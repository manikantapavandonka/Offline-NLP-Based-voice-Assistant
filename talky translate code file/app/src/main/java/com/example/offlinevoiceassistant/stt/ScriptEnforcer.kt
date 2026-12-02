package com.example.offlinevoiceassistant.stt

import android.util.Log
import com.example.offlinevoiceassistant.util.TransliterationEngine

/**
 * 🛡️ THE GUARDIAN: High-Precision Script Enforcer
 * Ensures that Whisper output strictly adheres to the selected language's native script.
 * If Whisper produces Romanized output (common in 'base' models), this engine automatically 
 * transliterates it back to native script using ICU4J logic.
 */
object ScriptEnforcer {
    private const val TAG = "ScriptEnforcer"

    fun enforce(text: String, langCode: String): String {
        if (langCode == "en") return text.trim()
        
        val cleanText = text.trim()
        if (cleanText.isBlank()) return ""
        
        // 🚀 UNIVERSAL SCRIPT RANGE PROTECTOR
        val scriptRange = getScriptRange(langCode)

        // If it's a script-based language, we MUST have at least some native characters.
        if (scriptRange != (Character.MIN_VALUE..Character.MAX_VALUE)) {
            val hasNativeScript = cleanText.any { it in scriptRange }
            
            if (!hasNativeScript) {
                // 🛑 FAIL-SAFE: If Whisper gave us English-script for a native language,
                // do NOT discard it! Use the Transliteration Engine to convert it back to native script!
                if (TransliterationEngine.isSupported(langCode)) {
                    Log.d(TAG, "Transliterating Romanized $langCode back to script: $cleanText")
                    return TransliterationEngine.transliterate(cleanText, langCode)
                }
                
                // If not even transliterable, it's likely a complete hallucination (e.g. "Thank you for watching")
                Log.d(TAG, "Discarding non-$langCode hallucination: $cleanText")
                return ""
            }
        }
        
        return cleanText
    }

    private fun getScriptRange(langCode: String): CharRange {
        return when (langCode) {
            "te" -> '\u0C00'..'\u0C7F' // Telugu
            "hi", "mr", "ne" -> '\u0900'..'\u097F' // Devanagari (Hindi, Marathi, Nepali)
            "ta" -> '\u0B80'..'\u0BFF' // Tamil
            "kn" -> '\u0C80'..'\u0CFF' // Kannada
            "ml" -> '\u0D00'..'\u0D7F' // Malayalam
            "bn", "as" -> '\u0980'..'\u09FF' // Bengali / Assamese
            "gu" -> '\u0A80'..'\u0AFF' // Gujarati
            "pa" -> '\u0A00'..'\u0A7F' // Gurmukhi (Punjabi)
            "ur", "ar" -> '\u0600'..'\u06FF' // Arabic / Urdu
            "or" -> '\u0B00'..'\u0B7F' // Odia
            "si" -> '\u0D80'..'\u0DFF' // Sinhala
            "my" -> '\u1000'..'\u109F' // Burmese
            "th" -> '\u0E00'..'\u0E7F' // Thai
            "vi" -> '\u00C0'..'\u1EF9' // Vietnamese (Latin with tones)
            else -> Character.MIN_VALUE..Character.MAX_VALUE // Fallback for pure Latin-based (Fr, De, Es)
        }
    }
}
