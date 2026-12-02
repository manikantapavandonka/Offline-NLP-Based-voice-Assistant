package com.example.offlinevoiceassistant.audio

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.os.Build
import android.media.AudioManager
import android.util.Log
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRoutingManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val TAG = "AudioRoutingManager"
    
    // Audio focus request for Android O+
    private var audioFocusRequest: android.media.AudioFocusRequest? = null
    private var isReceiverRegistered = false

    private val _routingMode = MutableStateFlow(AudioMode.DEVICE)
    val routingMode: StateFlow<AudioMode> = _routingMode.asStateFlow()

    private val _isScoConnected = MutableStateFlow(false)
    val isScoConnected: StateFlow<Boolean> = _isScoConnected.asStateFlow()

    // 🔋 Fires instantly when earpods physically plug in or out (ACL events)
    private val _isBluetoothDeviceConnected = MutableStateFlow(false)
    val isBluetoothDeviceConnected: StateFlow<Boolean> = _isBluetoothDeviceConnected.asStateFlow()

    // Optional callback — MainViewModel sets this to auto-switch routing on connect/disconnect
    var onBluetoothConnectionChanged: ((connected: Boolean) -> Unit)? = null

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(android.bluetooth.BluetoothProfile.EXTRA_STATE, -1)
                    if (state == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                        Log.i(TAG, "🎧 Bluetooth Earpods CONNECTED contextually")
                        _isBluetoothDeviceConnected.value = true
                        onBluetoothConnectionChanged?.invoke(true)
                    } else if (state == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                        if (!isAnyBluetoothDeviceConnected()) {
                            Log.i(TAG, "🎧 Bluetooth Earpods DISCONNECTED contextually")
                            _isScoConnected.value = false
                            _isBluetoothDeviceConnected.value = false
                            onBluetoothConnectionChanged?.invoke(false)
                        }
                    }
                }
                AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED -> {
                    val state = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
                    when (state) {
                        AudioManager.SCO_AUDIO_STATE_CONNECTED -> {
                            Log.d(TAG, "✅ SCO Connected — Bluetooth Mic is NOW ACTIVE")
                            _isScoConnected.value = true
                        }
                        AudioManager.SCO_AUDIO_STATE_DISCONNECTED -> {
                            Log.d(TAG, "❌ SCO Disconnected")
                            _isScoConnected.value = false
                        }
                        AudioManager.SCO_AUDIO_STATE_CONNECTING -> {
                            Log.d(TAG, "⏳ SCO Connecting...")
                        }
                    }
                }
            }
        }
    }

    init {
        // Check if a Bluetooth device is already connected at startup
        _isBluetoothDeviceConnected.value = isAnyBluetoothDeviceConnected()

        val filter = IntentFilter().apply {
            addAction(android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
        }
        if (!isReceiverRegistered) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(bluetoothReceiver, filter)
            }
            isReceiverRegistered = true
        }
    }

    /**
     * Check if any Bluetooth audio device (SCO / A2DP / LE Audio) is currently connected.
     * Used at startup to set the initial state.
     */
    fun isAnyBluetoothDeviceConnected(): Boolean {
        // 🔒 SECURITY GUARD: On Android 12+, we MUST check permission before calling getDevices if it filters Bluetooth.
        // If we don't have permission yet, we assume false to avoid a SecurityException/Crash during startup.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothConnectPermission()) {
            Log.w(TAG, "Mowa, skipping BT check: BLUETOOTH_CONNECT permission not yet granted.")
            return false
        }

        return try {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            
            val hasBluetoothOutput = outputs.any { d ->
                d.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                d.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                d.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                d.type == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER
            }
            
            val hasBluetoothInput = inputs.any { d ->
                d.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                d.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET
            }

            hasBluetoothOutput || hasBluetoothInput
        } catch (e: Exception) {
            Log.w(TAG, "isAnyBluetoothDeviceConnected check failed", e)
            false
        }
    }

    /**
     * Helper to check Bluetooth permissions on Android 12+
     */
    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * 🎧 Activate Bluetooth SCO for Mic Input and Earpod Output.
     */
    suspend fun switchToBluetooth() {
        _routingMode.value = AudioMode.BLUETOOTH
        
        // 🔒 SECURITY GUARD: Check permission before calling any Bluetooth API that requires it
        if (!hasBluetoothConnectPermission()) {
            Log.e(TAG, "Mowa, cannot switchToBluetooth. BLUETOOTH_CONNECT permission missing.")
            return
        }

        try {
            Log.d(TAG, "🎧 ROUTING SWITCH: Bluetooth Mode Persistent")
            
            // Only perform a 'hard' reset if we're not currently in communication mode or SCO is off
            @Suppress("DEPRECATION")
            val scOn = audioManager.isBluetoothScoOn
            if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION || !scOn) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                
                if (!scOn) {
                    try {
                        @Suppress("DEPRECATION")
                        audioManager.startBluetoothSco()
                        @Suppress("DEPRECATION")
                        audioManager.isBluetoothScoOn = true
                    } catch (e: SecurityException) {
                        Log.e(TAG, "SecurityException while starting SCO. Permission may be missing.", e)
                        return
                    }
                }
            }

            // 🚀 MODERN ROUTING (Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.getAvailableCommunicationDevices()
                val targetDevice = devices.firstOrNull { 
                    it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == android.media.AudioDeviceInfo.TYPE_HEARING_AID
                }
                if (targetDevice != null) {
                    Log.i(TAG, "🎧 Modern Routing: Binding to ${targetDevice.productName} (Type: ${targetDevice.type})")
                    audioManager.setCommunicationDevice(targetDevice)
                } else {
                    Log.w(TAG, "⚠️ No matching communication device found for Bluetooth.")
                }
            }

            @Suppress("DEPRECATION")
            val currentScoState = audioManager.isBluetoothScoOn
            Log.i(TAG, "🎧 BLUETOOTH SCO STATE: [Mode=${audioManager.mode}, SCO=$currentScoState]")
            // 🔥 REMOVED blocking delay for instantaneous application start
        } catch (e: Exception) {
            Log.e(TAG, "Bluetooth switch failed", e)
        }
    }

    /**
     * 📱 Restore phone speaker (loud) and phone mic.
     */
    suspend fun switchToMobile() {
        _routingMode.value = AudioMode.DEVICE
        try {
            Log.d(TAG, "📱 ROUTING SWITCH: Mobile Loudspeaker Mode")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }

            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = false
            @Suppress("DEPRECATION")
            audioManager.stopBluetoothSco()
            
            // 🔥 REMOVED blocking delay for instantaneous application stop

            audioManager.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
            
            Log.i(TAG, "📱 MOBILE LOUD SPEAKER ACTIVE ✓")
        } catch (e: Exception) {
            Log.e(TAG, "Mobile switch failed", e)
        }
    }

    /**
     * 🔊 Restores loud speaker output TEMPORARILY during TTS playback in DEVICE mode.
     * Called by TTSManager before speaking so the output is never stuck on earpiece.
     */
    /**
     * 🔊 Restores loud speaker output temporarily for TTS.
     * In DEVICE mode, it ensures the speaker is on.
     * In BLUETOOTH mode, it can FORCE the output to the phone speaker if [force] is true,
     * which is essential for "Side B" (handheld person) to hear the translation.
     */
    fun ensureSpeakerForPlayback(force: Boolean = false) {
        try {
            if (_routingMode.value == AudioMode.BLUETOOTH) {
                if (force) {
                    Log.d(TAG, "🔊 FORCING Phone Speaker Override")
                    audioManager.mode = AudioManager.MODE_NORMAL
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                } else {
                    if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    }
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                }
            } else {
                audioManager.mode = AudioManager.MODE_NORMAL
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "ensureSpeakerForPlayback failed", e)
        }
    }

    fun setRoutingMode(mode: AudioMode) {
        _routingMode.value = mode
    }

    /**
     * ⏳ Suspend until SCO is confirmed connected, or timeout expires.
     * Used by AudioCaptureManager before opening AudioRecord on Bluetooth.
     * Returns true if SCO connected within timeout, false on timeout.
     */
    suspend fun waitForScoConnected(timeoutMs: Int = 3000): Boolean {
        val step = 100
        var waited = 0
        while (!_isScoConnected.value && waited < timeoutMs) {
            delay(step.toLong())
            waited += step
        }
        return _isScoConnected.value
    }

    fun getOptimalAttributes(): AudioAttributes {
        return if (_routingMode.value == AudioMode.BLUETOOTH) {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        } else {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }
    }

    /**
     * Gains transient Audio Focus for exact control of the microphone and speaker
     */
    fun requestAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusRequest = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(getOptimalAttributes())
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener { focusChange ->
                        Log.d(TAG, "Audio focus changed: $focusChange")
                    }
                    .build()
                audioFocusRequest = focusRequest
                audioManager.requestAudioFocus(focusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    { focusChange -> Log.d(TAG, "Audio focus changed: $focusChange") },
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed requesting AudioFocus", e)
        }
    }

    /**
     * Releases focus
     */
    fun releaseAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus { }
            }
            audioFocusRequest = null
        } catch (e: Exception) {
            Log.e(TAG, "Failed releasing AudioFocus", e)
        }
    }

    fun release() {
        try {
            if (isReceiverRegistered) {
                context.unregisterReceiver(bluetoothReceiver)
                isReceiverRegistered = false
            }
            // Use runBlocking for cleanup but handle exceptions
            @Suppress("OPT_IN_USAGE")
            runBlocking {
                try {
                    switchToMobile()
                } catch (e: Exception) {
                    Log.e(TAG, "Release switch failed", e)
                }
            }
            releaseAudioFocus()
        } catch (e: Exception) {
            Log.w(TAG, "Cleanup error", e)
        }
    }
}
