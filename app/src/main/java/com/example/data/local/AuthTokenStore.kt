package com.example.data.local

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.example.model.resolveEffectiveFreeLetterDate
import java.io.File
import java.security.MessageDigest

class AuthTokenStore(context: Context) {

    private val appContext = context.applicationContext
    private val authPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val deviceAllowancePrefs = appContext.getSharedPreferences(
        DEVICE_ALLOWANCE_PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val deviceAllowanceFile = File(appContext.noBackupFilesDir, ALLOWANCE_BACKUP_FILE)

    @SuppressLint("HardwareIds")
    private val deviceKeySuffix: String = runCatching {
        val rawId = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        if (rawId.isBlank()) "default" else sha256Short(rawId)
    }.getOrDefault("default")

    private val perDeviceDateKey = "${KEY_DEVICE_FREE_LETTER_DATE}_$deviceKeySuffix"
    private val perDeviceEpochKey = "${KEY_DEVICE_FREE_LETTER_EPOCH}_$deviceKeySuffix"

    @Volatile
    private var cachedToken: String = authPrefs.getString(KEY_AUTH_TOKEN, "").orEmpty()

    @Volatile
    private var cachedRememberedMobile: String = authPrefs.getString(KEY_REMEMBERED_MOBILE, "").orEmpty()

    @Volatile
    private var cachedDeviceFreeLetterDate: String = readStoredDeviceFreeLetterDate()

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
     * Stores the latest day key (yyyy-MM-dd) when this physical device used its daily free letter.
     * Persisted across 3 independent layers (global prefs key, hashed ANDROID_ID key, and a
     * noBackupFilesDir marker file) and NEVER cleared on logout so switching accounts, creating
     * a brand-new account, or rolling back the system clock cannot restore the free daily letter.
     */
    fun saveDeviceFreeLetterDate(dayKey: String, nowEpochMillis: Long = System.currentTimeMillis()) {
        val clean = dayKey.trim()
        if (clean.isBlank()) return
        val mergedDate = resolveEffectiveFreeLetterDate(readStoredDeviceFreeLetterDate(), clean)
        val mergedEpoch = maxOf(readStoredDeviceEpoch(), nowEpochMillis)
        cachedDeviceFreeLetterDate = mergedDate

        deviceAllowancePrefs.edit()
            .putString(KEY_DEVICE_FREE_LETTER_DATE, mergedDate)
            .putString(perDeviceDateKey, mergedDate)
            .putLong(KEY_DEVICE_FREE_LETTER_EPOCH, mergedEpoch)
            .putLong(perDeviceEpochKey, mergedEpoch)
            .commit()

        runCatching {
            deviceAllowanceFile.parentFile?.mkdirs()
            deviceAllowanceFile.writeText("$mergedDate|$deviceKeySuffix|$mergedEpoch")
        }
    }

    fun getDeviceFreeLetterDate(): String {
        val latest = resolveEffectiveFreeLetterDate(cachedDeviceFreeLetterDate, readStoredDeviceFreeLetterDate())
        cachedDeviceFreeLetterDate = latest
        return latest
    }

    fun getDeviceLastUsedEpochMillis(): Long = readStoredDeviceEpoch()

    private fun readStoredDeviceFreeLetterDate(): String {
        val globalDate = deviceAllowancePrefs.getString(KEY_DEVICE_FREE_LETTER_DATE, "").orEmpty().trim()
        val scopedDate = deviceAllowancePrefs.getString(perDeviceDateKey, "").orEmpty().trim()
        val fileDate = runCatching {
            if (deviceAllowanceFile.exists()) {
                deviceAllowanceFile.readText().trim().substringBefore("|").trim()
            } else {
                ""
            }
        }.getOrDefault("")
        val epochDate = readStoredDeviceEpoch()
            .takeIf { it > 0L }
            ?.let { com.example.model.currentLocalDayKey(it) }
            .orEmpty()

        return listOf(globalDate, scopedDate, fileDate, epochDate)
            .fold("") { acc, next -> resolveEffectiveFreeLetterDate(acc, next) }
    }

    private fun readStoredDeviceEpoch(): Long {
        val globalEpoch = deviceAllowancePrefs.getLong(KEY_DEVICE_FREE_LETTER_EPOCH, 0L)
        val scopedEpoch = deviceAllowancePrefs.getLong(perDeviceEpochKey, 0L)
        val fileEpoch = runCatching {
            if (deviceAllowanceFile.exists()) {
                deviceAllowanceFile.readText().trim().split("|").getOrNull(2)?.toLongOrNull() ?: 0L
            } else {
                0L
            }
        }.getOrDefault(0L)
        return maxOf(globalEpoch, scopedEpoch, fileEpoch)
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val PREFS_NAME = "letterhub_auth_prefs"
        const val DEVICE_ALLOWANCE_PREFS_NAME = "letterhub_device_allowance_prefs"
        private const val ALLOWANCE_BACKUP_FILE = "device_allowance.dat"
        private const val KEY_AUTH_TOKEN = "auth_bearer_token"
        private const val KEY_REMEMBERED_MOBILE = "remembered_mobile_number"
        private const val KEY_DEVICE_FREE_LETTER_DATE = "device_last_free_letter_date"
        private const val KEY_DEVICE_FREE_LETTER_EPOCH = "device_last_free_letter_epoch"
    }
}
