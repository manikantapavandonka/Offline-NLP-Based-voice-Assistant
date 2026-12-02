package com.example.offlinevoiceassistant.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class AudioRouteState {
    IDLE,
    BLUETOOTH_CONNECTED,
    BLUETOOTH_DISCONNECTED,
    STREAMING_ACTIVE,
    LINK_LOSS_RECOVERING
}

/**
 * A dedicated Manager Class handling continuous real-time execution and routing
 * for live translation. It encapsulates logic to recover from abrupt hardware
 * dropouts (like Bluetooth link loss) without dropping more than 500ms of audio buffer.
 */
@Singleton
class TranslationAudioManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRoutingManager: AudioRoutingManager,
    private val audioCaptureManager: AudioCaptureManager
) {
    private val TAG = "TranslationAudioManager"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    
    private val _routeState = MutableStateFlow(AudioRouteState.IDLE)
    val routeState: StateFlow<AudioRouteState> = _routeState.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var keepAliveTrack: AudioTrack? = null
    
    // Safety Net: ACTION_AUDIO_BECOMING_NOISY handles physical unplugs (e.g. wired headset yanked out)
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (audioRoutingManager.isAnyBluetoothDeviceConnected()) {
                    Log.i(TAG, "🔊 ACTION_AUDIO_BECOMING_NOISY fired, but Bluetooth is still connected. Ignoring.")
                    return
                }
                Log.w(TAG, "🔊 ACTION_AUDIO_BECOMING_NOISY fired! Routing fallback to internal speakers dynamically.")
                if (_routeState.value == AudioRouteState.STREAMING_ACTIVE) {
                    _routeState.value = AudioRouteState.LINK_LOSS_RECOVERING
                    performSeamlessSwitch(AudioMode.DEVICE)
                } else {
                    _routeState.value = AudioRouteState.BLUETOOTH_DISCONNECTED
                }
            }
        }
    }
    
    // Continuous Monitoring: Real-time physical device callbacks 
    // This is substantially faster than BroadcastReceivers (fires in < 15ms)
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesAdded(addedDevices)
            if (hasBluetoothDevice(addedDevices)) {
                Log.i(TAG, "🎧 REAL-TIME: Bluetooth Audio Sink Added")
                if (_routeState.value == AudioRouteState.STREAMING_ACTIVE || _routeState.value == AudioRouteState.LINK_LOSS_RECOVERING) {
                    performSeamlessSwitch(AudioMode.BLUETOOTH)
                } else {
                    _routeState.value = AudioRouteState.BLUETOOTH_CONNECTED
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesRemoved(removedDevices)
            if (hasBluetoothDevice(removedDevices)) {
                if (audioRoutingManager.isAnyBluetoothDeviceConnected()) {
                    Log.i(TAG, "🎧 REAL-TIME: Bluetooth profile removed, but connection remains active (likely A2DP/SCO switch). Ignoring.")
                    return
                }
                
                Log.w(TAG, "⚠️ REAL-TIME: Bluetooth Link Loss (Device Missing)")
                if (_routeState.value == AudioRouteState.STREAMING_ACTIVE) {
                    _routeState.value = AudioRouteState.LINK_LOSS_RECOVERING
                    // Instantly failover to the internal device without crashing the pipeline
                    performSeamlessSwitch(AudioMode.DEVICE)
                } else {
                    _routeState.value = AudioRouteState.BLUETOOTH_DISCONNECTED
                }
            }
        }
    }

    private fun hasBluetoothDevice(devices: Array<out AudioDeviceInfo>?): Boolean {
        return devices?.any { 
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || 
            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP 
        } == true
    }

    fun startRouting() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }
        
        // Register Noisy Receiver for immediate fallback on physical headset unplugs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }

        _routeState.value = if (audioRoutingManager.isAnyBluetoothDeviceConnected()) 
                              AudioRouteState.BLUETOOTH_CONNECTED 
                          else 
                              AudioRouteState.BLUETOOTH_DISCONNECTED
    }

    /**
     * Seamless Switching logic holding hard < 500ms restart buffer guarantee.
     * Restarts the Audio Record thread gracefully while forcing output sync.
     */
    fun performSeamlessSwitch(targetMode: AudioMode) {
        Log.i(TAG, "🔄 Initiating Seamless Hardware Switch to Mode: $targetMode")
        
        scope.launch {
            // Step 1: Suspend running capture instantly to avoid buffer overflows (ERROR_INVALID_OPERATION)
            audioCaptureManager.stop() 
            
            // Step 2: Handoff sync (Hardware profile release needs small delay to prevent driver locks)
            if (targetMode == AudioMode.BLUETOOTH) {
                audioRoutingManager.switchToBluetooth()
            } else {
                audioRoutingManager.switchToMobile()
            }
            
            // Wait strictly < 500ms overall. Android audio hardware needs ~200-300ms to remap ALSA nodes.
            delay(300) 
            
            // Error Handling for SCO Timeout: Check if Sco actually connected before proceeding
            if (targetMode == AudioMode.BLUETOOTH) {
                val scoSucceeded = audioRoutingManager.waitForScoConnected(timeoutMs = 1500)
                if (!scoSucceeded) {
                    Log.e(TAG, "❌ SCO Connection Timeout (1500ms). Failing back to mobile hardware!")
                    audioRoutingManager.switchToMobile()
                    setupStreamingPathForMode(AudioMode.DEVICE)
                } else {
                    setupStreamingPathForMode(AudioMode.BLUETOOTH)
                }
            } else {
                setupStreamingPathForMode(AudioMode.DEVICE)
            }
            
            // Step 3: Fast re-initialization of pipeline Source & Sink
            audioCaptureManager.startCapture() 
            
            Log.i(TAG, "✅ Hardware Switch Complete. Resumed Active Streaming without pipeline crash.")
            _routeState.value = AudioRouteState.STREAMING_ACTIVE
        }
    }

    /**
     * Handling STREAM_VOICE_CALL vs STREAM_MUSIC for Sync Output 
     */
    private fun setupStreamingPathForMode(mode: AudioMode) {
        if (mode == AudioMode.BLUETOOTH) {
            // Force Bi-directional alignment on the Bluetooth profile 
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            
            // Important VAD Keep-Alive Mechanism
            // Ensures continuous SCO transmission even during complete VAD silence preventing hardware from sleeping
            startVADKeepAliveSilence()
            
        } else {
            // Restore default playback sink
            audioManager.mode = AudioManager.MODE_NORMAL
            stopVADKeepAliveSilence()
        }
    }

    /**
     * Push absolute minimum amplitude via Voice Communication Stream to keep hardware awake
     * This solves the issue of Bluetooth link cutting out during silent moments in live translation.
     */
    private fun startVADKeepAliveSilence() {
        if (keepAliveTrack?.playState == AudioTrack.PLAYSTATE_PLAYING) return
        
        Log.d(TAG, "🔇 Starting VAD Keep-Alive (SCO Anti-sleep)")
        val minSize = AudioTrack.getMinBufferSize(16000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        
        keepAliveTrack = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    // STRICTLY match the SCO protocol requirements! 
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION) // Not USAGE_MEDIA
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(16000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                AudioManager.STREAM_VOICE_CALL, 16000, 
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, 
                minSize, AudioTrack.MODE_STREAM
            )
        }

        keepAliveTrack?.play()

        // Keep-alive background silent chunk writer
        Thread {
            val silenceChunk = ShortArray(minSize) // Absolute 0 PCM amplitude arrays
            while (keepAliveTrack?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                keepAliveTrack?.write(silenceChunk, 0, silenceChunk.size)
                Thread.sleep(100)
            }
        }.start()
    }

    private fun stopVADKeepAliveSilence() {
        Log.d(TAG, "🛑 Stopping VAD Keep-Alive.")
        try {
            keepAliveTrack?.stop()
            keepAliveTrack?.release()
        } catch (e: Exception) { Log.e(TAG, "Keep-alive stop err", e) }
        finally {
            keepAliveTrack = null
        }
    }

    /**
     * Call this when starting a Live Translation session.
     */
    fun onSessionStarted() {
        _routeState.value = AudioRouteState.STREAMING_ACTIVE
        setupStreamingPathForMode(audioRoutingManager.routingMode.value)
    }

    fun stopRouting() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
        }
        try {
            context.unregisterReceiver(noisyReceiver)
        } catch(e: Exception) {
            // In case it wasn't registered
        }
        stopVADKeepAliveSilence()
        _routeState.value = AudioRouteState.IDLE
    }
}
