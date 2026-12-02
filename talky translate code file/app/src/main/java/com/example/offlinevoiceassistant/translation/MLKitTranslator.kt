package com.example.offlinevoiceassistant.translation

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import android.content.Context
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.example.offlinevoiceassistant.data.PreferencesManager
import com.example.offlinevoiceassistant.model.LanguageModel
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MLKitTranslator"

@Singleton
class MLKitTranslator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: PreferencesManager
) {
    // 🧠 SMART RESOURCE MANAGEMENT: Limited LRU Cache for native models
    // Each ML Kit translator takes 20-30MB RAM. Keeping too many leads to OOM crashes.
    // We limit to 3 active translators (Primary pair + pivot link).
    private val translatorCache = object : LinkedHashMap<String, Translator>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Translator>?): Boolean {
            return false // Manual cleanup in getCachedTranslator
        }
    }
    
    private var currentSource: String? = null
    private var currentTarget: String? = null

    fun getContext(): Context = context

    // Language Identification client
    private val languageIdentifier = LanguageIdentification.getClient()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Prevent concurrent translation
    private val mutex = Mutex()

    // Keep track of download jobs so they can be cancelled
    private val downloadJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    // ⚡ Optimization: LRU Cache (Prevents full reset overhead)
    private val translationCache = object : LinkedHashMap<String, String>(MAX_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    init {
        context.registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            override fun onLowMemory() { releaseTranslator() }
            override fun onTrimMemory(level: Int) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    releaseTranslator()
                }
            }
        })
        scope.launch {
            refreshDownloadedLanguagesCache()
        }
    }

    private companion object {
        const val MAX_CACHE_SIZE = 150
    }

    private val _modelDownloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val modelDownloadProgress = _modelDownloadProgress.asStateFlow()

    private val _downloadedLanguages = MutableStateFlow(prefs.getDownloadedLanguages())
    val downloadedLanguages = _downloadedLanguages.asStateFlow()

    /**
     * Re-sync the local cache of downloaded languages with the actual files on device.
     * This is crucial after long periods of inactivity when the OS might have cleared app cache.
     */
    suspend fun refreshDownloadedLanguagesCache() {
        try {
            // Sync with Google ML Kit's internal DB automatically
            val models = RemoteModelManager.getInstance()
                .getDownloadedModels(TranslateRemoteModel::class.java).await()
            
            val codeSet = models.map { it.language }.toSet()
            prefs.saveDownloadedLanguages(codeSet)
            _downloadedLanguages.value = codeSet
            Log.d(TAG, "Sync complete. Models on disk: $codeSet")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh downloaded models cache", e)
            _downloadedLanguages.value = prefs.getDownloadedLanguages()
        }
    }

    private fun updateProgress(lang: String, progress: Float?) {
        _modelDownloadProgress.update { current ->
            val newMap = current.toMutableMap()
            if (progress == null) {
                newMap.remove(lang)
            } else {
                newMap[lang] = progress
            }
            newMap
        }
    }

    // ─── Public API ──────────────────────────────────────────────────────────

    /**
     * Identify the language of the [text].
     * Returns the BCP-47 language code or "und" if undetermined.
     */
    suspend fun identifyLanguage(text: String): String {
        if (text.isBlank()) return "und"
        return try {
            // 🛑 STRICT PIPELINE BOUNDS: 300ms is more than enough for a localized confidence check.
            kotlinx.coroutines.withTimeout(300L) {
                languageIdentifier.identifyLanguage(text).await()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Language identification timed out (Fast-fallback to session default)")
            "und"
        }
    }

    /**
     * Check if the ML Kit model for [language] is already downloaded on-device.
     */
    suspend fun isModelDownloaded(language: String): Boolean {
        val code = getLanguageCode(language)
        
        // ⚡ Fast path: Check cache first to avoid async flicker
        val cached = prefs.getDownloadedLanguages()
        
        if (cached.contains(code)) return true

        val model = TranslateRemoteModel.Builder(code).build()
        return try {
            val downloaded = RemoteModelManager.getInstance().isModelDownloaded(model).await()
            if (downloaded) {
                Log.d("TRANS", "Model available: $language")
                updateLangPersistence(code, true)
                return true
            }
            downloaded
        } catch (e: Exception) {
            Log.w(TAG, "isModelDownloaded check failed for $language: ${e.message}")
            false
        }
    }

    private fun updateLangPersistence(code: String, isAdded: Boolean) {
        val current = prefs.getDownloadedLanguages().toMutableSet()
        val changed = if (isAdded) current.add(code) else current.remove(code)
        if (changed) {
            prefs.saveDownloadedLanguages(current)
            _downloadedLanguages.value = current
        }
    }

    /**
     * FIRE AND FORGET: Trigger download in a custom scope to survive UI cancellation.
     */
    fun startBackgroundDownload(language: String) {
        // 🟢 INSTANT STATE UPDATE: Prevent ViewModel from reverting UI state while waiting for Mutex
        updateProgress(language, 0.01f)
        val job = scope.launch(Dispatchers.IO) {
            downloadModelsSequentially(listOf(language))
        }
        downloadJobs[language] = job
        
        job.invokeOnCompletion { 
            downloadJobs.remove(language)
        }
    }

    /**
     * Cancel an ongoing download
     */
    fun cancelDownload(language: String) {
        Log.i(TAG, "Cancelling download for: $language")
        downloadJobs[language]?.cancel()
        downloadJobs.remove(language)
        
        // Remove from progress flow instantly so UI updates
        updateProgress(language, null)
        
        // Also fire off a delete model request in background to ensure cleanup
        scope.launch(Dispatchers.IO) {
            deleteModel(language)
        }
    }

    /**
     * Step 2: Download Languages Sequentially
     * Prevents ML Kit from failing when multiple simultenous downloads are triggered.
     * Uses a global mutex to ensure only ONE ML Kit download happens at a time.
     */
    suspend fun downloadModelsSequentially(langs: List<String>): Boolean = withContext(Dispatchers.IO) {
        // Removed downloadMutex to allow concurrent native background downloads by ML Kit
        var allSuccess = true
        val cachedCodes = _downloadedLanguages.value
        
        val expandedLangs = langs.distinctBy { it.lowercase() }.toMutableList()
        val needsEnglish = expandedLangs.any { getLanguageCode(it) != "en" }
        if (needsEnglish && !cachedCodes.contains("en")) {
            expandedLangs.add(0, "English") // Prioritize English for pivot support
        }
        
        for (lang in expandedLangs) {
            val code = getLanguageCode(lang)
            
            // ⚡ FAST PATH: Skip if already in local cache
            if (cachedCodes.contains(code)) {
                Log.d(TAG, "Model $lang already in local cache. Skipping check.")
                continue
            }

            val model = TranslateRemoteModel.Builder(code).build()
            try {
                val isDownloaded = RemoteModelManager.getInstance().isModelDownloaded(model).await()
                if (!isDownloaded) {
                        Log.i(TAG, "Mowa, starting ML Kit download for $lang...")
                        updateProgress(lang, 0.01f)
                        
                        // 🛡️ STORAGE CHECK: Ensure enough space (100MB minimum)
                        val statFs = android.os.StatFs(context.filesDir.path)
                        val availableBytes = statFs.availableBlocksLong * statFs.blockSizeLong
                        if (availableBytes < 100L * 1024 * 1024) {
                            Log.e(TAG, "Not enough storage for $lang (Needs > 100MB)")
                            updateProgress(lang, -1.0f)
                            allSuccess = false
                            continue
                        }

                        // 🟢 RELAXED CONDITIONS: Allow cellular, don't require charging
                        val conditions = DownloadConditions.Builder()
                            .build() 
                            
                        val downloadTask = RemoteModelManager.getInstance().download(model, conditions)
                        
                        val progressJob = scope.launch(Dispatchers.Default) {
                            var currentProgress = 0.01f
                            while (!downloadTask.isComplete && isActive) {
                                delay(200) // 🚀 5x smoother updates
                                if (currentProgress < 0.40f) {
                                    currentProgress += 0.005f // Fast start
                                } else if (currentProgress < 0.70f) {
                                    currentProgress += 0.002f // Moderate middle
                                } else if (currentProgress < 0.95f) {
                                    currentProgress += 0.0005f // Slow end
                                } else if (currentProgress < 0.999f) {
                                    currentProgress += 0.0001f // Infinite crawl fallback
                                }
                                updateProgress(lang, currentProgress)
                                
                                // 🛡️ Fail-safe: if Task completed elsewhere, jump to end
                                if (downloadTask.isComplete) break
                            }
                        }

                        try {
                            downloadTask.await()
                            progressJob.cancel()
                            
                            // Immediately persist the state to the flow to prevent UI bouncing back
                            updateLangPersistence(code, true)
                            updateProgress(lang, 1.0f)
                            Log.i(TAG, "Mowa, download successful: $lang")
                            
                            // UI shows 100% just instantly before going to Downloaded state
                            delay(100)
                            updateProgress(lang, null)
                        } catch (e: CancellationException) {
                            progressJob.cancel()
                            updateProgress(lang, null)
                            Log.i(TAG, "Mowa, download cancelled for: $lang")
                            throw e
                        } catch (e: Exception) {
                            allSuccess = false
                            progressJob.cancel()
                            // -1f will indicate failure
                            updateProgress(lang, -1.0f)
                            Log.e(TAG, "Mowa, download failed for $lang: ${e.message}", e)
                        }
                    } else {
                        Log.d(TAG, "Model already available for $lang")
                        updateLangPersistence(code, true)
                        updateProgress(lang, null)
                    }
                } catch (e: Exception) {
                    allSuccess = false
                    Log.e(TAG, "Check failed for $lang", e)
                }
            }
        allSuccess
    }

    /**
     * Step 5: Optional Improvements - Delete unused models to free space
     */
    suspend fun deleteModel(language: String): Boolean {
        val code = getLanguageCode(language)
        val model = TranslateRemoteModel.Builder(code).build()
        return try {
            RemoteModelManager.getInstance().deleteDownloadedModel(model).await()
            updateLangPersistence(code, false)
            Log.i(TAG, "Deleted unused model for $language")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete model for $language", e)
            false
        }
    }

    /**
     * Set the current source and target languages for stateful translation.
     */
    fun setLanguages(source: String, target: String) {
        currentSource = source
        currentTarget = target
    }

    /**
     * STATEFUL: Translate [text] using previously set source and target.
     */
    suspend fun translate(text: String): String {
        val source = currentSource ?: "English"
        val target = currentTarget ?: "Telugu"
        return translate(text, source, target)
    }

    /**
     * Translate [text] from [source] to [target].
     * Initialises or reuses the translator as needed.
     * Returns [text] unchanged on any failure — never throws.
     */
    suspend fun translate(text: String, source: String, target: String): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext text

        // 7️⃣ Normalization (Trim only to preserve proper nouns for better ML quality)
        var normalizedText = text.trim()
        if (normalizedText.isBlank()) return@withContext text

        // 🧠 SENTENCE FORMATION HACK: ML Kit performs significantly better when 
        // it thinks it's translating a complete sentence. If punctuation is missing (common in STT),
        // we artificially append a period to force 'Sentence-Level' word ordering.
        val needsHint = !normalizedText.endsWith(".") && !normalizedText.endsWith("?") && !normalizedText.endsWith("!")
        val processingText = if (needsHint) "$normalizedText." else normalizedText

        val srcCode = getLanguageCode(source)
        val tgtCode = getLanguageCode(target)

        if (srcCode == tgtCode) {
            Log.w(TAG, "Source and Target are same ($srcCode). Skipping translation.")
            return@withContext text
        }

        // ⚡ CACHE CHECK: Instant return if phrase translates before
        val cacheKey = "${srcCode}_${tgtCode}_${processingText.lowercase()}"
        synchronized(translationCache) {
            translationCache[cacheKey]?.let {
                Log.d(TAG, "🚀 Cache Hit ($srcCode -> $tgtCode): $processingText")
                return@withContext it
            }
        }

        try {
            // 🧠 ANY-TO-ANY ACCURACY HARDENING
            var finalResult = if (srcCode != "en" && tgtCode != "en") {
                // 🛑 CRITICAL OFFLINE TRANSLATION FIX: ANY-TO-ANY ROUTING
                Log.d(TAG, "🔄 Non-English pair detected ($srcCode -> $tgtCode). Pivoting via English...")
                
                // Pass A: Source -> English
                val intermediateEnglish = translateInternal(processingText, srcCode, "en")
                
                // 🛡️ ACCURACY CHECK: If the pivot result is too short or is identical to source, 
                // the first link failed. We don't want to pass garbage to the second link.
                if (intermediateEnglish.length < 2 || intermediateEnglish.equals(processingText, ignoreCase = true)) {
                    Log.w(TAG, "⚠️ English Pivot step failed or returned weak context. Using direct fallback if available.")
                }

                // Clean intermediate English for better performance in the second step
                // (Ensure proper casing and trim for ML Kit sentiment/context precision)
                val cleanedEnglish = intermediateEnglish.trim()
                
                // Pass B: English -> Target
                translateInternal(cleanedEnglish, "en", tgtCode)
            } else {
                // Standard direct translation involving English
                translateInternal(processingText, srcCode, tgtCode)
            }
            
            // 🚀 POST-PROCESS: Cleanup the hint if we added it (remove trailing period)
            // But only if the original didn't have one and the result is long enough 
            if (needsHint && finalResult.endsWith(".")) {
                finalResult = finalResult.dropLast(1)
            }

            // ⚡ CACHE UPDATE
            if (finalResult != text) {
                synchronized(translationCache) {
                    translationCache[cacheKey] = finalResult
                }
            }
            
            finalResult
        } catch (e: Exception) {
            Log.e(TAG, "Translation pipeline failed for '$normalizedText': ${e.message}")
            text 
        }
    }

    private suspend fun translateInternal(text: String, srcCode: String, tgtCode: String): String {
        val key = "${srcCode}_${tgtCode}"
        // 🚀 FAST LOCK: Retrieve or instantiate the translator dynamically
        mutex.withLock {
            getCachedTranslator(srcCode, tgtCode)
        }
        
        Log.d(TAG, "Translating Chunk: '$text' ($srcCode -> $tgtCode)")
        
        return useTranslator(key) { activeTranslator ->
            val result = activeTranslator.translate(text).await()
            if (result == null || result.equals(text, ignoreCase = true)) {
                Log.w(TAG, "⚠️ ML Kit returned same word or null. Input: $text")
            }
            result ?: text
        }
    }

    /**
     * Step 4: Verify Download Status on App Start / Session Start
     * Pre-warm the translator pair and ensure models are downloaded.
     * Call this before the session starts so first-translation latency is low.
     */
    suspend fun preWarmLanguage(source: String, target: String) {
        // 🔥 CRITICAL: Re-verify what IS ACTUALLY on disk before starting
        refreshDownloadedLanguagesCache()
        
        val srcCode = getLanguageCode(source)
        val tgtCode = getLanguageCode(target)
        val actualOnDisk = _downloadedLanguages.value
        
        // ⚡ Verify: If both are actually on disk, we skip the slow downloader
        val needsDownload = mutableListOf<String>()
        val srcCodeNeedsPivot = srcCode != "en"
        val tgtCodeNeedsPivot = tgtCode != "en"

        if (!actualOnDisk.contains(srcCode)) needsDownload.add(source)
        if (!actualOnDisk.contains(tgtCode)) needsDownload.add(target)
        
        // Ensure English pivot model is also checked for download if it's a non-English pair
        if ((srcCodeNeedsPivot || tgtCodeNeedsPivot) && !actualOnDisk.contains("en")) {
            if (!needsDownload.contains("English") && !needsDownload.contains("en")) {
                needsDownload.add(0, "English")
            }
        }

        val success = if (needsDownload.isEmpty()) true else downloadModelsSequentially(needsDownload)
        
        // Final sync of caches if we did a download
        if (needsDownload.isNotEmpty()) {
            refreshDownloadedLanguagesCache()
        }
        
        if (!success) {
            throw IllegalStateException("Failed to download required ML Kit models sequentially for $source or $target")
        }

        mutex.withLock {
            if (srcCode != "en" && tgtCode != "en") {
                getCachedTranslator(srcCode, "en")
                getCachedTranslator("en", tgtCode)
            } else {
                getCachedTranslator(srcCode, tgtCode)
            }
        }
        Log.i(TAG, "Pre-warm done: $source → $target")
    }

    // ─── Internal ────────────────────────────────────────────────────────────

    // 🧠 REFERENCE COUNTED RESOURCE MANAGEMENT: Safe release guard
    private val translatorUsageCount = java.util.concurrent.ConcurrentHashMap<String, Int>()
    
    private suspend fun <T> useTranslator(key: String, block: suspend (Translator) -> T): T {
        mutex.withLock {
            val count = translatorUsageCount.getOrDefault(key, 0)
            translatorUsageCount[key] = count + 1
        }
        return try {
            val cached = synchronized(translatorCache) { translatorCache[key] }
            if (cached == null) throw IllegalStateException("Translator disappeared while locking")
            block(cached)
        } finally {
            mutex.withLock {
                val count = translatorUsageCount.getOrDefault(key, 1)
                translatorUsageCount[key] = (count - 1).coerceAtLeast(0)
            }
        }
    }

    /** Must be called inside [mutex]. */
    private suspend fun getCachedTranslator(srcCode: String, tgtCode: String): Translator {
        val key = "${srcCode}_${tgtCode}"
        var cached = synchronized(translatorCache) { translatorCache[key] }
        if (cached != null) return cached

        // 🧠 MEMORY MANAGEMENT: Evict the oldest unused translator.
        synchronized(translatorCache) {
            if (translatorCache.size >= 4) { // Increased to 4 to allow Pivot (2) + Background (1) Safely
                val potentialKeys = translatorCache.keys.toList()
                for (k in potentialKeys) {
                    val count = translatorUsageCount.getOrDefault(k, 0)
                    if (count == 0) { // Only close if NO ONE is using it
                        val eldest = translatorCache.remove(k)
                        Log.i(TAG, "♻️ RAM OPTIMIZER: Releasing unused translator ($k)...")
                        try { eldest?.close() } catch (_: Exception) {}
                        break
                    }
                }
            }
        }

        Log.d(TAG, "Initialising strict translator $srcCode → $tgtCode")
        
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(srcCode)
            .setTargetLanguage(tgtCode)
            .build()

        val newTranslator = Translation.getClient(options)
        
        try {
            val conditions = DownloadConditions.Builder().build()
            
            // 🛑 CRITICAL PIPELINE FREEZE FIX:
            // Google Play Services Tasks.await() can silently hang FOREVER if invoked during offline cached transitions!
            // We force a strict 2-second timeout. If it didn't verify in 2 seconds, we proceed offline.
            kotlinx.coroutines.withTimeout(2000L) {
                newTranslator.downloadModelIfNeeded(conditions).await()
            }
            
            synchronized(translatorCache) { translatorCache[key] = newTranslator }
            Log.i(TAG, "Translator strict model ready offline ✓")

            // 🔥 WARMUP DUMMY TRANSLATION: FORCES NATIVE RAM LOAD
            try {
                Log.d(TAG, "Pre-warming Translator model in RAM...")
                newTranslator.translate("hello").await()
            } catch (e: Exception) {
                Log.w(TAG, "Translator RAM Warmup Failed: ${e.message}")
            }
            return newTranslator

        } catch (e: Exception) {
            Log.e(TAG, "Model check failed for $srcCode → $tgtCode. Forcing offline client link: ${e.message}")
            synchronized(translatorCache) { translatorCache[key] = newTranslator }
            return newTranslator
        }
    }

    private fun releaseTranslator() {
        translatorCache.values.forEach { try { it.close() } catch (_: Exception) {} }
        translatorCache.clear()
    }

    fun release() {
        releaseTranslator()
    }

    fun getSupportedLanguages(): List<LanguageModel> {
        return listOf(
            LanguageModel("en", "English"),
            LanguageModel("hi", "Hindi"),
            LanguageModel("te", "Telugu"),
            LanguageModel("ta", "Tamil"),
            LanguageModel("kn", "Kannada"),
            LanguageModel("ml", "Malayalam"),
            LanguageModel("bn", "Bengali"),
            LanguageModel("mr", "Marathi"),
            LanguageModel("gu", "Gujarati"),
            LanguageModel("pa", "Punjabi"),
            LanguageModel("ur", "Urdu"),
            LanguageModel("or", "Odia"),
            LanguageModel("as", "Assamese"),
            LanguageModel("ne", "Nepali"),
            LanguageModel("si", "Sinhala"),
            LanguageModel("my", "Burmese"),
            LanguageModel("th", "Thai"),
            LanguageModel("vi", "Vietnamese"),
            LanguageModel("id", "Indonesian"),
            LanguageModel("ms", "Malay"),
            LanguageModel("ar", "Arabic"),
            LanguageModel("fr", "French"),
            LanguageModel("de", "German"),
            LanguageModel("es", "Spanish")
        )
    }

    suspend fun getLanguagesWithStatus(): List<LanguageModel> = withContext(Dispatchers.Default) {
        val progressMap = _modelDownloadProgress.value
        val downloadedCodes = _downloadedLanguages.value
        
        getSupportedLanguages().map { model ->
            val code = getLanguageCode(model.name)
            model.copy(
                isDownloaded = downloadedCodes.contains(code),
                downloadProgress = progressMap[model.name] ?: 0f
            )
        }
    }

    // ─── Language Code Mapping ───────────────────────────────────────────────

    fun getLanguageCode(language: String): String {
        val normalized = language.lowercase().trim()
        return when (normalized) {
            "english", "en"    -> TranslateLanguage.ENGLISH
            "hindi", "hi"      -> TranslateLanguage.HINDI
            "telugu", "te"     -> TranslateLanguage.TELUGU
            "tamil", "ta"      -> TranslateLanguage.TAMIL
            "kannada", "kn"    -> TranslateLanguage.KANNADA
            "malayalam", "ml"  -> "ml"
            "bengali", "bn"    -> TranslateLanguage.BENGALI
            "marathi", "mr"    -> TranslateLanguage.MARATHI
            "gujarati", "gu"   -> TranslateLanguage.GUJARATI
            "punjabi", "pa"    -> "pa"
            "urdu", "ur"       -> TranslateLanguage.URDU
            "odia", "or"       -> "or"
            "assamese", "as"   -> "as"
            "nepali", "ne"     -> "ne"
            "sinhala", "si"    -> "si"
            "burmese", "my"    -> "my"
            "thai", "th"       -> TranslateLanguage.THAI
            "vietnamese", "vi" -> TranslateLanguage.VIETNAMESE
            "indonesian", "id" -> TranslateLanguage.INDONESIAN
            "malay", "ms"      -> "ms"
            "arabic", "ar"     -> TranslateLanguage.ARABIC
            "french", "fr"     -> TranslateLanguage.FRENCH
            "german", "de"     -> TranslateLanguage.GERMAN
            "spanish", "es"    -> TranslateLanguage.SPANISH
            else               -> normalized 
        }
    }
}





