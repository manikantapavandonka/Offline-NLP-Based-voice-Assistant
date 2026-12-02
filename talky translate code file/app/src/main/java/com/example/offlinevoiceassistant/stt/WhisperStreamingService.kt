package com.example.offlinevoiceassistant.stt

import android.util.Log
import io.github.givimad.whisperjni.WhisperFullParams
import io.github.givimad.whisperjni.WhisperJNI
import io.github.givimad.whisperjni.WhisperSamplingStrategy
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WhisperStreamingService @Inject constructor(
    private val whisperEngine: WhisperEngine
) {
    private val TAG = "WhisperStreaming"
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val inferenceMutex = Mutex()
    
    // 🔋 MEMORY LEAK PREVENTION: Pre-allocated buffer prevents massive Garbage Collection (GC) 
    // churn which causes App freezing and OOM crashes after hours of continuous live use.
    private val MAX_SAMPLES = 16000 * 30 // Max 30 seconds
    private val inferenceFloatBuffer = FloatArray(MAX_SAMPLES)
    
    private val endpoint = SpeechEndpointDetector(silenceThreshold = 12, minSpeechFrames = 3) // 🚀 1.2s gap for 24-Language Perfection
    
    private var streamingJob: Job? = null
    private var isRunning = false
    private val audioQueue = ConcurrentLinkedQueue<ShortArray>()
    private var targetLanguage: String = "en"
    
    private var totalSamplesPushed = 0L
    @Volatile private var latestPartialText = ""
    
    // Unified Output Flow 
    private val _events = MutableSharedFlow<TranscriptionEvent>(
        replay = 0,
        extraBufferCapacity = 10,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<TranscriptionEvent> = _events.asSharedFlow()

    sealed class TranscriptionEvent {
        data class Partial(val text: String) : TranscriptionEvent()
        data class Final(val text: String) : TranscriptionEvent()
        data class Error(val message: String) : TranscriptionEvent()
    }

    // 🚀 Performance optimization fields
    private val preRollQueue = java.util.LinkedList<ShortArray>()
    private val PRE_ROLL_MAX_CHUNKS = 50 // 50 * 20ms = 1 second

    fun setLanguage(code: String) {
        targetLanguage = code
        Log.d(TAG, "Whisper targeted to: $code")
    }

    fun acceptAudio(samples: ShortArray) {
        if (!isRunning) return
        audioQueue.add(samples)
        totalSamplesPushed += samples.size
    }

    fun start(language: String = "en") {
        if (isRunning) return
        isRunning = true
        targetLanguage = language
        audioQueue.clear()
        endpoint.reset()
        preRollQueue.clear()

        streamingJob = scope.launch(Dispatchers.Default) {
            try {
                val currentPhraseBuf = mutableListOf<ShortArray>()
                var currentPhraseSize = 0
                var lastInferenceTime = 0L
                var speaking = false
                
                // Sync initial state
                totalSamplesPushed = 0
                latestPartialText = ""

                while (isActive && isRunning) {
                    var endOfSentence = false
                    val hasPunctuation = latestPartialText.matches(Regex(".*[.?!]$")) || latestPartialText.matches(Regex(".*[.?!][\"']$"))

                    // 1. Drain Queue (Bounded to prevent OOM)
                    val maxQueueLength = 1000 // approx 20 seconds of lag max
                    while (audioQueue.isNotEmpty()) {
                        if (audioQueue.size > maxQueueLength) audioQueue.poll() // Drop oldest to prevent OOM
                        
                        val chunk = audioQueue.poll() ?: break
                        val isEnd = endpoint.update(chunk, hasPunctuation)
                        val currentlySpeaking = endpoint.isSpeaking()

                        if (currentlySpeaking) {
                            if (!speaking) {
                                currentPhraseBuf.addAll(preRollQueue)
                                for (p in preRollQueue) currentPhraseSize += p.size
                                preRollQueue.clear()
                            }
                            speaking = true
                            currentPhraseBuf.add(chunk)
                            currentPhraseSize += chunk.size
                        } else if (speaking) {
                            currentPhraseBuf.add(chunk)
                            currentPhraseSize += chunk.size
                            if (isEnd) {
                                endOfSentence = true
                                speaking = false
                                break
                            }
                        } else {
                            preRollQueue.add(chunk)
                            if (preRollQueue.size > PRE_ROLL_MAX_CHUNKS) preRollQueue.removeFirst()
                        }

                        // 🔋 SAFETY LIMIT: Auto-cut at 26s
                        if (currentPhraseSize > 16000 * 26) { 
                            endOfSentence = true
                            speaking = false
                            break
                        }
                    }

                    // 2. 🚀 INSTANT LIVE INFERENCE (Non-blocking)
                    if (speaking && currentPhraseSize > 6400) {
                        val now = System.currentTimeMillis()
                        if (now - lastInferenceTime >= 500) { // 500ms for CPU cooling
                            lastInferenceTime = now
                            // Atomic capture of current audio for partial
                            val partialAudio = flattenBuffer(currentPhraseBuf.toList())
                            launch { performInference(partialAudio, isFinal = false) }
                        }
                    }

                    // 3. Final Phrase Inference
                    if (endOfSentence && currentPhraseSize > 4800) {
                        val finalSamples = flattenBuffer(currentPhraseBuf.toList())
                        currentPhraseBuf.clear()
                        currentPhraseSize = 0
                        latestPartialText = ""
                        launch { performInference(finalSamples, isFinal = true) }
                    }

                    delay(20)
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(TAG, "Streaming loop crashed", e)
                    _events.emit(TranscriptionEvent.Error("Streaming Issue: ${e.localizedMessage}"))
                }
            }
        }
    }

    private fun flattenBuffer(buffer: List<ShortArray>): ShortArray {
        if (buffer.isEmpty()) return ShortArray(0)
        return try {
            val totalSize = buffer.sumOf { it.size }
            val result = ShortArray(totalSize)
            var offset = 0
            for (chunk in buffer) {
                System.arraycopy(chunk, 0, result, offset, chunk.size)
                offset += chunk.size
            }
            result
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Buffer too large, clearing", e)
            ShortArray(0)
        }
    }

    fun stop() {
        isRunning = false
        streamingJob?.cancel()
        streamingJob = null
        audioQueue.clear()
        preRollQueue.clear()
    }

    fun isReady(): Boolean = whisperEngine.isReady()

    private suspend fun performInference(samples: ShortArray, isFinal: Boolean) {
        if (!isReady()) return
        
        // 🛡️ RE-ENTRY PROTECTED BY MUTEX
        inferenceMutex.withLock {
            try {
                val safeSize = minOf(samples.size, MAX_SAMPLES)
                if (safeSize <= 0) return@withLock
                
                for (i in 0 until safeSize) {
                    inferenceFloatBuffer[i] = (samples[i] / 32768f).coerceIn(-1.0f, 1.0f)
                }

                val params = configureParams(isFinal)
                val result = whisperEngine.transcribe(inferenceFloatBuffer, targetLanguage, params, safeSize)
                val cleanedText = cleanResult(result)
                
                if (cleanedText.isNotBlank()) {
                    if (!isFinal) latestPartialText = cleanedText
                    _events.emit(if (isFinal) TranscriptionEvent.Final(cleanedText) else TranscriptionEvent.Partial(cleanedText))
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(TAG, "Inference Failed", e)
                }
            }
        }
    }

    private fun cleanResult(text: String): String {
        return ScriptEnforcer.enforce(text, targetLanguage)
    }

    private fun configureParams(@Suppress("UNUSED_PARAMETER") isFinal: Boolean): WhisperFullParams {
        val strategy = WhisperSamplingStrategy.GREEDY
        val params = WhisperFullParams(strategy)
        params.language = targetLanguage // Force manually selected language for instant STT

        params.nThreads = 4 // 🔥 TURBO: 4 threads is the sweet spot for mobile (8 causes CPU thrashing)
        
        // 🚀 PERFECT NATIVE RECOGNITION WITHOUT HALLUCINATIONS:
        params.noContext = false // Context helps stabilize script choice for Indic languages
        params.singleSegment = true 
        
        params.audioCtx = 1024 
        params.entropyThold = 2.2f // 🚀 ZERO-TRASH: Strictly reject ghosting in quiet rooms
        
        // 🚀 LANGUAGE-SPECIFIC PROMPTING (Critical for 24-Language Perfection):
        // Whisper base models are heavily English-biased. If a user speaks Telugu/Hindi, 
        // the model often hallucinates or outputs English. Injecting a native-script 
        // prompt forces the hidden states into that language's token subspace instantly!
        val prompts = mapOf(
            "en" to "Hello, this is English transcription.",
            "te" to "నమస్కారం, ఇది తెలుగు భాష. తెలుగులో మాత్రమే రాయాలి.",
            "hi" to "नमस्ते, यह हिंदी है।",
            "ta" to "வணக்கம், இது தமிழ்.",
            "kn" to "ನಮಸ್ಕಾರ, ಇದು ಕನ್ನಡ.",
            "ml" to "നമസ്കാരം, ഇത് മലയാളം.",
            "bn" to "নমস্কার, এটা বাংলা।",
            "mr" to "नमस्कार, ही मराठी आहे.",
            "gu" to "નમસ્તે, આ ગુજરાતી છે.",
            "pa" to "ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ, ਇਹ ਪੰਜਾਬੀ ਹੈ।",
            "ur" to "ہیلو، یہ اردو ہے۔",
            "or" to "ନମସ୍କାର, ଏହା ଓଡିଆ |",
            "as" to "নমস্কাৰ, এইটো অসমীয়া।",
            "ne" to "नमस्ते, यो नेपाली हो।",
            "si" to "ආයුබෝවන්, මෙය සිංහල.",
            "my" to "မင်္ဂလာပါ၊ ၎င်းသည်မြန်မာဖြစ်သည်။",
            "th" to "สวัสดี นี่คือภาษาไทย",
            "vi" to "Xin chào, đây là tiếng Việt.",
            "id" to "Halo, ini bahasa Indonesia.",
            "ms" to "Halo, ini bahasa Melayu.",
            "ar" to "مرحبا، هذه هي اللغة العربية.",
            "fr" to "Bonjour, c'est le français.",
            "de" to "Hallo, das ist Deutsch.",
            "es" to "Hola, esto es español."
        )
        try {
            val field = params.javaClass.getField("initialPrompt")
            field.set(params, prompts[targetLanguage] ?: "")
        } catch (_: Exception) {}

        // A known Whisper trick: explicitly enforce non-translation to block
        // the English-Pivot base model mechanics from overriding native spoken words.
        try {
            val translateField = params.javaClass.getField("translate")
            translateField.set(params, false)
        } catch (_: Exception) {}

        params.suppressBlank = true
        params.temperature = 0.0f
        return params
    }
}
