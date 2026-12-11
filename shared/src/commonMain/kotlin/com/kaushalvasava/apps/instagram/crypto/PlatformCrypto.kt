package com.kaushalvasava.apps.instagram.crypto

/** Platform CSPRNG and default single-port Rust server URL. */
expect fun secureRandomBytes(size: Int): ByteArray

expect fun defaultServerBaseUrl(): String
