package com.kaushalvasava.apps.instagram.util

import com.kaushalvasava.apps.instagram.api.KtorModule

object AppConstants {
    const val APP_NAME = "Волна"
    const val MY_USER_ID = "12340"
    const val DATE_FORMAT = "dd MMM, yy hh:mm a"
    val BASE_URL: String get() = KtorModule.serverBaseUrl.value
    const val SPLASH_SCREEN_TIME = 1200L
}