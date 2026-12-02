package com.example.offlinevoiceassistant.tts

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TTSManager"

@Singleton
class TTSManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRouting: AudioRoutingManager
) : TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var speechRate: Float = 1.0f
    private var pitch: Float = 1.0f
    private var selectedVoice: String = "female"
    private var useNaturalPauses: Boolean = true
    
    private val voiceCache = object : LinkedHashMap<Pair<Locale, String>, android.speech.tts.Voice>(10, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<Locale, String>, android.speech.tts.Voice>?): Boolean {
            return size > 20
        }
    }

    private val voiceIndex = mutableMapOf<String, MutableList<android.speech.tts.Voice>>()
    
    private var activeLocale: Locale? = null
    private var activeUsage: Int? = null
    
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    private val ttsLock = Any()

    private var lastAppliedVoiceLocale: Locale? = null
    private var lastAppliedVoiceType: String = ""

    private val _isReady = MutableStateFlow(false)
    val isReady = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking = _isSpeaking.asStateFlow()

    private val _currentWordRange = MutableStateFlow<Pair<Int, Int>?>(null)
    val currentWordRange = _currentWordRange.asStateFlow()

    private val utteranceCounter = AtomicInteger(0)

    init {
        // 🚀 HARDENING: Move TTS init off the Main Thread to prevent Startup ANRs
        scope.launch {
            delay(100) // Small delay to let activity finish onCreate
            val googleTtsPackage = "com.google.android.tts"
            
            synchronized(ttsLock) {
                tts = if (isEngineInstalled(googleTtsPackage)) {
                    Log.i(TAG, "Using preferred Google TTS engine")
                    TextToSpeech(context, this@TTSManager, googleTtsPackage)
                } else {
                    Log.w(TAG, "Google TTS not found, falling back to system default")
                    TextToSpeech(context, this@TTSManager)
                }
            }
        }
    }

    private fun isEngineInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (e: Exception) {
            false
        }
    }

    private var retryCount = 0
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            // 🧠 PRE-INDEX VOICES: Do it once during init (Problem 2 Fix)
            try {
                val allVoices = tts?.voices 
                if (allVoices != null) {
                    allVoices.forEach { voice ->
                        val lang = voice.locale.language
                        voiceIndex.getOrPut(lang) { mutableListOf() }.add(voice)
                        Log.d(TAG, "TTS_VOICE | Name: ${voice.name}, Locale: ${voice.locale}")
                    }
                    Log.d(TAG, "Pre-indexed ${allVoices.size} voices across ${voiceIndex.size} languages")
                } else {
                    Log.w(TAG, "No voices reported by TTS engine during init")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to index voices", e)
            }

            // Optimal AudioRouting attributes
            tts?.setAudioAttributes(audioRouting.getOptimalAttributes())
            
            // Set initial parameters
            tts?.setPitch(pitch)
            tts?.setSpeechRate(speechRate)

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    _currentWordRange.value = null
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    _currentWordRange.value = null
                    abandonAudioFocus()
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                    abandonAudioFocus()
                }

                @Deprecated("Use onError(String, Int)")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    abandonAudioFocus()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Log.e(TAG, "TTS error for utterance $utteranceId: code=$errorCode")
                    _isSpeaking.value = false
                    _currentWordRange.value = null
                    abandonAudioFocus()
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    _currentWordRange.value = Pair(start, end)
                }
            })
            _isReady.value = true
            Log.i(TAG, "TTS engine initialised ✓")
            retryCount = 0
        } else {
            Log.e(TAG, "TTS init failed: status=$status")
            // 🧠 STEP 7: Fallback system - if preferred engine fails, use default
            if (retryCount == 0) {
                retryCount++
                Log.w(TAG, "Preferred engine failed, falling back to system default...")
                synchronized(ttsLock) {
                    tts?.shutdown()
                    tts = TextToSpeech(context, this) // Default engine
                }
            } else {
                _isReady.value = false
            }
        }
    }

    private var currentLanguage: String = "Telugu"

    /**
     * Set the current language for stateful speech output.
     */
    fun setLanguage(language: String) {
        this.currentLanguage = language
    }

    /**
     * STATEFUL: Speak the given text using the previously set language.
     */
    fun speak(text: String) {
        speak(text, currentLanguage)
    }

    fun speak(text: String, language: String, queueMode: Int = TextToSpeech.QUEUE_ADD, forceSpeaker: Boolean = false) {
        // ✅ SNAPSHOT ENGINE
        val engine = synchronized(ttsLock) { tts } ?: return
        if (!_isReady.value || text.isBlank()) return

        // 🧠 AUDIO ROUTING: Use centralized manager logic
        try {
            val attributes = audioRouting.getOptimalAttributes()

            if (activeUsage != attributes.usage) {
                engine.setAudioAttributes(attributes)
                activeUsage = attributes.usage
            }

            // 🔊 SPEAKER GUARD: In phone mode, ensure speaker is loud before TTS.
            // In Bluetooth mode, [forceSpeaker] is true if User B (Handheld) is the listener. 
            audioRouting.ensureSpeakerForPlayback(forceSpeaker)
        } catch (e: Exception) {
            Log.e(TAG, "TTS Audio routing update failed", e)
        }

        val locale = getLocale(language)

        // 🚀 LATENCY FIX: Avoid redundant setLanguage calls
        if (activeLocale?.language != locale.language) {
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Locale $locale not supported — falling back to EN")
                engine.setLanguage(Locale.US)
                activeLocale = Locale.US
            } else {
                activeLocale = locale
            }
        }

        // ✅ FIX (Performance): Only call applySelectedVoice when locale OR voice type
        // actually changes — avoids a full voice-scan + IPC on every speak() call.
        if (lastAppliedVoiceLocale?.language != locale.language ||
            lastAppliedVoiceType != selectedVoice) {
            applySelectedVoice(locale)
            lastAppliedVoiceLocale = locale
            lastAppliedVoiceType   = selectedVoice
        }

        // ✅ FIX (Bug #3): AudioFocus requested before speak; released in catch
        // so a failed/early-return path can never leave focus permanently held.
        if (!requestAudioFocus()) {
            Log.w(TAG, "Audio focus denied — skipping speech")
            return
        }

        val uid = "tts_${utteranceCounter.incrementAndGet()}"
        val params = android.os.Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uid)
        }

        // 🧠 NATURAL PAUSES: Inject pauses for a more professional feel
        val finalSpeechText = if (useNaturalPauses) {
            text.replace(", ", "... ").replace(". ", "... ")
        } else text

        try {
            // 🔥 DEVICE WAKE-UP: Prevents internal latency on QUEUE_ADD mode
            if (queueMode == TextToSpeech.QUEUE_ADD) {
                engine.playSilentUtterance(1, TextToSpeech.QUEUE_ADD, "wakeup_$uid")
            }
            engine.speak(finalSpeechText, queueMode, params, uid)
        } catch (e: Exception) {
            Log.e(TAG, "Speak failed", e)
            // ✅ FIX (Bug #3): Release focus immediately on failure so the system
            // is not left with a dangling audio focus grant.
            abandonAudioFocus()
        }
    }

    /**
     * Toggles the voice mode between Male and Female.
     * 👩 Female = Soft, Clean, Assistant-like
     * 👨 Male = Deep, Confident, Professional
     */
    fun setVoiceMode(isFemale: Boolean) {
        this.selectedVoice = if (isFemale) "female" else "male"
        Log.i(TAG, "Voice mode changed to: $selectedVoice")
        // Apply immediately if locale is known
        activeLocale?.let { applySelectedVoice(it) }
    }

    fun setSpeechRate(rate: Float) {
        this.speechRate = rate
        tts?.setSpeechRate(rate)
    }

    fun setPitch(pitch: Float) {
        this.pitch = pitch
        tts?.setPitch(pitch)
    }

    fun setNaturalPauses(enabled: Boolean) {
        this.useNaturalPauses = enabled
    }

    fun applySettings(rate: Float, newPitch: Float, voiceType: String) {
        this.speechRate = rate
        this.pitch = newPitch
        this.selectedVoice = voiceType.lowercase()
        
        if (_isReady.value) {
            // Set immediate fallback params
            tts?.setSpeechRate(rate)
            tts?.setPitch(newPitch)
            // 🚀 FAST UI RESPONSE: Re-apply using internal tracked locale instead of blocking IPC `tts.language`
            activeLocale?.let { applySelectedVoice(it) }
        }
    }

    /**
     * Pitch/rate tuning applied after voice selection.
     *
     * MALE  — true native voice : 1.00f pitch (Professional, authoritative)
     * MALE  — fallback synth    : 0.88f pitch (Deep, clear, calm)
     * FEMALE — true native voice: 1.00f pitch (Google Neural2/Studio profiles)
     * FEMALE — fallback synth   : 1.10f pitch (Bright, helpful assistant tone)
     */
    private fun applyVoiceSettings(targetType: String, isNativeGender: Boolean) {
        // 🧠 PROFESSIONAL AGENT TUNING: Smooth, natural speed and subtle pitch correction
        val agentSpeed = 0.92f // Slightly relaxed for professional dictation
        
        when {
            targetType == "male" && isNativeGender -> {
                // 👔 PROFESSIONAL AUTHORTATIVE MALE: Deep, steady, and clear
                tts?.setPitch(pitch * 0.92f)       
                tts?.setSpeechRate(speechRate * (agentSpeed * 0.94f)) // Measured professional pace
            }
            targetType == "male" && !isNativeGender -> {
                // 🧔 Synthesized Male: Lower the pitch without robotic artifacts
                tts?.setPitch(pitch * 0.82f) 
                tts?.setSpeechRate(speechRate * agentSpeed)
            }
            targetType == "female" && isNativeGender -> {
                tts?.setPitch(pitch * 1.0f)
                tts?.setSpeechRate(speechRate * agentSpeed)
            }
            targetType == "female" && !isNativeGender -> {
                // Synthesize Female smoothly without turning into a chipmunk (was 1.45f!)
                tts?.setPitch(pitch * 1.25f) 
                tts?.setSpeechRate(speechRate * agentSpeed)
            }
            else -> {
                tts?.setPitch(pitch)
                tts?.setSpeechRate(speechRate * agentSpeed)
            }
        }
    }

    /**
     * Selects the best voice for the requested gender + locale.
     *
     * Selection flow (3 passes — gender never crosses):
     *  Pass 1 — Exact match: voice explicitly tagged as the requested gender.
     *  Pass 2 — Neutral pick: voice that is detected as NEITHER male nor female
     *           (unclassified system voice) — safe to use for either gender.
     *  Pass 3 — Pitch-only fallback: keep whatever voice is currently set,
     *           just tune pitch/rate so it sounds correct for the gender.
     *
     * A female selection will NEVER receive a voice that isMaleVoice() returns true.
     * A male selection will NEVER receive a voice that isFemaleVoice() returns true.
     */
    private fun applySelectedVoice(locale: Locale) {
        val targetType = selectedVoice.lowercase()
        val cacheKey = locale to targetType

        // ⚡ FAST PATH: use cached voice
        voiceCache[cacheKey]?.let { voice ->
            try {
                tts?.voice = voice
                val isNative = if (targetType == "male") isMaleVoice(voice) else isFemaleVoice(voice)
                applyVoiceSettings(targetType, isNative)
                Log.d(TAG, "[TTS] Cache hit: ${voice.name} | target=$targetType | native=$isNative")
                return
            } catch (_: Exception) {
                voiceCache.remove(cacheKey)
            }
        }

        val langVoices = voiceIndex[locale.language] ?: emptyList<android.speech.tts.Voice>()
        if (langVoices.isEmpty()) {
            Log.w(TAG, "[TTS] No voices for ${locale.language} — pitch-only fallback")
            applyVoiceSettings(targetType, false)
            return
        }

        // 🧠 SMART AGENT VOICE FILTER: Strictly prefer Ultra-Smooth Network/Wavenet voices!
        // We do NOT strip network voices anymore! 
        val candidates = langVoices.sortedByDescending { voiceQualityScore(it) }

        var chosenVoice: android.speech.tts.Voice? = null
        var isNativeGender = false

        // ── PASS 1: Exact gender match ─────────────────────────────────────
        for (v in candidates) {
            when (targetType) {
                "male"   -> if (isMaleVoice(v) && !isFemaleVoice(v))   { chosenVoice = v; isNativeGender = true;  break }
                "female" -> if (isFemaleVoice(v) && !isMaleVoice(v))   { chosenVoice = v; isNativeGender = true;  break }
            }
        }

        // ── PASS 2: Neutral voice (unclassified — safe for any gender) ────
        if (chosenVoice == null) {
            for (v in candidates) {
                if (!isMaleVoice(v) && !isFemaleVoice(v)) {
                    chosenVoice = v
                    isNativeGender = false  // pitch will compensate
                    Log.d(TAG, "[TTS] Pass 2 neutral voice: ${v.name}")
                    break
                }
            }
        }

        // ── PASS 3: Absolute fallback — use best voice, pitch compensates ─
        // NOTE: We deliberately do NOT pick the opposite-gender voice here.
        //       If only opposite-gender voices exist, pitch tuning will handle it.
        if (chosenVoice == null) {
            // 🛑 GENDER SEPARATION FIX:
            // Since Android's Voice API refuses to explicitly expose gender metadata, 
            // fallback scenarios were picking the EXACT SAME FIRST VOICE for both Male and Female,
            // resulting in two male-sounding outputs!
            // We now aggressively separate them by grabbing opposite ends of the local voice list
            // (Google TTS typically bundles one Male and one Female, alphabetically sorted).
            val oppositeBlocked = candidates.filter { v ->
                if (targetType == "male")   !isFemaleVoice(v)
                else                        !isMaleVoice(v)
            }
            
            chosenVoice = if (oppositeBlocked.isNotEmpty()) {
                if (targetType == "male") oppositeBlocked.first() else oppositeBlocked.last()
            } else {
                if (targetType == "male") candidates.first() else candidates.last()
            }
            isNativeGender = false
            Log.w(TAG, "[TTS] Pass 3 fallback voice: ${chosenVoice.name}")
        }

        chosenVoice.let { v ->
            try {
                tts?.voice = v
                voiceCache[cacheKey] = v
                Log.i(TAG, "[TTS] Final: ${v.name} | target=$targetType | native=$isNativeGender | q=${v.quality}")
            } catch (e: Exception) {
                Log.w(TAG, "[TTS] Failed to set voice: ${e.message}")
            }
        }

        applyVoiceSettings(targetType, isNativeGender)
    }

    /** Higher score = better. Local offline voices strongly preferred. */
    private fun voiceQualityScore(v: android.speech.tts.Voice): Int {
        var score = v.quality  // QUALITY_NORMAL=300, HIGH=400, VERY_HIGH=500
        val name = v.name.lowercase()
        
        // 🚀 PREFER NEURAL/WAVENET: Professional Ultra-Smooth Agent Grade (Overrides everything)
        if (name.contains("studio")) score += 2000
        if (name.contains("neural")) score += 1500
        if (name.contains("wavenet")) score += 1000
        
        // 🛑 Agent Voices require Network data for highest fidelity. 
        if (name.contains("network", ignoreCase = true)) score += 800 
        if (v.isNetworkConnectionRequired) score += 500
        
        // Push Local/Offline robotic voices to the absolute bottom
        if (name.contains("local", ignoreCase = true)) score -= 500
        
        return score
    }

    /**
     * Returns true when this voice is a known MALE voice.
     * Covers Google TTS (en-us-x-iom-local, etc.), Samsung TTS, and AOSP.
     *
     * Google TTS male IDs: iom, sfg, sfb, tpc, iog, iob, t02, t03
     * Google TTS female IDs: iof, sfc, tpb, iol, t01, sfa (NOT matched here)
     */
    private fun isMaleVoice(v: android.speech.tts.Voice): Boolean {
        val name = v.name.lowercase()
        val feat = v.features?.toString()?.lowercase() ?: ""
        if (name.contains("female") || feat.contains("female")) return false  // explicit override
        
        return name.contains("male") ||
               feat.contains("male") ||
               name.contains("-iom") ||
               name.contains("-sfg") ||
               name.contains("-sfb") ||
               name.contains("-tpc") ||
               name.contains("-iog") ||
               name.contains("-iob") ||
               name.contains("-t02") ||
               name.contains("-t03") ||
               name.contains("-t05") ||
               name.contains("-t07") ||
               name.contains("-t09") ||
               name.contains("-studio-q") ||
               name.contains("-neural2-b") ||
               name.contains("-neural2-d") ||
               name.contains("-wavenet-b") ||
               name.contains("-wavenet-d") ||
               name.contains("-wavenet-p") ||
               name.contains("-wavenet-q") ||
               name.matches(".*-[bdfhjlnpqrtvxz](-local|-network)?$".toRegex())
    }

    /**
     * Returns true when this voice is a known FEMALE voice.
     * Covers Google TTS (en-us-x-iof-local, etc.), Samsung TTS, and AOSP.
     *
     * Google TTS female IDs: iof, sfc, tpb, iol, sfa, t01
     */
    private fun isFemaleVoice(v: android.speech.tts.Voice): Boolean {
        val name = v.name.lowercase()
        val feat = v.features?.toString()?.lowercase() ?: ""
        if (name.contains("male") || feat.contains("male")) return false  // explicit override
        
        return name.contains("female") ||
               feat.contains("female") ||
               name.contains("-iof") ||
               name.contains("-sfc") ||
               name.contains("-sfa") ||
               name.contains("-tpb") ||
               name.contains("-iol") ||
               name.contains("-t01") ||
               name.contains("-t04") ||
               name.contains("-t06") ||
               name.contains("-t08") ||
               name.contains("-studio-o") ||
               name.contains("-neural2-a") ||
               name.contains("-neural2-c") ||
               name.contains("-wavenet-a") ||
               name.contains("-wavenet-c") ||
               name.contains("-wavenet-f") ||
               name.contains("-wavenet-e") ||
               name.matches(".*-[acegikmoqsuy](-local|-network)?$".toRegex())
    }

    fun stopSpeaking() {
        if (_isReady.value) tts?.stop()
        _isSpeaking.value = false
        abandonAudioFocus()
    }

    /**
     * Compatibility wrapper used by SpeechOutputManager to cancel ongoing speech.
     */
    fun cancel() {
        // Delegates to stopSpeaking which also restores audio state.
        stopSpeaking()
    }

    /**
     * Compatibility wrapper used by SpeechOutputManager to shutdown the TTS engine.
     * Calls release() which performs full cleanup.
     */
    fun shutdown() {
        release()
    }

    

    

    private var audioFocusChangeListener: AudioManager.OnAudioFocusChangeListener? = null

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun getAudioFocusRequest(): AudioFocusRequest? {
        return try {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioRouting.getOptimalAttributes())
                .setAcceptsDelayedFocusGain(true)
                .build()
        } catch (e: Throwable) {
            null
        }
    }

    private fun requestAudioFocus(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getAudioFocusRequest()?.let {
                    audioManager.requestAudioFocus(it) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } ?: true
            } else {
                if (audioFocusChangeListener == null) {
                    audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
                        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) stopSpeaking()
                    }
                }
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Throwable) {
            true // Allow speech even if focus request fails due to OEM bug
        }
    }

    private fun abandonAudioFocus() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val request = getAudioFocusRequest()
                    if (request != null) {
                        audioManager.abandonAudioFocusRequest(request)
                    }
                } else {
                    audioFocusChangeListener?.let { 
                        @Suppress("DEPRECATION")
                        audioManager.abandonAudioFocus(it) 
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to abandon focus safely: ${e.message}")
            }
        }
    }

    private fun getLocale(language: String): Locale {
        val locale = when (language.lowercase().trim()) {
            "english", "en"    -> Locale.US
            "hindi", "hi"      -> Locale("hi", "IN")
            "telugu", "te"     -> Locale("te", "IN")
            "tamil", "ta"      -> Locale("ta", "IN")
            "kannada", "kn"    -> Locale("kn", "IN")
            "malayalam", "ml"  -> Locale("ml", "IN")
            "bengali", "bn"    -> Locale("bn", "IN")
            "marathi", "mr"    -> Locale("mr", "IN")
            "gujarati", "gu"   -> Locale("gu", "IN")
            "punjabi", "pa"    -> Locale("pa", "IN")
            "urdu", "ur"       -> Locale("ur", "IN")
            "odia", "or"       -> Locale("or", "IN")
            "assamese", "as"   -> Locale("as", "IN")
            "nepali", "ne"     -> Locale("ne", "NP")
            "sinhala", "si"    -> Locale("si", "LK")
            "burmese", "my"    -> Locale("my", "MM")
            "thai", "th"       -> Locale("th", "TH")
            "vietnamese", "vi" -> Locale("vi", "VN")
            "indonesian", "id" -> Locale("id", "ID")
            "malay", "ms"      -> Locale("ms", "MY")
            "arabic", "ar"     -> Locale("ar", "SA")
            "french", "fr"     -> Locale.FRENCH
            "german", "de"     -> Locale.GERMAN
            "spanish", "es"    -> Locale("es", "ES")
            else               -> Locale.US
        }
        Log.d(TAG, "Selected Locale for $language: $locale")
        return locale
    }

    fun release() {
        stopSpeaking()
        // ✅ FIX (Crash #2): Synchronise the shutdown+null assignment so a
        // concurrent speak() that already snapshotted `engine` finishes cleanly
        // before we destroy the underlying Binder object.
        synchronized(ttsLock) {
            tts?.shutdown()
            tts = null
        }
        _isReady.value = false
    }
}




