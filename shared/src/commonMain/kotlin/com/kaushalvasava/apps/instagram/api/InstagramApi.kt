package com.kaushalvasava.apps.instagram.api

import com.kaushalvasava.apps.instagram.models.BaseResponse
import com.kaushalvasava.apps.instagram.models.EncryptedChatMessage
import com.kaushalvasava.apps.instagram.models.LoginRequest
import com.kaushalvasava.apps.instagram.models.Notification
import com.kaushalvasava.apps.instagram.models.Post
import com.kaushalvasava.apps.instagram.models.RegisterRequest
import com.kaushalvasava.apps.instagram.models.SendEncryptedMessageRequest
import com.kaushalvasava.apps.instagram.models.SessionRequest
import com.kaushalvasava.apps.instagram.models.SessionResponse
import com.kaushalvasava.apps.instagram.models.Story
import com.kaushalvasava.apps.instagram.models.User

interface InstagramApi {
    suspend fun establishSession(request: SessionRequest): SessionResponse
    suspend fun register(request: RegisterRequest): SessionResponse
    suspend fun login(request: LoginRequest): SessionResponse
    suspend fun logout()
    suspend fun getUsers(): BaseResponse<User>
    suspend fun getPosts(): BaseResponse<Post>
    suspend fun getStories(): BaseResponse<Story>
    suspend fun getNotifications(): BaseResponse<Notification>
    suspend fun getChatMessages(peerId: String): BaseResponse<EncryptedChatMessage>
    suspend fun sendEncryptedMessage(
        peerId: String,
        request: SendEncryptedMessageRequest,
    ): EncryptedChatMessage
}
