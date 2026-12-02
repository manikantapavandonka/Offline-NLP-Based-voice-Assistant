package com.example.offlinevoiceassistant.model

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*

enum class ModelType {
    STT,
    TRANSLATION,
    TTS
}

data class LanguageModel(
    val code: String,
    val name: String,
    val type: ModelType = ModelType.TRANSLATION,
    val sizeMB: Int = 0,
    val isDownloaded: Boolean = false,
    val downloadProgress: Float = 0f
)
