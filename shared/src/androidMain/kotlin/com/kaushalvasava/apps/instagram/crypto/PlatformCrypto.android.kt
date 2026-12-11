package com.kaushalvasava.apps.instagram.crypto

import java.security.SecureRandom

private val rng = SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray {
    val out = ByteArray(size)
    rng.nextBytes(out)
    return out
}

actual fun defaultServerBaseUrl(): String = "http://10.0.2.2:8080/api"
