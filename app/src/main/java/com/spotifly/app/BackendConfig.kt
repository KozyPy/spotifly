package com.spotifly.app

import android.content.Context

/**
 * Backend configuration: URL and default user id.
 * In production, move this to BuildConfig / secure storage and use real auth.
 */
object BackendConfig {
    private const val PREFS = "spotifly_backend"
    private const val KEY_URL = "backend_url"
    private const val KEY_USER = "user_id"

    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedUser: String? = null

    fun url(context: Context): String {
        cachedUrl?.let { return it }
        val u = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, "https://your-backend.example.com")
            ?: "https://your-backend.example.com"
        cachedUrl = u
        return u
    }

    fun setUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, url.trimEnd('/')).apply()
        cachedUrl = url.trimEnd('/')
    }

    fun userId(context: Context): String {
        cachedUser?.let { return it }
        val u = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_USER, "demo-user") ?: "demo-user"
        cachedUser = u
        return u
    }

    fun setUserId(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_USER, id).apply()
        cachedUser = id
    }
}
