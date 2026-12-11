mod auth;
mod db;
mod models;

use crate::auth::{
    authenticate_token, extract_bearer_token, hash_password, is_valid_id, issue_session,
    require_auth, revoke_session, verify_password,
};
use crate::db::{VolnaDB, DEFAULT_MAX_MEMORY_BYTES};
use crate::models::{
    BaseResponse, EncryptedChatMessage, HealthResponse, LoginRequest, Notification, Post,
    RegisterRequest, SendEncryptedMessageRequest, SessionRequest, SessionResponse, Story, User,
    VolnaEnvelope,
};
use axum::{
    extract::{
        ws::{Message as WsMessage, WebSocket, WebSocketUpgrade},
        DefaultBodyLimit, Path, Query, State,
    },
    http::{header, HeaderMap, HeaderValue, StatusCode},
    middleware::{self, Next},
    response::{IntoResponse, Response},
    routing::{get, post},
    Json, Router,
};
use futures_util::{SinkExt, StreamExt};
use rand::RngCore;
use serde::Deserialize;
use sha2::{Digest, Sha256};
use std::collections::HashMap;
use std::net::SocketAddr;
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

const MAX_CHAT_HISTORY: usize = 500;
const MAX_ENVELOPE_FIELD_LEN: usize = 131_072; // 128 KiB

#[derive(Clone)]
struct AppState {
    db: Arc<VolnaDB>,
}

#[tokio::main]
async fn main() {
    let mut cli_port: Option<String> = None;
    let mut cli_addr: Option<String> = None;
    let mut args = std::env::args().skip(1);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--port" | "-p" => cli_port = args.next(),
            "--addr" | "-a" => cli_addr = args.next(),
            _ => {}
        }
    }

    let addr_str = cli_addr
        .or_else(|| std::env::var("VOLNA_ADDR").ok())
        .unwrap_or_else(|| {
            let port = cli_port
                .or_else(|| std::env::var("VOLNA_PORT").ok())
                .unwrap_or_else(|| "20833".to_string());
            format!("0.0.0.0:{}", port)
        });
    let db_path = std::env::var("VOLNA_DB_PATH").unwrap_or_else(|_| "data/volna.vdb".to_string());
    let max_mb: usize = std::env::var("VOLNA_DB_MAX_MB")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(512);
    let max_bytes = max_mb
        .checked_mul(1024 * 1024)
        .unwrap_or(DEFAULT_MAX_MEMORY_BYTES);

    let enc_key = std::env::var("VOLNA_DB_KEY")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .map(|raw| {
            let hash = Sha256::digest(raw.as_bytes());
            let mut key = [0u8; 32];
            key.copy_from_slice(&hash);
            key
        });

    let db = VolnaDB::open(&db_path, max_bytes, enc_key)
        .expect("Failed to open VolnaDB storage file");
    seed_initial_data(&db);

    let state = AppState { db: db.clone() };
    let app = build_router(state);

    let addr: SocketAddr = addr_str
        .parse()
        .expect("Invalid VOLNA_ADDR / PORT bind address");
    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .expect("Failed to bind single-port listener");

    // Deliberately minimal startup line — zero PII, zero client IP logging.
    println!(
        "volna-server listening on {} (db={}, budget={}MB)",
        addr, db_path, max_mb
    );

    axum::serve(listener, app)
        .with_graceful_shutdown(shutdown_signal())
        .await
        .expect("Server runtime error");

    let _ = db.compact();
}

fn build_router(state: AppState) -> Router {
    Router::new()
        .route("/", get(health))
        .route("/api/health", get(health))
        .route("/api/auth/register", post(register))
        .route("/api/auth/login", post(login))
        .route("/api/auth/session", post(establish_session))
        .route("/api/auth/logout", post(logout))
        .route("/api/users", get(get_users))
        .route("/api/users/:id/key", get(get_user_key))
        .route("/api/posts", get(get_posts))
        .route("/api/stories", get(get_stories))
        .route("/api/notifications", get(get_notifications))
        .route(
            "/api/chats/:peer_id/messages",
            get(get_chat_messages).post(send_chat_message),
        )
        .route("/ws", get(ws_handler))
        .layer(DefaultBodyLimit::max(256 * 1024))
        .layer(middleware::from_fn(security_headers))
        .with_state(state)
}

async fn security_headers(req: axum::extract::Request, next: Next) -> Response {
    let mut res = if req.method() == axum::http::Method::OPTIONS {
        StatusCode::NO_CONTENT.into_response()
    } else {
        next.run(req).await
    };
    let headers = res.headers_mut();
    headers.insert(
        header::ACCESS_CONTROL_ALLOW_ORIGIN,
        HeaderValue::from_static("*"),
    );
    headers.insert(
        header::ACCESS_CONTROL_ALLOW_METHODS,
        HeaderValue::from_static("GET, POST, OPTIONS"),
    );
    headers.insert(
        header::ACCESS_CONTROL_ALLOW_HEADERS,
        HeaderValue::from_static("Authorization, Content-Type"),
    );
    headers.insert(
        header::X_CONTENT_TYPE_OPTIONS,
        HeaderValue::from_static("nosniff"),
    );
    headers.insert(
        header::CACHE_CONTROL,
        HeaderValue::from_static("no-store, no-cache, must-revalidate"),
    );
    headers.insert(
        header::REFERRER_POLICY,
        HeaderValue::from_static("no-referrer"),
    );
    res
}

async fn shutdown_signal() {
    let _ = tokio::signal::ctrl_c().await;
}

fn chat_pair_key(a: &str, b: &str) -> String {
    if a <= b {
        format!("chat:{}:{}", a, b)
    } else {
        format!("chat:{}:{}", b, a)
    }
}

fn validate_envelope(env: &VolnaEnvelope) -> bool {
    !env.ephemeral_pub_key.is_empty()
        && env.ephemeral_pub_key.len() <= 128
        && !env.nonce.is_empty()
        && env.nonce.len() <= 64
        && !env.ciphertext.is_empty()
        && env.ciphertext.len() <= MAX_ENVELOPE_FIELD_LEN
}

fn current_hm_label() -> String {
    let secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();
    let mins_day = (secs / 60) % 1440;
    format!("{:02}:{:02}", mins_day / 60, mins_day % 60)
}

fn random_msg_id() -> String {
    let mut b = [0u8; 12];
    rand::thread_rng().fill_bytes(&mut b);
    let mut s = String::with_capacity(24);
    for byte in b {
        s.push_str(&format!("{:02x}", byte));
    }
    s
}

// --- Handlers ---

async fn health(State(state): State<AppState>) -> Json<HealthResponse> {
    let st = state.db.stats();
    Json(HealthResponse {
        status: "ok",
        db_used_bytes: st.used_memory_bytes,
        db_max_bytes: st.max_memory_bytes,
        db_keys: st.key_count,
        db_disk_bytes: st.disk_file_bytes,
        db_ops_written: st.ops_written,
    })
}

async fn register(
    State(state): State<AppState>,
    Json(req): Json<RegisterRequest>,
) -> Result<Json<SessionResponse>, StatusCode> {
    if !is_valid_id(&req.username) || req.public_key.len() > 128 || req.public_key.is_empty() {
        return Err(StatusCode::BAD_REQUEST);
    }
    let cred_key = format!("cred:{}", req.username);
    if state.db.get(&cred_key).is_some() {
        return Err(StatusCode::CONFLICT);
    }

    let phc = hash_password(&req.password)?;
    state
        .db
        .set(&cred_key, phc.into_bytes(), None)
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;

    let user = User {
        id: req.username.clone(),
        name: req.display_name.unwrap_or_else(|| req.username.clone()),
        profile_image: "https://cdn.pixabay.com/photo/2023/05/28/03/34/flowers-8022731_1280.jpg"
            .to_string(),
        bio: "".to_string(),
        links: vec![],
        follower_ids: vec![],
        following_ids: vec![],
        post_ids: vec![],
        story_ids: vec![],
        public_key: req.public_key,
    };
    let encoded = serde_json::to_vec(&user).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    state
        .db
        .hset("users", &user.id, encoded)
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;

    let (token, expires_at) = issue_session(&state.db, &user.id)?;
    Ok(Json(SessionResponse {
        token,
        user_id: user.id,
        expires_at,
    }))
}

async fn login(
    State(state): State<AppState>,
    Json(req): Json<LoginRequest>,
) -> Result<Json<SessionResponse>, StatusCode> {
    if !is_valid_id(&req.username) {
        return Err(StatusCode::BAD_REQUEST);
    }
    let cred_key = format!("cred:{}", req.username);
    let stored = state.db.get(&cred_key).ok_or(StatusCode::UNAUTHORIZED)?;
    let phc = String::from_utf8(stored).map_err(|_| StatusCode::UNAUTHORIZED)?;
    if !verify_password(&req.password, &phc) {
        return Err(StatusCode::UNAUTHORIZED);
    }

    if let Some(pk) = req.public_key.filter(|p| !p.is_empty() && p.len() <= 128) {
        if let Some(raw_user) = state.db.hget("users", &req.username) {
            if let Ok(mut user) = serde_json::from_slice::<User>(&raw_user) {
                user.public_key = pk;
                if let Ok(encoded) = serde_json::to_vec(&user) {
                    let _ = state.db.hset("users", &user.id, encoded);
                }
            }
        }
    }

    let (token, expires_at) = issue_session(&state.db, &req.username)?;
    Ok(Json(SessionResponse {
        token,
        user_id: req.username,
        expires_at,
    }))
}

async fn establish_session(
    State(state): State<AppState>,
    Json(req): Json<SessionRequest>,
) -> Result<Json<SessionResponse>, StatusCode> {
    if !is_valid_id(&req.user_id) || req.public_key.is_empty() || req.public_key.len() > 128 {
        return Err(StatusCode::BAD_REQUEST);
    }
    // Password-registered accounts must log in via /api/auth/login.
    if state.db.get(&format!("cred:{}", req.user_id)).is_some() {
        return Err(StatusCode::FORBIDDEN);
    }

    if let Some(raw_user) = state.db.hget("users", &req.user_id) {
        if let Ok(mut user) = serde_json::from_slice::<User>(&raw_user) {
            user.public_key = req.public_key;
            if let Ok(encoded) = serde_json::to_vec(&user) {
                let _ = state.db.hset("users", &user.id, encoded);
            }
        }
    } else {
        let user = User {
            id: req.user_id.clone(),
            name: req.display_name,
            profile_image:
                "https://cdn.pixabay.com/photo/2023/05/28/03/34/flowers-8022731_1280.jpg"
                    .to_string(),
            bio: "".to_string(),
            links: vec![],
            follower_ids: vec![],
            following_ids: vec![],
            post_ids: vec![],
            story_ids: vec![],
            public_key: req.public_key,
        };
        if let Ok(encoded) = serde_json::to_vec(&user) {
            let _ = state.db.hset("users", &user.id, encoded);
        }
    }

    let (token, expires_at) = issue_session(&state.db, &req.user_id)?;
    Ok(Json(SessionResponse {
        token,
        user_id: req.user_id,
        expires_at,
    }))
}

async fn logout(State(state): State<AppState>, headers: HeaderMap) -> StatusCode {
    if let Some(token) = extract_bearer_token(&headers) {
        revoke_session(&state.db, &token);
    }
    StatusCode::NO_CONTENT
}

async fn get_users(State(state): State<AppState>) -> Json<BaseResponse<User>> {
    let mut users: Vec<User> = state
        .db
        .hgetall("users")
        .into_iter()
        .filter_map(|(_, v)| serde_json::from_slice::<User>(&v).ok())
        .collect();
    users.sort_by(|a, b| a.id.cmp(&b.id));
    Json(BaseResponse {
        kind: "success_user".to_string(),
        data: users,
    })
}

async fn get_user_key(
    State(state): State<AppState>,
    Path(id): Path<String>,
) -> Result<Json<HashMap<&'static str, String>>, StatusCode> {
    if !is_valid_id(&id) {
        return Err(StatusCode::BAD_REQUEST);
    }
    let raw = state.db.hget("users", &id).ok_or(StatusCode::NOT_FOUND)?;
    let user: User = serde_json::from_slice(&raw).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    let mut out = HashMap::new();
    out.insert("userId", user.id);
    out.insert("publicKey", user.public_key);
    Ok(Json(out))
}

async fn get_posts(State(state): State<AppState>) -> Json<BaseResponse<Post>> {
    let posts: Vec<Post> = state
        .db
        .lrange("posts", 100)
        .into_iter()
        .filter_map(|v| serde_json::from_slice::<Post>(&v).ok())
        .collect();
    Json(BaseResponse {
        kind: "success_post".to_string(),
        data: posts,
    })
}

async fn get_stories(State(state): State<AppState>) -> Json<BaseResponse<Story>> {
    let stories: Vec<Story> = state
        .db
        .lrange("stories", 100)
        .into_iter()
        .filter_map(|v| serde_json::from_slice::<Story>(&v).ok())
        .collect();
    Json(BaseResponse {
        kind: "success_story".to_string(),
        data: stories,
    })
}

async fn get_notifications(State(state): State<AppState>) -> Json<BaseResponse<Notification>> {
    let items: Vec<Notification> = state
        .db
        .lrange("notifications", 100)
        .into_iter()
        .filter_map(|v| serde_json::from_slice::<Notification>(&v).ok())
        .collect();
    Json(BaseResponse {
        kind: "success_notification".to_string(),
        data: items,
    })
}

async fn get_chat_messages(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(peer_id): Path<String>,
) -> Result<Json<BaseResponse<EncryptedChatMessage>>, StatusCode> {
    if !is_valid_id(&peer_id) {
        return Err(StatusCode::BAD_REQUEST);
    }
    let caller_id = require_auth(&state.db, &headers)?;
    let key = chat_pair_key(&caller_id, &peer_id);
    let msgs: Vec<EncryptedChatMessage> = state
        .db
        .lrange(&key, MAX_CHAT_HISTORY)
        .into_iter()
        .filter_map(|raw| serde_json::from_slice::<EncryptedChatMessage>(&raw).ok())
        .collect();

    Ok(Json(BaseResponse {
        kind: "success_messages".to_string(),
        data: msgs,
    }))
}

async fn send_chat_message(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(peer_id): Path<String>,
    Json(req): Json<SendEncryptedMessageRequest>,
) -> Result<Json<EncryptedChatMessage>, StatusCode> {
    if !is_valid_id(&peer_id)
        || !validate_envelope(&req.recipient_envelope)
        || !validate_envelope(&req.sender_envelope)
    {
        return Err(StatusCode::BAD_REQUEST);
    }
    let caller_id = require_auth(&state.db, &headers)?;
    let msg = EncryptedChatMessage {
        id: random_msg_id(),
        sender_id: caller_id.clone(),
        recipient_id: peer_id.clone(),
        time_stamp: current_hm_label(),
        is_seen: false,
        recipient_envelope: req.recipient_envelope,
        sender_envelope: req.sender_envelope,
    };

    let encoded = serde_json::to_vec(&msg).map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    let key = chat_pair_key(&caller_id, &peer_id);
    state
        .db
        .rpush(&key, encoded, req.ttl_secs)
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
    let _ = state.db.ltrim_tail(&key, MAX_CHAT_HISTORY);

    if let Ok(json_str) = serde_json::to_string(&msg) {
        state.db.publish(&format!("inbox:{}", peer_id), json_str);
    }

    Ok(Json(msg))
}

#[derive(Deserialize)]
struct WsQuery {
    token: Option<String>,
}

async fn ws_handler(
    ws: WebSocketUpgrade,
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(query): Query<WsQuery>,
) -> Result<impl IntoResponse, StatusCode> {
    let token = extract_bearer_token(&headers)
        .or(query.token)
        .ok_or(StatusCode::UNAUTHORIZED)?;
    let user_id = authenticate_token(&state.db, &token).ok_or(StatusCode::UNAUTHORIZED)?;
    Ok(ws.on_upgrade(move |socket| handle_ws(socket, state, user_id)))
}

async fn handle_ws(socket: WebSocket, state: AppState, user_id: String) {
    let (mut sender, mut receiver) = socket.split();
    let mut rx = state.db.subscribe(&format!("inbox:{}", user_id));

    let forward_task = tokio::spawn(async move {
        while let Ok(payload) = rx.recv().await {
            if sender.send(WsMessage::Text(payload)).await.is_err() {
                break;
            }
        }
    });

    while let Some(Ok(frame)) = receiver.next().await {
        if matches!(frame, WsMessage::Close(_)) {
            break;
        }
    }

    forward_task.abort();
}

fn seed_initial_data(db: &VolnaDB) {
    if !db.hgetall("users").is_empty() {
        return;
    }

    // Standard RFC 7748 valid 32-byte X25519 base64url demo peer keys
    let demo_users = vec![
        User {
            id: "12340".to_string(),
            name: "Вы".to_string(),
            profile_image:
                "https://cdn.pixabay.com/photo/2023/05/28/03/34/flowers-8022731_1280.jpg"
                    .to_string(),
            bio: "На связи в Волне".to_string(),
            links: vec![],
            follower_ids: vec!["12341".into(), "12342".into(), "12343".into()],
            following_ids: vec!["12341".into(), "12342".into(), "12343".into()],
            post_ids: vec!["123451".into()],
            story_ids: vec!["1234561".into()],
            public_key: "hSDwCYkwp1R0i33ctD73Wg2_Og0mOBr066SpjqqbTmo".to_string(),
        },
        User {
            id: "12341".to_string(),
            name: "Алина".to_string(),
            profile_image:
                "https://cdn.pixabay.com/photo/2023/07/14/10/50/flower-8126748_1280.jpg"
                    .to_string(),
            bio: "Дизайн и море".to_string(),
            links: vec![],
            follower_ids: vec!["12340".into(), "12342".into()],
            following_ids: vec!["12340".into()],
            post_ids: vec!["123452".into()],
            story_ids: vec!["1234562".into()],
            public_key: "3p7bfXt9wbTTW2HC7OQ1Nz-DQ8hbeGdNrfx-FG-IK08".to_string(),
        },
        User {
            id: "12342".to_string(),
            name: "Дмитрий".to_string(),
            profile_image:
                "https://vectorportal.com/storage/bD8Fzwwh5EDWD8YJkJfCCQCwQ8pxMUBIQaCbmKaZ.jpg"
                    .to_string(),
            bio: "Путешествия".to_string(),
            links: vec![],
            follower_ids: vec!["12340".into()],
            following_ids: vec!["12340".into(), "12341".into()],
            post_ids: vec![],
            story_ids: vec![],
            public_key: "3p7bfXt9wbTTW2HC7OQ1Nz-DQ8hbeGdNrfx-FG-IK08".to_string(),
        },
        User {
            id: "12343".to_string(),
            name: "Кира".to_string(),
            profile_image:
                "https://vectorportal.com/storage/anime-avatar.jpg".to_string(),
            bio: "Фотография".to_string(),
            links: vec![],
            follower_ids: vec!["12340".into()],
            following_ids: vec!["12340".into()],
            post_ids: vec![],
            story_ids: vec![],
            public_key: "3p7bfXt9wbTTW2HC7OQ1Nz-DQ8hbeGdNrfx-FG-IK08".to_string(),
        },
    ];

    for user in demo_users {
        if let Ok(bytes) = serde_json::to_vec(&user) {
            let _ = db.hset("users", &user.id, bytes);
        }
    }

    let posts = vec![
        Post {
            id: "123451".to_string(),
            user_id: "12340".to_string(),
            post_image:
                "https://cdn.pixabay.com/photo/2023/05/28/03/34/flowers-8022731_1280.jpg"
                    .to_string(),
            caption: "Тихое утро у воды".to_string(),
            like_count: 18,
        },
        Post {
            id: "123452".to_string(),
            user_id: "12341".to_string(),
            post_image:
                "https://cdn.pixabay.com/photo/2023/07/14/10/50/flower-8126748_1280.jpg"
                    .to_string(),
            caption: "Синий горизонт".to_string(),
            like_count: 34,
        },
    ];
    for p in posts {
        if let Ok(bytes) = serde_json::to_vec(&p) {
            let _ = db.rpush("posts", bytes, None);
        }
    }

    let stories = vec![Story {
        id: "1234562".to_string(),
        user_id: "12341".to_string(),
        name: Some("Море".to_string()),
        image: "https://cdn.pixabay.com/photo/2023/07/14/10/50/flower-8126748_1280.jpg".to_string(),
        like_count: 12,
    }];
    for s in stories {
        if let Ok(bytes) = serde_json::to_vec(&s) {
            let _ = db.rpush("stories", bytes, None);
        }
    }

    let notif = Notification {
        id: "n1".to_string(),
        image: "https://cdn.pixabay.com/photo/2023/07/14/10/50/flower-8126748_1280.jpg".to_string(),
        title: "Добро пожаловать в Волну".to_string(),
        time_date: SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs() as i64,
        action_by: "Волна".to_string(),
    };
    if let Ok(bytes) = serde_json::to_vec(&notif) {
        let _ = db.rpush("notifications", bytes, None);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};
    use tokio::net::TcpStream;

    async fn http_req(
        addr: SocketAddr,
        method: &str,
        path: &str,
        bearer: Option<&str>,
        body: Option<&str>,
    ) -> (u16, String) {
        let mut stream = TcpStream::connect(addr).await.unwrap();
        let body_bytes = body.unwrap_or("").as_bytes();
        let mut req = format!(
            "{} {} HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n",
            method, path
        );
        if let Some(tok) = bearer {
            req.push_str(&format!("Authorization: Bearer {}\r\n", tok));
        }
        if body.is_some() {
            req.push_str("Content-Type: application/json\r\n");
            req.push_str(&format!("Content-Length: {}\r\n", body_bytes.len()));
        }
        req.push_str("\r\n");
        stream.write_all(req.as_bytes()).await.unwrap();
        if !body_bytes.is_empty() {
            stream.write_all(body_bytes).await.unwrap();
        }
        let mut resp = Vec::new();
        stream.read_to_end(&mut resp).await.unwrap();
        let text = String::from_utf8_lossy(&resp).into_owned();
        let status: u16 = text
            .lines()
            .next()
            .and_then(|l| l.split_whitespace().nth(1))
            .and_then(|c| c.parse().ok())
            .unwrap_or(0);
        let resp_body = text
            .split_once("\r\n\r\n")
            .map(|(_, b)| b.to_string())
            .unwrap_or_default();
        (status, resp_body)
    }

    #[tokio::test]
    async fn full_single_port_auth_and_e2ee_message_flow() {
        let mut p = std::env::temp_dir();
        p.push(format!("volna_http_test_{}.vdb", rand::random::<u64>()));
        let db = VolnaDB::open(&p, 8 * 1024 * 1024, Some([0x11u8; 32])).unwrap();
        seed_initial_data(&db);

        let app = build_router(AppState { db: db.clone() });
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();

        let server_handle = tokio::spawn(async move {
            let _ = axum::serve(listener, app).await;
        });

        // 1. Health endpoint works on single port
        let (st, health_body) = http_req(addr, "GET", "/api/health", None, None).await;
        assert_eq!(st, 200);
        assert!(health_body.contains("\"status\":\"ok\""));

        // 2. Unauthenticated chat access is rejected with 401
        let (st, _) = http_req(addr, "GET", "/api/chats/12341/messages", None, None).await;
        assert_eq!(st, 401);

        // 3. Register with Argon2id password + X25519 pubkey
        let reg_payload = r#"{"username":"alice_v","password":"strong-pass-123","displayName":"Алиса","publicKey":"hSDwCYkwp1R0i33ctD73Wg2_Og0mOBr066SpjqqbTmo"}"#;
        let (st, reg_body) = http_req(
            addr,
            "POST",
            "/api/auth/register",
            None,
            Some(reg_payload),
        )
        .await;
        assert_eq!(st, 200);
        let sess: SessionResponse = serde_json::from_str(&reg_body).unwrap();
        assert_eq!(sess.user_id, "alice_v");

        // 4. Wrong password rejected with 401
        let bad_login = r#"{"username":"alice_v","password":"wrong-password"}"#;
        let (st, _) = http_req(addr, "POST", "/api/auth/login", None, Some(bad_login)).await;
        assert_eq!(st, 401);

        // 5. Send zero-knowledge encrypted envelope and read it back
        let msg_payload = r#"{"recipientEnvelope":{"ephemeralPubKey":"eph1","nonce":"nonce1","ciphertext":"ct_padded_256"},"senderEnvelope":{"ephemeralPubKey":"eph2","nonce":"nonce2","ciphertext":"ct_self_256"}}"#;
        let (st, _) = http_req(
            addr,
            "POST",
            "/api/chats/12341/messages",
            Some(&sess.token),
            Some(msg_payload),
        )
        .await;
        assert_eq!(st, 200);

        let (st, list_body) = http_req(
            addr,
            "GET",
            "/api/chats/12341/messages",
            Some(&sess.token),
            None,
        )
        .await;
        assert_eq!(st, 200);
        assert!(list_body.contains("ct_padded_256"));
        assert!(list_body.contains("\"senderId\":\"alice_v\""));

        server_handle.abort();
        let _ = std::fs::remove_file(&p);
    }
}
