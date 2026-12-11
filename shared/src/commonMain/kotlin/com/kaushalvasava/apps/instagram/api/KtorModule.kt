package com.kaushalvasava.apps.instagram.api

import com.kaushalvasava.apps.instagram.crypto.VolnaPrefs
import com.kaushalvasava.apps.instagram.crypto.defaultServerBaseUrl
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json

class KtorModule {
    companion object {
        private const val PREF_SERVER_URL = "server_base_url"
        private const val PREF_SESSION_TOKEN = "session_bearer_token"

        val DEFAULT_BASE_URL: String
            get() = defaultServerBaseUrl().trimEnd('/')

        val sessionToken = MutableStateFlow(
            VolnaPrefs.getString(PREF_SESSION_TOKEN)?.takeIf { it.isNotBlank() }
        )

        val serverBaseUrl = MutableStateFlow(loadInitialServerUrl())

        fun setSessionToken(token: String?) {
            val clean = token?.takeIf { it.isNotBlank() }
            sessionToken.value = clean
            if (clean == null) {
                VolnaPrefs.remove(PREF_SESSION_TOKEN)
            } else {
                VolnaPrefs.putString(PREF_SESSION_TOKEN, clean)
            }
        }

        private fun loadInitialServerUrl(): String {
            val saved = VolnaPrefs.getString(PREF_SERVER_URL)?.trim()?.trimEnd('/')
            return if (!saved.isNullOrEmpty() && (saved.startsWith("http://") || saved.startsWith("https://"))) {
                saved
            } else {
                DEFAULT_BASE_URL
            }
        }

        fun updateServerUrl(rawUrl: String): String {
            val cleaned = rawUrl.trim().trimEnd('/')
            val normalized = when {
                cleaned.isEmpty() -> DEFAULT_BASE_URL
                cleaned.endsWith("/api") -> cleaned
                cleaned.startsWith("http://") || cleaned.startsWith("https://") -> "$cleaned/api"
                else -> "http://$cleaned/api"
            }
            VolnaPrefs.putString(PREF_SERVER_URL, normalized)
            serverBaseUrl.value = normalized
            setSessionToken(null)
            return normalized
        }

        val httpClient = HttpClient {
            expectSuccess = true
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 20_000
            }
            install(ContentNegotiation) {
                json(
                    json = Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        coerceInputValues = true
                        encodeDefaults = true
                    }
                )
            }
        }

        suspend fun <T> withRetry(
            attempts: Int = 3,
            initialDelayMs: Long = 350L,
            block: suspend (attempt: Int) -> T,
        ): T {
            var lastError: Throwable? = null
            var waitMs = initialDelayMs
            for (attempt in 1..attempts) {
                try {
                    return block(attempt)
                } catch (e: ClientRequestException) {
                    throw e
                } catch (t: Throwable) {
                    lastError = t
                    if (attempt < attempts) {
                        delay(waitMs)
                        waitMs = (waitMs * 2).coerceAtMost(2_000L)
                    }
                }
            }
            throw lastError ?: IllegalStateException("Сервер не отвечает")
        }
    }
}