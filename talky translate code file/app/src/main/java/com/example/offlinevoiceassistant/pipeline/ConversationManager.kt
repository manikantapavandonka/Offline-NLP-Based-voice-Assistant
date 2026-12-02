package com.example.offlinevoiceassistant.pipeline

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationManager @Inject constructor() {

    enum class State {
        EXPECTING_SIDE_A,
        EXPECTING_SIDE_B
    }

    private var currentState = State.EXPECTING_SIDE_A
    private var isTwoWayMode = false

    // Always ISO codes
    private var sideALang = "en"
    private var sideBLang = "te"

    fun startSession(source: String, target: String, isTwoWay: Boolean) {
        sideALang = source.lowercase()
        sideBLang = target.lowercase()
        isTwoWayMode = isTwoWay
        currentState = State.EXPECTING_SIDE_A

        Log.d(
            "ConversationManager",
            "Session started | TwoWay=$isTwoWayMode | A=$sideALang B=$sideBLang"
        )
    }

    fun resolveDirection(detectedLang: String?): Direction {

        if (!isTwoWayMode) {
            return Direction(sideALang, sideBLang, "SIDE_A")
        }

        val lang = detectedLang?.lowercase()

        val detectedSideA =
            lang?.startsWith(sideALang) == true

        val detectedSideB =
            lang?.startsWith(sideBLang) == true

        return when {
            detectedSideB -> Direction(sideBLang, sideALang, "SIDE_B")

            detectedSideA -> Direction(sideALang, sideBLang, "SIDE_A")

            else -> {
                if (currentState == State.EXPECTING_SIDE_B) {
                    Direction(sideBLang, sideALang, "SIDE_B")
                } else {
                    Direction(sideALang, sideBLang, "SIDE_A")
                }
            }
        }
    }

    fun onSpeechFinished(speakingSide: String) {

        if (!isTwoWayMode) return

        currentState =
            if (speakingSide == "SIDE_A") {
                State.EXPECTING_SIDE_B
            } else {
                State.EXPECTING_SIDE_A
            }

        Log.d(
            "ConversationManager",
            "Turn flipped → $currentState"
        )
    }

    data class Direction(
        val from: String,
        val to: String,
        val speaker: String
    )
}
