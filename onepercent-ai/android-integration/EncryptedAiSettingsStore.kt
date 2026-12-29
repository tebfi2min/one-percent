package com.tebfi2min.onepercent.ai.android

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.tebfi2min.onepercent.ai.AiDefaults
import com.tebfi2min.onepercent.ai.AiLanguage
import com.tebfi2min.onepercent.ai.AiSettings
import com.tebfi2min.onepercent.ai.AiSettingsStore

/**
 * Drop-in Android Keystore-backed [AiSettingsStore] for the `app` module.
 *
 * Requires dependency:
 *   implementation("androidx.security:security-crypto:1.1.0-alpha06")
 *
 * Keeps the user's Gemini API key encrypted at rest using AES256-GCM.
 */
class EncryptedAiSettingsStore(context: Context) : AiSettingsStore {

    private val masterKey: MasterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context.applicationContext,
        PREFS_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    override fun getSettings(): AiSettings {
        val apiKey = prefs.getString(KEY_API_KEY, "").orEmpty()
        val model = prefs.getString(KEY_MODEL, AiDefaults.DEFAULT_MODEL)
            ?.takeIf { it.isNotBlank() }
            ?: AiDefaults.DEFAULT_MODEL
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val language = AiLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AiLanguage.ARABIC.code))
        return AiSettings(
            apiKey = apiKey,
            model = model,
            enabled = enabled,
            language = language
        )
    }

    override fun saveApiKey(apiKey: String) {
        prefs.edit().putString(KEY_API_KEY, apiKey.trim()).apply()
    }

    override fun saveModel(model: String) {
        val cleaned = model.trim()
        if (cleaned.isNotEmpty()) {
            prefs.edit().putString(KEY_MODEL, cleaned).apply()
        }
    }

    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    override fun setLanguage(language: AiLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    override fun clearApiKey() {
        prefs.edit().remove(KEY_API_KEY).apply()
    }

    companion object {
        private const val PREFS_NAME = "onepercent_ai_secure_prefs"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_ENABLED = "ai_enabled"
        private const val KEY_LANGUAGE = "ai_language"
    }
}
