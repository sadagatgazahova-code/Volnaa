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
import com.kaushalvasava.apps.instagram.util.AppConstants
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType

class InstagramApiImpl : InstagramApi {
    private fun HttpRequestBuilder.applyVolnaHeaders(includeAuth: Boolean = true) {
        if (includeAuth) {
            KtorModule.sessionToken.value?.let {
                header(HttpHeaders.Authorization, "Bearer $it")
            }
        }
    }

    override suspend fun establishSession(request: SessionRequest): SessionResponse {
        val response: SessionResponse = KtorModule.withRetry {
            KtorModule.httpClient.post("${AppConstants.BASE_URL}/auth/session") {
                applyVolnaHeaders(includeAuth = false)
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        }
        KtorModule.setSessionToken(response.token)
        return response
    }

    override suspend fun register(request: RegisterRequest): SessionResponse {
        val response: SessionResponse = KtorModule.withRetry(attempts = 2) {
            KtorModule.httpClient.post("${AppConstants.BASE_URL}/auth/register") {
                applyVolnaHeaders(includeAuth = false)
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        }
        KtorModule.setSessionToken(response.token)
        return response
    }

    override suspend fun login(request: LoginRequest): SessionResponse {
        val response: SessionResponse = KtorModule.withRetry(attempts = 2) {
            KtorModule.httpClient.post("${AppConstants.BASE_URL}/auth/login") {
                applyVolnaHeaders(includeAuth = false)
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        }
        KtorModule.setSessionToken(response.token)
        return response
    }

    override suspend fun logout() {
        try {
            KtorModule.httpClient.post("${AppConstants.BASE_URL}/auth/logout") {
                applyVolnaHeaders(includeAuth = true)
            }
        } catch (_: Throwable) {
            // Clear token locally regardless of network reachability.
        } finally {
            KtorModule.setSessionToken(null)
        }
    }

    override suspend fun getUsers(): BaseResponse<User> {
        return KtorModule.withRetry {
            KtorModule.httpClient.get("${AppConstants.BASE_URL}/users") {
                applyVolnaHeaders()
            }.body()
        }
    }

    override suspend fun getPosts(): BaseResponse<Post> {
        return KtorModule.withRetry {
            KtorModule.httpClient.get("${AppConstants.BASE_URL}/posts") {
                applyVolnaHeaders()
            }.body()
        }
    }

    override suspend fun getStories(): BaseResponse<Story> {
        return KtorModule.withRetry {
            KtorModule.httpClient.get("${AppConstants.BASE_URL}/stories") {
                applyVolnaHeaders()
            }.body()
        }
    }

    override suspend fun getNotifications(): BaseResponse<Notification> {
        return KtorModule.withRetry {
            KtorModule.httpClient.get("${AppConstants.BASE_URL}/notifications") {
                applyVolnaHeaders()
            }.body()
        }
    }

    override suspend fun getChatMessages(peerId: String): BaseResponse<EncryptedChatMessage> {
        return KtorModule.withRetry {
            KtorModule.httpClient.get("${AppConstants.BASE_URL}/chats/$peerId/messages") {
                applyVolnaHeaders()
            }.body()
        }
    }

    override suspend fun sendEncryptedMessage(
        peerId: String,
        request: SendEncryptedMessageRequest,
    ): EncryptedChatMessage {
        return KtorModule.withRetry {
            KtorModule.httpClient.post("${AppConstants.BASE_URL}/chats/$peerId/messages") {
                applyVolnaHeaders()
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        }
    }
}