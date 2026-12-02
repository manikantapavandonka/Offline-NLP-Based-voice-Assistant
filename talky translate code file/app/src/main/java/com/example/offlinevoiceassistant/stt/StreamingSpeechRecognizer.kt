package com.example.offlinevoiceassistant.stt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StreamingSpeechRecognizer @Inject constructor(
    private val whisper: WhisperEngine
) {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val inferenceDispatcher =
        Dispatchers.Default.limitedParallelism(1)

    suspend fun transcribe(
        audioChunk: ShortArray,
        language: String = "en",
        prompt: String = ""
    ): String =
        withContext(inferenceDispatcher) {
            whisper.transcribe(audioChunk, language, prompt).text
        }

    fun reset() {
        // Whisper state reset is handled automatically 
    }
}
