package com.example.data.local

import android.content.Context

class AuthTokenStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedToken: String = prefs.getString(KEY_AUTH_TOKEN, "").orEmpty()

    fun saveToken(token: String) {
        val clean = token.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        cachedToken = clean
        prefs.edit().putString(KEY_AUTH_TOKEN, clean).apply()
    }

    fun getToken(): String {
        val mem = cachedToken
        if (mem.isNotBlank()) return mem
        val stored = prefs.getString(KEY_AUTH_TOKEN, "").orEmpty().trim()
        cachedToken = stored
        return stored
    }

    fun clearToken() {
        cachedToken = ""
        prefs.edit().remove(KEY_AUTH_TOKEN).apply()
    }

    companion object {
        const val PREFS_NAME = "letterhub_auth_prefs"
        private const val KEY_AUTH_TOKEN = "auth_bearer_token"
    }
}
