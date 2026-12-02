package com.example.offlinevoiceassistant.audio

/**
 * 🎤 AudioEvent
 * A standard wrapper for audio chunks used by legacy pipeline components.
 */
data class AudioEvent(
    val samples: ShortArray,
    val isFinal: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
