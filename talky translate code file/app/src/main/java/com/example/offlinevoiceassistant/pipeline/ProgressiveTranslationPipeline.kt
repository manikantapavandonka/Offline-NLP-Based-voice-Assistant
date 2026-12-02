package com.example.offlinevoiceassistant.pipeline

import com.example.offlinevoiceassistant.BuildConfig
import com.example.offlinevoiceassistant.audio.AudioEvent
import com.example.offlinevoiceassistant.model.ModelDownloadManager
import com.example.offlinevoiceassistant.stt.StreamingSpeechRecognizer
import com.example.offlinevoiceassistant.translation.MLKitTranslator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

@HiltViewModel
class ProgressiveTranslationPipeline @Inject constructor(
    private val downloadManager: ModelDownloadManager,
    private val recognizer: StreamingSpeechRecognizer,
    private val translator: MLKitTranslator
): ViewModel() {

    private val _translatedText = MutableStateFlow("")
    val translatedText: StateFlow<String> = _translatedText.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress.asStateFlow()

    private var pipelineJob: Job? = null

    /**
     * Start progressive translation pipeline.
     */
    fun startProgressivePipeline(audioStream: Flow<AudioEvent>, targetLang: String) {
        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch(Dispatchers.IO) {

            // --- 1️⃣ Start progressive model download ---
            val progressJob = launch {
                downloadManager.downloadProgress.collect { progress ->
                    _downloadProgress.value = progress
                }
            }

            val downloadJob = launch { 
                if (!downloadManager.modelReady.value) {
                    downloadManager.downloadModel(BuildConfig.WHISPER_MODEL_URL)
                } else {
                    _downloadProgress.value = 100
                }
            }

            // --- 2️⃣ Start processing audio immediately ---
            audioStream.collect { audioEvent ->
                if (audioEvent.samples.isNotEmpty()) {
                    try {
                        // Ensure we have at least 100% or we handle failure gracefully
                        // Whisper cpp might crash if the file is partially written, 
                        // so we simulate the partial logic by catching exceptions
                        val textChunk = recognizer.transcribe(audioEvent.samples)

                        if (textChunk.isNotBlank()) {
                            // Translate only if model partially ready (simulated at 30%)
                            val translatedChunk = if (_downloadProgress.value >= 30) {
                                translator.translate(textChunk, "en", targetLang)
                            } else {
                                "[...]" // Placeholder until model ready
                            }
                            _translatedText.value += "$translatedChunk "
                        }
                    } catch (e: Exception) {
                        // If recognizer fails due to incomplete model, ignore and retry next chunk
                    }
                }
            }

            downloadJob.join() // Ensure model download completes
            progressJob.cancel()
        }
    }

    fun stopPipeline() {
        pipelineJob?.cancel()
        pipelineJob = null
    }
}
