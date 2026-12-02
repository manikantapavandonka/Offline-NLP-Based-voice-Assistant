package com.example.offlinevoiceassistant.stt

class SpeechEndpointDetector(
    var silenceThreshold: Int = 11, // 🗣️ 1.1s gap groups sentences properly for Southern languages
    private val minSpeechFrames: Int = 2   // 🗣️ Require 2 frames (200ms) to avoid noise triggers
) {
    private var silenceFrames = 0
    private var speechFrames = 0
    
    // 🚀 Performance Fix: Pre-allocated buffer to avoid GC pressure from += array copies
    private val frameBufS_INTERNAL = ShortArray(1600 * 2) 
    private var frameBufSize = 0
    
    // 🧠 Smart Ambient Noise Calibration for Noisy Environments
    private var noiseFloor = 200.0 
    private var dynamicThreshold = 800.0

    fun update(audio: ShortArray, hasPunctuation: Boolean = false): Boolean {
        if (audio.isEmpty()) return false

        // Step 1: Efficiently store incoming audio
        if (frameBufSize + audio.size <= frameBufS_INTERNAL.size) {
            System.arraycopy(audio, 0, frameBufS_INTERNAL, frameBufSize, audio.size)
            frameBufSize += audio.size
        } else {
            frameBufSize = 0
            System.arraycopy(audio, 0, frameBufS_INTERNAL, 0, audio.size)
            frameBufSize = audio.size
        }
        
        val frameSize = 1600 // 100ms
        var endpointHit = false

        // Step 2: Process whole frames
        while (frameBufSize >= frameSize) {
            var sum = 0.0
            for (j in 0 until frameSize) {
                val sample = frameBufS_INTERNAL[j].toDouble()
                sum += sample * sample
            }
            
            // Shift buffer
            val remaining = frameBufSize - frameSize
            if (remaining > 0) {
                System.arraycopy(frameBufS_INTERNAL, frameSize, frameBufS_INTERNAL, 0, remaining)
            }
            frameBufSize = remaining

            val rms = kotlin.math.sqrt(sum / frameSize)

            // 🚀 PERFECTION FIX: Baseline threshold tuned for Zero-Trash
            dynamicThreshold = (noiseFloor * 1.25 + 60.0).coerceIn(150.0, 5000.0)

            if (rms < dynamicThreshold) {
                silenceFrames++
                
                // Update noise floor ONLY during confirmed silence to prevent 'Speech creep',
                // keeping the baseline highly calibrated to actual ambient room noise.
                if (rms < 300.0) {
                   noiseFloor = (noiseFloor * 0.9 + rms * 0.1)
                }
            } else {
                speechFrames++
                silenceFrames = 0
            }

            // 🚀 SMOOTH CONTINUOUS SPEECH FIX: Don't snap-cut on 1 frame just because Whisper guessed a period.
            // If punctuation is detected, halve the threshold, but maintain at least a 400ms (4 frames) buffer.
            val activeSilenceLimit = if (hasPunctuation) kotlin.math.max(4, silenceThreshold / 2) else silenceThreshold

            if (silenceFrames >= activeSilenceLimit) {
                if (speechFrames >= minSpeechFrames) {
                    endpointHit = true
                }
                resetCounters() 
            }
        }

        return endpointHit
    }

    fun isSpeaking(): Boolean {
        return speechFrames >= minSpeechFrames
    }

    fun isDeadSilence(maxDeadFrames: Int = 30): Boolean {
        // maxDeadFrames=30 means 3.0 seconds
        return speechFrames == 0 && silenceFrames >= maxDeadFrames
    }

    fun reset() {
        silenceFrames = 0
        speechFrames = 0
        frameBufSize = 0
    }

    private fun resetCounters() {
        silenceFrames = 0
        speechFrames = 0
    }
}
