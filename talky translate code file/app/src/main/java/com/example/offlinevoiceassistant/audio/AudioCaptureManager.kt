package com.example.offlinevoiceassistant.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

@Singleton
class AudioCaptureManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRouting: AudioRoutingManager
) {
    private val TAG = "AudioCapture"
    private val SAMPLE_RATE = 16000
    private val MICRO_CHUNK_MS = 20
    private val MICRO_CHUNK_SAMPLES = SAMPLE_RATE * MICRO_CHUNK_MS / 1000 // 320 samples

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isUserSpeaking = MutableStateFlow(false)
    val isUserSpeaking: StateFlow<Boolean> = _isUserSpeaking.asStateFlow()

    // 🔥 Real-time high-priority stream callback
    var onAudioChunk: ((ShortArray) -> Unit)? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile private var audioRecord: AudioRecord? = null
    private val isCapturing = AtomicBoolean(false)

    private var audioThread: HandlerThread? = null
    private var audioHandler: Handler? = null
    
    // Smooth amplitude tracking
    private var smoothedAmplitude = 0f

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var captureJob: Job? = null

    private val _isClipping = MutableStateFlow(false)
    val isClipping: StateFlow<Boolean> = _isClipping.asStateFlow()

    fun isPrepared(): Boolean = true // Now statically ready for handshake
    
    /**
     * Pre-warms the routing but defers AudioRecord creation.
     */
    fun prepare() {
        Log.i(TAG, "AudioCaptureManager ready for handshake.")
    }

    /**
     * 🚀 Start capturing audio.
     * HARDENED: Automatically detects and handles Bluetooth vs Mobile routing handoffs.
     */
    suspend fun startCapture() {
        if (isCapturing.get()) return
        
        // 🎧 1. HARDWARE HANDSHAKE: Align hardware with USER PREFERENCE
        val targetMode = audioRouting.routingMode.value
        applyHardwareRouting(targetMode)

        // 🎤 2. INITIALIZE RECORD (Must happen AFTER routing is switched)
        try {
            openAudioRecord()
            
            val record = audioRecord ?: throw IllegalStateException("Record failed to open")
            record.startRecording()
            isCapturing.set(true)
            
            // Start the capture loop
            startCaptureLoop(record)

            Log.i(TAG, "Audio Capture ACTIVE ✅ [Mode: $targetMode]")

            // 🔄 ATOMIC HANDOFF OBSERVER: 
            // Listen for mid-session routing changes (user-toggled or hardware plug/unplug)
            // If the route changes, we MUST restart the AudioRecord to bind to the new mic path!
            scope.launch {
                audioRouting.routingMode
                    .drop(1) // Skip initial emission
                    .collect { newMode ->
                        if (isCapturing.get()) {
                            Log.i(TAG, "🔄 Routing Changed to $newMode - Initiating Atomic Handoff...")
                            restartCapture(newMode)
                        }
                    }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical capture failure", e)
            stop()
        }
    }

    private fun startCaptureLoop(record: AudioRecord) {
        captureJob?.cancel()
        captureJob = scope.launch(Dispatchers.IO) {
            val readBuf = ShortArray(MICRO_CHUNK_SAMPLES)
            while (isCapturing.get() && isActive) {
                val read = record.read(readBuf, 0, MICRO_CHUNK_SAMPLES)
                if (read > 0) {
                    val chunk = readBuf.copyOf(read)
                    onAudioChunk?.invoke(chunk)
                    updateAmplitude(chunk)
                }
            }
        }
    }

    private suspend fun applyHardwareRouting(mode: AudioMode) {
        if (mode == AudioMode.BLUETOOTH) {
            if (audioRouting.isAnyBluetoothDeviceConnected()) {
                Log.d(TAG, "🎧 Activating Bluetooth SCO...")
                audioRouting.switchToBluetooth()
                // Wait for the hardware broadcast confirm (reduced to 100ms for INSTANT UI start)
                val isReady = audioRouting.waitForScoConnected(100) 
                if (!isReady) Log.w(TAG, "⚠️ SCO Link Timed Out—Voice quality may be reduced")
            } else {
                Log.w(TAG, "Requested Bluetooth but no device found. Falling back to Mobile.")
                audioRouting.switchToMobile()
            }
        } else {
            Log.d(TAG, "📱 Activating Mobile Hardware...")
            audioRouting.switchToMobile()
        }
    }

    private suspend fun restartCapture(newMode: AudioMode) {
        // Step 1: Suspend active record
        isCapturing.set(false)
        captureJob?.cancel()
        audioRecord?.let { 
            try { it.stop(); it.release() } catch (_: Exception) {} 
        }
        audioRecord = null
        
        // Step 2: Switch hardware
        applyHardwareRouting(newMode)
        
        // Step 3: Re-open record on the new hardware path
        try {
            openAudioRecord()
            audioRecord?.startRecording()
            isCapturing.set(true)
            audioRecord?.let { startCaptureLoop(it) }
            Log.i(TAG, "🔄 Atomic Handoff COMPLETE ✓ [New Mode: $newMode]")
        } catch (e: Exception) {
            Log.e(TAG, "Atomic handoff failed", e)
            stop()
        }
    }

    fun stop() {
        if (!isCapturing.get() && audioRecord == null) return
        
        isCapturing.set(false)
        captureJob?.cancel()
        captureJob = null

        val r = audioRecord
        audioRecord = null
        
        // 🚀 NON-BLOCKING STOP FIX: AudioRecord.release() can block up to 500ms on some devices!
        scope.launch(Dispatchers.IO) {
            try {
                if (r?.recordingState == AudioRecord.RECORDSTATE_RECORDING) r.stop()
                r?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Release fail", e)
            }
        }
        
        // 🛑 PROBLEM 11 FIX: Do NOT automatically switch to Mobile on stop.
        // If the user preferred Bluetooth, we keep the SCO path warm for the next session.
        // We only release focus, not the entire hardware link.
        scope.launch {
            audioRouting.releaseAudioFocus()
        }
        
        _amplitude.value = 0f
        _isUserSpeaking.value = false
        Log.i(TAG, "Audio Capture RELEASED 🛑")
    }

    @SuppressLint("MissingPermission")
    private fun openAudioRecord() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val recordBuf = minBuf * 2

        // ALWAYS use VOICE_COMMUNICATION - it's the only way to get AEC and SCO together correctly.
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            recordBuf
        )

        // 🚀 Android 12+ Direct Communication Device Binding
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val device = audioManager.getCommunicationDevice()
            if (device != null) {
                Log.i(TAG, "Binding AudioRecord to Device: ${device.id} (Type: ${device.type})")
                record.setPreferredDevice(device)
            }
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            throw IllegalStateException("AudioRecord state failed!")
        }

        // Enable Hardware Effects
        val sessionId = record.audioSessionId
        try {
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(sessionId)?.enabled = true
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sessionId)?.enabled = true
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sessionId)?.enabled = true
        } catch (e: Exception) { Log.w(TAG, "FX init failed (Minor)") }

        audioRecord = record
    }

    private fun updateAmplitude(chunk: ShortArray) {
        var max = 0
        for (s in chunk) {
            val v = abs(s.toInt())
            if (v > max) max = v
        }
        val peak = (max / 32768f) * 4.0f // Tuned for Earpods volume feedback
        val alpha = if (peak > smoothedAmplitude) 0.4f else 0.15f
        smoothedAmplitude = smoothedAmplitude * (1f - alpha) + peak * alpha
        _amplitude.value = smoothedAmplitude.coerceIn(0f, 1f)
        _isUserSpeaking.value = smoothedAmplitude > 0.02f
        _isClipping.value = peak > 0.95f
    }
    
    fun setRoutingMode(mode: AudioMode) {
        scope.launch {
            if (mode == AudioMode.BLUETOOTH) audioRouting.switchToBluetooth()
            else audioRouting.switchToMobile()
        }
    }
}







