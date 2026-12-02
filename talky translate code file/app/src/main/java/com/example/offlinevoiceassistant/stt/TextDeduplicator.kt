package com.example.offlinevoiceassistant.stt

class TextDeduplicator {

    private var lastText = ""

    fun filter(newText: String): String? {
        val clean = newText.trim()
        if (clean.isBlank()) return null
        if (clean.equals(lastText, ignoreCase = true)) return null

        lastText = clean
        return clean
    }

    fun reset() {
        lastText = ""
    }

    fun getLastStableText(): String? {
        return if (lastText.isNotBlank()) lastText else null
    }
}
