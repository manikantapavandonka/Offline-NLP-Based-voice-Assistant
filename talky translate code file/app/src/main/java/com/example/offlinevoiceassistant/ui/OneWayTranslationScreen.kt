package com.example.offlinevoiceassistant.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.offlinevoiceassistant.pipeline.OneWayViewModel
import com.example.offlinevoiceassistant.pipeline.SessionState

@Composable
fun OneWayTranslationScreen(
    viewModel: OneWayViewModel,
    modelName: String = "mowa-en-hi",
    targetLang: String = "hi"
) {
    val state by viewModel.state.collectAsState()
    val sessionState by viewModel.sessionState.collectAsState()
    val isRunning = sessionState !is SessionState.Idle && sessionState !is SessionState.Stopped && sessionState !is SessionState.Error

    // Mount logic: Ensure basic downloaded ready state
    LaunchedEffect(Unit) {
        viewModel.ensureModel(modelName)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "One-Way Live Translation",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        Text(
            text = "English → Hindi (Real-time)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        // ── Status Display ─────────────────────────────
        StatusBadge(sessionState)

        Spacer(modifier = Modifier.height(24.dp))

        // ── Live Waveform ─────────────────────────────
        Box(
            modifier = Modifier
                .height(120.dp)
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isRunning) {
                LiveWaveform(amplitude = viewModel.amplitude)
            } else {
                Text(
                    "Press Start to Listen",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // ── Controls ─────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = {
                    if (state.isReady) {
                        viewModel.startTranslation(modelName, targetLang)
                    } else {
                        viewModel.ensureModel(modelName)
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !isRunning && (state.isReady || state.downloadProgress == 0),
                shape = RoundedCornerShape(12.dp)
            ) {
                when {
                    state.isDownloading -> Text("Downloading... ${state.downloadProgress}%")
                    state.isReady -> Text("Start Session")
                    else -> Text("Prepare Models")
                }
            }

            if (isRunning) {
                Button(
                    onClick = { viewModel.stopTranslation() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Stop Session")
                }
            }
        }

        if (state.isDownloading) {
            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { if (state.downloadProgress == 0) 0f else state.downloadProgress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(40.dp))

        // ── Transcript & Translation Cards ───────────────────────
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "TRANSCRIPT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = if (state.transcribedText.isBlank() && state.partialTranscribedText.isBlank()) 
                        "Speak to see transcription..." else state.transcribedText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (state.transcribedText.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                )
                
                if (state.partialTranscribedText.isNotBlank()) {
                    Text(
                        text = state.partialTranscribedText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                Text(
                    "TRANSLATION ($targetLang)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.ExtraBold
                )
                
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = state.translatedText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                
                if (state.partialTranslatedText.isNotBlank()) {
                    Text(
                        text = "${state.partialTranslatedText}...",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBadge(sessionState: SessionState) {
    val (color, text) = when (sessionState) {
        SessionState.Idle -> Color.Gray to "System Idle"
        SessionState.Starting -> MaterialTheme.colorScheme.primary to "Starting..."
        SessionState.Listening -> Color(0xFF4CAF50) to "Listening (VAD Active)"
        SessionState.Processing -> Color(0xFFFF9800) to "STT: Processing Audio"
        SessionState.Translating -> Color(0xFF2196F3) to "Translating Delta"
        SessionState.Speaking -> Color(0xFF9C27B0) to "TTS: Speaking"
        SessionState.Stopped -> Color.DarkGray to "Session Stopped"
        is SessionState.Error -> MaterialTheme.colorScheme.error to "Error: ${sessionState.msg}"
    }

    Surface(
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color, shape = RoundedCornerShape(50))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
