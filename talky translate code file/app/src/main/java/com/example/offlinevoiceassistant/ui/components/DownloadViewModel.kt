package com.example.offlinevoiceassistant.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.model.DownloadState
import com.example.offlinevoiceassistant.model.MasterDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val manager: MasterDownloadManager
) : ViewModel() {

    val state: StateFlow<DownloadState> = manager.state

    fun startDownload(targetLanguages: List<String> = listOf("Hindi", "Telugu")) {
        viewModelScope.launch {
            manager.downloadAllModels(targetLanguages)
        }
    }
}
