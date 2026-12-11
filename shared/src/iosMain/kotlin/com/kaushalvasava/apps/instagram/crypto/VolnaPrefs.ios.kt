package com.kaushalvasava.apps.instagram.crypto

import platform.Foundation.NSUserDefaults

actual object VolnaPrefs {
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults

    actual fun getString(key: String): String? = defaults.stringForKey("volna_$key")

    actual fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = "volna_$key")
    }

    actual fun remove(key: String) {
        defaults.removeObjectForKey("volna_$key")
    }
}
