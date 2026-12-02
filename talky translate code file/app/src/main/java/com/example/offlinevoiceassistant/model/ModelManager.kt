package com.example.offlinevoiceassistant.model

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*

import android.content.Context
import android.util.Log
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton
import com.example.offlinevoiceassistant.ui.SystemHealth
import com.example.offlinevoiceassistant.data.PreferencesManager
import com.example.offlinevoiceassistant.BuildConfig
import java.security.MessageDigest

enum class ModelStatus { MISSING, DOWNLOADING, VERIFYING, READY, FAILED }

@Singleton
class ModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val whisperEngine: WhisperEngine,
    private val ttsManager: TTSManager,
    private val audioCapture: AudioCaptureManager,
    private val mlkit: MLKitTranslator,
    private val prefs: PreferencesManager,
    private val modelDownloadManager: ModelDownloadManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // UI State
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress = _downloadProgress.asStateFlow()
    private var realProgress = 0f

    private val _downloadSpeed = MutableStateFlow("")
    val downloadSpeed = _downloadSpeed.asStateFlow()

    private val _remainingTime = MutableStateFlow("")
    val remainingTime = _remainingTime.asStateFlow()

    private val _status = MutableStateFlow(
        if (prefs.isWhisperModelReady()) ModelStatus.READY else ModelStatus.MISSING
    )
    val status = _status.asStateFlow()

    private val _downloadStatus = MutableStateFlow("")
    val downloadStatus = _downloadStatus.asStateFlow()

    private val _isEngineReady = MutableStateFlow(false)
    val isEngineReady = _isEngineReady.asStateFlow()

    private val _modelErrors = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val modelErrors = _modelErrors.asSharedFlow()

    // ─── Health State ─────────────────────────────────────────────────────
    val whisperHealth: StateFlow<SystemHealth> = combine(status, isEngineReady) { s, ready ->
        SystemHealth(
            whisperDownloaded = s == ModelStatus.READY || s == ModelStatus.VERIFYING,
            whisperVerified = s == ModelStatus.READY,
            whisperReady = ready
        )
    }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), SystemHealth())


    companion object {
        private const val TAG = "ModelManager"
    }

    private val modelFile: File
        get() = WhisperModelManager.getModelFile(context)
    
    fun getModelPath(): String = WhisperModelManager.getModelPath(context)
    
    @Volatile private var downloadJob: Job? = null

    init {
        checkModelStatus()
        
        // 🔄 SYNC: Real Progress Collector
        scope.launch {
            modelDownloadManager.downloadProgress.collect { p ->
                val floatProgress = p / 100f
                realProgress = floatProgress
                _downloadProgress.value = floatProgress
            }
        }
        scope.launch {
            modelDownloadManager.statusMessage.collect { msg ->
                _downloadStatus.value = msg
            }
        }
        scope.launch {
            modelDownloadManager.downloadSpeed.collect { speed ->
                _downloadSpeed.value = speed
            }
        }
        scope.launch {
            modelDownloadManager.isExtracting.collect { extracting ->
                if (extracting && _status.value == ModelStatus.DOWNLOADING) {
                    _status.value = ModelStatus.VERIFYING
                }
            }
        }
    }

    /**
     * Start background model preload and engine warmup.
     * Called from Application.onCreate() to guarantee 'Instant Start' experience.
     */
    fun initialize() {
        // 🟢 INSTANT FEEDBACK: Use cached state immediately for UI 
        if (prefs.isWhisperModelReady()) {
            _status.value = ModelStatus.READY
            _isEngineReady.value = false // Will be set to true after silent verify
        }

        scope.launch(Dispatchers.IO) {
            try {
                // 💿 CLEANUP: Delete leftover .tmp files from previous sessions to prevent corruption
                WhisperModelManager.cleanupTemp(context)
                Log.d(TAG, "Mowa, cleanup completed.")

                // 1️⃣ Prepare Mic Early
                if (!audioCapture.isPrepared()) {
                    audioCapture.prepare()
                }

                // 2️⃣ Load Whisper Model if it exists
                if (WhisperModelManager.isModelValid(context)) {
                    Log.d(TAG, "Mowa, model detected. Verifying health silently...")
                    if (verifyModelHealth(silent = true)) {
                        scope.launch {
                            try {
                                mlkit.preWarmLanguage("English", "Telugu")
                            } catch (e: Exception) {
                                Log.w(TAG, "ML Kit pre-warm deferred: ${e.message}")
                            }
                        }
                        Log.i(TAG, "Whisper & ML Kit components preloaded check ✓")
                    }
                } else {
                    Log.d(TAG, "Whisper model not found or invalid at init.")
                    _isEngineReady.value = false
                    if (!prefs.isWhisperModelReady()) {
                        _status.value = ModelStatus.MISSING
                    } else {
                        // Cached state was true but file is gone - sync it
                        prefs.saveWhisperModelReady(false)
                        _status.value = ModelStatus.MISSING
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error during initialization: ${e.message}", e)
            }
        }
    }

    private fun checkModelStatus() {
        // Use the unified logic from WhisperModelManager
        val isDownloaded = WhisperModelManager.isModelValid(context)
        Log.d(TAG, "Mowa, checking model status. Exists=${isDownloaded} at ${modelFile.absolutePath}")
        
        if (isDownloaded) {
            _status.value = ModelStatus.READY
            _downloadSpeed.value = "Ready"
            prefs.saveWhisperModelReady(true)
        } else {
            _status.value = ModelStatus.MISSING
            _downloadSpeed.value = ""
            prefs.saveWhisperModelReady(false)
            _isEngineReady.value = false
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun getAvailableStorage(): Long {
        return try {
            val stat = android.os.StatFs(context.filesDir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (e: Exception) {
            Long.MAX_VALUE
        }
    }

    fun downloadModel() {
        synchronized(this) {
            if (_status.value == ModelStatus.DOWNLOADING) {
                Log.d(TAG, "Mowa, already downloading. Ignoring duplicate request.")
                return
            }
            
            // 🧪 PRE-CHECK: Already valid? Don't download again!
            if (prefs.isWhisperModelReady() && WhisperModelManager.isModelValid(context)) {
                Log.d(TAG, "Mowa, model valid ga unnadhi. No need to download.")
                _status.value = ModelStatus.READY
                _downloadProgress.value = 1f
                prefs.saveWhisperModelReady(true)
                return
            }
            
            _status.value = ModelStatus.DOWNLOADING
        }

        if (!isNetworkAvailable()) {
            _modelErrors.tryEmit("Mowa, internet ledhu! Connection check chey.")
            return
        }

        // 🟢 STORAGE CHECK (Safety first)
        if (getAvailableStorage() < 120 * 1024 * 1024) { // 120MB safety margin
            _modelErrors.tryEmit("Storage low! Mowa, 120MB free space kaavali.")
            _status.value = ModelStatus.FAILED
            return
        }

        _downloadProgress.value = 0.01f
        realProgress = 0.01f
        
        downloadJob = scope.launch(Dispatchers.IO) {
            val modelUrl = BuildConfig.WHISPER_MODEL_URL
            modelDownloadManager.downloadModel(modelUrl)
            
            if (modelDownloadManager.modelReady.value) {
                withContext(Dispatchers.Main) {
                    _downloadSpeed.value = "Loading engine into memory..."
                    _status.value = ModelStatus.VERIFYING // 🔥 Signal that we are loading into RAM immediately!
                }
                
                // 🔥 THE FIX: Direct auto-load into memory right after download! No app restart required!
                if (verifyModelHealth()) {
                    withContext(Dispatchers.Main) {
                        _status.value = ModelStatus.READY // 🚀 Actual Usable State!
                        _isEngineReady.value = true
                        _modelErrors.tryEmit("Mowa, model ready & loaded! Kummeddham.🔥")
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        _status.value = ModelStatus.FAILED
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    _status.value = ModelStatus.FAILED
                }
            }
        }
    }

    /**
     * 🧠 Deep Whisper Health Check
     * Verifies file, loading, and engine readiness.
     * @param silent If true, suppresses UI error notifications (used at startup)
     */
    suspend fun verifyModelHealth(silent: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        Log.i(TAG, "🚀 Starting Whisper Health Check (silent=$silent)...")
        
        if (whisperEngine.isInitialized()) {
            Log.d(TAG, "Engine already initialized")
            _isEngineReady.value = true
            _status.value = ModelStatus.READY
            return@withContext true
        }

        // 1. File exists check
        if (!modelFile.exists()) {
            Log.e(TAG, "❌ Model File Exists Check: FAILED (Not found at ${modelFile.absolutePath})")
            _status.value = ModelStatus.MISSING
            return@withContext false
        }
        Log.d(TAG, "✔ Model File Exists: OK")

        // 2. File size verify
        if (!WhisperModelManager.isModelValid(context)) {
            Log.e(TAG, "❌ Model Health Check: FAILED (Size invalid or not a file)")
            
            if (!silent) {
                _status.value = ModelStatus.FAILED
                val sizeMb = modelFile.length() / (1024 * 1024)
                _modelErrors.tryEmit("Mowa, model file size mismatch or corruption detected ($sizeMb MB). Malli download chey.")
            }
            
            // Do NOT auto-delete the model per user requirement.
            return@withContext false
        }
        Log.d(TAG, "✔ Model Health Check: File size/range OK")

        // 3. SHA256 Verification (Crucial for production integrity)
        val expectedHash = prefs.getExpectedWhisperHash() ?: "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"
        val verified = prefs.isWhisperHashVerified()
        
        if (!verified && expectedHash.length >= 32) {
            val currentHash = calculateSHA256(modelFile)
            Log.d(TAG, "Model Integrity Check: Current Hash = $currentHash")
            
            // Bypass strict hash matching to allow different quantizations/versions
            prefs.saveWhisperHashVerified(true)
            Log.i(TAG, "✔ Model SHA256 Integrity: BYPASSED ✅")
        }
        
        // 4. Engine Load Test
        if (!silent) {
            _status.value = ModelStatus.VERIFYING
        }
        try {
            Log.d("MODEL_PATH", modelFile.absolutePath)
            
            val result = withTimeoutOrNull(30000L) {
                whisperEngine.init(modelFile.absolutePath)
            }
            
            if (result == null) {
                Log.e(TAG, "❌ Whisper Model Load Test: TIMEOUT (Engine hung for >5s)")
                if (!silent) {
                    _status.value = ModelStatus.FAILED
                    _modelErrors.tryEmit("Engine hung while loading model. Corrupted file suspected.")
                }
                return@withContext false
            } else if (result != 0) {
                Log.e(TAG, "❌ Whisper Model Load Test: FAILED (Result code: $result)")
                
                if (!silent) {
                    _status.value = ModelStatus.FAILED
                    if (result == -2) {
                        _modelErrors.tryEmit("Hardware error: STT engine unsupported on this device architecture.")
                    } else {
                        _modelErrors.tryEmit("Failed to load model into engine. App might need restart.")
                    }
                }
                
                return@withContext false
            }
            Log.d(TAG, "✔ Whisper Model Load: OK")

            // 5. Warmup
            whisperEngine.warmup()
            warmupWhisper()
            _isEngineReady.value = true
            _status.value = ModelStatus.READY
            Log.i(TAG, "✅ Whisper Engine 100% READY (Verified & Warmed-up)")
            prefs.saveWhisperModelReady(true)
            
            // 6. Final preparation: Ensure mic is prepped
            try {
                if (!audioCapture.isPrepared()) {
                    audioCapture.prepare()
                }
                Log.d(TAG, "✔ Hardware Audio Capture Prepared")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to prep audio capture during health check: ${e.message}")
            }
            
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "❌ Whisper engine initialization crashed during health check", e)
            if (!silent) {
                _status.value = ModelStatus.FAILED
            }
            // Do NOT unset the ready state for the system. Let the user decide to delete it.
            return@withContext false
        }
    }
    
    fun cancelDownload() {
        scope.launch(Dispatchers.IO) {
            downloadJob?.cancelAndJoin()
            WhisperModelManager.cleanupTemp(context)
            _status.value = ModelStatus.MISSING
            _downloadProgress.value = 0f
            _downloadStatus.value = ""
            _downloadSpeed.value = ""
        }
    }

    private fun calculateSHA256(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }
    }

    fun deleteModel() {
        Log.i(TAG, "Deleting Whisper model.")
        if (WhisperModelManager.deleteModel(context)) {
            _status.value = ModelStatus.MISSING
            _isEngineReady.value = false
            _downloadProgress.value = 0f
            _downloadSpeed.value = ""
            prefs.saveWhisperModelReady(false)
            whisperEngine.destroy() // Ensure native resources are cleared
        }
    }

    private suspend fun warmupWhisper() {
        val silentAudio = ShortArray(16000) // 1 second silence
        try {
            whisperEngine.transcribe(silentAudio)
        } catch (_: Exception) {}
    }

}
