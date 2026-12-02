package com.example.offlinevoiceassistant.ui

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Translate : Screen("translate") // New text-based translation screen
    data object Languages : Screen("languages")
    data object Settings : Screen("settings")
    data object History : Screen("history")
    data object LiveTranslator : Screen("live_translator")
    data object SessionDetail : Screen("session_detail/{sessionId}") {
        fun createRoute(sessionId: String) = "session_detail/$sessionId"
    }
    data object OneWay : Screen("one_way")
    data object LowLatency : Screen("low_latency")
    data object Progressive : Screen("progressive")
}



