package com.nexboard.ime.prefs

import android.content.Context
import android.content.SharedPreferences

enum class VoiceTargetLanguage(val code: String, val label: String, val promptName: String) {
    BANGLA("bn", "বাংলা", "Bengali (standard natural Bengali script)"),
    BANGLISH("banglish", "বাংলিশ", "Banglish (Bengali written naturally in English/Latin letters as used in Bangladesh)"),
    ENGLISH("en", "English", "English (natural, clear English)"),
    VIETNAMESE("vi", "Tiếng Việt", "Vietnamese (natural Vietnamese with proper diacritics)");

    companion object {
        fun fromCode(code: String?): VoiceTargetLanguage =
            entries.firstOrNull { it.code == code } ?: BANGLA
    }
}

class KeyboardPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nexboard_prefs", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var primaryModel: String
        get() = prefs.getString(KEY_PRIMARY_MODEL, DEFAULT_PRIMARY_MODEL) ?: DEFAULT_PRIMARY_MODEL
        set(value) = prefs.edit().putString(KEY_PRIMARY_MODEL, value.trim().ifEmpty { DEFAULT_PRIMARY_MODEL }).apply()

    var backupModel: String
        get() = prefs.getString(KEY_BACKUP_MODEL, DEFAULT_BACKUP_MODEL) ?: DEFAULT_BACKUP_MODEL
        set(value) = prefs.edit().putString(KEY_BACKUP_MODEL, value.trim().ifEmpty { DEFAULT_BACKUP_MODEL }).apply()

    var writingInstructions: String
        get() = prefs.getString(KEY_WRITING_INSTRUCTIONS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_WRITING_INSTRUCTIONS, value.trim()).apply()

    var themeId: String
        get() = prefs.getString(KEY_THEME_ID, "gboard_dark") ?: "gboard_dark"
        set(value) = prefs.edit().putString(KEY_THEME_ID, value).apply()

    var showNumberRow: Boolean
        get() = prefs.getBoolean(KEY_NUMBER_ROW, true)
        set(value) = prefs.edit().putBoolean(KEY_NUMBER_ROW, value).apply()

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTIC, value).apply()

    var autoLearnEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LEARN, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LEARN, value).apply()

    var isBanglaPhoneticMode: Boolean
        get() = prefs.getBoolean(KEY_BANGLA_PHONETIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BANGLA_PHONETIC, value).apply()

    var voiceTargetLanguage: VoiceTargetLanguage
        get() = VoiceTargetLanguage.fromCode(prefs.getString(KEY_VOICE_LANG, VoiceTargetLanguage.BANGLA.code))
        set(value) = prefs.edit().putString(KEY_VOICE_LANG, value.code).apply()

    companion object {
        const val DEFAULT_PRIMARY_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_BACKUP_MODEL = "gemini-3.1-flash-lite"

        val MODEL_PRESETS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash",
            "Custom..."
        )

        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_PRIMARY_MODEL = "primary_model"
        private const val KEY_BACKUP_MODEL = "backup_model"
        private const val KEY_WRITING_INSTRUCTIONS = "writing_instructions"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_HAPTIC = "haptic_enabled"
        private const val KEY_AUTO_LEARN = "auto_learn_enabled"
        private const val KEY_BANGLA_PHONETIC = "bangla_phonetic_mode"
        private const val KEY_VOICE_LANG = "voice_target_lang"
    }
}
