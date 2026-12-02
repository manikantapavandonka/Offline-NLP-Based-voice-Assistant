package com.example.offlinevoiceassistant.stt

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import android.annotation.SuppressLint
import android.content.Context
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import io.github.givimad.whisperjni.WhisperContext
import io.github.givimad.whisperjni.WhisperFullParams
import io.github.givimad.whisperjni.WhisperJNI
import io.github.givimad.whisperjni.WhisperSamplingStrategy
import com.getkeepsafe.relinker.ReLinker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import java.io.File
import java.io.FileOutputStream
import java.util.Arrays
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "WhisperEngine"

@Singleton
@OptIn(DelicateCoroutinesApi::class)
class WhisperEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : ComponentCallbacks2 {
    private var _whisper: WhisperJNI? = null
    private var whisperContext: WhisperContext? = null
    private var currentModelPath: String? = null
    private var isNativeLoaded = false
    private val textBuffer = StringBuilder()

    private val whisperDispatcher = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            runnable.run()
        }, "WhisperInferenceThread")
    }.asCoroutineDispatcher()

    init {
        loadNative()
        context.registerComponentCallbacks(this)
    }

    private var getProbMethod: java.lang.reflect.Method? = null

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    private fun loadNative() {
        try {
            ReLinker.loadLibrary(context, "whisperjni")
            isNativeLoaded = true
            
            // 🚀 PERFORMANCE CACHING: Find the probability method once to avoid reflection lag during inference
            try {
                getProbMethod = WhisperJNI::class.java.getMethod(
                    "fullGetSegmentP", 
                    WhisperContext::class.java, 
                    Int::class.javaPrimitiveType
                )
            } catch (_: Exception) {
                Log.w(TAG, "Native probability method info not found (Older JNI version?)")
            }
            
            Log.i(TAG, "Native library loaded successfully via ReLinker")
        } catch (t: Throwable) {
            Log.e(TAG, "FATAL: Native library load failed.", t)
            isNativeLoaded = false
        }
    }

    private val inferenceMutex = Mutex()

    suspend fun init(modelPath: String): Int = withContext(Dispatchers.IO) {
        inferenceMutex.withLock {
            if (!isNativeLoaded) loadNative()
            if (!isNativeLoaded) return@withLock -2

            if (currentModelPath == modelPath && whisperContext != null) return@withLock 0

            try {
                whisperContext?.close()
                whisperContext = null
                
                val modelFile = File(modelPath)
                if (!modelFile.exists()) return@withLock -1

                var whisperInstance = _whisper
                if (whisperInstance == null) {
                    whisperInstance = WhisperJNI()
                    _whisper = whisperInstance
                }

                val ctxParams = io.github.givimad.whisperjni.WhisperContextParams()
                val newContext = whisperInstance.init(modelFile.toPath(), ctxParams)
                
                if (newContext == null) return@withLock -1
                
                whisperContext = newContext
                currentModelPath = modelPath
                Log.i(TAG, "Whisper model loaded: $modelPath")
                0
            } catch (e: Exception) {
                Log.e(TAG, "Init failed", e)
                -1
            }
        }
    }

    fun isInitialized(): Boolean = whisperContext != null

    suspend fun warmup() {
        if (!isInitialized()) return
        val silentBuffer = ShortArray(16000)
        transcribe(silentBuffer, "en")
    }

    val supportedLanguages = mapOf(
        "en" to "English", "te" to "Telugu", "hi" to "Hindi", "ta" to "Tamil",
        "kn" to "Kannada", "ml" to "Malayalam", "bn" to "Bengali", "mr" to "Marathi",
        "gu" to "Gujarati", "pa" to "Punjabi", "ur" to "Urdu", "or" to "Odia",
        "as" to "Assamese", "ne" to "Nepali", "si" to "Sinhala", "my" to "Burmese",
        "th" to "Thai", "vi" to "Vietnamese", "id" to "Indonesian", "ms" to "Malay",
        "ar" to "Arabic", "fr" to "French", "de" to "German", "es" to "Spanish"
    )

    suspend fun transcribe(
        audioData: FloatArray,
        language: String,
        params: WhisperFullParams,
        actualSize: Int = audioData.size
    ): String = withContext(whisperDispatcher) {
        inferenceMutex.withLock {
            val ctx = whisperContext ?: return@withLock ""
            val jni = _whisper ?: return@withLock ""
            
            params.language = language
            params.noContext = false
            params.audioCtx = 1536
            params.temperature = 0.0f
            params.entropyThold = 2.4f // 🚀 STRICTOR: Reject hallucinations in quiet rooms
            
            // 🚀 SMART PROMPTING: Force native script tokens by priming the model's KV cache
            val nativePrompts = mapOf(
                "te" to "నమస్కారం, ఇది తెలుగు అక్షరాల్లో మాత్రమే రాయాలి.",
                "hi" to "नमस्ते, यह हिंदी डिक्टेशन है।",
                "ar" to "مرحبا، هذه هي اللغة العربية.",
                "ta" to "வணக்கம், இது தமிழ்.",
                "kn" to "ನಮಸ್ಕಾರ, ಇದು ಕನ್ನಡ.",
                "ml" to "നമസ്കാരം, ഇത് മലയാളം."
            )
            
            try {
                val prompt = nativePrompts[language] ?: ""
                if (prompt.isNotEmpty()) {
                    val field = params.javaClass.getField("initialPrompt")
                    field.set(params, prompt)
                }
            } catch (_: Exception) {}

            textBuffer.setLength(0)
            if (jni.full(ctx, params, audioData, actualSize) != 0) return@withLock ""

            val nSegments = jni.fullNSegments(ctx)
            var totalProb = 0.0
            var validSegments = 0

            for (i in 0 until nSegments) {
                val seg = jni.fullGetSegmentText(ctx, i)
                val prob = try {
                    getProbMethod?.let { (it.invoke(jni, ctx, i) as? Float)?.toDouble() } ?: 1.0
                } catch (_: Exception) { 1.0 }

                if (!seg.isNullOrBlank() && prob > 0.50) {
                    textBuffer.append(seg)
                    totalProb += prob
                    validSegments++
                }
            }
            
            val trashArtifacts = listOf(
                "thank you for watching", "thanks for watching", "please subscribe", 
                "please support", "shubham live", "you", "thanks", "thank you",
                "bye bye", "goodbye", "hello", "hi", "bye-bye", "good day", "sub", "like"
            )
            
            val finalResult = textBuffer.toString().trim()
            if (trashArtifacts.any { finalResult.lowercase().trim(',', '.', '?', '!', ' ').equals(it) }) return@withLock ""

            val avgProb = if (validSegments > 0) totalProb / validSegments else 0.0
            if (avgProb < 0.50 && finalResult.isNotEmpty()) return@withLock ""
            if (finalResult.length <= 3 && avgProb < 0.70) return@withLock ""

            finalResult
        }
    }

    suspend fun transcribe(
        audioData: ShortArray, 
        languageHint: String = "en", 
        prompt: String = ""
    ): TranscriptionResult {
        val floatSamples = FloatArray(audioData.size) { audioData[it] / 32768f }
        val params = WhisperFullParams(WhisperSamplingStrategy.GREEDY)
        params.language = languageHint
        params.nThreads = 4
        params.noContext = false 
        params.singleSegment = true
        params.audioCtx = 2048
        params.entropyThold = 2.2f

        try {
            val field = params.javaClass.getField("initialPrompt")
            field.set(params, prompt)
        } catch (_: Exception) {}

        try {
            val translateField = params.javaClass.getField("translate")
            translateField.set(params, false)
        } catch (_: Exception) {}

        val text = transcribe(floatSamples, languageHint, params)
        return TranscriptionResult(text, languageHint)
    }

    fun isReady(): Boolean = whisperContext != null
    override fun onConfigurationChanged(newConfig: Configuration) {}
    override fun onLowMemory() { runBlocking { releaseContextSafely() } }
    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) runBlocking { releaseContextSafely() }
    }

    suspend fun releaseContextSafely() {
        inferenceMutex.withLock {
            whisperContext?.close()
            whisperContext = null
        }
    }

    fun destroy() {
        runBlocking { releaseContextSafely() }
        (whisperDispatcher as? ExecutorCoroutineDispatcher)?.close()
        _whisper = null
    }

    data class TranscriptionResult(val text: String, val language: String)
    companion object {}
}
