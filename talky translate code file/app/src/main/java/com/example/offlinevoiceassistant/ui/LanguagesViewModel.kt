package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import android.util.Log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.example.offlinevoiceassistant.data.PreferencesManager
import com.example.offlinevoiceassistant.translation.MLKitTranslator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@HiltViewModel
class LanguagesViewModel @Inject constructor(
    private val mlkit: MLKitTranslator,
    private val prefs: PreferencesManager
) : ViewModel() {

    private val languagesList = listOf(
        "English" to "en", "Hindi" to "hi", "Telugu" to "te", "Tamil" to "ta",
        "Kannada" to "kn", "Malayalam" to "ml", "Bengali" to "bn", "Marathi" to "mr",
        "Gujarati" to "gu", "Punjabi" to "pa", "Urdu" to "ur", "Odia" to "or",
        "Assamese" to "as", "Nepali" to "ne", "Sinhala" to "si", "Burmese" to "my",
        "Thai" to "th", "Vietnamese" to "vi", "Indonesian" to "id", "Malay" to "ms",
        "Arabic" to "ar", "French" to "fr", "German" to "de", "Spanish" to "es"
    )

    private val _availablePackages = MutableStateFlow<List<LanguagePackage>>(
        languagesList.map { (name, code) ->
            val isCached = prefs.getDownloadedLanguages().contains(code)
            LanguagePackage(
                id = code,
                name = name,
                code = code,
                status = if (isCached) PackageStatus.READY else PackageStatus.NOT_DOWNLOADED,
                translationStatus = if (isCached) PackageStatus.INSTALLED else PackageStatus.NOT_DOWNLOADED,
                flagEmoji = getFlagForLanguage(name)
            )
        }
    )
    val availablePackages: StateFlow<List<LanguagePackage>> = _availablePackages.asStateFlow()

    private val remoteModelManager = RemoteModelManager.getInstance()

    init {
        refreshStatuses()
        observeDownloadProgress()
        observeDownloadedLanguages()
    }

    private fun observeDownloadedLanguages() {
        viewModelScope.launch {
            mlkit.downloadedLanguages.collect { codes ->
                Log.d("LANGS_VM", "Mowa, downloaded languages changed: $codes")
                refreshStatuses()
            }
        }
    }

    private fun observeDownloadProgress() {
        viewModelScope.launch {
            mlkit.modelDownloadProgress.collect { progressMap ->
                val currentPackages = _availablePackages.value
                
                // 🟢 High Performance: Only update affected items
                _availablePackages.value = currentPackages.map { pkg ->
                    val progress = progressMap[pkg.name]
                    if (progress != null) {
                        pkg.copy(
                            translationStatus = when {
                                progress >= 1.0f -> PackageStatus.INSTALLED
                                progress < 0.0f -> PackageStatus.FAILED
                                else -> PackageStatus.DOWNLOADING
                            },
                            downloadProgress = if (progress < 0.0f) null else progress
                        )
                    } else if (pkg.translationStatus == PackageStatus.DOWNLOADING) {
                        // 🟢 Check persistence for final state
                        val isDownloaded = prefs.getDownloadedLanguages().contains(pkg.code)
                        pkg.copy(
                            translationStatus = if (isDownloaded) PackageStatus.INSTALLED else PackageStatus.NOT_DOWNLOADED,
                            status = if (isDownloaded) PackageStatus.READY else PackageStatus.NOT_DOWNLOADED,
                            downloadProgress = null
                        )
                    } else {
                        pkg
                    }
                }
            }
        }
    }
    

    fun refreshStatuses() {
        viewModelScope.launch {
            val progressMap = mlkit.modelDownloadProgress.value
            val downloadedCodes = prefs.getDownloadedLanguages()
            
            val updatedPackages = languagesList.map { (name, code) ->
                val isDownloaded = downloadedCodes.contains(code)
                val currentProgress = progressMap[name]
                
                LanguagePackage(
                    id = code,
                    name = name,
                    code = code,
                    status = if (isDownloaded) PackageStatus.READY else PackageStatus.NOT_DOWNLOADED,
                    translationStatus = when {
                        isDownloaded -> PackageStatus.INSTALLED
                        currentProgress == null -> PackageStatus.NOT_DOWNLOADED
                        currentProgress < 0.0f -> PackageStatus.FAILED
                        else -> PackageStatus.DOWNLOADING
                    },
                    downloadProgress = if (currentProgress != null && currentProgress < 0.0f) null else currentProgress,
                    flagEmoji = getFlagForLanguage(name)
                )
            }
            _availablePackages.value = updatedPackages
        }
    }

    private fun getFlagForLanguage(lang: String): String = getFlagEmoji(lang)

    fun downloadPackage(id: String) {
        // 🟢 Immediate UI feedback
        _availablePackages.value = _availablePackages.value.map { pkg: LanguagePackage ->
            if (pkg.id == id) pkg.copy(translationStatus = PackageStatus.DOWNLOADING, downloadProgress = 0.01f) else pkg
        }
        
        val name = getLanguageNameFromCode(id)
        Log.d("LANGS_VM", "Starting background download for: $name (id: $id)")
        
        // 🚀 FIRE AND FORGET: Starts in global scope, survives if user leaves this screen
        mlkit.startBackgroundDownload(name)
    }

    private fun getLanguageNameFromCode(code: String): String {
        return when (code) {
            "en" -> "English"
            "hi" -> "Hindi"
            "te" -> "Telugu"
            "ta" -> "Tamil"
            "kn" -> "Kannada"
            "ml" -> "Malayalam"
            "bn" -> "Bengali"
            "mr" -> "Marathi"
            "gu" -> "Gujarati"
            "pa" -> "Punjabi"
            "ur" -> "Urdu"
            "or" -> "Odia"
            "as" -> "Assamese"
            "ne" -> "Nepali"
            "si" -> "Sinhala"
            "my" -> "Burmese"
            "th" -> "Thai"
            "vi" -> "Vietnamese"
            "id" -> "Indonesian"
            "ms" -> "Malay"
            "ar" -> "Arabic"
            "fr" -> "French"
            "de" -> "German"
            "es" -> "Spanish"
            else -> "English"
        }
    }

    fun cancelDownload(id: String) {
        val name = getLanguageNameFromCode(id)
        Log.d("LANGS_VM", "Cancelling download for: $name (id: $id)")
        
        // 🟢 Immediate UI feedback
        _availablePackages.value = _availablePackages.value.map { pkg: LanguagePackage ->
            if (pkg.id == id) {
                // Check if already in persistent storage
                val isDownloaded = prefs.getDownloadedLanguages().contains(id)
                pkg.copy(
                    translationStatus = if (isDownloaded) PackageStatus.INSTALLED else PackageStatus.NOT_DOWNLOADED,
                    downloadProgress = null
                )
            } else pkg
        }
        
        mlkit.cancelDownload(name)
    }
    
    fun deletePackage(id: String) {
        viewModelScope.launch {
            val name = getLanguageNameFromCode(id)
            val success = mlkit.deleteModel(name)
            if (success) {
                Log.d("LANGS_VM", "Successfully deleted $name ($id)")
            } else {
                Log.e("LANGS_VM", "Failed to delete $name ($id)")
            }
        }
    }
    
}




