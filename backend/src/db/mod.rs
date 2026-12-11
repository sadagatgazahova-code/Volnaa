use chacha20poly1305::{
    aead::{Aead, KeyInit},
    ChaCha20Poly1305, Nonce,
};
use crc32fast::Hasher;
use rand::RngCore;
use std::collections::{HashMap, HashSet, VecDeque};
use std::fs::{File, OpenOptions};
use std::io::{self, BufReader, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex, RwLock};
use std::time::{SystemTime, UNIX_EPOCH};
use tokio::sync::broadcast;

/// Default 512 MiB memory ceiling for VolnaDB.
pub const DEFAULT_MAX_MEMORY_BYTES: usize = 512 * 1024 * 1024;
const MAX_SINGLE_VALUE_BYTES: usize = 16 * 1024 * 1024;
const SHARD_COUNT: usize = 64;
const FRAME_MAGIC: &[u8; 4] = b"VLDB";
const FORMAT_VERSION: u8 = 1;
const FLAG_ENCRYPTED: u8 = 0x01;

#[repr(u8)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum OpCode {
    Set = 1,
    Del = 2,
    RPush = 3,
    LPush = 4,
    LTrim = 5,
    HSet = 6,
    HDel = 7,
    SAdd = 8,
    SRem = 9,
    Expire = 10,
}

impl OpCode {
    fn from_u8(v: u8) -> Option<Self> {
        match v {
            1 => Some(Self::Set),
            2 => Some(Self::Del),
            3 => Some(Self::RPush),
            4 => Some(Self::LPush),
            5 => Some(Self::LTrim),
            6 => Some(Self::HSet),
            7 => Some(Self::HDel),
            8 => Some(Self::SAdd),
            9 => Some(Self::SRem),
            10 => Some(Self::Expire),
            _ => None,
        }
    }
}

#[derive(Debug, Clone)]
pub enum DbValue {
    Bytes(Vec<u8>),
    List(VecDeque<Vec<u8>>),
    Hash(HashMap<String, Vec<u8>>),
    Set(HashSet<String>),
}

impl DbValue {
    fn byte_len(&self) -> usize {
        match self {
            DbValue::Bytes(b) => b.len(),
            DbValue::List(l) => l.iter().map(|v| v.len() + 24).sum(),
            DbValue::Hash(h) => h.iter().map(|(k, v)| k.len() + v.len() + 32).sum(),
            DbValue::Set(s) => s.iter().map(|v| v.len() + 24).sum(),
        }
    }
}

#[derive(Debug, Clone)]
struct Entry {
    value: DbValue,
    expires_at_ms: Option<u64>,
    last_access_ms: u64,
    byte_size: usize,
}

impl Entry {
    fn is_expired(&self, now_ms: u64) -> bool {
        matches!(self.expires_at_ms, Some(exp) if exp <= now_ms)
    }
}

#[derive(Debug, Clone, Copy)]
pub struct DbStats {
    pub used_memory_bytes: usize,
    pub max_memory_bytes: usize,
    pub key_count: usize,
    pub ops_written: u64,
    pub disk_file_bytes: u64,
}

struct WalWriter {
    file: File,
    bytes_written: u64,
    ops_written: u64,
}

/// Fast, sharded, Redis-compatible in-memory database engine with a strict
/// 512 MiB memory budget and immediate fsync-backed persistence straight to disk.
pub struct VolnaDB {
    path: PathBuf,
    shards: Vec<RwLock<HashMap<String, Entry>>>,
    wal: Mutex<WalWriter>,
    used_memory: AtomicUsize,
    max_memory: usize,
    ops_counter: AtomicU64,
    cipher: Option<ChaCha20Poly1305>,
    pubsub: RwLock<HashMap<String, broadcast::Sender<String>>>,
}

impl VolnaDB {
    pub fn open<P: AsRef<Path>>(
        path: P,
        max_memory_bytes: usize,
        encryption_key: Option<[u8; 32]>,
    ) -> io::Result<Arc<Self>> {
        let path_buf = path.as_ref().to_path_buf();
        if let Some(parent) = path_buf.parent() {
            if !parent.as_os_str().is_empty() {
                std::fs::create_dir_all(parent)?;
            }
        }

        let cipher = encryption_key.map(|k| ChaCha20Poly1305::new((&k).into()));

        let mut shards = Vec::with_capacity(SHARD_COUNT);
        for _ in 0..SHARD_COUNT {
            shards.push(RwLock::new(HashMap::new()));
        }

        let file = OpenOptions::new()
            .create(true)
            .read(true)
            .write(true)
            .open(&path_buf)?;
        let initial_len = file.metadata()?.len();

        let db = Arc::new(Self {
            path: path_buf,
            shards,
            wal: Mutex::new(WalWriter {
                file,
                bytes_written: initial_len,
                ops_written: 0,
            }),
            used_memory: AtomicUsize::new(0),
            max_memory: max_memory_bytes.max(64 * 1024),
            ops_counter: AtomicU64::new(0),
            cipher,
            pubsub: RwLock::new(HashMap::new()),
        });

        db.replay_wal()?;
        Ok(db)
    }

    fn now_ms() -> u64 {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_millis() as u64
    }

    fn shard_index(key: &str) -> usize {
        // FNV-1a 64-bit hash for fast uniform shard distribution
        let mut h: u64 = 0xcbf29ce484222325;
        for b in key.as_bytes() {
            h ^= *b as u64;
            h = h.wrapping_mul(0x100000001b3);
        }
        (h as usize) & (SHARD_COUNT - 1)
    }

    fn adjust_memory(&self, old_size: usize, new_size: usize) {
        if new_size >= old_size {
            self.used_memory
                .fetch_add(new_size - old_size, Ordering::Relaxed);
        } else {
            self.used_memory
                .fetch_sub(old_size - new_size, Ordering::Relaxed);
        }
    }

    fn ensure_memory_budget(&self, needed_bytes: usize) -> io::Result<()> {
        if needed_bytes > MAX_SINGLE_VALUE_BYTES || needed_bytes > self.max_memory {
            return Err(io::Error::new(
                io::ErrorKind::InvalidInput,
                "value exceeds memory budget",
            ));
        }

        let now = Self::now_ms();
        if self.used_memory.load(Ordering::Relaxed) + needed_bytes <= self.max_memory {
            return Ok(());
        }

        // Pass 1: purge expired keys across shards
        for shard_lock in &self.shards {
            let mut map = shard_lock.write().unwrap();
            let expired: Vec<String> = map
                .iter()
                .filter(|(_, e)| e.is_expired(now))
                .map(|(k, _)| k.clone())
                .collect();
            for k in expired {
                if let Some(removed) = map.remove(&k) {
                    self.adjust_memory(removed.byte_size, 0);
                }
            }
        }

        // Pass 2: LRU eviction of oldest-accessed keys if still over 512 MiB cap
        let mut attempts = 0;
        while self.used_memory.load(Ordering::Relaxed) + needed_bytes > self.max_memory
            && attempts < SHARD_COUNT * 4
        {
            let mut victim: Option<(usize, String, u64)> = None;
            for (idx, shard_lock) in self.shards.iter().enumerate() {
                let map = shard_lock.read().unwrap();
                for (k, e) in map.iter() {
                    match &victim {
                        None => victim = Some((idx, k.clone(), e.last_access_ms)),
                        Some((_, _, ts)) if e.last_access_ms < *ts => {
                            victim = Some((idx, k.clone(), e.last_access_ms));
                        }
                        _ => {}
                    }
                }
            }
            if let Some((idx, k, _)) = victim {
                let mut map = self.shards[idx].write().unwrap();
                if let Some(removed) = map.remove(&k) {
                    self.adjust_memory(removed.byte_size, 0);
                }
            } else {
                break;
            }
            attempts += 1;
        }

        Ok(())
    }

    fn encode_frame(
        &self,
        op: OpCode,
        expires_at_ms: u64,
        key: &str,
        field: &str,
        value: &[u8],
    ) -> io::Result<Vec<u8>> {
        let mut inner = Vec::with_capacity(1 + 8 + 4 + 4 + 4 + key.len() + field.len() + value.len());
        inner.push(op as u8);
        inner.extend_from_slice(&expires_at_ms.to_le_bytes());
        inner.extend_from_slice(&(key.len() as u32).to_le_bytes());
        inner.extend_from_slice(&(field.len() as u32).to_le_bytes());
        inner.extend_from_slice(&(value.len() as u32).to_le_bytes());
        inner.extend_from_slice(key.as_bytes());
        inner.extend_from_slice(field.as_bytes());
        inner.extend_from_slice(value);

        let (flags, payload) = if let Some(cipher) = &self.cipher {
            let mut nonce_bytes = [0u8; 12];
            rand::thread_rng().fill_bytes(&mut nonce_bytes);
            let nonce = Nonce::from_slice(&nonce_bytes);
            let ct = cipher
                .encrypt(nonce, inner.as_ref())
                .map_err(|_| io::Error::new(io::ErrorKind::Other, "WAL encryption failed"))?;
            let mut combined = Vec::with_capacity(12 + ct.len());
            combined.extend_from_slice(&nonce_bytes);
            combined.extend_from_slice(&ct);
            (FLAG_ENCRYPTED, combined)
        } else {
            (0u8, inner)
        };

        let mut hasher = Hasher::new();
        hasher.update(&[FORMAT_VERSION, flags]);
        hasher.update(&(payload.len() as u32).to_le_bytes());
        hasher.update(&payload);
        let crc = hasher.finalize();

        let mut frame = Vec::with_capacity(4 + 1 + 1 + 4 + 4 + payload.len());
        frame.extend_from_slice(FRAME_MAGIC);
        frame.push(FORMAT_VERSION);
        frame.push(flags);
        frame.extend_from_slice(&crc.to_le_bytes());
        frame.extend_from_slice(&(payload.len() as u32).to_le_bytes());
        frame.extend_from_slice(&payload);
        Ok(frame)
    }

    fn append_wal(
        &self,
        op: OpCode,
        expires_at_ms: u64,
        key: &str,
        field: &str,
        value: &[u8],
    ) -> io::Result<()> {
        let frame = self.encode_frame(op, expires_at_ms, key, field, value)?;
        let mut wal = self.wal.lock().unwrap();
        wal.file.seek(SeekFrom::End(0))?;
        wal.file.write_all(&frame)?;
        // Immediate persistence straight to disk ("сразу же это все летает в файл").
        wal.file.sync_data()?;
        wal.bytes_written += frame.len() as u64;
        wal.ops_written += 1;
        self.ops_counter.fetch_add(1, Ordering::Relaxed);
        Ok(())
    }

    fn replay_wal(&self) -> io::Result<()> {
        let mut wal = self.wal.lock().unwrap();
        wal.file.seek(SeekFrom::Start(0))?;
        let file_len = wal.file.metadata()?.len();
        let mut reader = BufReader::new(&wal.file);
        let mut valid_offset: u64 = 0;
        let now = Self::now_ms();

        loop {
            let mut header = [0u8; 14];
            match reader.read_exact(&mut header) {
                Ok(()) => {}
                Err(e) if e.kind() == io::ErrorKind::UnexpectedEof => break,
                Err(e) => return Err(e),
            }

            if &header[0..4] != FRAME_MAGIC || header[4] != FORMAT_VERSION {
                break;
            }
            let flags = header[5];
            let expected_crc = u32::from_le_bytes(header[6..10].try_into().unwrap());
            let payload_len = u32::from_le_bytes(header[10..14].try_into().unwrap()) as usize;
            if payload_len > MAX_SINGLE_VALUE_BYTES + 1024 {
                break;
            }

            let mut payload = vec![0u8; payload_len];
            if reader.read_exact(&mut payload).is_err() {
                break;
            }

            let mut hasher = Hasher::new();
            hasher.update(&[FORMAT_VERSION, flags]);
            hasher.update(&(payload_len as u32).to_le_bytes());
            hasher.update(&payload);
            if hasher.finalize() != expected_crc {
                break;
            }

            let inner = if (flags & FLAG_ENCRYPTED) != 0 {
                let cipher = self.cipher.as_ref().ok_or_else(|| {
                    io::Error::new(
                        io::ErrorKind::InvalidData,
                        "database file is encrypted; set VOLNA_DB_KEY",
                    )
                })?;
                if payload.len() < 12 + 16 {
                    break;
                }
                let nonce = Nonce::from_slice(&payload[0..12]);
                match cipher.decrypt(nonce, &payload[12..]) {
                    Ok(pt) => pt,
                    Err(_) => {
                        return Err(io::Error::new(
                            io::ErrorKind::PermissionDenied,
                            "invalid VOLNA_DB_KEY or corrupted frame",
                        ));
                    }
                }
            } else {
                payload
            };

            if inner.len() < 21 {
                break;
            }
            let Some(op) = OpCode::from_u8(inner[0]) else {
                break;
            };
            let expires_at_ms = u64::from_le_bytes(inner[1..9].try_into().unwrap());
            let key_len = u32::from_le_bytes(inner[9..13].try_into().unwrap()) as usize;
            let field_len = u32::from_le_bytes(inner[13..17].try_into().unwrap()) as usize;
            let val_len = u32::from_le_bytes(inner[17..21].try_into().unwrap()) as usize;
            if 21 + key_len + field_len + val_len != inner.len() {
                break;
            }

            let key = String::from_utf8_lossy(&inner[21..21 + key_len]).into_owned();
            let field = String::from_utf8_lossy(&inner[21 + key_len..21 + key_len + field_len]).into_owned();
            let val = inner[21 + key_len + field_len..].to_vec();

            let exp_opt = if expires_at_ms == 0 {
                None
            } else {
                Some(expires_at_ms)
            };

            self.apply_in_memory(op, &key, &field, val, exp_opt, now);
            valid_offset += 14 + payload_len as u64;
        }

        // Safely truncate torn tail if last frame was interrupted mid-write.
        if valid_offset < file_len {
            wal.file.set_len(valid_offset)?;
            wal.file.sync_data()?;
        }
        wal.file.seek(SeekFrom::End(0))?;
        wal.bytes_written = valid_offset;
        Ok(())
    }

    fn apply_in_memory(
        &self,
        op: OpCode,
        key: &str,
        field: &str,
        val: Vec<u8>,
        expires_at_ms: Option<u64>,
        now_ms: u64,
    ) {
        let idx = Self::shard_index(key);
        let mut map = self.shards[idx].write().unwrap();

        match op {
            OpCode::Set => {
                if matches!(expires_at_ms, Some(exp) if exp <= now_ms) {
                    if let Some(old) = map.remove(key) {
                        self.adjust_memory(old.byte_size, 0);
                    }
                    return;
                }
                let db_val = DbValue::Bytes(val);
                let sz = key.len() + db_val.byte_len() + 48;
                let old_sz = map.get(key).map(|e| e.byte_size).unwrap_or(0);
                map.insert(
                    key.to_string(),
                    Entry {
                        value: db_val,
                        expires_at_ms,
                        last_access_ms: now_ms,
                        byte_size: sz,
                    },
                );
                self.adjust_memory(old_sz, sz);
            }
            OpCode::Del => {
                if let Some(old) = map.remove(key) {
                    self.adjust_memory(old.byte_size, 0);
                }
            }
            OpCode::RPush | OpCode::LPush => {
                let entry = map.entry(key.to_string()).or_insert_with(|| Entry {
                    value: DbValue::List(VecDeque::new()),
                    expires_at_ms: None,
                    last_access_ms: now_ms,
                    byte_size: key.len() + 48,
                });
                let old_sz = entry.byte_size;
                if !matches!(entry.value, DbValue::List(_)) {
                    entry.value = DbValue::List(VecDeque::new());
                }
                if let DbValue::List(ref mut list) = entry.value {
                    if op == OpCode::RPush {
                        list.push_back(val);
                    } else {
                        list.push_front(val);
                    }
                }
                if expires_at_ms.is_some() {
                    entry.expires_at_ms = expires_at_ms;
                }
                entry.last_access_ms = now_ms;
                let new_sz = key.len() + entry.value.byte_len() + 48;
                entry.byte_size = new_sz;
                self.adjust_memory(old_sz, new_sz);
            }
            OpCode::LTrim => {
                if val.len() == 8 {
                    let max_keep = u64::from_le_bytes(val.try_into().unwrap()) as usize;
                    if let Some(entry) = map.get_mut(key) {
                        let old_sz = entry.byte_size;
                        if let DbValue::List(ref mut list) = entry.value {
                            while list.len() > max_keep {
                                list.pop_front();
                            }
                        }
                        let new_sz = key.len() + entry.value.byte_len() + 48;
                        entry.byte_size = new_sz;
                        self.adjust_memory(old_sz, new_sz);
                    }
                }
            }
            OpCode::HSet => {
                let entry = map.entry(key.to_string()).or_insert_with(|| Entry {
                    value: DbValue::Hash(HashMap::new()),
                    expires_at_ms: None,
                    last_access_ms: now_ms,
                    byte_size: key.len() + 48,
                });
                let old_sz = entry.byte_size;
                if !matches!(entry.value, DbValue::Hash(_)) {
                    entry.value = DbValue::Hash(HashMap::new());
                }
                if let DbValue::Hash(ref mut h) = entry.value {
                    h.insert(field.to_string(), val);
                }
                entry.last_access_ms = now_ms;
                let new_sz = key.len() + entry.value.byte_len() + 48;
                entry.byte_size = new_sz;
                self.adjust_memory(old_sz, new_sz);
            }
            OpCode::HDel => {
                if let Some(entry) = map.get_mut(key) {
                    let old_sz = entry.byte_size;
                    if let DbValue::Hash(ref mut h) = entry.value {
                        h.remove(field);
                    }
                    let new_sz = key.len() + entry.value.byte_len() + 48;
                    entry.byte_size = new_sz;
                    self.adjust_memory(old_sz, new_sz);
                }
            }
            OpCode::SAdd => {
                let entry = map.entry(key.to_string()).or_insert_with(|| Entry {
                    value: DbValue::Set(HashSet::new()),
                    expires_at_ms: None,
                    last_access_ms: now_ms,
                    byte_size: key.len() + 48,
                });
                let old_sz = entry.byte_size;
                if !matches!(entry.value, DbValue::Set(_)) {
                    entry.value = DbValue::Set(HashSet::new());
                }
                if let DbValue::Set(ref mut s) = entry.value {
                    s.insert(field.to_string());
                }
                entry.last_access_ms = now_ms;
                let new_sz = key.len() + entry.value.byte_len() + 48;
                entry.byte_size = new_sz;
                self.adjust_memory(old_sz, new_sz);
            }
            OpCode::SRem => {
                if let Some(entry) = map.get_mut(key) {
                    let old_sz = entry.byte_size;
                    if let DbValue::Set(ref mut s) = entry.value {
                        s.remove(field);
                    }
                    let new_sz = key.len() + entry.value.byte_len() + 48;
                    entry.byte_size = new_sz;
                    self.adjust_memory(old_sz, new_sz);
                }
            }
            OpCode::Expire => {
                if let Some(entry) = map.get_mut(key) {
                    entry.expires_at_ms = expires_at_ms;
                }
            }
        }
    }

    // --- Public Redis-like API ---

    pub fn set(&self, key: &str, value: Vec<u8>, ttl_secs: Option<u64>) -> io::Result<()> {
        self.ensure_memory_budget(key.len() + value.len() + 64)?;
        let now = Self::now_ms();
        let expires_at = ttl_secs.map(|s| now.saturating_add(s.saturating_mul(1000)));
        self.append_wal(OpCode::Set, expires_at.unwrap_or(0), key, "", &value)?;
        self.apply_in_memory(OpCode::Set, key, "", value, expires_at, now);
        Ok(())
    }

    pub fn get(&self, key: &str) -> Option<Vec<u8>> {
        let now = Self::now_ms();
        let idx = Self::shard_index(key);
        let expired = {
            let map = self.shards[idx].read().unwrap();
            match map.get(key) {
                Some(entry) if entry.is_expired(now) => true,
                Some(entry) => {
                    return match &entry.value {
                        DbValue::Bytes(b) => Some(b.clone()),
                        _ => None,
                    };
                }
                None => return None,
            }
        };
        if expired {
            let mut map = self.shards[idx].write().unwrap();
            if let Some(old) = map.remove(key) {
                self.adjust_memory(old.byte_size, 0);
            }
        }
        None
    }

    pub fn del(&self, key: &str) -> io::Result<bool> {
        let idx = Self::shard_index(key);
        let existed = self.shards[idx].read().unwrap().contains_key(key);
        if existed {
            self.append_wal(OpCode::Del, 0, key, "", &[])?;
            self.apply_in_memory(OpCode::Del, key, "", Vec::new(), None, Self::now_ms());
        }
        Ok(existed)
    }

    #[allow(dead_code)]
    pub fn expire(&self, key: &str, ttl_secs: u64) -> io::Result<bool> {
        let idx = Self::shard_index(key);
        if !self.shards[idx].read().unwrap().contains_key(key) {
            return Ok(false);
        }
        let now = Self::now_ms();
        let exp = now.saturating_add(ttl_secs.saturating_mul(1000));
        self.append_wal(OpCode::Expire, exp, key, "", &[])?;
        self.apply_in_memory(OpCode::Expire, key, "", Vec::new(), Some(exp), now);
        Ok(true)
    }

    pub fn rpush(&self, key: &str, value: Vec<u8>, ttl_secs: Option<u64>) -> io::Result<()> {
        self.ensure_memory_budget(key.len() + value.len() + 64)?;
        let now = Self::now_ms();
        let exp = ttl_secs.map(|s| now.saturating_add(s.saturating_mul(1000)));
        self.append_wal(OpCode::RPush, exp.unwrap_or(0), key, "", &value)?;
        self.apply_in_memory(OpCode::RPush, key, "", value, exp, now);
        Ok(())
    }

    pub fn ltrim_tail(&self, key: &str, max_keep: usize) -> io::Result<()> {
        let payload = (max_keep as u64).to_le_bytes().to_vec();
        self.append_wal(OpCode::LTrim, 0, key, "", &payload)?;
        self.apply_in_memory(OpCode::LTrim, key, "", payload, None, Self::now_ms());
        Ok(())
    }

    pub fn lrange(&self, key: &str, limit_tail: usize) -> Vec<Vec<u8>> {
        let now = Self::now_ms();
        let idx = Self::shard_index(key);
        let map = self.shards[idx].read().unwrap();
        let Some(entry) = map.get(key) else {
            return Vec::new();
        };
        if entry.is_expired(now) {
            return Vec::new();
        }
        match &entry.value {
            DbValue::List(list) => {
                if limit_tail == 0 || list.len() <= limit_tail {
                    list.iter().cloned().collect()
                } else {
                    list.iter().skip(list.len() - limit_tail).cloned().collect()
                }
            }
            _ => Vec::new(),
        }
    }

    pub fn hset(&self, key: &str, field: &str, value: Vec<u8>) -> io::Result<()> {
        self.ensure_memory_budget(key.len() + field.len() + value.len() + 64)?;
        self.append_wal(OpCode::HSet, 0, key, field, &value)?;
        self.apply_in_memory(OpCode::HSet, key, field, value, None, Self::now_ms());
        Ok(())
    }

    pub fn hget(&self, key: &str, field: &str) -> Option<Vec<u8>> {
        let now = Self::now_ms();
        let idx = Self::shard_index(key);
        let map = self.shards[idx].read().unwrap();
        let entry = map.get(key)?;
        if entry.is_expired(now) {
            return None;
        }
        match &entry.value {
            DbValue::Hash(h) => h.get(field).cloned(),
            _ => None,
        }
    }

    pub fn hgetall(&self, key: &str) -> Vec<(String, Vec<u8>)> {
        let now = Self::now_ms();
        let idx = Self::shard_index(key);
        let map = self.shards[idx].read().unwrap();
        let Some(entry) = map.get(key) else {
            return Vec::new();
        };
        if entry.is_expired(now) {
            return Vec::new();
        }
        match &entry.value {
            DbValue::Hash(h) => h.iter().map(|(k, v)| (k.clone(), v.clone())).collect(),
            _ => Vec::new(),
        }
    }

    pub fn sadd(&self, key: &str, member: &str) -> io::Result<()> {
        self.ensure_memory_budget(key.len() + member.len() + 64)?;
        self.append_wal(OpCode::SAdd, 0, key, member, &[])?;
        self.apply_in_memory(OpCode::SAdd, key, member, Vec::new(), None, Self::now_ms());
        Ok(())
    }

    pub fn smembers(&self, key: &str) -> Vec<String> {
        let now = Self::now_ms();
        let idx = Self::shard_index(key);
        let map = self.shards[idx].read().unwrap();
        let Some(entry) = map.get(key) else {
            return Vec::new();
        };
        if entry.is_expired(now) {
            return Vec::new();
        }
        match &entry.value {
            DbValue::Set(s) => s.iter().cloned().collect(),
            _ => Vec::new(),
        }
    }

    #[allow(dead_code)]
    pub fn keys_with_prefix(&self, prefix: &str) -> Vec<String> {
        let now = Self::now_ms();
        let mut result = Vec::new();
        for shard_lock in &self.shards {
            let map = shard_lock.read().unwrap();
            for (k, e) in map.iter() {
                if !e.is_expired(now) && k.starts_with(prefix) {
                    result.push(k.clone());
                }
            }
        }
        result
    }

    /// Rewrites live, non-expired entries into a fresh file and atomically swaps it over `volna.vdb`.
    pub fn compact(&self) -> io::Result<()> {
        let now = Self::now_ms();
        let tmp_path = self.path.with_extension("vdb.tmp");
        let mut wal = self.wal.lock().unwrap();
        let mut tmp_file = OpenOptions::new()
            .create(true)
            .truncate(true)
            .write(true)
            .open(&tmp_path)?;
        let mut total_bytes: u64 = 0;

        for shard_lock in &self.shards {
            let map = shard_lock.read().unwrap();
            for (k, entry) in map.iter() {
                if entry.is_expired(now) {
                    continue;
                }
                let exp = entry.expires_at_ms.unwrap_or(0);
                match &entry.value {
                    DbValue::Bytes(b) => {
                        let f = self.encode_frame(OpCode::Set, exp, k, "", b)?;
                        tmp_file.write_all(&f)?;
                        total_bytes += f.len() as u64;
                    }
                    DbValue::List(list) => {
                        for item in list {
                            let f = self.encode_frame(OpCode::RPush, exp, k, "", item)?;
                            tmp_file.write_all(&f)?;
                            total_bytes += f.len() as u64;
                        }
                    }
                    DbValue::Hash(h) => {
                        for (field, v) in h {
                            let f = self.encode_frame(OpCode::HSet, 0, k, field, v)?;
                            tmp_file.write_all(&f)?;
                            total_bytes += f.len() as u64;
                        }
                    }
                    DbValue::Set(s) => {
                        for member in s {
                            let f = self.encode_frame(OpCode::SAdd, 0, k, member, &[])?;
                            tmp_file.write_all(&f)?;
                            total_bytes += f.len() as u64;
                        }
                    }
                }
            }
        }

        tmp_file.sync_all()?;
        drop(tmp_file);
        std::fs::rename(&tmp_path, &self.path)?;

        let reopened = OpenOptions::new()
            .create(true)
            .read(true)
            .write(true)
            .open(&self.path)?;
        wal.file = reopened;
        wal.file.seek(SeekFrom::End(0))?;
        wal.bytes_written = total_bytes;
        Ok(())
    }

    pub fn publish(&self, channel: &str, payload: String) {
        let sender = {
            let map = self.pubsub.read().unwrap();
            map.get(channel).cloned()
        };
        if let Some(tx) = sender {
            let _ = tx.send(payload);
        }
    }

    pub fn subscribe(&self, channel: &str) -> broadcast::Receiver<String> {
        let mut map = self.pubsub.write().unwrap();
        let tx = map
            .entry(channel.to_string())
            .or_insert_with(|| broadcast::channel(128).0);
        tx.subscribe()
    }

    pub fn stats(&self) -> DbStats {
        let now = Self::now_ms();
        let mut keys = 0usize;
        for shard_lock in &self.shards {
            let map = shard_lock.read().unwrap();
            keys += map.values().filter(|e| !e.is_expired(now)).count();
        }
        let disk_bytes = self.wal.lock().unwrap().bytes_written;
        DbStats {
            used_memory_bytes: self.used_memory.load(Ordering::Relaxed),
            max_memory_bytes: self.max_memory,
            key_count: keys,
            ops_written: self.ops_counter.load(Ordering::Relaxed),
            disk_file_bytes: disk_bytes,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Duration;

    fn temp_db_path(name: &str) -> PathBuf {
        let mut p = std::env::temp_dir();
        let nonce: u64 = rand::random();
        p.push(format!("volnadb_test_{}_{}.vdb", name, nonce));
        p
    }

    #[test]
    fn persists_immediately_and_recovers_after_reopen() {
        let path = temp_db_path("persist");
        {
            let db = VolnaDB::open(&path, 4 * 1024 * 1024, None).unwrap();
            db.set("user:1", b"alice".to_vec(), None).unwrap();
            db.rpush("chat:1:2", b"enc-frame-1".to_vec(), None).unwrap();
            db.rpush("chat:1:2", b"enc-frame-2".to_vec(), None).unwrap();
            db.hset("keys", "1", b"pubkey-alice".to_vec()).unwrap();
            db.sadd("peers:1", "2").unwrap();
        }

        // Reopen from disk and confirm every structure survived
        let db2 = VolnaDB::open(&path, 4 * 1024 * 1024, None).unwrap();
        assert_eq!(db2.get("user:1"), Some(b"alice".to_vec()));
        assert_eq!(
            db2.lrange("chat:1:2", 10),
            vec![b"enc-frame-1".to_vec(), b"enc-frame-2".to_vec()]
        );
        assert_eq!(db2.hget("keys", "1"), Some(b"pubkey-alice".to_vec()));
        assert_eq!(db2.smembers("peers:1"), vec!["2".to_string()]);
        let _ = std::fs::remove_file(&path);
    }

    #[test]
    fn encrypts_wal_at_rest_and_hides_plaintext_on_disk() {
        let path = temp_db_path("encrypted");
        let key = [0x42u8; 32];
        {
            let db = VolnaDB::open(&path, 4 * 1024 * 1024, Some(key)).unwrap();
            db.set("secret_key", b"TOP_SECRET_PAYLOAD_999".to_vec(), None)
                .unwrap();
        }

        // Raw bytes on disk must NOT contain the plaintext or key name
        let raw = std::fs::read(&path).unwrap();
        let raw_str = String::from_utf8_lossy(&raw);
        assert!(!raw_str.contains("TOP_SECRET_PAYLOAD_999"));
        assert!(!raw_str.contains("secret_key"));

        // Reopening with correct key recovers exact value
        let db2 = VolnaDB::open(&path, 4 * 1024 * 1024, Some(key)).unwrap();
        assert_eq!(
            db2.get("secret_key"),
            Some(b"TOP_SECRET_PAYLOAD_999".to_vec())
        );

        // Wrong key must fail cleanly
        let wrong = VolnaDB::open(&path, 4 * 1024 * 1024, Some([0x99u8; 32]));
        assert!(wrong.is_err());
        let _ = std::fs::remove_file(&path);
    }

    #[test]
    fn handles_torn_tail_and_compaction() {
        let path = temp_db_path("compact");
        {
            let db = VolnaDB::open(&path, 4 * 1024 * 1024, None).unwrap();
            db.set("keep", b"alive".to_vec(), None).unwrap();
            db.set("drop", b"temp".to_vec(), None).unwrap();
            db.del("drop").unwrap();
            db.compact().unwrap();
        }
        // Append garbage bytes simulating power loss mid-write
        {
            let mut f = OpenOptions::new().append(true).open(&path).unwrap();
            f.write_all(b"VLDB\x01\x00BROKEN_PARTIAL").unwrap();
        }
        let db2 = VolnaDB::open(&path, 4 * 1024 * 1024, None).unwrap();
        assert_eq!(db2.get("keep"), Some(b"alive".to_vec()));
        assert_eq!(db2.get("drop"), None);
        let _ = std::fs::remove_file(&path);
    }

    #[test]
    fn enforces_memory_ceiling_and_ttl() {
        let path = temp_db_path("budget");
        let db = VolnaDB::open(&path, 64 * 1024, None).unwrap();
        db.set("ephemeral", b"gone".to_vec(), Some(1)).unwrap();
        std::thread::sleep(Duration::from_millis(1100));
        assert_eq!(db.get("ephemeral"), None);

        for i in 0..40 {
            let k = format!("k{}", i);
            db.set(&k, vec![0xAB; 4096], None).unwrap();
        }
        assert!(db.stats().used_memory_bytes <= 64 * 1024);
        let _ = std::fs::remove_file(&path);
    }
}
