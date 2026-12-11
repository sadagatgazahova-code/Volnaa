use crate::db::VolnaDB;
use argon2::{
    password_hash::{rand_core::OsRng, PasswordHash, PasswordHasher, PasswordVerifier, SaltString},
    Argon2,
};
use axum::http::{HeaderMap, StatusCode};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use rand::RngCore;
use sha2::{Digest, Sha256};
use std::time::{SystemTime, UNIX_EPOCH};

pub const SESSION_TTL_SECS: u64 = 86_400; // 24 hours

pub fn is_valid_id(id: &str) -> bool {
    !id.is_empty()
        && id.len() <= 64
        && id
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

pub fn hash_password(password: &str) -> Result<String, StatusCode> {
    if password.len() < 8 || password.len() > 256 {
        return Err(StatusCode::BAD_REQUEST);
    }
    let salt = SaltString::generate(&mut OsRng);
    let argon2 = Argon2::default();
    argon2
        .hash_password(password.as_bytes(), &salt)
        .map(|h| h.to_string())
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)
}

pub fn verify_password(password: &str, phc_hash: &str) -> bool {
    let Ok(parsed) = PasswordHash::new(phc_hash) else {
        return false;
    };
    Argon2::default()
        .verify_password(password.as_bytes(), &parsed)
        .is_ok()
}

fn hash_token(raw_token: &str) -> String {
    let digest = Sha256::digest(raw_token.as_bytes());
    URL_SAFE_NO_PAD.encode(digest)
}

pub fn issue_session(db: &VolnaDB, user_id: &str) -> Result<(String, u64), StatusCode> {
    let mut raw = [0u8; 32];
    OsRng.fill_bytes(&mut raw);
    let token = URL_SAFE_NO_PAD.encode(raw);
    let key = format!("session:{}", hash_token(&token));
    let now_secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();
    let expires_at = now_secs + SESSION_TTL_SECS;

    db.set(&key, user_id.as_bytes().to_vec(), Some(SESSION_TTL_SECS))
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    Ok((token, expires_at))
}

pub fn revoke_session(db: &VolnaDB, token: &str) {
    let key = format!("session:{}", hash_token(token));
    let _ = db.del(&key);
}

pub fn extract_bearer_token(headers: &HeaderMap) -> Option<String> {
    let auth = headers.get("authorization")?.to_str().ok()?;
    let stripped = auth.strip_prefix("Bearer ")?;
    if stripped.len() < 16 || stripped.len() > 256 {
        return None;
    }
    Some(stripped.to_string())
}

pub fn authenticate_token(db: &VolnaDB, token: &str) -> Option<String> {
    let key = format!("session:{}", hash_token(token));
    let bytes = db.get(&key)?;
    String::from_utf8(bytes).ok()
}

pub fn require_auth(db: &VolnaDB, headers: &HeaderMap) -> Result<String, StatusCode> {
    let token = extract_bearer_token(headers).ok_or(StatusCode::UNAUTHORIZED)?;
    authenticate_token(db, &token).ok_or(StatusCode::UNAUTHORIZED)
}
