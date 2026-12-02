package com.example.offlinevoiceassistant.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 📥 DownloadRepository
 * 
 * Responsible for raw file downloading with progress tracking.
 * Part of the "Ideal Pipeline" architecture.
 */
@Singleton
class DownloadRepository @Inject constructor() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Downloads a file from the given URL to the target file.
     * Progress is emitted as an Int (0-100).
     */
    suspend fun downloadFile(
        url: String,
        file: File,
        progress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        // 🔍 Check for existing partial file to resume
        val existingSize = if (file.exists()) file.length() else 0L

        // 🔗 1. RESOLVE REDIRECTS (Crucial for HuggingFace + Range Resumes)
        // A direct HEAD request helps bypass 302s without losing Range headers on subsequent requests
        var finalUrl = url
        try {
            val probeRequest = Request.Builder().url(url).head().build()
            client.newCall(probeRequest).execute().use { probeResponse ->
                finalUrl = probeResponse.request.url.toString()
            }
        } catch (e: Exception) {
            // Ignore probe failure, fallback to original URL
        }

        val requestBuilder = Request.Builder()
            .url(finalUrl)
            .header("User-Agent", "TalkyTranslate/1.2")

        if (existingSize > 0) {
            // 🛰️ Request only remaining bytes
            requestBuilder.header("Range", "bytes=$existingSize-")
        }

        val request = requestBuilder.build()

        client.newCall(request).execute().use { response ->
            // 🛑 Handle non-successful codes. 206 is SUCCESS for Range requests.
            if (!response.isSuccessful && response.code != 206) {
                if (response.code == 416) {
                    // 🛡️ FATAL RANGE MISMATCH: The partial file length exceeds the remote file or is invalid.
                    // This happens when the server file updates, or the temp file was corrupted.
                    file.delete()
                    throw IOException("HTTP 416: Invalid Resume Range. Trashed partial file. Restarting fresh next attempt.")
                }
                throw IOException("Mowa, download failed: HTTP ${response.code}")
            }

            // ⚠️ If we asked for resume (206) but got 200 (OK), server doesn't support Range.
            // In that case, we must start from scratch.
            val isResuming = response.code == 206
            val finalExistingSize = if (isResuming) existingSize else 0L

            val body = response.body ?: throw IOException("Empty response body")
            val contentLen = body.contentLength()
            
            // 📈 Total size = bytes already on disk + bytes coming from network
            // If contentLen is -1, totalBytes will be -1 (unknown)
            val totalBytes = if (contentLen != -1L) finalExistingSize + contentLen else -1L
            
            body.byteStream().use { inputStream ->
                file.parentFile?.mkdirs()
                
                // 📝 Use append mode if we are actually resuming
                FileOutputStream(file, isResuming).use { outputStream ->
                    val buffer = ByteArray(65536) // 🚀 64KB for faster downloads
                    var bytesRead: Int
                    var totalDownloaded = finalExistingSize
                    var lastPercent = -1

                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        coroutineContext.ensureActive()

                        outputStream.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        
                        if (totalBytes > 0) {
                            val currentPercent = ((totalDownloaded * 100) / totalBytes).toInt()
                            if (currentPercent > lastPercent) {
                                progress(currentPercent)
                                lastPercent = currentPercent
                            }
                        } else {
                            // Fallback for unknown total length
                            val downloadedMb = (totalDownloaded / (1024 * 1024)).toInt()
                            if (downloadedMb > lastPercent) {
                                progress(downloadedMb)
                                lastPercent = downloadedMb
                            }
                        }
                    }
                    outputStream.flush()
                }
            }
        }
    }
}
