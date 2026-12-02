package com.example.offlinevoiceassistant.pipeline

/**
 * 📊 SessionState
 * Represents the high-level operational state of a translation session for UI feedback.
 */
sealed class SessionState {
    object Idle : SessionState()
    object Starting : SessionState()
    object Listening : SessionState()
    object Processing : SessionState()
    object Translating : SessionState()
    object Speaking : SessionState()
    object Stopped : SessionState()
    data class Error(val msg: String) : SessionState()
}
