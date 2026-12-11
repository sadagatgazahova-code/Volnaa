package com.kaushalvasava.apps.instagram.models

import com.kaushalvasava.apps.instagram.crypto.VolnaEnvelope
import kotlinx.serialization.Serializable

@Serializable
data class SessionRequest(
    val userId: String,
    val displayName: String,
    val publicKey: String,
)

@Serializable
data class RegisterRequest(
    val username: String,
    val password: String,
    val displayName: String? = null,
    val publicKey: String,
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val publicKey: String? = null,
)

@Serializable
data class SessionResponse(
    val token: String,
    val userId: String,
    val expiresAt: Long,
)

@Serializable
data class SendEncryptedMessageRequest(
    val recipientEnvelope: VolnaEnvelope,
    val senderEnvelope: VolnaEnvelope,
    val ttlSecs: Long? = null,
)

@Serializable
data class EncryptedChatMessage(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val timeStamp: String,
    val isSeen: Boolean = false,
    val recipientEnvelope: VolnaEnvelope,
    val senderEnvelope: VolnaEnvelope,
)
