package com.example.offlinevoiceassistant.ui.components

import android.widget.Toast
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
fun ModelDownloadButton(
    modelName: String,
    viewModel: ModelDownloadViewModel,
    onStartTranslation: () -> Unit
) {
    val context = LocalContext.current
    var progress by remember { mutableStateOf(viewModel.getProgress(modelName)) }
    var downloaded by remember { mutableStateOf(viewModel.isDownloaded(modelName)) }

    // Observe live progress updates
    LaunchedEffect(modelName) {
        viewModel.progressMap.collect { map ->
            val updatedProgress = map[modelName] ?: if (viewModel.isDownloaded(modelName)) 100 else 0
            if (updatedProgress > progress || updatedProgress == 0) {
               progress = updatedProgress
            }
            if (progress >= 100 || viewModel.isDownloaded(modelName)) {
                downloaded = true
                progress = 100
            }
        }
    }

    Button(
        onClick = {
            when {
                downloaded -> {
                    // Start translation
                    onStartTranslation()
                }
                progress in 1..99 -> {
                    // Do nothing, still downloading
                    Toast.makeText(context, "Downloading... please wait", Toast.LENGTH_SHORT).show()
                }
                else -> {
                    // Trigger download
                    viewModel.startDownload(modelName)
                }
            }
        },
        enabled = downloaded || progress == 0
    ) {
        when {
            downloaded -> Text("Start Translation")
            progress in 1..99 -> Text("Downloading... $progress%")
            else -> Text("Download Model")
        }
    }
}
