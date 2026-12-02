# OfflineVoiceAssistant — Complete Project Details

> **App name:** Offline Voice Assistant (TalkyTranslate)  
> **Package:** `com.example.offlinevoiceassistant`  
> **Language:** Kotlin · Jetpack Compose · Hilt DI · Room · Coroutines/Flow  
> **minSdk:** 26 · **compileSdk:** 34 · **versionName:** 1.0.1

---

## 1 · Project Overview

A fully **offline-capable** Android voice translation app that:

1. Records microphone audio via `AudioCaptureManager` (16 kHz, PCM-16).
2. Detects speech endpoints with `VoiceActivityDetector` + `SpeechEndpointDetector`.
3. Runs **Whisper.cpp** (GGML Q5_1 quantised base model, ~57 MB) on-device for STT.
4. Translates with **Google ML Kit** (offline models, downloaded at first run) via `MLKitTranslator`.
5. Speaks back the translation via Android `TextToSpeech` through `TTSManager`.

Supports **one-way** and **two-way** (bidirectional) real-time conversation translation across 24 languages including Telugu, Hindi, English, Spanish, and more.

---

## 2 · Tech Stack & Key Dependencies

| Area | Library |
|------|---------|
| UI | Jetpack Compose + Material 3, Accompanist Permissions |
| DI | Hilt 2.50 (kapt) |
| Persistence | Room 2.6.1 (WAL mode) |
| STT Engine | whisper-jni 1.7.1 (whisper.cpp JNI bindings) |
| Translation | Google ML Kit `translate:17.0.3` + `language-id:17.0.6` |
| TTS | Android `TextToSpeech` (Google TTS engine preferred) |
| Download | OkHttp 4.12.0 (resume-capable, Range requests) |
| Navigation | Jetpack Navigation Compose 2.7.7 |
| Background | WorkManager 2.9.0 |
| Splash | Core Splashscreen 1.0.1 |

---

## 3 · Project Structure

```
app/src/main/java/com/example/offlinevoiceassistant/
├── MainActivity.kt                   # Entry point, bottom-nav, permission
├── OfflineVoiceAssistantApp.kt       # @HiltAndroidApp, global crash handler
│
├── audio/
│   ├── AudioCaptureManager.kt        # Mic recording, VAD, amplitude
│   ├── AudioRoutingModels.kt         # AudioMode / AudioSource enums
│   ├── AudioStreamRecorder.kt        # Interface + Impl for stream recording
│   └── MicAudioSource.kt             # Low-level mic source
│
├── data/
│   ├── AppDatabase.kt                # Room DB (v4, WAL mode)
│   ├── DAOs.kt                       # SessionDao, EntryDao
│   ├── DownloadRepository.kt         # OkHttp file downloader w/ resume + progress
│   ├── Entities.kt                   # SessionEntity, EntryEntity
│   ├── PreferencesManager.kt         # SharedPreferences wrapper
│   └── SessionRepository.kt         # Domain↔DB mapper + TM store
│
├── di/
│   ├── BackendModule.kt              # Hilt bindings: TranslationBackend, AudioStreamRecorder
│   └── DatabaseModule.kt            # DB, DAOs, RollingAudioBuffer providers
│
├── domain/
│   └── VoiceActivityDetector.kt     # Energy-based VAD (RMS > 1800)
│
├── model/
│   ├── LanguageModel.kt              # Data class + ModelType enum
│   ├── MasterDownloadManager.kt      # Orchestrates Whisper + ML Kit downloads
│   ├── ModelDownloadManager.kt       # Whisper download pipeline (retry, resume, extract)
│   ├── ModelManager.kt               # Model lifecycle, health check, SHA256 verify
│   └── WhisperModelManager.kt        # Model file paths, validation, cleanup
│
├── pipeline/
│   ├── ConversationManager.kt        # Two-way turn tracking (SIDE_A / SIDE_B)
│   ├── LiveTranslationPipeline.kt    # Live pipeline (streaming)
│   ├── LiveTranslatorEngine.kt       # Core live translator
│   ├── LowLatencyPartialPipeline.kt  # Low-latency partial results
│   ├── OneWayTranslationPipeline.kt  # One-way pipeline
│   ├── OneWayViewModel.kt            # ViewModel for one-way mode
│   ├── ProgressiveTranslationPipeline.kt
│   ├── RealtimeTranslationPipeline.kt
│   ├── SentenceBuffer.kt             # Accumulates sentences
│   ├── SessionManager.kt             # Session lifecycle
│   ├── SessionState.kt               # Sealed class: Idle/Listening/Processing…
│   ├── SpeechTranslationPipeline.kt
│   ├── StreamingSpeechProcessor.kt
│   ├── StreamingWhisperProcessor.kt  # Streaming Whisper wrapper
│   ├── TranscriptStabilizer.kt       # Dedup & stabilise partial transcripts
│   ├── TranslationBackend.kt         # Interface (all state flows + actions)
│   ├── TranslationBackendImpl.kt     # ★ Main Reactive Pipeline implementation (Unified Event Flow)
│   ├── TranslationPipelineManager.kt
│   ├── TranslationService.kt         # Foreground Service (mic type)
│   └── TranslationTestManager.kt     # Diagnostics + unit tests
│
├── stt/
│   ├── OneWaySTT.kt                  # STT for one-way mode
│   ├── RollingAudioBuffer.kt         # Lock-free sliding audio window
│   ├── SpeechEndpointDetector.kt     # VAD-style endpoint detection (100ms frames)
│   ├── StreamingAudioWindow.kt       # Windowed streaming audio
│   ├── StreamingSpeechRecognizer.kt
│   ├── TextDeduplicator.kt           # Remove streaming STT duplicates
│   ├── WhisperContextMemory.kt       # Multi-sentence context prompt builder
│   └── WhisperEngine.kt             # ★ Full whisper-jni wrapper (647 lines)
│
├── translation/
│   ├── MLKitTranslator.kt            # ★ ML Kit offline translation + download (604 lines)
│   └── TranslatorEngine.kt          # TM lookup → ML Kit wrapper + phrasebook
│
├── tts/
│   ├── SpeechOutputManager.kt        # Higher-level TTS facade
│   └── TTSManager.kt                 # ★ Full TTS engine (683 lines) — voice selection, audio focus
│
└── ui/
    ├── AppIcons.kt
    ├── HistoryScreen.kt + HistoryViewModel.kt
    ├── HomeScreen.kt
    ├── LanguageUtils.kt
    ├── LanguagesScreen.kt + LanguagesViewModel.kt
    ├── LiveTranslatorScreen.kt + LiveTranslatorViewModel.kt
    ├── LiveWaveform.kt
    ├── LowLatencyOneWayScreen.kt
    ├── MainViewModel.kt              # ★ Root ViewModel (763 lines)
    ├── NavGraph.kt
    ├── OneWayTranslationPage.kt + OneWayTranslationScreen.kt
    ├── ProgressiveTranslationScreen.kt
    ├── Screen.kt
    ├── SessionDetailScreen.kt
    ├── SettingsScreen.kt
    ├── SharedComponents.kt
    ├── TranslateScreen.kt + TranslationScreen.kt
    ├── UIExtensions.kt
    ├── UIModels.kt                   # All UI data classes & enums
    ├── components/
    │   ├── DownloadViewModel.kt
    │   ├── ModelDownloadButton.kt
    │   └── ModelDownloadViewModel.kt
    ├── modifiers/
    │   ├── AnimatedBackground.kt
    │   └── AnimatedBorder.kt
    └── theme/
        ├── Color.kt
        ├── Theme.kt
        └── Type.kt
```

---

## 4 · Architecture & Data Flow

```mermaid
flowchart TD
    Mic["🎤 Mic (16kHz PCM-16)"]
    ACM["AudioCaptureManager\n(VOICE_COMMUNICATION + Bluetooth SCO)"]
    WSS["WhisperStreamingService\n(Reactive Event Stream)"]
    WE["WhisperEngine\n(Native JNI, FloatArray Support)"]
    TR["TranslatorEngine\n(Any-to-Any English Pivot)"]
    TEL["TeluguNlpEngine\n(Native Grammar Fix)"]
    TTS["TTSManager\n(Android TTS, Bluetooth Routing)"]
    TBI["TranslationBackendImpl\n(Reactive Bridge)"]
    UI["Jetpack Compose UI\n(Sub-200ms Update Flow)"]

    Mic --> ACM
    ACM --> |"Reactive Chunk Stream"| WSS
    WSS --> |"Buffered Audio"| WE
    WE --> |"TranscriptionEvent (Partial/Final)"| TBI
    TBI --> |"Translation Request"| TR
    TR --> TEL
    TEL --> |"Finalized Result"| TTS
    TTS --> |"Audio Feedback"| UI
    TBI --> |"UI State Updates"| UI
```

---

## 5 · Build Configuration

### `settings.gradle.kts`
```kotlin
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "OfflineVoiceAssistant"
include(":app")
```

### `build.gradle.kts` (root)
```kotlin
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
    id("com.google.dagger.hilt.android") version "2.50" apply false
    id("com.google.devtools.ksp") version "1.9.22-1.0.17" apply false
}
```

### `app/build.gradle.kts` (key highlights)
```kotlin
android {
    namespace = "com.example.offlinevoiceassistant"
    compileSdk = 34
    ndkVersion = "25.1.8937393"
    defaultConfig {
        applicationId = "com.example.offlinevoiceassistant"
        minSdk = 26; targetSdk = 34
        versionCode = 2; versionName = "1.0.1"
        // Whisper model URL (Q5_1 quantised base)
        buildConfigField("String", "WHISPER_MODEL_URL",
          "\"https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin\"")
        ndk { abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a")) }
    }
    buildTypes {
        release {
            isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; isCoreLibraryDesugaringEnabled = true }
    kotlinOptions { jvmTarget = "17"; allWarningsAsErrors = true }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.8" }
    packaging {
        jniLibs {
            useLegacyPackaging = true   // mmap .so files
            pickFirsts.add("lib/**/libc++_shared.so")
            pickFirsts.add("lib/**/libwhisperjni.so")
            pickFirsts.add("lib/**/libwhisper.so")
            pickFirsts.add("lib/**/libggml.so")
        }
    }
}
dependencies {
    // Compose BOM + Material3 + Navigation + Icons
    implementation(platform("androidx.compose:compose-bom:2024.04.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.compose.material:material-icons-extended")
    // Lifecycle + ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-process:2.7.0")
    // Hilt
    implementation("com.google.dagger:hilt-android:2.50")
    kapt("com.google.dagger:hilt-compiler:2.50")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    // ML Kit
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    // Whisper STT
    implementation("io.github.givimad:whisper-jni:1.7.1")
    implementation("com.getkeepsafe.relinker:relinker:1.4.5")
    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Misc
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("com.google.accompanist:accompanist-permissions:0.34.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.0.4")
}
```

---

## 6 · AndroidManifest.xml

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />
<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />

<application android:name=".OfflineVoiceAssistantApp" ...>
    <activity android:name=".MainActivity" android:exported="true" />
    <service android:name=".pipeline.TranslationService"
             android:foregroundServiceType="microphone" />
</application>
```

---

## 7 · Core Source Files

### 7.1 `OfflineVoiceAssistantApp.kt`
```kotlin
@HiltAndroidApp
class OfflineVoiceAssistantApp : Application() {
    @Inject lateinit var modelManager: ModelManager

    override fun onCreate() {
        super.onCreate()
        // Global crash logger
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("GLOBAL_CRASH", "App crashed on thread: ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }
        createNotificationChannel()
        // Instant-start: preload model in background
        modelManager.initialize()
    }
    private fun createNotificationChannel() { /* IMPORTANCE_LOW channel for downloads */ }
}
```

---

### 7.2 `audio/AudioCaptureManager.kt` — key constants
| Constant | Value | Purpose |
|----------|-------|---------|
| `SAMPLE_RATE` | 16 000 Hz | Whisper requirement |
| `MICRO_CHUNK_MS` | 20 ms | Tight read loop |
| `MAX_SPEECH_SAMPLES` | 96 000 (6 s) | Buffer cap |
| `MIN_SPEECH_SAMPLES` | 4 000 (250 ms) | Short phrase floor |
| `SILENCE_THRESHOLD_FRAMES` | 6 × 80ms = 480ms | End-of-speech |

- Uses `VOICE_COMMUNICATION` audio source (OEM-compatible Bluetooth routing).
- Attaches hardware `NoiseSuppressor`, `AcousticEchoCanceler`, `AutomaticGainControl`.
- Dedicated `HandlerThread` at `THREAD_PRIORITY_URGENT_AUDIO`.
- Self-healing: restarts after `ERROR_INVALID_OPERATION` or 600ms of silent reads.
- Exposes `amplitude: StateFlow<Float>` (peak + exponential smooth, 2.5× gain).

---

### 7.3 `domain/VoiceActivityDetector.kt`
```kotlin
@Singleton
class VoiceActivityDetector @Inject constructor() {
    private val _isUserSpeaking = MutableStateFlow(false)
    val isUserSpeaking = _isUserSpeaking.asStateFlow()

    fun isSpeech(audioData: ShortArray, length: Int): Boolean {
        var sum = 0.0
        for (i in 0 until length) { val s = audioData[i].toDouble(); sum += s * s }
        val rms = sqrt(sum / length)
        val speechDetected = rms > 1800.0   // tunable threshold
        _isUserSpeaking.value = speechDetected
        return speechDetected
    }
    fun reset() { _isUserSpeaking.value = false }
}
```

---

### 7.4 `stt/RollingAudioBuffer.kt`
- Lock-free deque of `ShortArray` chunks.
- `windowSize` = 480 000 samples (30 s @ 16 kHz).
- `push()` appends chunk, prunes oldest when over window.
- `getWindow()` returns a flat copy of all stored samples.
- `totalSamplesPushed` counter drives the pipeline stride check.

---

### 7.5 `stt/SpeechEndpointDetector.kt`
- Processes 100ms frames (1 600 samples).
- RMS threshold: 1 500 → silence / ≥ 1 500 → speech.
- `silenceThreshold = 8` frames = **800 ms** of silence = sentence boundary.
- `isDeadSilence(30)` → 3 seconds of silence → clear buffer.

---

### 7.6 `stt/WhisperEngine.kt` — highlights
- Loads `libwhisperjni.so` via 4 fallback strategies: System.loadLibrary → ReLinker → nativeDir scan → APK extraction.
- `init(modelPath)`: thread-safe under `inferenceMutex`, releases old context first.
- `transcribe()` runs on a **dedicated** `THREAD_PRIORITY_URGENT_AUDIO` dispatcher.
- Params: `nThreads=4`, `beamSize=1`, `bestOf=1`, `speedUp=true`, `translate=false`.
- `warmup()`: 2 silent 1-second passes to pre-heat the inference pipeline.
- Implements `ComponentCallbacks2` — releases context on `onLowMemory`.

**WhisperFullParams key values:**
| Param | Value | Reason |
|-------|-------|--------|
| `nThreads` | 4 | Exploit big cores, RTF < 1.0 |
| `beamSize` | 1 | Maximum speed |
| `bestOf` | 1 | Maximum speed |
| `noContext` | true | Prevent cumulative hallucinations |
| `suppressBlank` | true | Clean output |
| `translate` | false | **MUST** be false — do not force-translate to English |
| `temperature` | 0f | Greedy decoding |
| `maxTokens` | 128 | Prevent word cropping |

---

### 7.7 `model/ModelManager.kt` — Whisper lifecycle
```
initialize()
  └── cleanupTemp()                  ← remove leftover .download files
  └── audioCapture.prepare()        ← warm up mic
  └── if (model valid) verifyModelHealth(silent=true)
        └── whisperEngine.init(modelPath)
        └── mlkit.preWarmLanguage("English", "Telugu")
        └── whisperEngine.warmup()

downloadModel()
  ├── network check
  ├── storage check (>120MB)
  ├── modelDownloadManager.downloadModel(url)
  │     ├── OkHttp Range-resume download → .download temp file
  │     ├── Atomic rename .download → .bin
  │     └── Verify size > 10MB
  └── verifyModelHealth() → load engine → set isEngineReady=true
```

**ModelStatus enum:** `MISSING → DOWNLOADING → VERIFYING → READY / FAILED`

---

### 7.8 `pipeline/TranslationBackendImpl.kt` — Unified Reactive Pipeline

**Modern Event-Driven Architecture:**
1. **Reactive Lifecycle**: Subscribes to `WhisperStreamingService.events` (SharedFlow).
2. **Sub-200ms Response**: Directly processes partial transcripts for "live feel".
3. **Bluetooth Hardening**: Enforces `VOICE_COMMUNICATION` and Bluetooth SCO handshake via `AudioCaptureManager`.
4. **Any-Any Logic**: Enforces English-pivot (`te -> en -> hi`) for all non-English ML Kit model pairs.
5. **Native Telugu NLP**: Integrates the `TeluguNlpEngine` rules for natural colloquial speech.

**Transcription Event Logic:**
```
WHISPER EVENT (SharedFlow)
  ├── Partial -> Update UI Live Transcript -> Background Translation Preview
  └── Final -> Full Translation -> NLP Improvements -> TTS Feedback -> Save to DB
```

**TeluguNlpEngine** (inner class in `TranslationBackendImpl`):
- Strips leaked context prefixes.
- Converts 20+ Grandhika (bookish) Telugu forms to colloquial native forms.
- Substitutes loan-words (e.g., `కృతజ్ఞతలు` → `థాంక్స్`).

**Language support map (Whisper codes):**
en, es, te, hi, de, fr, it, pt, zh, ja, ko, ru, ar, nl, tr, vi, pl, id, th, mr, bn, ta, kn, gu

---

### 7.9 `translation/MLKitTranslator.kt` — key design decisions

| Design | Detail |
|--------|--------|
| Translator cache | `ConcurrentHashMap<"src_tgt", Translator>` |
| Translation cache | LRU `LinkedHashMap` (max 150 entries) |
| Any-to-Any pivot | Non-English pairs route via English: `te→hi = te→en→hi` |
| English always downloaded | Injected into every `downloadModelsSequentially()` call |
| `identifyLanguage` timeout | 500ms strict (prevents silent ML Kit hangs) |
| `downloadModelIfNeeded` timeout | 2 000ms strict (prevents pipeline boot stall) |
| Progress simulation | 5Hz updates with staged deceleration curve |

**Supported languages (24):** English, Spanish, Telugu, Hindi, German, French, Italian, Portuguese, Chinese, Japanese, Korean, Russian, Arabic, Dutch, Turkish, Vietnamese, Polish, Indonesian, Thai, Marathi, Bengali, Tamil, Kannada, Gujarati

---

### 7.10 `translation/TranslatorEngine.kt`

Layers on top of `MLKitTranslator`:
1. **Native Telugu override dictionary** — 20 hand-crafted EN→TE phrases (e.g., "how are you" → "ఎలా ఉన్నారు?") that beat ML Kit quality.
2. **Universal English normaliser** — idiom simplification ("whats up" → "how are you") to improve non-English ML Kit accuracy.
3. **Translation Memory (TM)** — `sessionRepository.findTranslation()` DB lookup before running ML Kit.
4. If new translation, auto-saves to TM via `saveTranslationToTM()`.

---

### 7.11 `tts/TTSManager.kt` — highlights

- Prefers **Google TTS** engine (`com.google.android.tts`), falls back to system default.
- **Voice selection** — 3-pass algorithm:
  - Pass 1: exact gender match (male/female by name heuristic)
  - Pass 2: neutral unclassified voice
  - Pass 3: pitch-only compensation fallback
- `voiceQualityScore()` prefers Neural/WaveNet/Studio voices.
- Bluetooth routing: switches `USAGE_VOICE_COMMUNICATION` + forces speakerphone on phone mode.
- `audioFocusRequest`: `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` — politely ducks other audio.
- Natural pauses: `, ` → `... ` and `. ` → `... ` for professional pacing.
- Thread-safe: all `tts` access inside `synchronized(ttsLock)`.

---

### 7.12 `data/` — Room Database

**DB name:** `offline_voice_assistant.db`  
**Version:** 4 (destructive migration in dev)  
**Journal mode:** WAL

#### Entities

| Table | PK | Key Columns |
|-------|----|-------------|
| `sessions` | `id: String` | name, startTime, type, sourceLanguage, targetLanguage, duration, translationCount, summary, isFavorite |
| `session_entries` | `id: String` | sessionId (FK CASCADE), timestamp, speaker, sourceText, translatedText, sourceLanguage, targetLanguage |

#### Special session: `GLOBAL_TM_SESSION`
Permanent session that acts as the translation memory store. All successful translations are upserted here for TM lookup.

#### DAOs
- `SessionDao`: CRUD + `pruneOldSessions(limit=100)` + `renameSession` + `setFavorite`
- `EntryDao`: insert + `pruneOldEntries(limit=5000)` + `searchEntries(query)` + `findTranslation(text, src, tgt)`

---

### 7.13 `data/DownloadRepository.kt` — OkHttp download pipeline

1. HEAD probe to resolve redirects (HuggingFace 302s).
2. `Range: bytes=N-` resume header if partial file exists.
3. Handles HTTP 416 (invalid range) → delete partial + retry.
4. 64KB buffer, per-percent progress callback.
5. `coroutineContext.ensureActive()` — cancellation-safe.

---

### 7.14 `di/` — Hilt Modules

#### `BackendModule` (abstract, `@Binds`)
- `TranslationBackend` → `TranslationBackendImpl`
- `AudioStreamRecorder` → `AudioStreamRecorderImpl`

#### `DatabaseModule` (`@Provides`)
- `AppDatabase` (singleton, WAL)
- `SessionDao`, `EntryDao`
- `RollingAudioBuffer(windowSize = 480_000)`

---

### 7.15 `ui/UIModels.kt` — UI state types

```kotlin
enum class BackendStatus  { IDLE, DOWNLOADED, LOADING, READY, RUNNING, ERROR }
enum class AppState       { IDLE, MODEL_READY, SESSION_RUNNING, SESSION_STOPPED, LOADING }
enum class ModelStatus    { MISSING, DOWNLOADING, VERIFYING, READY, FAILED }
enum class PackageStatus  { NOT_DOWNLOADED, DOWNLOADING, EXTRACTING, INSTALLED, READY, FAILED }
enum class ThemeMode      { LIGHT, DARK, SYSTEM }
enum class TtsVoice       { MALE, FEMALE }
enum class AudioMode      { UNDEFINED, SPEAKER, HEADPHONES, BLUETOOTH, DEVICE }

data class SystemHealth(
    val micOk, sttOk, whisperDownloaded, whisperVerified, whisperReady, translationOk, ttsOk, storageOk: Boolean
) { val isAllOk = mic: Boolean && sttOk: Boolean && whisperReady: Boolean && translationOk: Boolean && ttsOk: Boolean && storageOk: Boolean }

data class TranslationSession(val id: String, val name: String, val startTime: Long, val type: String, val sourceLanguage: String, val targetLanguage: String, val duration: Long, val translationCount: Int, val summary: String, val isFavorite: Boolean)
data class SessionEntry(val id: String, val sessionId: String, val timestamp: Long, val speaker: String, val sourceText: String, val translatedText: String, val sourceLanguage: String, val targetLanguage: String)
```

---

### 7.16 `ui/MainViewModel.kt` — state machine summary

| State Flow | Source |
|------------|--------|
| `whisperStatus` | `ModelManager.status` |
| `isModelDownloaded` | `PreferencesManager` + `ModelManager.status` |
| `isSourceReady`, `isTargetReady` | `MLKitTranslator.downloadedLanguages` |
| `isAllModelsReady` | `isModelDownloaded && isSourceReady && isTargetReady` |
| `appState` | `backend.status` × `isAllModelsReady` |
| `transcriptText`, `translatedText` | `TranslationBackend.transcript/translation` |
| `amplitude`, `waveformAmplitude` | `AudioCaptureManager.amplitude` |
| `isTtsSpeaking` | `TTSManager.isSpeaking` |
| `isListening` | `VoiceActivityDetector.isUserSpeaking` |

**Key actions:**
- `prepareAndStartSession(isTwoWay)` → toggles session
- `downloadWhisperModel()` → delegates to `ModelManager.downloadModel()`
- `setSourceLanguage()` / `setTargetLanguage()` / `swapLanguages()`
- `translateText()` / `translateTwoWayText()` — manual text translation
- `setThemeMode()` / `setSpeechRate()` / `setPitch()` / `setTtsVoice()` — settings
- `onTranslateInputChanged()` — live transliteration via `TransliterationEngine`

---

### 7.17 `pipeline/TranslationService.kt`

Foreground Service with `foregroundServiceType="microphone"`.  
Keeps microphone alive during background/minimised state.  
Android 14: starts with `FOREGROUND_SERVICE_TYPE_MICROPHONE` flag.  
Started by `TranslationBackendImpl.runSession()`, stopped on session end.

---

### 7.18 `pipeline/ConversationManager.kt`

Tracks which side is expected next in two-way mode.
```kotlin
data class Direction(val from: String, val to: String, val speaker: String)
// speaker = "SIDE_A" or "SIDE_B"
```
`resolveDirection(detectedLang)` compares `detectedLang` against `sideALang`/`sideBLang` ISO codes to auto-flip translation direction.

---

### 7.19 `pipeline/SessionState.kt`
```kotlin
sealed class SessionState {
    object Idle, Starting, Listening, Processing, Translating, Speaking, Stopped : SessionState()
    data class Error(val msg: String) : SessionState()
}
```

---

## 8 · Model File Details

| Property | Value |
|----------|-------|
| Model | `ggml-base-q5_1.bin` |
| Size | ~57 MB (expected ±5 MB) |
| Storage path | `context.filesDir/models/ggml-base-q5_1.bin` |
| Download URL | `https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin` |
| Valid check | File exists, `.bin` extension, size > 10 MB, no `.download` suffix |
| Warmup | 2 × 1s silent inference on first load |
| Memory | Loaded into RAM via `WhisperContext`; released on low-memory signal |

---

## 9 · Key Design Decisions & Notes

1. **No noise gate on raw audio stream** — Whisper is noise-robust; gating destroys whispers. VAD only informs the STT layer.
2. **Volume ducking via software** — During TTS playback, `audioCapture.onAudioChunk` silently drops chunks to `rollingBuffer` to prevent the translator from hearing its own output.
3. **English prompt forced disabled** — Passing an English `initialPrompt` to Whisper biases its hidden state and corrupts South-Indian language transcription (Telugu → Urdu-like garbage). Prompt is empty string.
4. **Transliteration** — `TransliterationEngine.transliterate()` provides romanised input for non-Latin scripts in the Translate tab.
5. **Database** — Uses destructive migration in dev (`fallbackToDestructiveMigration`). Must replace with `Migration` objects before production.
6. **SHA256 verification** — Currently bypassed (`prefs.saveWhisperHashVerified(true)`) to support different quantizations.
7. **`allWarningsAsErrors = true`** in kotlinOptions — all code must compile clean.
8. **Native loading** — 4-strategy fallback: System.loadLibrary → ReLinker → nativeDir scan → APK extraction. Ensures compatibility across OEMs.
9. **Two-way language detection** — ML Kit `identifyLanguage()` (500ms timeout) decides which direction to translate in real time.
10. **Session onboarding flow** — On first launch: permissions → check model → download popup (if missing) → routing popup.

---

## 10 · Screens / Navigation

| Route | Screen | Purpose |
|-------|---------|---------|
| `home` | `HomeScreen` | Main mic button, waveform, live transcript/translation |
| `translate` | `TranslateScreen` | Text input translation |
| `languages` | `LanguagesScreen` | Download ML Kit language models |
| `settings` | `SettingsScreen` | Theme, TTS voice, speed, pitch |
| `history/{sessionId}` | `SessionDetailScreen` | Replay session entries |
| `live_translator` | `LiveTranslatorScreen` | Streaming live mode |
| `one_way` | `OneWayTranslationScreen` | One-directional pipeline |
| `low_latency` | `LowLatencyOneWayScreen` | Ultra-low latency mode |
| `progressive` | `ProgressiveTranslationScreen` | Progressive pipeline |

Navigation uses `rememberNavController()` with a custom `FloatingNavigationBar` (4 tabs: Home, Translate, Languages, Settings).

---

*Generated from full source-code analysis — all 57+ Kotlin files across 9 packages.*

---

## 11 · Complete Source: `data/` Package

### `data/AppDatabase.kt`
```kotlin
@Database(entities = [SessionEntity::class, EntryEntity::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun entryDao(): EntryDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context).also { INSTANCE = it }
            }
        }

        private fun build(context: Context) = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "offline_voice_assistant.db"
        )
            .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)  // WAL for concurrent access
            .fallbackToDestructiveMigration()                  // TODO: replace with Migrations
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }
}
```

---

### `data/Entities.kt`
```kotlin
@Entity(tableName = "sessions", indices = [Index(value = ["startTime"])])
data class SessionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val startTime: Long,
    val type: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val duration: Long,
    val translationCount: Int,
    val summary: String?,
    val isFavorite: Boolean
)

@Entity(
    tableName = "session_entries",
    foreignKeys = [ForeignKey(
        entity = SessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index(value = ["sessionId", "timestamp"]),
        Index(value = ["sourceText", "sourceLanguage", "targetLanguage"])
    ]
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val timestamp: Long,
    val speaker: String,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val targetLanguage: String
)
```

---

### `data/DAOs.kt`
```kotlin
@Dao interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startTime DESC")
    fun getAllSessions(): Flow<List<SessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Delete suspend fun deleteSession(session: SessionEntity)

    @Query("UPDATE sessions SET name = :newName WHERE id = :id")
    suspend fun renameSession(id: String, newName: String)

    @Query("UPDATE sessions SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Delete suspend fun deleteAllSessions(sessions: List<SessionEntity>)

    @Query("DELETE FROM sessions") suspend fun clearAllHistory()

    // Prune keeping last :limit non-favourite sessions
    @Query("DELETE FROM sessions WHERE isFavorite = 0 AND id NOT IN (SELECT id FROM sessions ORDER BY startTime DESC LIMIT :limit)")
    suspend fun pruneOldSessions(limit: Int)
}

@Dao interface EntryDao {
    @Query("SELECT * FROM session_entries WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getEntriesForSession(sessionId: String): Flow<List<EntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: EntryEntity)

    @Query("DELETE FROM session_entries WHERE id NOT IN (SELECT id FROM session_entries ORDER BY timestamp DESC LIMIT :limit)")
    suspend fun pruneOldEntries(limit: Int)

    @Query("SELECT * FROM session_entries WHERE sourceText LIKE :query OR translatedText LIKE :query ORDER BY timestamp DESC")
    fun searchEntries(query: String): Flow<List<EntryEntity>>

    // Translation Memory lookup — returns the cached translatedText if present
    @Query("""
        SELECT translatedText FROM session_entries
        WHERE sourceText = :text AND sourceLanguage = :src AND targetLanguage = :tgt
        ORDER BY timestamp DESC LIMIT 1
    """)
    suspend fun findTranslation(text: String, src: String, tgt: String): String?
}
```

---

### `data/SessionRepository.kt` — key methods
```kotlin
@Singleton
class SessionRepository @Inject constructor(
    private val sessionDao: SessionDao,
    private val entryDao: EntryDao
) {
    // ─── Public API ────────────────────────────────────────────────────────
    fun getAllSessions(): Flow<List<TranslationSession>> =
        sessionDao.getAllSessions().map { it.map { e -> e.toDomain() } }

    suspend fun insertSession(session: TranslationSession) {
        sessionDao.insertSession(session.toEntity())
        sessionDao.pruneOldSessions(100)     // cap at 100 sessions
    }

    suspend fun insertEntry(entry: SessionEntry) {
        entryDao.insertEntry(entry.toEntity())
        entryDao.pruneOldEntries(5000)       // cap at 5000 entries
    }

    fun getEntriesForSession(sessionId: String): Flow<List<SessionEntry>> =
        entryDao.getEntriesForSession(sessionId).map { it.map { e -> e.toDomain() } }

    suspend fun findTranslation(text: String, src: String, tgt: String): String? =
        entryDao.findTranslation(text, src, tgt)

    // Translation Memory — saves every successful translation to GLOBAL_TM_SESSION
    suspend fun saveTranslationToTM(text: String, translation: String, src: String, tgt: String) {
        ensureGlobalSessionExists()
        entryDao.insertEntry(EntryEntity(
            id = UUID.randomUUID().toString(),
            sessionId = "GLOBAL_TM_SESSION",
            timestamp = System.currentTimeMillis(),
            speaker = "SYSTEM",
            sourceText = text, translatedText = translation,
            sourceLanguage = src, targetLanguage = tgt
        ))
    }

    private suspend fun ensureGlobalSessionExists() {
        sessionDao.insertSession(SessionEntity(
            id = "GLOBAL_TM_SESSION", name = "Translation Memory",
            startTime = 0, type = "SYSTEM",
            sourceLanguage = "Auto", targetLanguage = "Auto",
            duration = 0, translationCount = 0,
            summary = "Global repository for cached translations", isFavorite = true
        ))
    }

    suspend fun clearAllHistory() = sessionDao.clearAllHistory()
    suspend fun setFavorite(id: String, isFavorite: Boolean) = sessionDao.setFavorite(id, isFavorite)
    suspend fun renameSession(id: String, newName: String) = sessionDao.renameSession(id, newName)
    suspend fun deleteSession(session: TranslationSession) = sessionDao.deleteSession(session.toEntity())
}
```

---

### `data/PreferencesManager.kt`
```kotlin
// SharedPreferences file: "app_prefs"
// Keys and accessors:
KEY_THEME_MODE          → ThemeMode (default: SYSTEM)
KEY_SPEECH_RATE         → Float     (default: 1.0f)
KEY_PITCH               → Float     (default: 1.0f)
KEY_TTS_VOICE           → TtsVoice  (default: FEMALE)
KEY_WHISPER_READY       → Boolean   (default: false)
KEY_WHISPER_HASH        → String    (default: "unknown")
KEY_WHISPER_HASH_VERIFIED → Boolean (default: false)
KEY_TRANSLITERATION_MODE → Boolean  (default: true)
"mlkit_downloaded_langs" → Set<String> (ML Kit language codes)
```

---

## 12 · Complete Source: `di/` Package

### `di/BackendModule.kt`
```kotlin
@Module @InstallIn(SingletonComponent::class)
abstract class BackendModule {
    @Binds @Singleton
    abstract fun bindTranslationBackend(impl: TranslationBackendImpl): TranslationBackend

    @Binds @Singleton
    abstract fun bindAudioStreamRecorder(impl: AudioStreamRecorderImpl): AudioStreamRecorder
}
```

### `di/DatabaseModule.kt`
```kotlin
@Module @InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase = AppDatabase.get(context)

    @Provides fun provideSessionDao(db: AppDatabase): SessionDao = db.sessionDao()
    @Provides fun provideEntryDao(db: AppDatabase): EntryDao = db.entryDao()

    @Provides @Singleton
    fun provideRollingAudioBuffer(): RollingAudioBuffer =
        RollingAudioBuffer(windowSize = 480_000)  // 30 seconds @ 16kHz
}
```

---

## 13 · Complete Source: `model/` Package

### `model/WhisperModelManager.kt`
```kotlin
object WhisperModelManager {
    private const val MODELS_DIR = "models"
    const val MODEL_NAME = "ggml-base-q5_1.bin"
    private const val EXPECTED_SIZE = 57L * 1024 * 1024   // ~57 MB
    private const val SIZE_TOLERANCE = 5L * 1024 * 1024   // ±5 MB

    fun getModelDir(context: Context): File       // context.filesDir/models/
    fun getModelFile(context: Context): File      // .../models/ggml-base-q5_1.bin
    fun getModelPath(context: Context): String    // absolute path string

    fun sha256(file: File): String                // SHA-256 hex of file bytes

    fun hasValidChecksum(file: File): Boolean     // size > 10 MB (relaxed check)

    fun hasValidHeader(file: File): Boolean {     // first 4 bytes in {ggml,ggjt,ggla,GGUF,gguf}
        val magic = String(file.inputStream().read(4))
        return magic in listOf("ggml", "ggjt", "ggla", "GGUF", "gguf")
    }

    fun isModelValid(context: Context): Boolean {
        val file = getModelFile(context)
        if (!file.exists() || !file.isFile) return false
        if (!file.name.endsWith(".bin", ignoreCase = true)) return false
        if (file.name.endsWith(".download", ignoreCase = true)) return false
        return file.length() >= 10L * 1024 * 1024   // > 10 MB
    }

    fun requireModel(context: Context): File      // throws if not valid
    fun deleteModel(context: Context): Boolean    // deletes .bin file
    fun cleanupTemp(context: Context)             // deletes .download and .tmp files
}
```

---

### `model/ModelDownloadManager.kt` — download pipeline

**State flows exposed:**
| Flow | Type | Initial |
|------|------|---------|
| `downloadProgress` | `StateFlow<Int>` | 0 (percent) |
| `isDownloading` | `StateFlow<Boolean>` | false |
| `isExtracting` | `StateFlow<Boolean>` | false |
| `modelReady` | `StateFlow<Boolean>` | prefs value |
| `statusMessage` | `StateFlow<String>` | "" |
| `downloadSpeed` | `StateFlow<String>` | "" (e.g. "2.3 MB/s") |
| `remainingTime` | `StateFlow<String>` | "" (e.g. "45s remaining") |

**`downloadModel(url)` — full pipeline:**
```
1. Fast check: already ready + valid → return immediately
2. Compute temp = modelDir/ggml-base-q5_1.bin.download  (resume-capable)
3. Retry wrapper (max 3 attempts, 2s backoff):
     repository.downloadFile(url, tempFile) { percent → emit progress }
     + realtime speed/ETA calculation (resume-aware: only counts new bytes)
4. If ZIP URL: extract → atomic rename .tmp → .bin
   If BIN URL: atomic Files.move (.download → .bin)
5. Verify: isModelReady() [size > 10MB + WhisperModelManager.isModelValid()]
6. if ok → prefs.saveWhisperModelReady(true), emit status READY
   if not → delete all temp files, emit FAILED
```

**ZIP extraction features:**
- Path-traversal protection (canonical path check)
- Extracts `.bin` to a `.tmp` first, then atomic-renames to final path
- Deletes source zip on success

---

## 14 · Hilt Dependency Graph (Summary)

```
SingletonComponent
├── AppDatabase               (DatabaseModule)
│   ├── SessionDao
│   └── EntryDao
├── RollingAudioBuffer        (DatabaseModule)
├── PreferencesManager        (Hilt @Singleton)
├── SessionRepository         (Hilt @Singleton)
├── MLKitTranslator           (Hilt @Singleton)
├── TranslatorEngine          (Hilt @Singleton)  ← wraps MLKitTranslator + SessionRepository
├── WhisperEngine             (Hilt @Singleton)
├── ModelDownloadManager      (Hilt @Singleton)
├── ModelManager              (Hilt @Singleton)  ← orchestrates all model ops
├── AudioCaptureManager       (Hilt @Singleton)
├── VoiceActivityDetector     (Hilt @Singleton)
├── TTSManager                (Hilt @Singleton)
├── ConversationManager       (Hilt @Singleton)
├── TranslationBackend        (BackendModule @Binds → TranslationBackendImpl)
│   └── TranslationBackendImpl (Hilt @Singleton)
│       ← injects all of the above
└── AudioStreamRecorder       (BackendModule @Binds → AudioStreamRecorderImpl)

ActivityRetainedComponent
└── MainViewModel             (@HiltViewModel)
    ← injects TranslationBackend, ModelManager, ModelDownloadManager,
               MLKitTranslator, TTSManager, TranslationTestManager, PreferencesManager
```

---

## 15 · SharedPreferences Keys Reference

| Key | Type | Default | Description |
|-----|------|---------|-------------|
| `theme_mode` | String | `"SYSTEM"` | Light/Dark/System |
| `speech_rate` | Float | `1.0` | TTS speech rate multiplier |
| `pitch` | Float | `1.0` | TTS pitch multiplier |
| `tts_voice` | String | `"FEMALE"` | TTS voice gender |
| `whisper_ready` | Boolean | `false` | Whisper model downloaded + verified |
| `whisper_hash` | String | `"unknown"` | Expected SHA-256 (not enforced) |
| `whisper_hash_verified` | Boolean | `false` | Always set true (bypass hash check) |
| `mlkit_downloaded_langs` | Set\<String\> | `{}` | ML Kit language ISO codes |
| `transliteration_mode` | Boolean | `true` | Romanised input → script conversion |

---

*Documentation generated from complete source analysis — 60+ Kotlin files across 10+ packages. Last updated: 2026-03-24.*
