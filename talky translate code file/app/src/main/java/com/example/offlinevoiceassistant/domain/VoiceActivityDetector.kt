package com.example.offlinevoiceassistant.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Energy-based Voice Activity Detector.
 * Simplified per user instructions to use absolute RMS.
 */
@Singleton
class VoiceActivityDetector @Inject constructor() {

    private val _isUserSpeaking = MutableStateFlow(false)
    val isUserSpeaking = _isUserSpeaking.asStateFlow()

    /**
     * Efficiently detects speech using simple energy.
     */
    fun isSpeech(audioData: ShortArray, length: Int): Boolean {
        if (audioData.isEmpty() || length == 0) return false

        var sum = 0.0
        for (i in 0 until length) {
            val sample = audioData[i].toDouble()
            sum += sample * sample
        }
        val rms = sqrt(sum / length)
        
        // 🧠 Tune the threshold (Professional, responsive, but avoids hiss)
        // 🚀 RESPONSIVENESS FIX: Lowered from 200 to 150 to catch even quiet conversational volumes
        val speechDetected = rms > 150.0

        _isUserSpeaking.value = speechDetected
        return speechDetected
    }

    fun reset() {
        _isUserSpeaking.value = false
    }
}
