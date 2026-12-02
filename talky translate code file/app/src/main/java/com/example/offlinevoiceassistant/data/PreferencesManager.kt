package com.example.offlinevoiceassistant.data

import android.content.Context
import android.content.SharedPreferences
import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.ui.ThemeMode
import com.example.offlinevoiceassistant.ui.TtsVoice
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_PITCH = "pitch"
        private const val KEY_TTS_VOICE = "tts_voice"
        private const val KEY_WHISPER_READY = "whisper_ready"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val KEY_WHISPER_HASH = "whisper_hash"
        private const val KEY_WHISPER_HASH_VERIFIED = "whisper_hash_verified"
        private const val KEY_TRANSLITERATION_MODE = "transliteration_mode"
        private const val KEY_SRC_LANG = "src_lang"
        private const val KEY_TGT_LANG = "tgt_lang"
    }

    fun saveTransliteration(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TRANSLITERATION_MODE, enabled) }
    }

    fun getTransliteration(): Boolean = prefs.getBoolean(KEY_TRANSLITERATION_MODE, true)

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }

    fun getThemeMode(): ThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return try { ThemeMode.valueOf(name ?: ThemeMode.SYSTEM.name) } catch (e: Exception) { ThemeMode.SYSTEM }
    }

    fun saveSpeechRate(rate: Float) {
        prefs.edit { putFloat(KEY_SPEECH_RATE, rate) }
    }

    fun getSpeechRate(): Float = prefs.getFloat(KEY_SPEECH_RATE, 1.0f)

    fun savePitch(pitch: Float) {
        prefs.edit { putFloat(KEY_PITCH, pitch) }
    }

    fun getPitch(): Float = prefs.getFloat(KEY_PITCH, 1.0f)

    fun saveTtsVoice(voice: TtsVoice) {
        prefs.edit { putString(KEY_TTS_VOICE, voice.name) }
    }

    fun getTtsVoice(): TtsVoice {
        val name = prefs.getString(KEY_TTS_VOICE, TtsVoice.FEMALE.name)
        return try { TtsVoice.valueOf(name ?: TtsVoice.FEMALE.name) } catch (e: Exception) { TtsVoice.FEMALE }
    }

    fun saveWhisperModelReady(isReady: Boolean) {
        prefs.edit { putBoolean(KEY_WHISPER_READY, isReady) }
    }

    fun isWhisperModelReady(): Boolean = prefs.getBoolean(KEY_WHISPER_READY, false)

    fun saveWhisperHash(hash: String) {
        prefs.edit { putString(KEY_WHISPER_HASH, hash) }
    }

    fun getExpectedWhisperHash(): String? = prefs.getString(KEY_WHISPER_HASH, "unknown")

    fun saveWhisperHashVerified(verified: Boolean) {
        prefs.edit { putBoolean(KEY_WHISPER_HASH_VERIFIED, verified) }
    }

    fun isWhisperHashVerified(): Boolean = prefs.getBoolean(KEY_WHISPER_HASH_VERIFIED, false)

    fun saveDownloadId(id: Long) {
        prefs.edit { putLong(KEY_DOWNLOAD_ID, id) }
    }

    fun getDownloadId(): Long = prefs.getLong(KEY_DOWNLOAD_ID, -1L)

    fun saveDownloadedLanguages(languages: Set<String>) {
        prefs.edit { putStringSet("mlkit_downloaded_langs", languages) }
    }

    fun getDownloadedLanguages(): Set<String> = prefs.getStringSet("mlkit_downloaded_langs", emptySet()) ?: emptySet()

    fun saveSourceLanguage(lang: String) {
        prefs.edit { putString(KEY_SRC_LANG, lang) }
    }

    fun getSourceLanguage(): String = prefs.getString(KEY_SRC_LANG, "English") ?: "English"

    fun saveTargetLanguage(lang: String) {
        prefs.edit { putString(KEY_TGT_LANG, lang) }
    }

    fun getTargetLanguage(): String = prefs.getString(KEY_TGT_LANG, "Telugu") ?: "Telugu"
}
