package com.kaushalvasava.apps.instagram.viewmodel

import com.kaushalvasava.apps.instagram.api.InstagramApiImpl
import com.kaushalvasava.apps.instagram.api.KtorModule
import com.kaushalvasava.apps.instagram.crypto.IdentityKeyPair
import com.kaushalvasava.apps.instagram.crypto.VolnaCrypto
import com.kaushalvasava.apps.instagram.crypto.VolnaPrefs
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
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class HomeViewModel : ViewModel() {
    companion object {
        private const val PREF_IDENTITY_PRIV = "device_x25519_priv"
        private const val PREF_USER_ID = "active_user_id"
        private const val PREF_DISPLAY_NAME = "active_display_name"
    }

    private val instagramApiImpl: InstagramApiImpl by lazy { InstagramApiImpl() }
    private val homeRepo: HomeRepo by lazy { HomeRepo(instagramApiImpl) }

    private val identityKeys: IdentityKeyPair = loadOrCreateIdentityKeyPair()
    private val myPublicKeyBase64: String = VolnaCrypto.base64UrlEncode(identityKeys.publicKey)

    private val _currentUserId = MutableStateFlow(
        VolnaPrefs.getString(PREF_USER_ID)?.takeIf { it.isNotBlank() } ?: MY_USER_ID
    )
    val currentUserId: StateFlow<String> = _currentUserId.asStateFlow()

    private val _currentDisplayName = MutableStateFlow(
        VolnaPrefs.getString(PREF_DISPLAY_NAME)?.takeIf { it.isNotBlank() } ?: "Вы"
    )
    val currentDisplayName: StateFlow<String> = _currentDisplayName.asStateFlow()

    val serverUrl: StateFlow<String> = KtorModule.serverBaseUrl

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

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
        retryAll()
    }

    private fun loadOrCreateIdentityKeyPair(): IdentityKeyPair {
        val savedPriv = VolnaPrefs.getString(PREF_IDENTITY_PRIV)
        if (!savedPriv.isNullOrBlank()) {
            try {
                val priv = VolnaCrypto.base64UrlDecode(savedPriv)
                if (priv.size == 32) {
                    return IdentityKeyPair(priv, VolnaCrypto.derivePublicKey(priv))
                }
            } catch (_: Throwable) {
                // Regenerate cleanly if corrupted.
            }
        }
        val created = VolnaCrypto.generateKeyPair()
        VolnaPrefs.putString(PREF_IDENTITY_PRIV, VolnaCrypto.base64UrlEncode(created.privateKey))
        return created
    }

    fun retryAll() {
        _users.value = BaseState.Loading
        _posts.value = BaseState.Loading
        _stories.value = BaseState.Loading
        _notifications.value = BaseState.Loading
        bootstrapAndLoad()
    }

    private fun bootstrapAndLoad() {
        viewModelScope.launch {
            ensureSession()
        }
        getUsers()
        getPosts()
        getStories()
        getNotifications()
    }

    private suspend fun ensureSession(forceRefresh: Boolean = false): Boolean {
        if (!forceRefresh && KtorModule.sessionToken.value != null) return true
        return try {
            homeRepo.establishSession(
                userId = _currentUserId.value,
                displayName = _currentDisplayName.value,
                publicKeyBase64 = myPublicKeyBase64,
            )
            _isConnected.value = true
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun updateServerUrl(rawUrl: String) {
        KtorModule.updateServerUrl(rawUrl)
        _isConnected.value = false
        retryAll()
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun registerAccount(
        username: String,
        password: String,
        displayName: String,
        onSuccess: () -> Unit = {},
    ) {
        val cleanUser = username.trim()
        if (cleanUser.length < 3 || !cleanUser.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            _authError.value = "Логин: латиница, цифры, _ или - (от 3 символов)"
            return
        }
        if (password.length < 8) {
            _authError.value = "Пароль должен быть не короче 8 символов"
            return
        }
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            try {
                val resp = homeRepo.register(
                    username = cleanUser,
                    password = password,
                    displayName = displayName.trim().ifBlank { cleanUser },
                    publicKeyBase64 = myPublicKeyBase64,
                )
                persistActiveAccount(resp.userId, displayName.trim().ifBlank { cleanUser })
                _isConnected.value = true
                _chatMessages.value = emptyMap()
                getUsers()
                getPosts()
                getStories()
                getNotifications()
                onSuccess()
            } catch (e: Throwable) {
                _authError.value = formatFriendlyError(e, isAuth = true)
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    fun loginAccount(
        username: String,
        password: String,
        onSuccess: () -> Unit = {},
    ) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) {
            _authError.value = "Введите логин и пароль"
            return
        }
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            try {
                val resp = homeRepo.login(
                    username = cleanUser,
                    password = password,
                    publicKeyBase64 = myPublicKeyBase64,
                )
                persistActiveAccount(resp.userId, cleanUser)
                _isConnected.value = true
                _chatMessages.value = emptyMap()
                getUsers()
                getPosts()
                getStories()
                getNotifications()
                onSuccess()
            } catch (e: Throwable) {
                _authError.value = formatFriendlyError(e, isAuth = true)
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    fun logoutAccount() {
        viewModelScope.launch {
            homeRepo.logout()
            VolnaPrefs.remove(PREF_USER_ID)
            VolnaPrefs.remove(PREF_DISPLAY_NAME)
            _currentUserId.value = MY_USER_ID
            _currentDisplayName.value = "Вы"
            _chatMessages.value = emptyMap()
            retryAll()
        }
    }

    private fun persistActiveAccount(userId: String, displayName: String) {
        VolnaPrefs.putString(PREF_USER_ID, userId)
        VolnaPrefs.putString(PREF_DISPLAY_NAME, displayName)
        _currentUserId.value = userId
        _currentDisplayName.value = displayName
    }

    fun getUsers() {
        viewModelScope.launch {
            try {
                val response = homeRepo.getUserResponse()
                if (response.type == "success_user") {
                    val userList = response.data
                    _isConnected.value = true
                    if (userList.isNotEmpty()) {
                        getTweets(userList)
                    }
                    _users.value = BaseState.Success(userList)
                } else {
                    _users.value = BaseState.Failed(ApiFailure.Unknown("Неожиданный ответ сервера"))
                }
            } catch (e: Throwable) {
                _isConnected.value = false
                _users.value = BaseState.Failed(ApiFailure.Unknown(formatFriendlyError(e)))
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
            } catch (e: Throwable) {
                BaseState.Failed(ApiFailure.Unknown(formatFriendlyError(e)))
            }
        }
    }

    fun getStories() {
        viewModelScope.launch {
            _stories.value = try {
                BaseState.Success(homeRepo.getStories())
            } catch (e: Throwable) {
                BaseState.Failed(ApiFailure.Unknown(formatFriendlyError(e)))
            }
        }
    }

    fun getNotifications() {
        viewModelScope.launch {
            _notifications.value = try {
                BaseState.Success(homeRepo.getNotifications())
            } catch (e: Throwable) {
                BaseState.Failed(ApiFailure.Unknown(formatFriendlyError(e)))
            }
        }
    }

    fun loadChat(peerId: String) {
        viewModelScope.launch {
            try {
                ensureSession()
                val encrypted = try {
                    homeRepo.getChatMessages(peerId)
                } catch (e: ClientRequestException) {
                    if (e.response.status.value == 401 && ensureSession(forceRefresh = true)) {
                        homeRepo.getChatMessages(peerId)
                    } else {
                        throw e
                    }
                }
                val decrypted = encrypted.mapNotNull { decryptChatMessage(it) }
                if (decrypted.isNotEmpty() || !_chatMessages.value.containsKey(peerId)) {
                    _chatMessages.value = _chatMessages.value + (peerId to decrypted)
                }
                _isConnected.value = true
            } catch (_: Throwable) {
                // Keep existing in-memory messages if temporarily unreachable.
            }
        }
    }

    fun sendMessage(peerId: String, plaintext: String) {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return

        val me = _currentUserId.value
        val nowLabel = currentTimeLabel()
        val optimistic = Message(
            msg = trimmed,
            timeStamp = nowLabel,
            isSeen = false,
            userId = me,
        )
        val existing = _chatMessages.value[peerId].orEmpty()
        _chatMessages.value = _chatMessages.value + (peerId to (existing + optimistic))

        viewModelScope.launch {
            try {
                ensureSession()
                val peer = getUserById(peerId)
                val peerPubKey = if (peer != null && peer.publicKey.isNotBlank()) {
                    VolnaCrypto.base64UrlDecode(peer.publicKey)
                } else {
                    identityKeys.publicKey
                }
                val aad = "$me:$peerId".encodeToByteArray()
                val recipientEnv = VolnaCrypto.sealMessage(trimmed, peerPubKey, aad)
                val senderEnv = VolnaCrypto.sealMessage(trimmed, identityKeys.publicKey, aad)
                val req = SendEncryptedMessageRequest(
                    recipientEnvelope = recipientEnv,
                    senderEnvelope = senderEnv,
                )

                try {
                    homeRepo.sendEncryptedMessage(peerId = peerId, request = req)
                } catch (e: ClientRequestException) {
                    if (e.response.status.value == 401 && ensureSession(forceRefresh = true)) {
                        homeRepo.sendEncryptedMessage(peerId = peerId, request = req)
                    } else {
                        throw e
                    }
                }
                _isConnected.value = true
                loadChat(peerId)
            } catch (_: Throwable) {
                // Optimistic message stays visible locally until next sync.
            }
        }
    }

    private fun decryptChatMessage(item: EncryptedChatMessage): Message? {
        val me = _currentUserId.value
        val aad = "${item.senderId}:${item.recipientId}".encodeToByteArray()
        val envelope = if (item.senderId == me) {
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

    private fun formatFriendlyError(error: Throwable, isAuth: Boolean = false): String {
        val url = KtorModule.serverBaseUrl.value
        return when (error) {
            is HttpRequestTimeoutException -> "Таймаут подключения к $url"
            is ClientRequestException -> when (error.response.status.value) {
                401 -> if (isAuth) "Неверный логин или пароль" else "Требуется авторизация"
                403 -> "Аккаунт защищён паролем — войдите через логин"
                409 -> "Пользователь с таким логином уже существует"
                400 -> "Проверьте корректность введённых данных"
                else -> "Ошибка сервера (${error.response.status.value}) — $url"
            }
            else -> {
                val typeName = error::class.simpleName ?: "NetworkError"
                val detail = error.message?.take(120)?.takeIf { it.isNotBlank() }
                if (detail != null) {
                    "Нет связи с $url ($typeName: $detail)"
                } else {
                    "Нет связи с $url ($typeName)"
                }
            }
        }
    }

    private fun currentTimeLabel(): String {
        val dt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val h = dt.hour.toString().padStart(2, '0')
        val m = dt.minute.toString().padStart(2, '0')
        return "$h:$m"
    }

    fun getUsersByIds(users: List<User>, userIds: List<String>): List<User> {
        return users.filter { user -> userIds.any { user.id == it } }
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