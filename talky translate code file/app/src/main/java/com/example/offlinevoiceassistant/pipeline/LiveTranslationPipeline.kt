package com.example.offlinevoiceassistant.pipeline

import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.offlinevoiceassistant.audio.AudioCaptureManager
import com.example.offlinevoiceassistant.stt.WhisperStreamingService
import com.example.offlinevoiceassistant.translation.TranslatorEngine
import com.example.offlinevoiceassistant.tts.TTSManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LiveTranslationPipeline @Inject constructor(
    private val stt: WhisperStreamingService,
    private val translator: TranslatorEngine,
    private val tts: TTSManager,
    private val audioCapture: AudioCaptureManager
) {

    // 🔥 UI STATE
    private val _inputText = MutableStateFlow("")
    val sttText: StateFlow<String> = _inputText

    private val _translatedText = MutableStateFlow("")
    val translatedText: StateFlow<String> = _translatedText

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Idle)
    val sessionState: StateFlow<SessionState> = _sessionState

    private val _isClipping = MutableStateFlow(false)
    val isClipping: StateFlow<Boolean> = _isClipping

    // 🔥 COROUTINE
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // 🔥 STATE
    private val isRunning = AtomicBoolean(false)

    private var currentSourceLang = "en"
    private var currentTargetLang = "te"

    // 🔥 QUEUES
    private val textQueue = MutableSharedFlow<String>(extraBufferCapacity = 50)
    
    // 🔥 NEW: Ordered Parallel Translation Queue
    private val translationJobQueue = MutableSharedFlow<Deferred<String>>(extraBufferCapacity = 50)
    
    private val ttsQueue = MutableSharedFlow<String>(extraBufferCapacity = 50)

    // 🚀 START
    fun start(sourceLang: String, targetLang: String) {
        if (isRunning.get()) return
        isRunning.set(true)
        currentSourceLang = sourceLang
        currentTargetLang = targetLang
        
        _sessionState.value = SessionState.Listening

        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        // 🔥 TTS Warmup: INSTANT TARGET LANGUAGE RAM PRE-LOAD
        // Pre-loading the target language (Telugu) model prevents the 1.5s delay you experience on the first chunk!
        tts.applySettings(1.0f, 1.0f, "female") // Professional voice parameters
        tts.setNaturalPauses(false) // Disable artificial punctuation pauses (...) that slow down Indian TTS models
        tts.speak(" ", currentTargetLang, queueMode = TextToSpeech.QUEUE_FLUSH, forceSpeaker = true)

        // 🔥 TRANSLATOR WARM-UP: INSTANT RAM PRE-LOAD
        scope.launch(Dispatchers.IO) {
            try {
                translator.translate("hello", currentSourceLang, currentTargetLang)
            } catch (e: Exception) {
                // Ignore silent warmup failure
            }
        }

        // hardware echo cancellation handles mic muting natively.
        var partialTranslationJob: Job? = null

        // 🎤 NEW: REACTIVE EVENT ENGINE
        // Replaces old callbacks for better thread safety and sub-50ms reactivity.
        scope.launch {
            stt.events.collect { event ->
                if (!isRunning.get()) return@collect
                
                when (event) {
                    is WhisperStreamingService.TranscriptionEvent.Partial -> {
                         _inputText.value = event.text
                        
                        partialTranslationJob?.cancel()
                        partialTranslationJob = scope.launch(Dispatchers.IO) {
                            try {
                                val partialTranslated = translator.translate(event.text, currentSourceLang, currentTargetLang)
                                val improved = improveTelugu(partialTranslated)
                                withContext(Dispatchers.Main) {
                                    if (isRunning.get()) _translatedText.value = improved + "..."
                                }
                            } catch (e: Exception) {}
                        }
                    }
                    is WhisperStreamingService.TranscriptionEvent.Final -> {
                        _inputText.value = event.text
                        partialTranslationJob?.cancel()
                        textQueue.emit(event.text)
                    }
                    is WhisperStreamingService.TranscriptionEvent.Error -> {
                        Log.e("PIPELINE", "STT Error: ${event.message}")
                        stop()
                    }
                }
            }
        }

        // 🔊 Detect Audio Clipping
        scope.launch {
            audioCapture.amplitude.collect { amp ->
                _isClipping.value = amp > 0.95f
            }
        }

        // 🚀 Parallel Translation Dispatcher (FINAL SENTENCES FOR TTS)
        scope.launch(Dispatchers.IO) {
            textQueue.collect { text ->
                val deferredJob = scope.async(Dispatchers.IO) {
                    try {
                        val translated = translator.translate(text, currentSourceLang, currentTargetLang)
                        improveTelugu(translated)
                    } catch (e: Exception) {
                        Log.e("PIPELINE", "Translation APi Error: ${e.message}")
                        ""
                    }
                }
                translationJobQueue.emit(deferredJob)
            }
        }

        // 🚀 Ordered Output Worker
        // Collects finished translations in the EXACT order they were spoken and sends to TTS instantly.
        scope.launch(Dispatchers.IO) {
            translationJobQueue.collect { deferredJob ->
                try {
                    // Await guarantees we don't skip ahead
                    val improved = deferredJob.await()
                    
                    if (improved.isNotBlank()) {
                        withContext(Dispatchers.Main) {
                            _translatedText.value = improved
                        }
                        ttsQueue.emit(improved)
                    }
                } catch (e: Exception) {
                    if (e !is CancellationException) {
                        Log.e("PIPELINE", "Translation worker failed: ${e.message}")
                    }
                }
            }
        }

        // 🚀 Parallel TTS Worker (Non-blocking)
        scope.launch(Dispatchers.IO) {
            ttsQueue.collect { text ->
                try {
                    // DON'T block mic – independent queue loop
                    tts.speak(
                        text,
                        currentTargetLang,
                        queueMode = TextToSpeech.QUEUE_ADD,
                        forceSpeaker = true
                    )
                } catch (e: Exception) {
                    Log.e("PIPELINE", "TTS worker failed: ${e.message}")
                }
            }
        }

        // 🚀 START ENGINE AND PUMP
        scope.launch(Dispatchers.Default) {
            try {
                Log.d("PIPELINE", "Starting audio pump...")
                
                // 🔥 DIRECT STREAM PIPELINE BIND
                audioCapture.onAudioChunk = { audio ->
                    stt.acceptAudio(audio)
                }
                
                audioCapture.startCapture()
                val isoCode = translator.getLanguageCode(currentSourceLang)
                stt.start(isoCode)
                Log.d("PIPELINE", "System actively streaming with STT Lang: $isoCode")
            } catch(e: Exception) {
                Log.e("PIPELINE", "Engine startup err", e)
                withContext(Dispatchers.Main) { stop() }
            }
        }
    }

    fun stop() {
        if (!isRunning.get()) return
        Log.i("PIPELINE", "Stopping pipeline")
        isRunning.set(false)
        stt.stop()
        audioCapture.stop()
        tts.stopSpeaking()
        _sessionState.value = SessionState.Stopped
        scope.coroutineContext.cancelChildren()
    }

    // 🧠 TELUGU IMPROVER
    private fun improveTelugu(text: String): String {
        var t = text.lowercase()
        t = t.replace("choosthunnaru", "choodataniki unnaru")
        t = t.replace("kanipisthunnaru", "kanipinchela unnaru")
        t = t.replace("la undi", "la unnadi")
        return t
    }

    // 🔄 RESET
    fun reset() {
        Log.i("PIPELINE", "Pipeline state reset")
        _inputText.value = ""
        _translatedText.value = ""
        _sessionState.value = SessionState.Idle
    }
}
