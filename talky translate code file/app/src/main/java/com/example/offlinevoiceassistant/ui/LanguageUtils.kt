package com.example.offlinevoiceassistant.ui

/**
 * ─── Language Utility Functions ───────────────────────────────────────────────
 */
object LanguageUtils {
    
    // Map for faster lookups of common language codes/names to flags
    private val flagMap = mapOf(
        "english" to "🇺🇸", "en" to "🇺🇸",
        "spanish" to "🇪🇸", "es" to "🇪🇸",
        "telugu" to "🇮🇳", "te" to "🇮🇳",
        "hindi" to "🇮🇳", "hi" to "🇮🇳",
        "german" to "🇩🇪", "de" to "🇩🇪",
        "french" to "🇫🇷", "fr" to "🇫🇷",
        "italian" to "🇮🇹", "it" to "🇮🇹",
        "portuguese" to "🇵🇹", "pt" to "🇵🇹",
        "chinese" to "🇨🇳", "zh" to "🇨🇳",
        "japanese" to "🇯🇵", "ja" to "🇯🇵",
        "korean" to "🇰🇷", "ko" to "🇰🇷",
        "russian" to "🇷🇺", "ru" to "🇷🇺",
        "arabic" to "🇸🇦", "ar" to "🇸🇦",
        "dutch" to "🇳🇱", "nl" to "🇳🇱",
        "turkish" to "🇹🇷", "tr" to "🇹🇷",
        "vietnamese" to "🇻🇳", "vi" to "🇻🇳",
        "polish" to "🇵🇱", "pl" to "🇵🇱",
        "indonesian" to "🇮🇩", "id" to "🇮🇩",
        "thai" to "🇹🇭", "th" to "🇹🇭",
        "marathi" to "🇮🇳", "mr" to "🇮🇳",
        "bengali" to "🇮🇳", "bn" to "🇮🇳",
        "tamil" to "🇮🇳", "ta" to "🇮🇳",
        "kannada" to "🇮🇳", "kn" to "🇮🇳",
        "gujarati" to "🇮🇳", "gu" to "🇮🇳",
        "malayalam" to "🇮🇳", "ml" to "🇮🇳",
        "punjabi" to "🇮🇳", "pa" to "🇮🇳",
        "urdu" to "🇵🇰", "ur" to "🇵🇰",
        "odia" to "🇮🇳", "or" to "🇮🇳",
        "assamese" to "🇮🇳", "as" to "🇮🇳",
        "nepali" to "🇳🇵", "ne" to "🇳🇵",
        "sinhala" to "🇱🇰", "si" to "🇱🇰",
        "burmese" to "🇲🇲", "my" to "🇲🇲",
        "malay" to "🇲🇾", "ms" to "🇲🇾",
        "persian" to "🇮🇷", "fa" to "🇮🇷",
        "hebrew" to "🇮🇱", "he" to "🇮🇱", "iw" to "🇮🇱",
        "greek" to "🇬🇷", "el" to "🇬🇷",
        "norwegian" to "🇳🇴", "no" to "🇳🇴",
        "swedish" to "🇸🇪", "sv" to "🇸🇪",
        "finnish" to "🇫🇮", "fi" to "🇫🇮",
        "danish" to "🇩🇰", "da" to "🇩🇰",
        "czech" to "🇨🇿", "cs" to "🇨🇿",
        "hungarian" to "🇭🇺", "hu" to "🇭🇺",
        "romanian" to "🇷🇴", "ro" to "🇷🇴",
        "ukrainian" to "🇺🇦", "uk" to "🇺🇦",
        "bulgarian" to "🇧🇬", "bg" to "🇧🇬",
        "filipino" to "🇵🇭", "tl" to "🇵🇭",
        "swahili" to "🇰🇪", "sw" to "🇰🇪",
        "afrikaans" to "🇿🇦", "af" to "🇿🇦"
    )

    /**
     * Returns the flag emoji for a given language name or code.
     */
    fun getFlagEmoji(language: String): String {
        val normalized = language.lowercase().trim()
        
        // 1. Direct map lookup
        flagMap[normalized]?.let { return it }
        
        // 2. Prefix matching for codes like "en-US"
        flagMap.entries.find { normalized.startsWith(it.key) }?.let { return it.value }
        
        return "🌍"
    }
}
