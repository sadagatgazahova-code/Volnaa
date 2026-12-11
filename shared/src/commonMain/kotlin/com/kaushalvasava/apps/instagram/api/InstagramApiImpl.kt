package com.kaushalvasava.apps.instagram.api

import com.kaushalvasava.apps.instagram.models.BaseResponse
import com.kaushalvasava.apps.instagram.models.EncryptedChatMessage
import com.kaushalvasava.apps.instagram.models.Notification
import com.kaushalvasava.apps.instagram.models.Post
import com.kaushalvasava.apps.instagram.models.SendEncryptedMessageRequest
import com.kaushalvasava.apps.instagram.models.SessionRequest
import com.kaushalvasava.apps.instagram.models.SessionResponse
import com.kaushalvasava.apps.instagram.models.Story
import com.kaushalvasava.apps.instagram.models.User
import com.kaushalvasava.apps.instagram.util.AppConstants
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType

class InstagramApiImpl : InstagramApi {
    override suspend fun establishSession(request: SessionRequest): SessionResponse {
        val response: SessionResponse = KtorModule.httpClient.post("${AppConstants.BASE_URL}/auth/session") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
        KtorModule.sessionToken.value = response.token
        return response
    }

    override suspend fun getUsers(): BaseResponse<User> {
        return KtorModule.httpClient.get("${AppConstants.BASE_URL}/users") {
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }.body()
    }

    override suspend fun getPosts(): BaseResponse<Post> {
        return KtorModule.httpClient.get("${AppConstants.BASE_URL}/posts") {
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }.body()
    }

    override suspend fun getStories(): BaseResponse<Story> {
        return KtorModule.httpClient.get("${AppConstants.BASE_URL}/stories") {
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }.body()
    }

    override suspend fun getNotifications(): BaseResponse<Notification> {
        return KtorModule.httpClient.get("${AppConstants.BASE_URL}/notifications") {
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }.body()
    }

    override suspend fun getChatMessages(peerId: String): BaseResponse<EncryptedChatMessage> {
        return KtorModule.httpClient.get("${AppConstants.BASE_URL}/chats/$peerId/messages") {
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }.body()
    }

    override suspend fun sendEncryptedMessage(
        peerId: String,
        request: SendEncryptedMessageRequest,
    ): EncryptedChatMessage {
        return KtorModule.httpClient.post("${AppConstants.BASE_URL}/chats/$peerId/messages") {
            contentType(ContentType.Application.Json)
            KtorModule.sessionToken.value?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            setBody(request)
        }.body()
    }
}