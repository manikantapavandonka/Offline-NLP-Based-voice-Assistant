package com.example.offlinevoiceassistant.pipeline

import javax.inject.Inject
import javax.inject.Singleton

private fun StringBuilder.clear() {
    setLength(0)
}

/**
 * 🧠 SentenceBuffer
 * Collects partial STT Results and detects natural boundaries
 * to trigger translation and TTS for minimal conversational lag.
 */
@Singleton
class SentenceBuffer @Inject constructor() {
    private val builder = StringBuilder()

    // ⏱ Flush after 1500ms of no new input — handles unpunctuated speech
    // (e.g. Telugu/Hindi where Whisper rarely outputs periods)
    private val idleTimeoutMs = 1500L
    private var lastUpdateTime = 0L

    /**
     * Updates the buffer with new text from an overlapping streaming window.
     * Detects if the new text is an extension or a correction of the current buffer.
     */
    fun addText(newText: String): String? {

        val trimmed = newText.trim()
        val current = builder.toString().trim()
        val now = System.currentTimeMillis()

        if (trimmed.isNotEmpty()) {
            if (current.isEmpty()) {
                builder.append(trimmed)
                lastUpdateTime = now
            } else {
                // 🧠 Incremental Update Logic
                val isNewerVersion = trimmed.startsWith(current, ignoreCase = true) ||
                                     trimmed.length > current.length ||
                                     calculateSimiliarity(current, trimmed) < 0.7f

                if (isNewerVersion) {
                    builder.clear()
                    builder.append(trimmed)
                    lastUpdateTime = now
                }
            }
        }

        val finalized = builder.toString().trim()

        // ✅ FLUSH 1: Sentence-ending punctuation
        if (
            finalized.endsWith(".") ||
            finalized.endsWith("?") ||
            finalized.endsWith("!")
        ) {
            return consume()
        }

        // ✅ FLUSH 2: Word-count cap (prevents TTS from waiting too long)
        val wordCount = finalized.split(" ").size
        if (wordCount >= 12) {
            return consume()
        }

        // ✅ FLUSH 3: Idle timeout — speech drifted; emit what we have so far.
        // Critical for languages that Whisper transcribes without punctuation.
        if (finalized.isNotEmpty() && lastUpdateTime > 0 &&
            (now - lastUpdateTime) >= idleTimeoutMs) {
            return consume()
        }

        return null
    }

    /**
     * Call this inside the polling loop to automatically flush the sentence
     * if the user has stopped speaking for `idleTimeoutMs` seconds.
     */
    fun checkTimeout(): String? {
        val finalized = builder.toString().trim()
        val now = System.currentTimeMillis()
        if (finalized.isNotEmpty() && lastUpdateTime > 0 &&
            (now - lastUpdateTime) >= idleTimeoutMs) {
            return consume()
        }
        return null
    }

    private fun calculateSimiliarity(s1: String, s2: String): Float {
        if (s1 == s2) return 1.0f
        if (s1.isEmpty() || s2.isEmpty()) return 0.0f
        val longer = if (s1.length >= s2.length) s1 else s2
        val shorter = if (s1.length < s2.length) s1 else s2
        val longerLength = longer.length.toFloat()
        val editDistance = levenshteinDistance(longer, shorter)
        return (longerLength - editDistance) / longerLength
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j
        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, minOf(dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost))
            }
        }
        return dp[s1.length][s2.length]
    }

    fun reset() {
        builder.clear()
        lastUpdateTime = 0L
    }

    fun clear() {
        reset()
    }

    fun getCurrentText(): String {
        return builder.toString().trim()
    }

    /**
     * Checks if the current buffer contains a complete sentence.
     */
    fun isSentenceComplete(): Boolean {
        val text = getCurrentText()
        if (text.isEmpty()) return false
        return text.endsWith(".") || text.endsWith("?") || text.endsWith("!")
    }

    fun consume(): String {
        val result = getCurrentText()
        reset()
        return result
    }
}




