package com.example.data.local

import android.content.Context
import com.example.model.resolveEffectiveFreeLetterDate

class AuthTokenStore(context: Context) {

    private val authPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val deviceAllowancePrefs = context.applicationContext.getSharedPreferences(
        DEVICE_ALLOWANCE_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Volatile
    private var cachedToken: String = authPrefs.getString(KEY_AUTH_TOKEN, "").orEmpty()

    @Volatile
    private var cachedRememberedMobile: String = authPrefs.getString(KEY_REMEMBERED_MOBILE, "").orEmpty()

    @Volatile
    private var cachedDeviceFreeLetterDate: String = deviceAllowancePrefs.getString(
        KEY_DEVICE_FREE_LETTER_DATE,
        ""
    ).orEmpty()

    fun saveToken(token: String) {
        val clean = token.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        cachedToken = clean
        authPrefs.edit().putString(KEY_AUTH_TOKEN, clean).commit()
    }

    fun getToken(): String {
        val mem = cachedToken
        if (mem.isNotBlank()) return mem
        val stored = authPrefs.getString(KEY_AUTH_TOKEN, "").orEmpty().trim()
        cachedToken = stored
        return stored
    }

    fun clearToken() {
        cachedToken = ""
        authPrefs.edit().remove(KEY_AUTH_TOKEN).commit()
    }

    fun saveRememberedMobile(mobile: String) {
        val clean = mobile.trim()
        if (clean.isBlank()) return
        cachedRememberedMobile = clean
        authPrefs.edit().putString(KEY_REMEMBERED_MOBILE, clean).commit()
    }

    fun getRememberedMobile(): String {
        val mem = cachedRememberedMobile
        if (mem.isNotBlank()) return mem
        val stored = authPrefs.getString(KEY_REMEMBERED_MOBILE, "").orEmpty().trim()
        cachedRememberedMobile = stored
        return stored
    }

    /**
     * Stores the latest day key (yyyy-MM-dd) when this phone used its daily free letter.
     * Kept in a dedicated preferences file and NEVER cleared on logout so switching or
     * creating another account on the same phone does not reset the free allowance.
     */
    fun saveDeviceFreeLetterDate(dayKey: String) {
        val clean = dayKey.trim()
        if (clean.isBlank()) return
        val merged = resolveEffectiveFreeLetterDate(getDeviceFreeLetterDate(), clean)
        cachedDeviceFreeLetterDate = merged
        deviceAllowancePrefs.edit().putString(KEY_DEVICE_FREE_LETTER_DATE, merged).commit()
    }

    fun getDeviceFreeLetterDate(): String {
        val mem = cachedDeviceFreeLetterDate
        if (mem.isNotBlank()) return mem
        val stored = deviceAllowancePrefs.getString(KEY_DEVICE_FREE_LETTER_DATE, "").orEmpty().trim()
        cachedDeviceFreeLetterDate = stored
        return stored
    }

    companion object {
        const val PREFS_NAME = "letterhub_auth_prefs"
        const val DEVICE_ALLOWANCE_PREFS_NAME = "letterhub_device_allowance_prefs"
        private const val KEY_AUTH_TOKEN = "auth_bearer_token"
        private const val KEY_REMEMBERED_MOBILE = "remembered_mobile_number"
        private const val KEY_DEVICE_FREE_LETTER_DATE = "device_last_free_letter_date"
    }
}
