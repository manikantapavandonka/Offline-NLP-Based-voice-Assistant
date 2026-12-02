package com.example.offlinevoiceassistant.model

import android.content.Context
import android.util.Log
import com.example.offlinevoiceassistant.data.DownloadRepository
import com.example.offlinevoiceassistant.data.PreferencesManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🏗️ ModelDownloadManager
 * 
 * Orchestrates the full model download pipeline: 
 * Download -> Extract -> Verify -> Notify.
 */
@Singleton
class ModelDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: DownloadRepository,
    private val prefs: PreferencesManager
) {
    private val TAG = "ModelDownloadManager"

    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading = _isDownloading.asStateFlow()

    private val _isExtracting = MutableStateFlow(false)
    val isExtracting = _isExtracting.asStateFlow()

    private val _modelReady = MutableStateFlow(prefs.isWhisperModelReady())
    val modelReady = _modelReady.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage = _statusMessage.asStateFlow()

    private val _downloadSpeed = MutableStateFlow("")
    val downloadSpeed = _downloadSpeed.asStateFlow()

    private val _remainingTime = MutableStateFlow("")
    val remainingTime = _remainingTime.asStateFlow()

    init {
        // 🔹 Check if model is already available on disk
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val exists = isDownloaded(WhisperModelManager.MODEL_NAME)
            _modelReady.value = exists
            if (exists) {
                _downloadProgress.value = 100
            }
        }
    }

    private val downloadMutex = Mutex()

    /**
     * Starts the ideal download pipeline.
     */
    suspend fun downloadModel(url: String) {
        downloadMutex.withLock {
            if (_isDownloading.value) return
            // 🟢 INSTANT UI FEEDBACK: Emit state immediately before any suspending IO
            _isDownloading.value = true
        }
        
        _modelReady.value = false
        _statusMessage.value = "Starting Download..."
        _downloadProgress.value = 0

        withContext(Dispatchers.IO) {
            // 🟢 1. FAST CHECK: If it claims to be ready, verify it
            if (prefs.isWhisperModelReady() && WhisperModelManager.isModelValid(context)) {
                _modelReady.value = true
                _isDownloading.value = false
                _downloadProgress.value = 100
                _statusMessage.value = "Ready"
                return@withContext
            }

        val modelDir = WhisperModelManager.getModelDir(context)
        val isZip = url.endsWith(".zip", ignoreCase = true)
        val modelName = WhisperModelManager.MODEL_NAME
        val tempFile = File(modelDir, if (isZip) "$modelName.zip.download" else "$modelName.download")

        // 🟢 2. RESUME SUPPORT: Do not delete tempFile if it exists!
        // We will rely on HTTP Range requests (206) to resume from where it left off.


        try {
            // 🔄 2. RETRY WRAPPER: Handle flaky connections
            var lastEmit = -1
            var success = false
            var lastError: Exception? = null
              val sessionStartSize = if (tempFile.exists()) tempFile.length() else 0L
            val startTime = System.currentTimeMillis()
            
            repeat(3) { attempt ->
                if (success) return@repeat
                
                try {
                    Log.d(TAG, "Download attempt ${attempt + 1} for $url")
                    repository.downloadFile(url, tempFile) { percent ->
                        // 🚀 3. PROGRESS THROTTLING: Smooth UI feel
                        if (percent >= lastEmit) {
                            lastEmit = percent
                            _downloadProgress.value = percent
                            _statusMessage.value = "Downloading... $percent%"
                            
                            // 📈 4. SPEED & TIME CALCULATION (Resumed-Aware)
                            val now = System.currentTimeMillis()
                            val elapsed = (now - startTime) / 1000.0
                            if (elapsed > 0.5) {
                                // Track only what we've downloaded in THIS session
                                val totalOnDisk = tempFile.length()
                                val newlyDownloaded = totalOnDisk - sessionStartSize
                                val speedBytesPerSec = newlyDownloaded / elapsed
                                val speedMb = speedBytesPerSec / (1024 * 1024)
                                _downloadSpeed.value = String.format("%.1f MB/s", speedMb)
                                
                                // Naive ETA calculation
                                if (speedBytesPerSec > 0 && percent < 100) {
                                    val estimatedTotalSize = if (percent > 0) (totalOnDisk * 100) / percent else 0L
                                    val remainingBytes = estimatedTotalSize - totalOnDisk
                                    if (remainingBytes > 0) {
                                        val secondsLeft = remainingBytes / speedBytesPerSec
                                        _remainingTime.value = if (secondsLeft > 60) "${secondsLeft / 60}m ${secondsLeft % 60}s remaining" 
                                                              else "${secondsLeft.toInt()}s remaining"
                                    }
                                }
                            }
                        }
                    }
                    success = true
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Attempt ${attempt + 1} failed: ${e.message}")
                    if (attempt < 2) delay(2000)
                }
            }

            if (!success) throw lastError ?: IOException("Failed after 3 attempts")

            // 4️⃣ Download Phase Complete (Set to 99% until Extraction is explicitly finished)
            _downloadProgress.value = 99
            _statusMessage.value = "Download Complete, Verifying..."

            // 5️⃣ Extract Model (if zip)
            if (isZip) {
                _isExtracting.value = true
                _statusMessage.value = "Extracting model... Please wait"
                extractModel(tempFile, modelDir)
                _isExtracting.value = false
            } else {
                val targetFile = WhisperModelManager.getModelFile(context)
                
                // 🟢 ATOMIC RENAME STRATEGY: .download -> .bin only after full download
                try {
                    java.nio.file.Files.move(
                        tempFile.toPath(),
                        targetFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Atomic move failed, falling back to copy+delete: ${e.message}")
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            }

            // 6️⃣ Verify Files
            _statusMessage.value = "Finalizing..."
            if (isModelReady()) {
                _modelReady.value = true
                _downloadProgress.value = 100
                _statusMessage.value = "Model Ready ✅"
                prefs.saveWhisperModelReady(true)
                Log.i(TAG, "Model download and verification successful.")
            } else {
                _modelReady.value = false
                _statusMessage.value = "Verification Failed ❌"
                deleteModelFiles()
                Log.e(TAG, "Model verification failed after download.")
            }

        } catch (e: Exception) {
            Log.e(TAG, "Pipeline failed: ${e.message}", e)
            _statusMessage.value = "Download Failed: ${e.message}"
            _modelReady.value = false
            // 🛑 CLEANUP: Delete garbage on failure
            if (tempFile.exists()) tempFile.delete()
        } finally {
            _isDownloading.value = false
        }
        } // Closing for withContext(Dispatchers.IO)
    }

    /**
     * Extracts a zip file to the destination directory cleanly and atomically.
     */
    private fun extractModel(zip: File, destination: File) {
        val destPath = destination.canonicalPath
        ZipInputStream(FileInputStream(zip)).use { zipStream ->
            var entry = zipStream.nextEntry
            while (entry != null) {
                // Flatten .bin files to correct WhisperModelManager path (TMP first!)
                val isTargetBin = entry.name.endsWith(".bin")
                val finalFile = if (isTargetBin) {
                    File(destination, WhisperModelManager.MODEL_NAME)
                } else {
                    File(destination, entry.name)
                }
                
                // 🛡️ Safe path: Extract to a .tmp file so the app doesn't read half-extracted data
                val extractFile = if (isTargetBin) File(destination, WhisperModelManager.MODEL_NAME + ".tmp") else finalFile
                
                // 🛡️ PATH TRAVERSAL PROTECTION
                val filePath = finalFile.canonicalPath
                if (!filePath.startsWith(destPath)) {
                    throw IOException("Zip path traversal detected: ${entry.name}")
                }

                if (entry.isDirectory) {
                    finalFile.mkdirs()
                } else {
                    extractFile.parentFile?.mkdirs()
                    FileOutputStream(extractFile).use { output ->
                        zipStream.copyTo(output)
                    }
                    
                    // 🛡️ Only rename to the actual file format when fully extracted!
                    if (isTargetBin) {
                        try {
                            java.nio.file.Files.move(
                                extractFile.toPath(),
                                finalFile.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                                java.nio.file.StandardCopyOption.ATOMIC_MOVE
                            )
                        } catch (e: Exception) {
                            extractFile.renameTo(finalFile)
                        }
                    }
                }
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
        }
        zip.delete()
    }

    private fun isModelReady(): Boolean {
        // We look for any .bin file > 10MB
        val file = WhisperModelManager.getModelFile(context)
        if (!file.exists()) return false
        if (file.length() < 10L * 1024 * 1024) return false // > 10MB safe boundary Check
        
        // 🛡️ Integrity Check: SHA256 verification to prevent corruption loops
        if (!WhisperModelManager.hasValidChecksum(file)) {
            Log.e(TAG, "SHA256 checksum verification failed! File is corrupted.")
            return false
        }
        
        return WhisperModelManager.isModelValid(context)
    }

    private fun deleteModelFiles() {
        WhisperModelManager.deleteModel(context)
    }

    /**
     * Delete a model
     */
    fun deleteModel(modelName: String) {
        deleteModelFiles()
        prefs.saveWhisperModelReady(false)
        _modelReady.value = false
        _downloadProgress.value = 0
        Log.i(TAG, "$modelName deleted")
    }

    /**
     * Returns true if model file already exists.
     */
    @Suppress("UNUSED_PARAMETER")
    fun isDownloaded(modelName: String): Boolean {
        return prefs.isWhisperModelReady() && WhisperModelManager.isModelValid(context)
    }

    /**
     * List all downloaded models
     */
    fun listDownloadedModels(): List<String> {
        val modelDir = WhisperModelManager.getModelDir(context)
        return modelDir.listFiles()?.map { it.nameWithoutExtension } ?: emptyList()
    }
}
