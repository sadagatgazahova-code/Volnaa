package com.kaushalvasava.apps.instagram.crypto

/** Lightweight local key-value storage for device identity key, user id, and server URL. */
expect object VolnaPrefs {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}
