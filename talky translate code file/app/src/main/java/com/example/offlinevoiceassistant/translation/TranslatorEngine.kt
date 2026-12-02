package com.example.offlinevoiceassistant.translation

import com.example.offlinevoiceassistant.data.SessionRepository
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🌍 TranslatorEngine
 * Modern coroutine-based wrapper for the ML Kit Translator + Translation Memory (TM).
 */
@Singleton
class TranslatorEngine @Inject constructor(
    private val mlkit: MLKitTranslator,
    private val sessionRepository: SessionRepository
) {
    private val TAG = "TranslatorEngine"

    /**
     * Translates text from source to target language.
     * ⚡ Features:
     * 1. Persistent Translation Memory (TM) - 0ms DB lookup
     * 2. ML Kit Offline Translation - On-device AI
     */
    suspend fun translate(
        text: String,
        fromLang: String,
        toLang: String
    ): String {
        if (text.isBlank()) return text
        
        val normalized = text.trim()
        
        // Skip translating strings that contain no alphabetic or numeric characters
        // This prevents small hallucinations or standalone punctuation from becoming fake sentences.
        if (!normalized.any { it.isLetterOrDigit() }) {
            return text
        }
        
        // 💎 1. NATIVE CONVERSATIONAL OVERRIDES (Perfect Meaning for Specific Languages)
        // Hardcoded phrasebook designed to beat ML Kit's bookish/literal translations
        // for extremely common conversational intents. Runs in 0ms.
        val envSrc = getLanguageCode(fromLang)
        val envTgt = getLanguageCode(toLang)
        
        if (envSrc == "en" && envTgt == "te") {
            val nativeOverride = getNativeTeluguOverride(normalized)
            if (nativeOverride != null) {
                Log.d(TAG, "💎 Native Override HIT: '$normalized' -> '$nativeOverride'")
                return nativeOverride
            }
        }
        
        // 🌍 2. UNIVERSAL ENGLISH NORMALIZER (For All 24 Languages)
        // Simplifies difficult English idioms into clear literal English. 
        // This stops ML Kit from producing literal garbage in Hindi/Spanish/French etc.
        val textToTranslate = if (envSrc == "en") {
            val simplified = getSimplifiedEnglish(normalized)
            if (simplified != normalized) {
                Log.d(TAG, "🌍 English Normalizer HIT: '$normalized' -> '$simplified'")
            }
            simplified
        } else {
            normalized
        }

        return try {
            // 🛡️ 3. TRANSLATION MEMORY (TM) CHECK
            // If the user said this before, we don't need to run the model again.
            val persistentCached = sessionRepository.findTranslation(textToTranslate, fromLang, toLang)
            
            if (persistentCached != null) {
                Log.d(TAG, "⚡ Translation Memory HIT: '$textToTranslate' -> '$persistentCached'")
                return persistentCached
            }

            // 🤖 4. ML KIT TRANSLATION
            // If not in TM, run the actual AI model on the SIMPLIFIED text
            val translated = mlkit.translate(textToTranslate, fromLang, toLang)
            
            // 💾 5. SAVE TO TM (If successful)
            if (translated != textToTranslate && translated.isNotBlank()) {
                sessionRepository.saveTranslationToTM(textToTranslate, translated, fromLang, toLang)
            }
            
            translated
        } catch (e: Exception) {
            Log.e(TAG, "Translation engine failed", e)
            text
        }
    }

    suspend fun preWarmLanguage(source: String, target: String) {
        mlkit.preWarmLanguage(source, target)
    }

    suspend fun identifyLanguage(text: String): String {
        return mlkit.identifyLanguage(text)
    }

    suspend fun isModelDownloaded(language: String): Boolean {
        return mlkit.isModelDownloaded(language)
    }

    fun getLanguageCode(language: String): String {
        return mlkit.getLanguageCode(language)
    }

    // ─── Native Conversational Dictionary ─────────────────────────────────────
    
    private fun getNativeTeluguOverride(text: String): String? {
        val clean = text.lowercase()
            .replace(Regex("[^a-z0-9 ]"), "") // Remove punctuation for strict matching
            .trim()

        return nativeTeluguMap[clean]
    }

    private val nativeTeluguMap = mapOf(
        "is everything ok" to "అంతా సరిగ్గానే ఉందా?",
        "is everything okay" to "అంతా సరిగ్గానే ఉందా?",
        "is everything alright" to "అంతా సరిగ్గానే ఉందా?",
        "are you ok" to "మీరు బాగున్నారా?",
        "are you okay" to "మీరు బాగున్నారా?",
        
        "what happened" to "ఏమైంది?",
        "what is happening" to "ఏం జరుగుతోంది?",
        "dont worry" to "కంగారు పడకండి.",
        "do not worry" to "కంగారు పడకండి.",
        "no problem" to "పర్వాలేదు.",
        "it is fine" to "పర్వాలేదు.",
        
        "how are you" to "ఎలా ఉన్నారు?",
        "where are you" to "ఎక్కడ ఉన్నారు?",
        "what are you doing" to "ఏం చేస్తున్నారు?",
        "what did you do" to "ఏం చేశారు?",
        
        "i dont know" to "నాకు తెలియదు.",
        "i do not know" to "నాకు తెలియదు.",
        "tell me" to "చెప్పండి.",
        "can you tell me" to "చెబుతారా?",
        "listen to me" to "నా మాట వినండి.",
        
        "wait a minute" to "ఒక్క నిమిషం ఆగండి.",
        "just a minute" to "ఒక్క నిమిషం.",
        "come here" to "ఇక్కడికి రండి.",
        "go there" to "అక్కడికి వెళ్ళండి.",
        "see you later" to "తర్వాత కలుద్దాం.",
        "take care" to "జాగ్రత్త.",
        
        "are you sure" to "మీకు కచ్చితంగా తెలుసా?",
        "what is this" to "ఇదేంటి?",
        "who is that" to "ఎవరు వారు?",
        "who are you" to "మీరు ఎవరు?",
        
        "thank you" to "ధన్యవాదాలు.",
        "thanks" to "ధన్యవాదాలు."
    )

    // ─── Universal English Normalizer ─────────────────────────────────────────
    
    // Simplifies English idioms so ML Kit translates them perfectly to ALL target languages.
    private fun getSimplifiedEnglish(text: String): String {
        val clean = text.lowercase()
            .replace(Regex("[^a-z0-9 ]"), "")
            .trim()
            
        return englishNormalizerMap[clean] ?: text
    }

    private val englishNormalizerMap = mapOf(
        "whats up" to "how are you",
        "what is up" to "how are you",
        "what s up" to "how are you",
        "is everything ok" to "is all fine",
        "is everything okay" to "is all fine",
        "is everything alright" to "is all fine",
        "got it" to "i understand",
        "i got it" to "i understand",
        "im cool" to "i am fine",
        "i am cool" to "i am fine",
        "im good" to "i am fine",
        "i am good" to "i am fine",
        "my bad" to "it is my mistake",
        "hang on" to "please wait",
        "hold on" to "please wait",
        "no worries" to "no problem",
        "dont sweat it" to "do not worry",
        "never mind" to "it does not matter",
        "im exhausted" to "i am very tired",
        "i am exhausted" to "i am very tired",
        "im starving" to "i am very hungry",
        "i am starving" to "i am very hungry",
        "sounds good" to "i agree",
        "that sounds good" to "i agree",
        "give me a hand" to "please help me",
        "lend me a hand" to "please help me",
        "i feel under the weather" to "i feel sick",
        "i am beat" to "i am tired"
    )
}




