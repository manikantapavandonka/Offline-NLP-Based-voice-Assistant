package com.example.offlinevoiceassistant.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.offlinevoiceassistant.pipeline.OneWayViewModel

@Composable
fun MainModelDownloadButton(
    modelName: String,
    viewModel: OneWayViewModel,
    onReady: () -> Unit
) {
    val state by viewModel.state.collectAsState()

    Button(
        enabled = !state.isDownloading,
        onClick = { 
            when {
                state.isReady -> {
                    onReady()
                }
                else -> {
                    viewModel.ensureModel(modelName)
                }
            }
        }
    ) {
        when {
            state.isDownloading -> {
                Text("Downloading... ${state.downloadProgress}%")
            }
            state.isReady -> {
                Text("Start Translation")
            }
            else -> {
                Text("Download Model")
            }
        }
    }
}

@Composable
fun OneWayTranslationPage(viewModel: OneWayViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    Column(modifier = Modifier.padding(16.dp)) {
        MainModelDownloadButton(modelName = "english_model", viewModel = viewModel) {
            Toast.makeText(context, "Translation Started", Toast.LENGTH_SHORT).show()
            viewModel.startTranslation("english_model", targetLang = "te")
        }

        Spacer(modifier = Modifier.height(16.dp))
        
        Button(onClick = { viewModel.stopTranslation() }) {
            Text("Stop Translation")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Recognized: ${state.transcribedText}", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Translated: ${state.translatedText}", style = MaterialTheme.typography.bodyLarge)
    }
}
