package com.spotifly.app

import android.content.Context

object SettingsStore {
    private const val PREFS = "spotifly_prefs"
    private const val KEY_BACKEND_URL = "backend_url"
    private const val KEY_USER_ID = "user_id"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun backendUrl(ctx: Context): String =
        prefs(ctx).getString(KEY_BACKEND_URL, "https://your-backend.example.com")
            ?: "https://your-backend.example.com"

    fun setBackendUrl(ctx: Context, url: String) {
        prefs(ctx).edit().putString(KEY_BACKEND_URL, url.trimEnd('/')).apply()
    }

    fun userId(ctx: Context): String =
        prefs(ctx).getString(KEY_USER_ID, "demo-user") ?: "demo-user"

    fun setUserId(ctx: Context, id: String) {
        prefs(ctx).edit().putString(KEY_USER_ID, id).apply()
    }
}
