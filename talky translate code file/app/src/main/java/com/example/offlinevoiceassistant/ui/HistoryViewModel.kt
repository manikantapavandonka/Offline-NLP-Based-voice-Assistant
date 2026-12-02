package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinevoiceassistant.data.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: SessionRepository
) : ViewModel() {

    val sessions: StateFlow<List<TranslationSession>> = repository.getAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedSessionEntries = MutableStateFlow<List<SessionEntry>>(emptyList())
    val selectedSessionEntries: StateFlow<List<SessionEntry>> = _selectedSessionEntries.asStateFlow()

    private var entriesJob: Job? = null

    fun loadEntries(sessionId: String) {
        entriesJob?.cancel()
        entriesJob = viewModelScope.launch {
            repository.getEntriesForSession(sessionId).collect {
                _selectedSessionEntries.value = it
            }
        }
    }

    fun toggleFavorite(session: TranslationSession) {
        viewModelScope.launch {
            repository.setFavorite(session.id, !session.isFavorite)
        }
    }

    fun renameSession(session: TranslationSession, newName: String) {
        viewModelScope.launch {
            repository.renameSession(session.id, newName)
        }
    }

    fun deleteSession(session: TranslationSession) {
        viewModelScope.launch {
            repository.deleteSession(session)
        }
    }

    fun deleteSessions(sessionsToDelete: List<TranslationSession>) {
        viewModelScope.launch {
            repository.deleteSessions(sessionsToDelete)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
        }
    }
}



