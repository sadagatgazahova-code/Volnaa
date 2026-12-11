package com.kaushalvasava.apps.instagram.viewmodel

import com.kaushalvasava.apps.instagram.api.InstagramApiImpl
import com.kaushalvasava.apps.instagram.crypto.IdentityKeyPair
import com.kaushalvasava.apps.instagram.crypto.VolnaCrypto
import com.kaushalvasava.apps.instagram.models.ApiFailure
import com.kaushalvasava.apps.instagram.models.BaseState
import com.kaushalvasava.apps.instagram.models.EncryptedChatMessage
import com.kaushalvasava.apps.instagram.models.Message
import com.kaushalvasava.apps.instagram.models.Notification
import com.kaushalvasava.apps.instagram.models.Post
import com.kaushalvasava.apps.instagram.models.SendEncryptedMessageRequest
import com.kaushalvasava.apps.instagram.models.Story
import com.kaushalvasava.apps.instagram.models.Tweet
import com.kaushalvasava.apps.instagram.models.User
import com.kaushalvasava.apps.instagram.repos.HomeRepo
import com.kaushalvasava.apps.instagram.util.AppConstants.MY_USER_ID
import dev.icerock.moko.mvvm.viewmodel.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class HomeViewModel : ViewModel() {
    private val instagramApiImpl: InstagramApiImpl by lazy {
        InstagramApiImpl()
    }
    private val homeRepo: HomeRepo by lazy {
        HomeRepo(instagramApiImpl)
    }

    // Device identity keypair for transparent end-to-end sealed envelopes.
    private val identityKeys: IdentityKeyPair = VolnaCrypto.generateKeyPair()
    private val myPublicKeyBase64: String = VolnaCrypto.base64UrlEncode(identityKeys.publicKey)

    private val _users =
        MutableStateFlow<BaseState<List<User>, ApiFailure>>(BaseState.Loading)
    val users = _users.asStateFlow()

    private val _posts =
        MutableStateFlow<BaseState<List<Post>, ApiFailure>>(BaseState.Loading)
    val posts = _posts.asStateFlow()

    private val _stories =
        MutableStateFlow<BaseState<List<Story>, ApiFailure>>(BaseState.Loading)
    val stories = _stories.asStateFlow()

    private val _notifications =
        MutableStateFlow<BaseState<List<Notification>, ApiFailure>>(BaseState.Loading)
    val notifications = _notifications.asStateFlow()

    private val _tweets =
        MutableStateFlow<BaseState<List<Tweet>, ApiFailure>>(BaseState.Loading)
    val tweets = _tweets.asStateFlow()

    private val _chatMessages =
        MutableStateFlow<Map<String, List<Message>>>(emptyMap())
    val chatMessages = _chatMessages.asStateFlow()

    init {
        bootstrapAndLoad()
    }

    private fun bootstrapAndLoad() {
        viewModelScope.launch {
            try {
                homeRepo.establishSession(
                    userId = MY_USER_ID,
                    displayName = "Вы",
                    publicKeyBase64 = myPublicKeyBase64,
                )
            } catch (_: Exception) {
                // Continue loading so retry UI or read endpoints remain responsive.
            }
            getUsers()
            getPosts()
            getStories()
            getNotifications()
        }
    }

    fun getUsers() {
        viewModelScope.launch {
            try {
                val response = homeRepo.getUserResponse()
                if (response.type == "success_user") {
                    val userList = response.data
                    if (userList.isNotEmpty()) {
                        getTweets(userList)
                    }
                    _users.value = BaseState.Success(userList)
                } else {
                    _users.value = BaseState.Failed(ApiFailure.Unknown("Не удалось загрузить контакты"))
                }
            } catch (e: Exception) {
                _users.value = BaseState.Failed(ApiFailure.Unknown(e.message ?: "Ошибка сети"))
            }
        }
    }

    fun getUserById(userId: String): User? {
        val current = _users.value as? BaseState.Success ?: return null
        return current.data.find { it.id == userId }
    }

    fun getPostById(postId: String): Post? {
        val current = _posts.value as? BaseState.Success ?: return null
        return current.data.find { it.id == postId }
    }

    fun getStoryById(storyId: String): Story? {
        val current = _stories.value as? BaseState.Success ?: return null
        return current.data.find { it.id == storyId }
    }

    fun getPosts() {
        viewModelScope.launch {
            _posts.value = try {
                BaseState.Success(homeRepo.getPosts())
            } catch (e: Exception) {
                BaseState.Failed(ApiFailure.Unknown(e.message ?: "Ошибка загрузки"))
            }
        }
    }

    fun getStories() {
        viewModelScope.launch {
            _stories.value = try {
                BaseState.Success(homeRepo.getStories())
            } catch (e: Exception) {
                BaseState.Failed(ApiFailure.Unknown(e.message ?: "Ошибка загрузки"))
            }
        }
    }

    private fun getNotifications() {
        viewModelScope.launch {
            _notifications.value = try {
                BaseState.Success(homeRepo.getNotifications())
            } catch (e: Exception) {
                BaseState.Failed(ApiFailure.Unknown(e.message ?: "Ошибка загрузки"))
            }
        }
    }

    fun loadChat(peerId: String) {
        viewModelScope.launch {
            try {
                val encrypted = homeRepo.getChatMessages(peerId)
                val decrypted = encrypted.mapNotNull { decryptChatMessage(it) }
                if (decrypted.isNotEmpty() || !_chatMessages.value.containsKey(peerId)) {
                    _chatMessages.value = _chatMessages.value + (peerId to decrypted)
                }
            } catch (_: Exception) {
                // Keep existing in-memory messages if temporarily unreachable.
            }
        }
    }

    fun sendMessage(peerId: String, plaintext: String) {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return

        val nowLabel = currentTimeLabel()
        val optimistic = Message(
            msg = trimmed,
            timeStamp = nowLabel,
            isSeen = false,
            userId = MY_USER_ID,
        )
        val existing = _chatMessages.value[peerId].orEmpty()
        _chatMessages.value = _chatMessages.value + (peerId to (existing + optimistic))

        viewModelScope.launch {
            try {
                val peer = getUserById(peerId)
                val peerPubKey = if (peer != null && peer.publicKey.isNotBlank()) {
                    VolnaCrypto.base64UrlDecode(peer.publicKey)
                } else {
                    identityKeys.publicKey
                }
                val aad = "$MY_USER_ID:$peerId".encodeToByteArray()
                val recipientEnv = VolnaCrypto.sealMessage(trimmed, peerPubKey, aad)
                val senderEnv = VolnaCrypto.sealMessage(trimmed, identityKeys.publicKey, aad)

                homeRepo.sendEncryptedMessage(
                    peerId = peerId,
                    request = SendEncryptedMessageRequest(
                        recipientEnvelope = recipientEnv,
                        senderEnvelope = senderEnv,
                    )
                )
            } catch (_: Exception) {
                // Message remains queued locally in session state.
            }
        }
    }

    private fun decryptChatMessage(item: EncryptedChatMessage): Message? {
        val aad = "${item.senderId}:${item.recipientId}".encodeToByteArray()
        val envelope = if (item.senderId == MY_USER_ID) {
            item.senderEnvelope
        } else {
            item.recipientEnvelope
        }
        val text = VolnaCrypto.openMessage(
            envelope = envelope,
            recipientPrivateKey = identityKeys.privateKey,
            recipientPublicKey = identityKeys.publicKey,
            associatedData = aad,
        ) ?: return null
        return Message(
            msg = text,
            timeStamp = item.timeStamp,
            isSeen = item.isSeen,
            userId = item.senderId,
        )
    }

    private fun currentTimeLabel(): String {
        val dt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val h = dt.hour.toString().padStart(2, '0')
        val m = dt.minute.toString().padStart(2, '0')
        return "$h:$m"
    }

    fun getUsersByIds(users: List<User>, userIds: List<String>): List<User> {
        return users.filter { user ->
            userIds.any { user.id == it }
        }
    }

    fun getPosts(ids: List<String>): List<Post> {
        val current = _posts.value as? BaseState.Success ?: return emptyList()
        return current.data.filter { post -> ids.any { post.id == it } }
    }

    fun getStories(ids: List<String>): List<Story> {
        val current = _stories.value as? BaseState.Success ?: return emptyList()
        return current.data.filter { story -> ids.any { story.id == it } }
    }

    fun getFollowers(user: User): List<User> {
        val current = _users.value as? BaseState.Success ?: return emptyList()
        return current.data.filter { u -> user.followerIds.any { id -> u.id == id } }
    }

    fun getFollowings(user: User): List<User> {
        val current = _users.value as? BaseState.Success ?: return emptyList()
        return current.data.filter { u -> user.followingIds.any { id -> u.id == id } }
    }

    fun getTweets(userList: List<User>) {
        viewModelScope.launch {
            if (userList.isEmpty()) return@launch
            val tweetList = homeRepo.getTweets().map {
                val userId = userList.random().id
                it.copy(userId = userId)
            }
            _tweets.value = BaseState.Success(tweetList.sortedByDescending { it.timeStamp })
        }
    }

    fun updateTweet(tweet: Tweet) {
        viewModelScope.launch {
            val current = (_tweets.value as? BaseState.Success)?.data.orEmpty()
            _tweets.value = BaseState.Success((current + tweet).sortedByDescending { it.timeStamp })
        }
    }
}