package com.example.offlinevoiceassistant.stt

class StreamingAudioWindow(
    private val windowSize: Int,
    private val stepSize: Int
) {

    private var lastExtractedTotal = 0L

    fun nextWindow(
        audio: ShortArray,
        totalPushed: Long
    ): ShortArray? {

        // Allow fast first-inference (Fix 1: <500ms STT start)
        if (lastExtractedTotal == 0L) {
            if (audio.size < stepSize || totalPushed < stepSize) return null
            
            lastExtractedTotal = totalPushed
            val startIdx = (audio.size - stepSize).coerceAtLeast(0)
            return audio.copyOfRange(startIdx, audio.size)
        }

        // Standard sliding window requires full 1.0s overlap 
        if (audio.size < windowSize || totalPushed < windowSize) return null

        val newSamples = totalPushed - lastExtractedTotal

        if (newSamples < stepSize) {
            return null  // Wait for more samples
        }

        // TRUE OVERLAP ALIGNMENT:
        // We calculate the mathematical window boundary we need to extract.
        // This ensures the chunks strictly overlap correctly even if this function 
        // is called slightly late due to inference taking extra time.
        val targetEndAbsolute = lastExtractedTotal + stepSize
        
        // Map absolute sample position to the relative index within our buffer snapshot
        val endIndex = audio.size - (totalPushed - targetEndAbsolute).toInt()
        val startIndex = endIndex - windowSize

        return if (startIndex >= 0 && endIndex <= audio.size) {
            // We have complete chronological data for the perfect stride!
            lastExtractedTotal += stepSize
            audio.copyOfRange(startIndex, endIndex)
        } else {
            // We fell significantly behind (inference took longer than rolling buffer size)
            // Skip the missed frames and sync to the newest available window
            lastExtractedTotal = totalPushed
            audio.copyOfRange(audio.size - windowSize, audio.size)
        }
    }

    fun reset() {
        lastExtractedTotal = 0L
    }
}
