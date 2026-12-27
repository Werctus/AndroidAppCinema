package com.example.cinemaclient.util

import com.example.cinemaclient.BuildConfig

object Constants {
    // Передайте -PcinemaServerUrl с адресом API, доступным устройству.
    const val BASE_URL = BuildConfig.SERVER_URL

    const val PREFS_NAME = "cinema_prefs"
    const val KEY_AUTH_TOKEN = "auth_token"
    const val KEY_USER_ROLE = "user_role"
}
