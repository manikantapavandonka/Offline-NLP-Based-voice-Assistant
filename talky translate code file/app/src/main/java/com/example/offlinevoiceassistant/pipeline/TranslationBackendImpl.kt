package com.example.offlinevoiceassistant.pipeline

import android.content.Context
import android.util.Log
import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.data.SessionRepository
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.TTSManager
import com.example.offlinevoiceassistant.ui.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TranslationBackend"

@Singleton
class TranslationBackendImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioCapture: AudioCaptureManager,
    private val whisperService: WhisperStreamingService,
    private val translator: TranslatorEngine,
    private val tts: TTSManager,
    private val modelManager: ModelManager,
    private val repository: SessionRepository,
    private val translationAudioManager: TranslationAudioManager
) : TranslationBackend {

    private val nlp = TeluguNlpEngine()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var translationJob: Job? = null
    private val pipelineMutex = Mutex()
    
    // UI State Flows
    private val _status = MutableStateFlow(BackendStatus.IDLE)
    override val status: StateFlow<BackendStatus> = _status.asStateFlow()

    private val _transcript = MutableStateFlow("")
    override val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _translation = MutableStateFlow("")
    override val translation: StateFlow<String> = _translation.asStateFlow()

    private val _isPartial = MutableStateFlow(false)
    override val isPartial: StateFlow<Boolean> = _isPartial.asStateFlow()

    override val amplitude: StateFlow<Float> = audioCapture.amplitude
    override val waveformAmplitude: StateFlow<Float> = audioCapture.amplitude
    override val isSpeaking: StateFlow<Boolean> = tts.isSpeaking
    
    private val _isListening = MutableStateFlow(false)
    override val isListening: StateFlow<Boolean> = _isListening.asStateFlow()
    
    override val isClipping: StateFlow<Boolean> = audioCapture.isClipping
    
    private val _latencyMs = MutableStateFlow(0L)
    override val latencyMs: StateFlow<Long> = _latencyMs.asStateFlow()

    private val _errors = MutableSharedFlow<String>(replay = 0, extraBufferCapacity = 5)
    override val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _currentSpeakingSpeaker = MutableStateFlow("")
    override val currentSpeakingSpeaker: StateFlow<String> = _currentSpeakingSpeaker.asStateFlow()

    private val _currentWordRange = MutableStateFlow<Pair<Int, Int>?>(null)
    override val currentWordRange: StateFlow<Pair<Int, Int>?> = _currentWordRange.asStateFlow()

    private val currentSessionId = MutableStateFlow("")
    private var lastProcessedText: String = ""
    
    @OptIn(ExperimentalCoroutinesApi::class)
    override val currentSessionEntries: Flow<List<SessionEntry>> = currentSessionId.flatMapLatest { id ->
        if (id.isEmpty()) flowOf(emptyList()) else repository.getEntriesForSession(id)
    }

    override val health: StateFlow<SystemHealth> = modelManager.whisperHealth.map { h ->
        SystemHealth(sttOk = h.whisperReady, ttsOk = true, translationOk = true)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), SystemHealth())

    private var sessionSourceLang: String = "English"
    private var sessionTargetLang: String = "Telugu"
    private var isTwoWaySession: Boolean = false

    init {
        scope.launch {
            whisperService.events.collect { event ->
                handleTranscriptionEvent(event)
            }
        }
    }

    override suspend fun preWarm(): Unit = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "🚀 Master Ignition: Pre-warming hardware engines...")
            audioCapture.prepare()
            translationAudioManager.startRouting()
            modelManager.initialize()
            Log.i(TAG, "Hardware pre-warmed successfully.")
        } catch (e: Exception) {
            Log.w(TAG, "Passive pre-warm deferred: ${e.message}")
        }
    }

    override suspend fun startSession(source: String, target: String, isTwoWay: Boolean) {
        if (_status.value == BackendStatus.RUNNING) return
        
        try {
            _status.value = BackendStatus.LOADING
            _errors.emit("") 
            resetLatestTexts()
            
            this.sessionSourceLang = source
            this.sessionTargetLang = target
            this.isTwoWaySession = isTwoWay
            
            TranslationService.start(context)

            val sessionId = java.util.UUID.randomUUID().toString()
            currentSessionId.value = sessionId
            
            repository.insertSession(TranslationSession(
                id = sessionId, 
                name = "Live Session", 
                startTime = System.currentTimeMillis(),
                sourceLanguage = source, 
                targetLanguage = target, 
                type = if (isTwoWay) "TWO_WAY" else "ONE_WAY"
            ))

            val srcCode = translator.getLanguageCode(source)
            coroutineScope {
                val whisperJob = async {
                    if (!isReady()) {
                        modelManager.verifyModelHealth(silent = true)
                    }
                    whisperService.setLanguage(if (isTwoWay) "auto" else srcCode)
                }
                
                val translatorJob = async {
                    translator.preWarmLanguage(source, target)
                    if (isTwoWay) translator.preWarmLanguage(target, source)
                }
                
                whisperJob.await()
                translatorJob.await()
            }

            audioCapture.onAudioChunk = { chunk ->
                whisperService.acceptAudio(chunk)
            }
            
            audioCapture.prepare()
            whisperService.start(if (isTwoWay) "auto" else srcCode)
            audioCapture.startCapture()
            
            _status.value = BackendStatus.RUNNING
            _isListening.value = true
        } catch (e: Exception) {
            _status.value = BackendStatus.ERROR
            _errors.emit("System could not start: ${e.localizedMessage}")
            stopSession()
        }
    }

    override suspend fun stopSession() {
        if (_status.value == BackendStatus.IDLE) return
        try {
            _status.value = BackendStatus.IDLE
            _isListening.value = false
            audioCapture.onAudioChunk = null
            audioCapture.stop()
            whisperService.stop()
            tts.stopSpeaking()
            TranslationService.stop(context)
            _transcript.value = ""
            _translation.value = ""
        } catch (e: Exception) {
            Log.e(TAG, "Stop session failure", e)
        }
    }

    override suspend fun updateLanguages(source: String, target: String) {
        sessionSourceLang = source
        sessionTargetLang = target
        val srcCode = translator.getLanguageCode(source)
        whisperService.setLanguage(srcCode)
        scope.launch(Dispatchers.IO) {
            translator.preWarmLanguage(source, target)
        }
        _transcript.value = ""
        _translation.value = ""
    }

    private suspend fun handleTranscriptionEvent(event: WhisperStreamingService.TranscriptionEvent) {
        when (event) {
            is WhisperStreamingService.TranscriptionEvent.Partial -> {
                if (event.text == lastProcessedText) return
                lastProcessedText = event.text
                _transcript.value = event.text
                _isPartial.value = true
                if (event.text.isNotBlank()) {
                    translationJob?.cancel()
                    translationJob = scope.launch(Dispatchers.Default) {
                        delay(600)
                        processTranslation(event.text, isFinal = false)
                    }
                }
            }
            is WhisperStreamingService.TranscriptionEvent.Final -> {
                translationJob?.cancel()
                _transcript.value = event.text
                _isPartial.value = false
                lastProcessedText = ""
                scope.launch(Dispatchers.Default) {
                    processTranslation(event.text, isFinal = true)
                }
            }
            is WhisperStreamingService.TranscriptionEvent.Error -> {
                _errors.emit("Inference Issue: ${event.message}")
            }
        }
    }

    private suspend fun processTranslation(text: String, isFinal: Boolean) {
        if (text.isBlank()) return
        try {
            pipelineMutex.withLock {
                var actSrc = sessionSourceLang
                var actTgt = sessionTargetLang
                var speakerSide = "SIDE_A"

                if (isTwoWaySession) {
                    val tgtCode = translator.getLanguageCode(sessionTargetLang)
                    if (detectLanguageFast(text) == tgtCode) {
                        actSrc = sessionTargetLang
                        actTgt = sessionSourceLang
                        speakerSide = "SIDE_B"
                    }
                }
                
                _currentSpeakingSpeaker.value = if (isFinal) speakerSide else ""
                val startTs = System.currentTimeMillis()
                val result = translator.translate(text, actSrc, actTgt)
                val improved = if (translator.getLanguageCode(actTgt) == "te") nlp.improveTelugu(result) else result
                
                if (_status.value == BackendStatus.RUNNING) {
                    _translation.value = improved
                    if (isFinal && improved.isNotBlank()) {
                        repository.insertEntry(SessionEntry(
                            id = java.util.UUID.randomUUID().toString(),
                            sessionId = currentSessionId.value,
                            timestamp = System.currentTimeMillis(),
                            speaker = if (speakerSide == "SIDE_A") "User A" else "User B",
                            sourceText = text,
                            translatedText = improved,
                            sourceLanguage = actSrc,
                            targetLanguage = actTgt
                        ))
                        tts.speak(improved, actTgt, forceSpeaker = true)
                        scope.launch {
                            delay(2500)
                            if (_currentSpeakingSpeaker.value == speakerSide) _currentSpeakingSpeaker.value = ""
                        }
                    }
                }
                _latencyMs.value = System.currentTimeMillis() - startTs
            }
        } catch (e: Exception) {
            Log.e(TAG, "Translation error", e)
        }
    }

    private fun detectLanguageFast(text: String): String {
        val teluguChars = text.count { it in '\u0C00'..'\u0C7F' }
        return if (teluguChars > 2) "te" else "und"
    }

    override fun setRoutingMode(mode: AudioMode) {
        if (_status.value == BackendStatus.RUNNING) {
            @Suppress("OPT_IN_USAGE")
            GlobalScope.launch { translationAudioManager.performSeamlessSwitch(mode) }
        } else {
            audioCapture.setRoutingMode(mode)
        }
    }

    override fun resetLatestTexts() {
        _transcript.value = ""
        _translation.value = ""
    }

    override suspend fun processText(text: String, source: String, target: String) {
        val res = translator.translate(text, source, target)
        _translation.value = if (translator.getLanguageCode(target) == "te") nlp.improveTelugu(res) else res
    }

    override suspend fun translateOneShot(text: String, source: String, target: String): String {
        return try {
            val result = translator.translate(text, source, target)
            if (translator.getLanguageCode(target) == "te") nlp.improveTelugu(result) else result
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    override suspend fun clearAllHistory() { repository.clearAllHistory() }
    override fun isReady(): Boolean = whisperService.isReady()
    
    override suspend fun restartSession() {
        val src = sessionSourceLang
        val tgt = sessionTargetLang
        val isTwo = isTwoWaySession
        stopSession()
        startSession(src, tgt, isTwo)
    }

    override fun release() {
        scope.cancel()
        runBlocking { try { stopSession() } catch (_: Exception) {} }
        translationAudioManager.stopRouting()
        audioCapture.stop()
        whisperService.stop()
        tts.release()
    }

    private class TeluguNlpEngine {
        fun improveTelugu(text: String): String {
            var t = text.trim()
            if (t.isEmpty()) return ""
            t = t.replace(Regex("చున్నా(ను|వు|డు|ది|ము|రు|యి)"), "తున్నా$1")
            t = t.replace(Regex("యడం"), "యటం")
            t = t.replace(Regex("చుచున్నా"), "చూస్తున్నా")
            t = t.replace("వెళుతు", "వెళ్తు")
            t = t.replace("చెబుతు", "చెప్తు")
            if ((t.startsWith("నేను") || t.startsWith("నే ")) && !t.endsWith("ను") && t.length > 5) {
                if (t.endsWith("న్నా")) t += "ను"
                else if (t.endsWith("డ్డి")) t = t.dropLast(1) + "ాను"
            }
            t = t.replace("చేయడం జరుగుతుంది", "చేస్తాను")
            t = t.replace("మాట్లాడటం జరుగుతోంది", "మాట్లాడుతున్నాను")
            t = t.replace(Regex("\\s(కు|లో|తో|ని|ను|గా|యీ)"), "$1")
            t = t.replace("నమస్కారము", "నమస్కారం")
            t = t.replace("శుభోదయం", "గుడ్ మార్నింగ్")
            t = t.replace("ఏమిటి", "ఏంటి")
            t = t.replace("ఎందుకు", "ఎందుకని")
            t = t.replace("క్షమించండి", "సారీ")
            t = t.replace("అవును", "అవును,")
            t = t.replace(" ఉన్నాను", "ున్నాను")
            t = t.replace(" ఉన్నాడు", "ున్నాడు")
            t = t.replace(" ఉన్నారు", "ున్నారు")
            return t.trim()
        }
    }
}
