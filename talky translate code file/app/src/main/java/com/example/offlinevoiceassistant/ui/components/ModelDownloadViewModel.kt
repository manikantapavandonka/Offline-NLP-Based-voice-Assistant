package com.example.offlinevoiceassistant.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.BuildConfig
import com.example.offlinevoiceassistant.model.ModelDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelDownloadViewModel @Inject constructor(
    private val downloadManager: ModelDownloadManager
) : ViewModel() {

    // Map to track each model's download progress
    private val _progressMap = MutableStateFlow<Map<String, Int>>(emptyMap())
    val progressMap: StateFlow<Map<String, Int>> = _progressMap.asStateFlow()

    init {
        viewModelScope.launch {
            downloadManager.downloadProgress.collect { progress ->
                // Keep the default model properly synced with persistent state
                _progressMap.update { it + ("mowa-en-hi" to progress) }
                _progressMap.update { it + ("english_model" to progress) }
            }
        }
    }

    // Check if a model is downloaded
    fun isDownloaded(modelName: String): Boolean {
        // Adapting to our existing whisper app logic
        return downloadManager.isDownloaded(modelName)
    }

    // Delete a model
    fun deleteModel(modelName: String) {
        downloadManager.deleteModel(modelName)
        _progressMap.update { it - modelName }
    }

    // Start downloading a model
    fun startDownload(modelName: String) {
        if (isDownloaded(modelName)) {
            _progressMap.update { it + (modelName to 100) }
            return
        }

        viewModelScope.launch {
            
            downloadManager.downloadModel(BuildConfig.WHISPER_MODEL_URL)
            if (downloadManager.modelReady.value) {
                _progressMap.update { it + (modelName to 100) }
            }
        }
    }

    // Get current progress of a model
    fun getProgress(modelName: String): Int {
        return _progressMap.value[modelName] ?: if (isDownloaded(modelName)) 100 else 0
    }
}
