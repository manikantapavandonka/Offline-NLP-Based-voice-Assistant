package com.example.offlinevoiceassistant.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.offlinevoiceassistant.audio.AudioEvent
import com.example.offlinevoiceassistant.pipeline.ProgressiveTranslationPipeline
import kotlinx.coroutines.flow.Flow

@Composable
fun ProgressiveTranslationScreen(
    pipeline: ProgressiveTranslationPipeline,
    audioStream: Flow<AudioEvent>,
    targetLang: String = "te"
) {
    val progress by pipeline.downloadProgress.collectAsState()
    val text by pipeline.translatedText.collectAsState()

    Column(modifier = Modifier.padding(16.dp)) {
        Button(
            onClick = { pipeline.startProgressivePipeline(audioStream, targetLang) },
            enabled = progress < 100
        ) {
            if (progress in 1..99) Text("Downloading: $progress%")
            else if (progress == 0) Text("Start Progressive Translation")
            else Text("Translation Active")
        }

        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { if (progress == 0) 0f else progress / 100f },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text("Translated Text (Streams Partially):", style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
