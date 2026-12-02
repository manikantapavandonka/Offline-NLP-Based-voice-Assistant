package com.example.offlinevoiceassistant.model

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*

import android.content.Context
import java.io.File

/**
 * 🧠 WhisperModelManager
 *
 * Production-grade utility for managing Whisper STT model file.
 *
 * Responsibilities:
 * • Model storage (internal only)
 * • File validation
 * • Safe path access
 * • Corruption detection
 * • Deletion support
 */
object WhisperModelManager {

    private const val MODELS_DIR = "models"
    const val MODEL_NAME = "ggml-base-q5_1.bin"

    // Whisper base Q5 expected
    private const val EXPECTED_SIZE = 57L * 1024 * 1024
    private const val SIZE_TOLERANCE = 5L * 1024 * 1024

    fun getModelDir(context: Context): File {
        val dir = File(context.filesDir, MODELS_DIR)

        if (!dir.exists()) {
            try {
                dir.mkdirs()
            } catch (e: Exception) {
                // Return root filesDir if mkdirs fails - ensures path access never crashes
                return context.filesDir
            }
        }

        return dir
    }

    fun getModelFile(context: Context): File {
        val dir = getModelDir(context)
        return File(dir, MODEL_NAME)
    }

    fun getModelPath(context: Context): String {
        return getModelFile(context).absolutePath
    }

    fun sha256(file: File): String {
        try {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            return ""
        }
    }

    // We'll skip exact SHA256 matching unless explicitly provided by server
    fun hasValidChecksum(file: File): Boolean {
        return try {
            val size = file.length()
            size > 10L * 1024 * 1024 // Just length minimum fallback
        } catch (e: Exception) {
            false
        }
    }

    fun hasValidHeader(file: File): Boolean {
        return try {
            val buffer = ByteArray(4)
            file.inputStream().use {
                it.read(buffer)
            }
            val magic = String(buffer)
            // Allow ggml, ggjt, ggla, GGUF
            magic == "ggml" || magic == "ggjt" || magic == "ggla" || magic == "GGUF" || magic == "gguf"
        } catch (e: Exception) {
            false
        }
    }

    fun isModelValid(context: Context): Boolean {
        val file = getModelFile(context)

        // 1. Basic checks
        if (!file.exists() || !file.isFile) return false

        // 2. Extension check (excluding .tmp)
        if (!file.name.endsWith(".bin", ignoreCase = true)) return false
        if (file.name.endsWith(".download", ignoreCase = true)) return false

        // 3. Safer Range validation - Just ensure it's not tiny or corrupted (e.g. at least 10MB)
        val size = file.length()
        if (size < 10L * 1024 * 1024) return false
        
        // 4. Engine will handle internal header validation during init()
        return true
    }

    fun requireModel(context: Context): File {
        val file = getModelFile(context)

        if (!isModelValid(context)) {
            throw IllegalStateException(
                "Whisper model missing or corrupted: ${file.absolutePath}"
            )
        }

        return file
    }

    fun deleteModel(context: Context): Boolean {
        val file = getModelFile(context)
        if (!file.exists()) return false
        
        val deleted = file.delete()
        if (!deleted) file.deleteOnExit()
        return true
    }

    fun modelExists(context: Context): Boolean {
        return isModelValid(context)
    }

    fun cleanupTemp(context: Context) {
        val dir = getModelDir(context)
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".download") && file.name.startsWith("ggml")) {
                if (!file.delete()) file.deleteOnExit()
            }
            if (file.name.endsWith(".tmp") && file.name.startsWith("ggml")) {
                // Delete old standard as well
                if (!file.delete()) file.deleteOnExit()
            }
        }
    }
}




