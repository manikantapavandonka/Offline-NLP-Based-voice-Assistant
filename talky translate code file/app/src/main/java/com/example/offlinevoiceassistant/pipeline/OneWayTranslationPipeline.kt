package com.example.offlinevoiceassistant.pipeline

import com.example.offlinevoiceassistant.BuildConfig
import com.example.offlinevoiceassistant.audio.AudioEvent
import com.example.offlinevoiceassistant.model.ModelDownloadManager
import com.example.offlinevoiceassistant.stt.StreamingSpeechRecognizer
import com.example.offlinevoiceassistant.translation.MLKitTranslator
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel

@HiltViewModel
class OneWayTranslationPipeline @Inject constructor(
    val downloadManager: ModelDownloadManager,
    private val recognizer: StreamingSpeechRecognizer,
    private val translator: MLKitTranslator
): ViewModel() {

    private val _translatedText = MutableStateFlow("")
    val translatedText: StateFlow<String> = _translatedText.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress.asStateFlow()

    private var pipelineJob: Job? = null
    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            downloadManager.downloadProgress.collect { progress ->
                _downloadProgress.value = progress
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun startDownload(modelName: String) {
        if (downloadManager.modelReady.value) return
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            downloadManager.downloadModel(BuildConfig.WHISPER_MODEL_URL)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun start(audioStream: Flow<AudioEvent>, modelName: String, sourceLang: String = "English", targetLang: String) {
        pipelineJob = viewModelScope.launch(Dispatchers.IO) {

            // Start download in background if not already downloaded
            if (!downloadManager.modelReady.value) {
                // Ensure download has been triggered
                if (downloadJob?.isActive != true) {
                    startDownload(modelName)
                }
            } else {
                _downloadProgress.value = 100
            }

            // Stream audio and transcribe
            audioStream.collect { audio ->
                if (audio.samples.isNotEmpty()) {
                    try {
                        val whisperLang = translator.getLanguageCode(sourceLang)
                        val textChunk = recognizer.transcribe(audio.samples, whisperLang)
                        if (textChunk.isNotBlank()) {
                            val translatedChunk = if (_downloadProgress.value >= 30) {
                                translator.translate(textChunk, sourceLang, targetLang)
                            } else "[...]"
                            _translatedText.value += "$translatedChunk "
                        }
                    } catch (_: Exception) {
                        // If recognizer fails due to model not ready, skip chunk
                    }
                }
            }
        }
    }

    fun stop() {
        pipelineJob?.cancel()
        pipelineJob = null
    }
}
