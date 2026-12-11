use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BaseResponse<T> {
    #[serde(rename = "type")]
    pub kind: String,
    pub data: Vec<T>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct User {
    pub id: String,
    pub name: String,
    #[serde(rename = "profileImage")]
    pub profile_image: String,
    pub bio: String,
    pub links: Vec<String>,
    #[serde(rename = "followerIds")]
    pub follower_ids: Vec<String>,
    #[serde(rename = "followingIds")]
    pub following_ids: Vec<String>,
    #[serde(rename = "postIds")]
    pub post_ids: Vec<String>,
    #[serde(rename = "storyIds")]
    pub story_ids: Vec<String>,
    #[serde(rename = "publicKey", default)]
    pub public_key: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Post {
    pub id: String,
    #[serde(rename = "userId")]
    pub user_id: String,
    #[serde(rename = "postImage")]
    pub post_image: String,
    pub caption: String,
    #[serde(rename = "likeCount")]
    pub like_count: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Story {
    pub id: String,
    #[serde(rename = "userId")]
    pub user_id: String,
    pub name: Option<String>,
    pub image: String,
    #[serde(rename = "likeCount")]
    pub like_count: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Notification {
    pub id: String,
    pub image: String,
    pub title: String,
    #[serde(rename = "timeDate")]
    pub time_date: i64,
    #[serde(rename = "actionBy")]
    pub action_by: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VolnaEnvelope {
    #[serde(rename = "ephemeralPubKey")]
    pub ephemeral_pub_key: String,
    pub nonce: String,
    pub ciphertext: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EncryptedChatMessage {
    pub id: String,
    #[serde(rename = "senderId")]
    pub sender_id: String,
    #[serde(rename = "recipientId")]
    pub recipient_id: String,
    #[serde(rename = "timeStamp")]
    pub time_stamp: String,
    #[serde(rename = "isSeen")]
    pub is_seen: bool,
    #[serde(rename = "recipientEnvelope")]
    pub recipient_envelope: VolnaEnvelope,
    #[serde(rename = "senderEnvelope")]
    pub sender_envelope: VolnaEnvelope,
}

#[derive(Debug, Clone, Deserialize)]
pub struct SendEncryptedMessageRequest {
    #[serde(rename = "recipientEnvelope")]
    pub recipient_envelope: VolnaEnvelope,
    #[serde(rename = "senderEnvelope")]
    pub sender_envelope: VolnaEnvelope,
    #[serde(rename = "ttlSecs")]
    pub ttl_secs: Option<u64>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct SessionRequest {
    #[serde(rename = "userId")]
    pub user_id: String,
    #[serde(rename = "displayName")]
    pub display_name: String,
    #[serde(rename = "publicKey")]
    pub public_key: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct RegisterRequest {
    pub username: String,
    pub password: String,
    #[serde(rename = "displayName")]
    pub display_name: Option<String>,
    #[serde(rename = "publicKey")]
    pub public_key: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct LoginRequest {
    pub username: String,
    pub password: String,
    #[serde(rename = "publicKey")]
    pub public_key: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SessionResponse {
    pub token: String,
    #[serde(rename = "userId")]
    pub user_id: String,
    #[serde(rename = "expiresAt")]
    pub expires_at: u64,
}

#[derive(Debug, Clone, Serialize)]
pub struct HealthResponse {
    pub status: &'static str,
    pub db_used_bytes: usize,
    pub db_max_bytes: usize,
    pub db_keys: usize,
    pub db_disk_bytes: u64,
    pub db_ops_written: u64,
}
