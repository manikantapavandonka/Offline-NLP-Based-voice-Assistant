package com.example.offlinevoiceassistant.stt

/**
 * Keeps recent words as context for Whisper streaming.
 */
class WhisperContextMemory(
    private val maxWords: Int = 15
) {

    private val words = ArrayDeque<String>()

    fun addSentence(sentence: String) {

        val tokens = sentence
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), "") // Allows any Unicode letter/number
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        for (token in tokens) {

            if (words.isNotEmpty() && words.last() == token) {
                continue
            }

            words.addLast(token)

            if (words.size > maxWords) {
                words.removeFirst()
            }
        }
    }

    fun buildPrompt(): String {

        if (words.isEmpty()) return ""

        return words.joinToString(" ")
    }

    fun reset() {
        words.clear()
    }
}
