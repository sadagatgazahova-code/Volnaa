package com.kaushalvasava.apps.instagram.util

import com.kaushalvasava.apps.instagram.crypto.defaultServerBaseUrl

object AppConstants {
    const val APP_NAME = "Волна"
    const val MY_USER_ID = "12340"
    const val DATE_FORMAT = "dd MMM, yy hh:mm a"
    val BASE_URL: String get() = defaultServerBaseUrl()
    const val SPLASH_SCREEN_TIME = 1800L
}