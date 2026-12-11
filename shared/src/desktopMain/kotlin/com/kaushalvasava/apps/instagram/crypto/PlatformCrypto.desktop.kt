package com.kaushalvasava.apps.instagram.crypto

import java.security.SecureRandom

private val rng = SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray {
    val out = ByteArray(size)
    rng.nextBytes(out)
    return out
}

actual fun defaultServerBaseUrl(): String = "http://127.0.0.1:8080/api"
