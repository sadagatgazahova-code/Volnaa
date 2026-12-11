package com.kaushalvasava.apps.instagram.crypto

import java.util.prefs.Preferences

actual object VolnaPrefs {
    private val prefs: Preferences = Preferences.userRoot().node("app/volna/messenger")

    actual fun getString(key: String): String? = prefs.get(key, null)

    actual fun putString(key: String, value: String) {
        prefs.put(key, value)
    }

    actual fun remove(key: String) {
        prefs.remove(key)
    }
}
