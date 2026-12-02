package com.example.offlinevoiceassistant.pipeline

/**
 * 📦 TranslationRequest
 * A data class used by legacy visualizers and simulators for batching translation jobs.
 */
data class TranslationRequest(
    val text: String,
    val from: String,
    val to: String,
    val speaker: String,
    val isPartial: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
