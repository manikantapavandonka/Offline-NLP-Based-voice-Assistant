package com.example.offlinevoiceassistant.data

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startTime DESC")
    fun getAllSessions(): Flow<List<SessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Delete
    suspend fun deleteSession(session: SessionEntity)

    @Query("UPDATE sessions SET name = :newName WHERE id = :id")
    suspend fun renameSession(id: String, newName: String)

    @Query("UPDATE sessions SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Delete
    suspend fun deleteAllSessions(sessions: List<SessionEntity>)

    @Query("DELETE FROM sessions")
    suspend fun clearAllHistory()

    @Query("DELETE FROM sessions WHERE isFavorite = 0 AND id NOT IN (SELECT id FROM sessions ORDER BY startTime DESC LIMIT :limit)")
    suspend fun pruneOldSessions(limit: Int)
}

@Dao
interface EntryDao {
    @Query("SELECT * FROM session_entries WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getEntriesForSession(sessionId: String): Flow<List<EntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: EntryEntity)

    @Query("DELETE FROM session_entries WHERE id NOT IN (SELECT id FROM session_entries ORDER BY timestamp DESC LIMIT :limit)")
    suspend fun pruneOldEntries(limit: Int)

    @Query("SELECT * FROM session_entries WHERE sourceText LIKE :query OR translatedText LIKE :query ORDER BY timestamp DESC")
    fun searchEntries(query: String): Flow<List<EntryEntity>>

    @Query("""
        SELECT translatedText FROM session_entries 
        WHERE sourceText = :text 
        AND sourceLanguage = :src 
        AND targetLanguage = :tgt 
        ORDER BY timestamp DESC 
        LIMIT 1
    """)
    suspend fun findTranslation(text: String, src: String, tgt: String): String?
}


