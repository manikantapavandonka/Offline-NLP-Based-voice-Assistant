package com.example.offlinevoiceassistant.pipeline

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.model.*

import android.util.Log
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.URL
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

import com.example.offlinevoiceassistant.translation.MLKitTranslator
import com.example.offlinevoiceassistant.stt.WhisperEngine
import com.example.offlinevoiceassistant.tts.TTSManager
import com.example.offlinevoiceassistant.model.WhisperModelManager
import com.example.offlinevoiceassistant.BuildConfig

private const val TAG = "TranslationTest"

@Singleton
class TranslationTestManager @Inject constructor(
    val mlkit: MLKitTranslator,
    val whisper: WhisperEngine,
    val tts: TTSManager
) {

    private fun toMlkitCode(lang: String): String {
        return when(lang.lowercase()) {
            "english" -> "en"
            "telugu" -> "te"
            "hindi" -> "hi"
            "spanish" -> "es"
            else -> "en"
        }
    }

    /**
     * 🧠 STEP 1: Supported Translation Models Check
     */
    fun checkDownloadedModels() {
        Log.i(TAG, "🔍 Checking downloaded ML Kit models...")
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                if (models.isEmpty()) {
                    Log.w(TAG, "No models downloaded yet.")
                }
                for (model in models) {
                    Log.d(TAG, "✅ Model Ready: ${model.language}")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to fetch models: ${e.message}")
            }
    }

    /**
     * 🧠 STEP 2 & 8: Translation Engine Test with Timeout + Performance Log
     */
    suspend fun testTranslation(source: String, target: String, text: String): String {
        val start = System.currentTimeMillis()
        
        // Timeout protection for offline translations
        val result = try {
            withTimeout(5000L) {
                mlkit.translate(text, toMlkitCode(source), toMlkitCode(target))
            }
        } catch (e: Exception) {
            Log.e(TAG, "⏱ Translation Timeout (>3s) for '$text'")
            ""
        }
        
        val end = System.currentTimeMillis()
        val duration = end - start

        // 🧠 STEP 4: Quality Check Logic
        if (result.isEmpty()) {
            Log.e(TAG, "❌ Empty output for '$text'")
        } else if (result.length < 2) {
            Log.w(TAG, "⚠️ Short/Invalid translation for '$text': $result")
        } else if (result.equals(text, ignoreCase = true) && text.length > 3) {
            Log.w(TAG, "⚠️ Same word returned (possible ready fail): $result")
        } else {
            if (duration > 2000) {
                Log.w(TAG, "⏱ SLOW: ${duration}ms | Input: $text -> Output: $result")
            } else {
                Log.d(TAG, "🚀 Speed: ${duration}ms | Input: $text -> Output: $result")
            }
        }
        
        return result
    }

    /**
     * Helper check for ML Kit Models downloaded required by LiveTranslatorViewModel.
     */
    suspend fun modelsDownloaded(target: String): Boolean {
        // Only target language model is needed for ML Kit
        return mlkit.isModelDownloaded(toMlkitCode(target))
    }

    /**
     * 🧠 STEP 3 & 9: Multiple Languages Auto Test / Batch Testing
     */
    suspend fun runFullDiagnostics() {
        Log.i(TAG, "🏁 Starting FULL Translation Diagnostics...")
        
        val languagePairs = listOf(
            "English" to "Telugu",
            "Telugu" to "English",
            "English" to "Hindi",
            "Hindi" to "English",
            "English" to "Spanish"
        )

        val testSentences = listOf(
            "hello",
            "how are you",
            "good morning",
            "thank you",
            "alright",
            "okay",
            "fine"
        )

        var totalSuccess = 0
        var totalTests = 0

        for (pair in languagePairs) {
            val (src, tgt) = pair
            Log.d(TAG, "--- Testing Pair: $src -> $tgt ---")
            
            // Check if models are actually there
            if (!mlkit.isModelDownloaded(src) || !mlkit.isModelDownloaded(tgt)) {
                Log.w(TAG, "Skipping $src->$tgt: Models not downloaded.")
                continue
            }

            for (sentence in testSentences) {
                totalTests++
                val result = testTranslation(src, tgt, sentence)
                if (result.isNotEmpty() && !result.equals(sentence, ignoreCase = true)) {
                    totalSuccess++
                }
                if (BuildConfig.DEBUG) delay(500) // 🧠 Artificial delay for diagnostic visibility
            }
        }

        val accuracy = if (totalTests > 0) (totalSuccess.toFloat() / totalTests * 100).toInt() else 0
        Log.i(TAG, "📊 Diagnostic Report: Accuracy ~$accuracy% ($totalSuccess/$totalTests passed)")
    }

    /**
     * 🧠 STEP 6: Continuous Translation Simulation (Real Voice style)
     */
    suspend fun simulateConversation(source: String, target: String) {
        val voiceInputs = listOf(
            "hello",
            "how are you",
            "where are you",
            "i am fine",
            "let's go outside",
            "it's a sunny day"
        )

        Log.i(TAG, "🔄 Simulating continuous translation for $source -> $target")
        for (voice in voiceInputs) {
            testTranslation(source, target, voice)
            if (BuildConfig.DEBUG) delay(1500) // Wait for user to "speak" next
        }
    }

    /**
     * 🧠 STEP 1: Whisper STT Model Check
     */
    suspend fun testWhisperLoading(modelPath: String): Boolean {
        Log.i(TAG, "🔍 Whisper Engine Loading check: $modelPath")
        val file = File(modelPath)
        if (!file.exists()) {
            Log.e(TAG, "❌ Model File missing at: $modelPath")
            return false
        }
        
        if (whisper.isInitialized()) {
            Log.i(TAG, "Whisper already initialized")
            return true
        }

        Log.d(TAG, "Model size: ${file.length() / (1024 * 1024)} MB")
        val result = whisper.init(modelPath)
        if (result == 0) {
            Log.i(TAG, "✅ Whisper Model Loaded Successfully")
            return true
        } else {
            Log.e(TAG, "❌ Failed to load Whisper model: code $result")
            return false
        }
    }

    /**
     * 🧠 STEP 2 & 4: Whisper Real Audio (Synthetic Speech Tone) Check
     */
    suspend fun testWhisperInference() {
        Log.i(TAG, "🔍 Testing Whisper inference with synthetic tone...")
        
        // Use a 440Hz synthetic tone to simulate basic audio signal
        val buffer = ShortArray(16000)
        for (i in buffer.indices) {
            buffer[i] = (kotlin.math.sin(2.0 * Math.PI * 440 * i / 16000) * 3000).toInt().toShort()
        }
        
        val result = whisper.transcribe(buffer, "en").text
        Log.d("WHISPER_TEST", "STT Output for tone: '$result'")
        Log.i(TAG, "✅ Whisper Inference check complete")
    }

    /**
     * 🧠 STEP 3: TTS Code Test
     */
    fun testTTS(text: String = "మీరు ఎలా ఉన్నారు", language: String = "Telugu") {
        Log.i(TAG, "🔊 Testing TTS Output: '$text' in $language")
        tts.stopSpeaking()
        tts.speak(text, language)
    }

    /**
     * 🧠 STEP 7: Real End-to-End Pipeline Diagnostic
     * Real Audio -> Whisper -> ML Kit -> TTS
     */
    suspend fun testRealPipeline(audio: ShortArray, sourceLang: String = "English", targetLang: String = "Telugu") {
        Log.i(TAG, "🚀 Starting Real Pipeline Test...")
        val whisperLang = when(sourceLang.lowercase()) {
            "english" -> "en"
            "telugu" -> "te"
            "hindi" -> "hi"
            "spanish" -> "es"
            else -> "en"
        }
        
        val startSTT = System.currentTimeMillis()
        val sttResult = whisper.transcribe(audio, whisperLang).text
        Log.d("PIPELINE", "1. STT: $sttResult (latency=${System.currentTimeMillis() - startSTT}ms)")
        
        if (sttResult.isNotBlank()) {
            val translation = mlkit.translate(sttResult, sourceLang, targetLang)
            Log.d("PIPELINE", "2. Translation: $translation")
            
            Log.d("PIPELINE", "3. TTS Speaking...")
            tts.speak(translation, targetLang)
        } else {
            Log.w(TAG, "Pipeline Stopped: No speech recognized.")
        }
    }

    /**
     * Diagnostic placeholder for mocked tests
     */
    suspend fun runFullPipelineTest(
        testInputText: String = "Hello how are you",
        sourceLang: String = "English",
        targetLang: String = "Telugu"
    ) {
        Log.i(TAG, "🚀 Starting Full Pipeline Test: '$testInputText' ($sourceLang -> $targetLang)")
        val start = System.currentTimeMillis()

        // 1. Mock STT output
        Log.d("PIPELINE", "STT Output: $testInputText")
        
        val translation = mlkit.translate(testInputText, toMlkitCode(sourceLang), toMlkitCode(targetLang))
        Log.d("PIPELINE", "Translation: $translation")
        
        // 3. Real TTS
        Log.d("PIPELINE", "TTS Speaking")
        tts.stopSpeaking()
        tts.speak(translation, targetLang)

        val end = System.currentTimeMillis()
        Log.d("PERF", "Total time: ${end - start} ms")
    }

    /**
     * 🧠 STEP 5: Safe Model Download (Uses .tmp to prevent corruption)
     */
    suspend fun downloadWhisperModel(modelUrl: String, destFile: File): Boolean {
        var success = false
        var retries = 0
        val maxRetries = 3
        
        val tempFile = File(destFile.absolutePath + ".tmp")

        while (!success && retries < maxRetries) {
            retries++
            try {
                Log.d("WhisperDownload", "Attempt $retries: Downloading model to .tmp")
                val connection = URL(modelUrl).openConnection()
                connection.connectTimeout = 15000
                connection.readTimeout = 30000

                connection.getInputStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                if (tempFile.exists() && tempFile.length() > 50 * 1024 * 1024) { // sanity check >50MB
                    if (tempFile.renameTo(destFile)) {
                        Log.i("WhisperDownload", "Download complete & Renamed: ${destFile.length() / (1024*1024)} MB")
                        success = true
                    } else {
                        Log.e("WhisperDownload", "Failed to rename temp file.")
                    }
                } else {
                    Log.w("WhisperDownload", "Downloaded file too small, retrying...")
                }
            } catch (e: Exception) {
                Log.e("WhisperDownload", "Download failed: ${e.message}, retrying...")
            } finally {
                if (!success && tempFile.exists()) tempFile.delete()
            }
        }
        return success
    }

    fun extractWhisperModel(file: File, destDir: File): Boolean {
        try {
            if (!file.exists() || file.length() == 0L) return false
            destDir.mkdirs()

            if (file.extension.lowercase() == "zip") {
                ZipInputStream(file.inputStream()).use { zipInput ->
                    var entry = zipInput.nextEntry
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        if (entry.isDirectory) outFile.mkdirs()
                        else {
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { output ->
                                zipInput.copyTo(output)
                            }
                        }
                        zipInput.closeEntry()
                        entry = zipInput.nextEntry
                    }
                }
            } else if (file.extension == "bin") {
                val outFile = File(destDir, WhisperModelManager.MODEL_NAME)
                file.copyTo(outFile, overwrite = true)
            }

            Log.i("WhisperDownload", "Extraction complete ✓")
            return true
        } catch (e: Exception) {
            Log.e("WhisperDownload", "Extraction failed: ${e.message}")
            return false
        }
    }

    suspend fun testWhisperDownloadFlow(modelUrl: String) {
        val context = mlkit.getContext()
        val modelFile = File(context.filesDir, "whisper_diagnostic_test.zip")
        val destDir = File(context.filesDir, "whisper_test_model")

        val downloaded = downloadWhisperModel(modelUrl, modelFile)
        if (!downloaded) {
            Log.e("WhisperTest", "❌ Download failed after retries")
            return
        }

        val extracted = extractWhisperModel(modelFile, destDir)
        if (!extracted) {
            Log.e("WhisperTest", "❌ Extraction failed")
            return
        }

        val finalModelFile: File? = if (File(destDir.absolutePath, WhisperModelManager.MODEL_NAME).exists()) {
             File(destDir.absolutePath, WhisperModelManager.MODEL_NAME)
        } else {
             val files: Array<File>? = destDir.listFiles()
             files?.find { file -> file.extension == "bin" }
        }

        if (finalModelFile == null) {
            Log.e("WhisperTest", "❌ No .bin file found in extracted directory")
            return
        }

        val loadResult = whisper.init(finalModelFile.absolutePath)
        if (loadResult == 0) Log.i("WhisperTest", "✅ Model loaded successfully")
        else Log.e("WhisperTest", "❌ Model failed to load, code=$loadResult")
    }
}




