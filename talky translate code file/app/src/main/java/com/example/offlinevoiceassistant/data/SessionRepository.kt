package com.example.offlinevoiceassistant.data

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import com.example.offlinevoiceassistant.data.EntryDao
import com.example.offlinevoiceassistant.data.EntryEntity
import com.example.offlinevoiceassistant.data.SessionDao
import com.example.offlinevoiceassistant.data.SessionEntity
import com.example.offlinevoiceassistant.ui.SessionEntry
import com.example.offlinevoiceassistant.ui.TranslationSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.debounce
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionRepository @Inject constructor(
    private val sessionDao: SessionDao,
    private val entryDao: EntryDao
) {
    fun getAllSessions(): Flow<List<TranslationSession>> = 
        sessionDao.getAllSessions().map { entities ->
            entities.map { it.toDomain() }
        }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun getAllSessionsDebounced(): Flow<List<TranslationSession>> =
        getAllSessions().debounce(200)

    suspend fun insertSession(session: TranslationSession) {
        try {
            sessionDao.insertSession(session.toEntity())
            // Keep DB clean: prune old sessions (last 100 max)
            sessionDao.pruneOldSessions(100)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to insert session", e)
        }
    }

    suspend fun insertEntry(entry: SessionEntry) {
        try {
            entryDao.insertEntry(entry.toEntity())
            // Keep DB size optimized by pruning entries beyond the latest 5000
            entryDao.pruneOldEntries(5000)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to insert entry", e)
        }
    }

    fun getEntriesForSession(sessionId: String): Flow<List<SessionEntry>> =
        entryDao.getEntriesForSession(sessionId).map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun renameSession(id: String, newName: String) {
        try {
            sessionDao.renameSession(id, newName)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to rename session", e)
        }
    }

    suspend fun setFavorite(id: String, isFavorite: Boolean) {
        try {
            sessionDao.setFavorite(id, isFavorite)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to set favorite", e)
        }
    }

    suspend fun deleteSession(session: TranslationSession) {
        try {
            sessionDao.deleteSession(session.toEntity())
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to delete session", e)
        }
    }

    suspend fun deleteSessions(sessions: List<TranslationSession>) {
        try {
            sessionDao.deleteAllSessions(sessions.map { it.toEntity() })
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to delete batch sessions", e)
        }
    }

    suspend fun clearAllHistory() {
        try {
            sessionDao.clearAllHistory()
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to clear all history", e)
        }
    }

    suspend fun findTranslation(text: String, src: String, tgt: String): String? {
        return try {
            entryDao.findTranslation(text, src, tgt)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to find translation", e)
            null
        }
    }

    /**
     * Saves a high-quality finished translation to a global TM store.
     */
    suspend fun saveTranslationToTM(text: String, translation: String, src: String, tgt: String) {
        try {
            ensureGlobalSessionExists()
            val entry = EntryEntity(
                id = java.util.UUID.randomUUID().toString(),
                sessionId = "GLOBAL_TM_SESSION",
                timestamp = System.currentTimeMillis(),
                speaker = "SYSTEM",
                sourceText = text,
                translatedText = translation,
                sourceLanguage = src,
                targetLanguage = tgt
            )
            entryDao.insertEntry(entry)
        } catch (e: Exception) {
            Log.e("SessionRepository", "Failed to save translation to TM", e)
        }
    }

    private suspend fun ensureGlobalSessionExists() {
        val globalSession = SessionEntity(
            id = "GLOBAL_TM_SESSION",
            name = "Translation Memory",
            startTime = 0,
            type = "SYSTEM",
            sourceLanguage = "Auto",
            targetLanguage = "Auto",
            duration = 0,
            translationCount = 0,
            summary = "Global repository for cached translations",
            isFavorite = true
        )
        sessionDao.insertSession(globalSession)
    }

    // Mappers
    private fun SessionEntity.toDomain() = TranslationSession(
        id = id, name = name, startTime = startTime, type = type,
        sourceLanguage = sourceLanguage, targetLanguage = targetLanguage,
        duration = duration, translationCount = translationCount,
        summary = summary ?: "", isFavorite = isFavorite
    )

    private fun TranslationSession.toEntity() = SessionEntity(
        id = id, name = name, startTime = startTime, type = type,
        sourceLanguage = sourceLanguage, targetLanguage = targetLanguage,
        duration = duration, translationCount = translationCount,
        summary = summary, isFavorite = isFavorite
    )

    private fun EntryEntity.toDomain() = SessionEntry(
        id = id, sessionId = sessionId, timestamp = timestamp, speaker = speaker,
        sourceText = sourceText, translatedText = translatedText,
        sourceLanguage = sourceLanguage, targetLanguage = targetLanguage
    )

    private fun SessionEntry.toEntity() = EntryEntity(
        id = id, sessionId = sessionId, timestamp = timestamp, speaker = speaker,
        sourceText = sourceText, translatedText = translatedText,
        sourceLanguage = sourceLanguage, targetLanguage = targetLanguage
    )
}


