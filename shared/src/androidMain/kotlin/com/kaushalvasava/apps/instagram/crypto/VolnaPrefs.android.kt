package com.kaushalvasava.apps.instagram.crypto

import android.content.Context
import android.content.SharedPreferences

actual object VolnaPrefs {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(
                "volna_device_prefs",
                Context.MODE_PRIVATE
            )
        }
    }

    actual fun getString(key: String): String? = prefs?.getString(key, null)

    actual fun putString(key: String, value: String) {
        prefs?.edit()?.putString(key, value)?.apply()
    }

    actual fun remove(key: String) {
        prefs?.edit()?.remove(key)?.apply()
    }
}
