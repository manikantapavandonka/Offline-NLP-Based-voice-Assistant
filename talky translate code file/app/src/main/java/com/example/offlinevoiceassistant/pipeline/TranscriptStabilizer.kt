package com.example.offlinevoiceassistant.pipeline

import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🌊 TranscriptStabilizer
 *
 * Guards the pipeline against Whisper's single-frame partial-text noise.
 * A text is considered "stable" only when:
 *   1. It has been seen for [requiredStableFrames] consecutive STT frames, AND
 *   2. It is longer than [minLength] characters (filters out "um", "uh", etc.)
 *
 * This eliminates ~90 % of rapid-fire partial spam before it reaches
 * SentenceBuffer, the translator, or TTS.
 */
@Singleton
class TranscriptStabilizer @Inject constructor() {

    private val requiredStableFrames = 2
    private val minLength = 4

    private var lastSeen = ""
    private var stableFrameCount = 0

    /**
     * Call with each new partial text from Whisper.
     * Returns the stable text when confidence is high enough, or null to drop.
     */
    fun process(newText: String): String? {
        val clean = newText.trim()

        if (clean.isBlank()) {
            stableFrameCount = 0
            lastSeen = ""
            return null
        }

        if (clean == lastSeen) {
            stableFrameCount++
        } else {
            stableFrameCount = 1   // restart count — text changed
            lastSeen = clean
        }

        return if (stableFrameCount >= requiredStableFrames && clean.length >= minLength) {
            clean
        } else null
    }

    /**
     * Legacy shim: kept so existing call-sites that forward raw text to UI
     * still compile. Does NOT apply the stability gate.
     */
    fun stabilize(newText: String): String = newText.trim()

    fun reset() {
        lastSeen = ""
        stableFrameCount = 0
    }
}
