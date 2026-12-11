package com.kaushalvasava.apps.instagram.crypto

import java.security.SecureRandom

private val rng = SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray {
    val out = ByteArray(size)
    rng.nextBytes(out)
    return out
}

actual fun defaultServerBaseUrl(): String =
    System.getenv("VOLNA_SERVER_URL")?.takeIf { it.isNotBlank() }
        ?: "http://e1.aurorix.net:20833/api"
