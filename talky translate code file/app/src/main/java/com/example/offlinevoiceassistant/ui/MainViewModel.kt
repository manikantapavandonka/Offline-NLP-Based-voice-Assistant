package com.example.offlinevoiceassistant.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.audio.AudioMode
import com.example.offlinevoiceassistant.data.PreferencesManager
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.ui.BackendStatus
import com.example.offlinevoiceassistant.pipeline.TranslationBackend
import com.example.offlinevoiceassistant.tts.TTSManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val application: Application,
    private val backend: TranslationBackend,
    private val prefs: PreferencesManager,
    private val ttsManager: TTSManager,
    private val modelManager: ModelManager
) : ViewModel() {

    private val TAG = "MainViewModel"

    // --- 1. CORE PIPELINE STATE ---
    val appState = backend.status
    val transcriptText = backend.transcript
    val translatedText = backend.translation
    val isPartial = backend.isPartial
    val amplitude = backend.amplitude

    private val _isSelectingSource = MutableStateFlow(true)
    val isSelectingSource = _isSelectingSource.asStateFlow()

    // --- 2. LANGUAGE STATE ---
    private val _sourceLanguage = MutableStateFlow(prefs.getSourceLanguage())
    val sourceLanguage = _sourceLanguage.asStateFlow()

    private val _targetLanguage = MutableStateFlow(prefs.getTargetLanguage())
    val targetLanguage = _targetLanguage.asStateFlow()

    val availableLanguages = flowOf(
        listOf(
            LanguageModel("en", "English"),
            LanguageModel("te", "Telugu"),
            LanguageModel("hi", "Hindi"),
            LanguageModel("ta", "Tamil"),
            LanguageModel("kn", "Kannada"),
            LanguageModel("ml", "Malayalam")
        )
    ).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- 3. MODEL & ENGINE STATE ---
    val whisperStatus = modelManager.status
    val isWhisperEngineReady = modelManager.isEngineReady
    val universalModelPackage = MutableStateFlow<LanguagePackage?>(null) // Placeholder for UI compatibility
    val isAutoDownloading = MutableStateFlow(false)
    val downloadSpeed = modelManager.downloadSpeed
    val modelDownloadStatus = modelManager.downloadStatus
    val lastModelError = modelManager.modelErrors.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    
    private val _isModelDownloaded = MutableStateFlow(prefs.isWhisperModelReady())
    val isModelDownloaded = _isModelDownloaded.asStateFlow()

    val systemHealth = modelManager.whisperHealth

    // --- 4. TTS & AUDIO ROUTING STATE ---
    val isBluetoothConnected = MutableStateFlow(false) // Managed by activity/system
    val isTtsSpeaking = ttsManager.isSpeaking
    val audioMode = MutableStateFlow(AudioMode.DEVICE) // Default
    
    private val _speechRate = MutableStateFlow(prefs.getSpeechRate())
    val speechRate = _speechRate.asStateFlow()

    private val _pitch = MutableStateFlow(prefs.getPitch())
    val pitch = _pitch.asStateFlow()

    private val _selectedVoice = MutableStateFlow(prefs.getTtsVoice())
    val selectedVoice = _selectedVoice.asStateFlow()

    // --- 5. UI & SESSION STATE ---
    private val _themeMode = MutableStateFlow(prefs.getThemeMode())
    val themeMode = _themeMode.asStateFlow()

    val isTwoWayModeActive = MutableStateFlow(false)
    val currentWordRange = MutableStateFlow<Pair<Int, Int>?>(null)
    val currentSpeakingSpeaker = MutableStateFlow("")

    private val _translateInputText = MutableStateFlow("")
    val translateInputText = _translateInputText.asStateFlow()

    private val _translateOutputText = MutableStateFlow("")
    val translateOutputText = _translateOutputText.asStateFlow()

    private val _isPreparing = MutableStateFlow(false)
    val isPreparing = _isPreparing.asStateFlow()

    val showRoutingPopup = MutableStateFlow(false)
    val showDownloadPopup = MutableStateFlow(false)

    private val _isTransliterationEnabled = MutableStateFlow(prefs.getTransliteration())
    val isTransliterationEnabled = _isTransliterationEnabled.asStateFlow()

    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent = _uiEvent.asSharedFlow()

    init {
        // Sync engine ready state
        viewModelScope.launch {
            isWhisperEngineReady.collect { ready ->
                if (ready) {
                    _isModelDownloaded.value = true
                    prefs.saveWhisperModelReady(true)
                }
            }
        }
    }

    // --- 6. CORE ACTIONS ---

    fun setSourceLanguage(lang: String) {
        _sourceLanguage.value = lang
        prefs.saveSourceLanguage(lang)
        viewModelScope.launch {
            backend.updateLanguages(lang, _targetLanguage.value)
        }
    }

    fun setTargetLanguage(lang: String) {
        _targetLanguage.value = lang
        prefs.saveTargetLanguage(lang)
        viewModelScope.launch {
            backend.updateLanguages(_sourceLanguage.value, lang)
        }
    }

    fun setSelectingSource(isSource: Boolean) {
        _isSelectingSource.value = isSource
    }

    fun onLanguageSelected(langName: String) {
        if (_isSelectingSource.value) {
            setSourceLanguage(langName)
        } else {
            setTargetLanguage(langName)
        }
    }

    fun swapLanguages() {
        val oldSource = _sourceLanguage.value
        val oldTarget = _targetLanguage.value
        setSourceLanguage(oldTarget)
        setTargetLanguage(oldSource)
    }

    fun setAudioMode(mode: AudioMode) {
        audioMode.value = mode
        // Logic to update backend/audio routing if needed
    }

    fun prepareAndStartSession(isTwoWay: Boolean) {
        isTwoWayModeActive.value = isTwoWay
        viewModelScope.launch {
            backend.startSession(_sourceLanguage.value, _targetLanguage.value)
        }
    }

    fun toggleSession() {
        viewModelScope.launch {
            if (appState.value == BackendStatus.RUNNING) {
                backend.stopSession()
            } else {
                backend.startSession(_sourceLanguage.value, _targetLanguage.value)
            }
        }
    }

    fun toggleTwoWayMode() {
        isTwoWayModeActive.value = !isTwoWayModeActive.value
    }

    // --- 7. MODEL ACTIONS ---

    fun downloadWhisperModel() {
        modelManager.downloadModel()
        showDownloadPopup.value = true
    }

    fun cancelWhisperDownload() {
        modelManager.cancelDownload()
    }

    fun deleteWhisperModel() {
        modelManager.deleteModel()
        _isModelDownloaded.value = false
    }

    fun runManualDiagnostics() {
        viewModelScope.launch {
            modelManager.verifyModelHealth(silent = false)
        }
    }

    fun testWhisperModelManual() {
        runManualDiagnostics()
    }

    fun runTranslatorDiagnostics() {
        // Logic for translation test
    }

    fun runWhisperDiagnostics() {
        runManualDiagnostics()
    }

    // --- 8. SETTINGS ACTIONS ---

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.saveThemeMode(mode)
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate
        prefs.saveSpeechRate(rate)
        ttsManager.setSpeechRate(rate)
    }

    fun setPitch(pitch: Float) {
        _pitch.value = pitch
        prefs.savePitch(pitch)
        ttsManager.setPitch(pitch)
    }

    fun setTtsVoice(voice: TtsVoice) {
        _selectedVoice.value = voice
        prefs.saveTtsVoice(voice)
        ttsManager.setVoiceMode(voice == TtsVoice.FEMALE)
    }

    fun playTestVoice() {
        val text = if (_targetLanguage.value == "Telugu") "నమస్కారం, ఇది పరీక్షా స్వరం" else "Hello, this is a test voice."
        ttsManager.speak(text)
    }

    fun saveVoiceSettings() {
        // Already saved via individual setters, but added for UI consistency
    }

    fun toggleTransliteration(enabled: Boolean) {
        _isTransliterationEnabled.value = enabled
        prefs.saveTransliteration(enabled)
    }

    fun onTranslateInputChanged(text: String) {
        _translateInputText.value = text
    }

    fun translateText() {
        if (_translateInputText.value.isBlank()) return
        viewModelScope.launch {
            _isPreparing.value = true
            try {
                // Bridge to backend translation logic if available, or use modelManager/mlkit directly
                val result = backend.translateOneShot(_translateInputText.value, _sourceLanguage.value, _targetLanguage.value)
                _translateOutputText.value = result
            } catch (e: Exception) {
                _translateOutputText.value = "Error: ${e.message}"
            } finally {
                _isPreparing.value = false
            }
        }
    }

    fun speakTranslateResult() {
        if (_translateOutputText.value.isNotBlank()) {
            ttsManager.speak(_translateOutputText.value)
        }
    }

    fun clearAllHistory() {
        // Logic to clear history from DB
    }

    // --- 9. POPUP MANAGEMENT ---

    fun openRoutingPopup() { showRoutingPopup.value = true }
    fun dismissRoutingPopup() { showRoutingPopup.value = false }
    fun openDownloadPopup() { showDownloadPopup.value = true }
    fun dismissDownloadPopup() { showDownloadPopup.value = false }

    fun notifyPermissionsFinished(granted: Boolean) {
        if (granted) {
            viewModelScope.launch {
                backend.preWarm()
            }
        }
    }

    fun getFlagForLanguage(language: String): String {
        return when (language) {
            "English" -> "🇺🇸"
            "Telugu" -> "🇮🇳"
            "Hindi" -> "🇮🇳"
            "Tamil" -> "🇮🇳"
            "Kannada" -> "🇮🇳"
            "Malayalam" -> "🇮🇳"
            else -> "🌐"
        }
    }
}
