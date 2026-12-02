package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import java.util.UUID

data class LanguagePackage(
    val id: String,
    val name: String,
    val code: String,
    val status: PackageStatus = PackageStatus.NOT_DOWNLOADED,
    val translationStatus: PackageStatus = PackageStatus.NOT_DOWNLOADED,
    val downloadProgress: Float? = null,
    val sizeOnDisk: Long = 0,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val modelUrl: String = "",
    val dirName: String = "",
    val flagEmoji: String = "",
    val isUniversal: Boolean = false
)

enum class PackageStatus {
    NOT_DOWNLOADED, DOWNLOADING, EXTRACTING, INSTALLED, READY, FAILED
}

data class TranslationSession(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    val startTime: Long = System.currentTimeMillis(),
    val type: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    var duration: Long = 0,
    var translationCount: Int = 0,
    var summary: String = "",
    var isFavorite: Boolean = false
)

data class SessionEntry(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val speaker: String,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val targetLanguage: String
)


enum class TtsVoice {
    MALE, FEMALE
}

enum class BackendStatus {
    IDLE, DOWNLOADED, LOADING, READY, RUNNING, ERROR
}

data class SystemHealth(
    val micOk: Boolean = false,
    val sttOk: Boolean = false,
    val whisperDownloaded: Boolean = false,
    val whisperVerified: Boolean = false,
    val whisperReady: Boolean = false,
    val translationOk: Boolean = false,
    val ttsOk: Boolean = false,
    val storageOk: Boolean = false
) {
    val isAllOk: Boolean get() = micOk && sttOk && whisperReady && translationOk && ttsOk && storageOk
}


enum class ThemeMode {
    LIGHT, DARK, SYSTEM
}



