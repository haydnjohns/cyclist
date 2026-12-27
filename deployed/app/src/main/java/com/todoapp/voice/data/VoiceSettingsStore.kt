package com.todoapp.voice.data

import android.content.Context
import java.io.File
import java.util.Locale

class VoiceSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getApiKey(): String = sanitizeApiKey(prefs.getString(KEY_API_KEY, "").orEmpty())

    fun setApiKey(key: String) {
        prefs.edit().putString(KEY_API_KEY, sanitizeApiKey(key)).apply()
    }

    fun getCompletedCount(): Int = prefs.getInt(KEY_LIFETIME_COMPLETED, 0).coerceAtLeast(0)

    fun adjustCompletedCount(delta: Int): Int {
        val next = (getCompletedCount() + delta).coerceAtLeast(0)
        prefs.edit().putInt(KEY_LIFETIME_COMPLETED, next).apply()
        return next
    }

    companion object {
        private const val PREFS_NAME = "voice_tasks_prefs"
        // Preserves the existing SharedPreferences key so saved API keys survive upgrade
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_LIFETIME_COMPLETED = "lifetime_completed_count"

        /** Strips whitespace, newlines, and non-printable chars so headers never throw. */
        fun sanitizeApiKey(raw: String): String =
            raw.trim().filter { it.code in 0x21..0x7E }

        fun getInstalledAppSizeLabel(context: Context): String {
            val bytes = runCatching { File(context.applicationInfo.sourceDir).length() }.getOrDefault(0L)
            return if (bytes > 0L) {
                String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            } else {
                "2.2 MB"
            }
        }
    }
}
