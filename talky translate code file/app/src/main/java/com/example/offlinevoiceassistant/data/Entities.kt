package com.example.offlinevoiceassistant.data

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.room.*

@Entity(
    tableName = "sessions",
    indices = [Index(value = ["startTime"])]
)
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
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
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


