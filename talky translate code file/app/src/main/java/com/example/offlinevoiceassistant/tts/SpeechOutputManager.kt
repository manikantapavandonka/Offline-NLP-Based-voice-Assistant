package com.example.offlinevoiceassistant.tts

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🔊 SpeechOutputManager
 * Handles instant TTS output with optimized queue management.
 */
@Singleton
class SpeechOutputManager @Inject constructor(
    private val tts: TTSManager
) {
    val speakingState: StateFlow<Boolean> = tts.isSpeaking

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var speechQueue = Channel<Pair<String, String>>(Channel.CONFLATED)
    private var lastSpoken = ""

    init {
        startWorker()
    }

    /**
     * 🚀 Starts the coroutine worker that consumes the speech queue.
     * Must be called whenever the channel is (re)created to avoid a dead channel.
     */
    private fun startWorker() {
        scope.launch {
            for ((text, lang) in speechQueue) {
                // FLUSH is correct here: CONFLATED already guarantees we only
                // hold the latest translation, so FLUSH cancels any stale
                // audio still playing from the previous cycle.
                tts.speak(text, lang, queueMode = TextToSpeech.QUEUE_FLUSH)
            }
        }
    }

    /**
     * Speaks the provided text by adding it to the processing queue.
     * Uses conflation to ensure only the latest translation is spoken.
     */
    fun speak(text: String, lang: String) {
        if (text.isBlank()) return
        // Skip only when the text is identical AND TTS is still actively
        // speaking it — avoids silence after a stop/start cycle.
        if (text == lastSpoken && isSpeaking()) return

        lastSpoken = text
        // Non-blocking send; CONFLATED channel keeps only the latest item.
        val result = speechQueue.trySend(text to lang)
        if (result.isFailure) {
            // Channel was closed mid-flight (e.g., stopAll racing with speak).
            // Safe to swallow: the next speak() call will use the fresh channel.
        }
    }

    /**
     * Checks if the TTS engine is currently speaking.
     */
    fun isSpeaking(): Boolean {
        return tts.isSpeaking.value
    }

    /**
     * Toggles between male and female voice profiles.
     */
    fun setVoiceMode(isFemale: Boolean) {
        tts.setVoiceMode(isFemale)
    }

    /**
     * Enables or disables natural pause processing (punctuation to ...).
     */
    fun setNaturalPauses(enabled: Boolean) {
        tts.setNaturalPauses(enabled)
    }
    
    /**
     * Cancels all pending and current speech and clears the queue.
     */
    fun stopAll() {
        speechQueue.close()          // terminates the old worker loop
        tts.stopSpeaking()           // cancel any audio already playing

        // Recreate channel and immediately attach a new consumer.
        // Without startWorker() here the new channel would be forever unread.
        speechQueue = Channel(Channel.CONFLATED)
        lastSpoken = ""
        startWorker()                // ✅ critical: restart the worker
    }

    /**
     * Releases the coroutine scope and shuts down TTS.
     * Call this when the owning component is permanently destroyed
     * (e.g., Application.onTerminate or a ViewModel.onCleared wrapper).
     */
    fun release() {
        scope.cancel()
        tts.shutdown()
    }
}




