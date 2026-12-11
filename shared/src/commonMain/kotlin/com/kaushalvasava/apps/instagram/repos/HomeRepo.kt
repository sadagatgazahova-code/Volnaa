package com.kaushalvasava.apps.instagram.repos

import com.kaushalvasava.apps.instagram.api.InstagramApiImpl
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
import com.kaushalvasava.apps.instagram.models.Tweet
import com.kaushalvasava.apps.instagram.models.User
import com.kaushalvasava.apps.instagram.util.DemoData
import com.kaushalvasava.apps.instagram.util.DemoData.tweets
import kotlinx.datetime.Clock
import kotlin.random.Random

class HomeRepo(private val instagramApiImpl: InstagramApiImpl) {
    private val tweetList = mutableListOf<Tweet>()

    suspend fun establishSession(
        userId: String,
        displayName: String,
        publicKeyBase64: String,
    ): SessionResponse {
        return instagramApiImpl.establishSession(
            SessionRequest(
                userId = userId,
                displayName = displayName,
                publicKey = publicKeyBase64,
            )
        )
    }

    suspend fun register(
        username: String,
        password: String,
        displayName: String,
        publicKeyBase64: String,
    ): SessionResponse {
        return instagramApiImpl.register(
            RegisterRequest(
                username = username,
                password = password,
                displayName = displayName.ifBlank { username },
                publicKey = publicKeyBase64,
            )
        )
    }

    suspend fun login(
        username: String,
        password: String,
        publicKeyBase64: String,
    ): SessionResponse {
        return instagramApiImpl.login(
            LoginRequest(
                username = username,
                password = password,
                publicKey = publicKeyBase64,
            )
        )
    }

    suspend fun logout() {
        instagramApiImpl.logout()
    }

    suspend fun getUserResponse(): BaseResponse<User> {
        return instagramApiImpl.getUsers()
    }

    suspend fun getPosts(): List<Post> {
        return instagramApiImpl.getPosts().data
    }

    suspend fun getStories(): List<Story> {
        return instagramApiImpl.getStories().data
    }

    suspend fun getNotifications(): List<Notification> {
        return instagramApiImpl.getNotifications().data
    }

    suspend fun getChatMessages(peerId: String): List<EncryptedChatMessage> {
        return instagramApiImpl.getChatMessages(peerId).data
    }

    suspend fun sendEncryptedMessage(
        peerId: String,
        request: SendEncryptedMessageRequest,
    ): EncryptedChatMessage {
        return instagramApiImpl.sendEncryptedMessage(peerId, request)
    }

    suspend fun getTweets(): List<Tweet> {
        if (tweetList.isNotEmpty()) return tweetList
        for (i in 1..20) {
            tweetList.add(
                Tweet(
                    description = tweets.random(),
                    userId = "",
                    comments = tweets.subList(0, Random.nextInt(1, 4)),
                    likeCount = i * i,
                    retweetCount = i * 2,
                    bookmarkCount = 10 * i,
                    imageUrl = DemoData.urls.subList(0, 2),
                    timeStamp = Clock.System.now().epochSeconds
                )
            )
        }
        return tweetList
    }
}