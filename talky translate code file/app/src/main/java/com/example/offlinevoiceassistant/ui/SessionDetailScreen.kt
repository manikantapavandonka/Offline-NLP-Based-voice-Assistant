package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.offlinevoiceassistant.ui.theme.*
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    sessionId: String,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val entries by viewModel.selectedSessionEntries.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val context = LocalContext.current
    
    LaunchedEffect(sessionId) {
        viewModel.loadEntries(sessionId)
    }

    SessionDetailScreenContent(
        entries = entries,
        onBack = onBack,
        onExportPdf = { 
            exportAsText(context, entries, sessions.find { it.id == sessionId }?.name ?: "Session", isPdf = true) 
        },
        onExportText = { 
            exportAsText(context, entries, sessions.find { it.id == sessionId }?.name ?: "Session", isPdf = false) 
        }
    )
}

private fun exportAsText(context: android.content.Context, entries: List<SessionEntry>, sessionName: String, isPdf: Boolean) {
    val transcript = StringBuilder()
    transcript.appendLine("Session: $sessionName")
    transcript.appendLine("Date: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}")
    transcript.appendLine("---")
    
    entries.forEach { entry ->
        val speaker = if (entry.speaker == "USER") "User (${entry.sourceLanguage})" else "Host (${entry.targetLanguage})"
        transcript.appendLine("$speaker: ${entry.sourceText}")
        transcript.appendLine("Translated: ${entry.translatedText}")
        transcript.appendLine()
    }

    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_SUBJECT, "Transcript: $sessionName")
        putExtra(android.content.Intent.EXTRA_TEXT, transcript.toString())
    }
    context.startActivity(android.content.Intent.createChooser(intent, if (isPdf) "Export (Text)" else "Share Transcript"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreenContent(
    entries: List<SessionEntry>,
    onBack: () -> Unit,
    onExportPdf: () -> Unit,
    onExportText: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SESSION DETAILS", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    var showExportMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Export")
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export as PDF") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    onExportPdf()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as Text") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    onExportText()
                                }
                            )
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                Text(
                    "SUMMARY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryModern,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    val summaryText = if (entries.isEmpty()) {
                        "No transcription recorded yet."
                    } else if (entries.size < 3) {
                        "A brief conversation discussing about: ${entries.first().translatedText}."
                    } else {
                        "A conversation involving ${entries.size} exchanges. Topics included: ${entries[0].translatedText}, and more."
                    }
                    Text(
                        text = summaryText,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            
            item {
                Text(
                    "TRANSCRIPT",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TertiaryModern,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            items(entries) { entry ->
                TranscriptItem(
                    sourceText = entry.sourceText,
                    translatedText = entry.translatedText,
                    isPrimary = entry.speaker == "USER"
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}


@Preview(showBackground = true)
@Composable
fun SessionDetailScreenPreview() {
    OfflineVoiceAssistantTheme {
        SessionDetailScreenContent(
            entries = listOf(
                SessionEntry(id = "1", sessionId = "1", sourceText = "How are you?", translatedText = "Ela unnavu?", speaker = "USER", sourceLanguage = "en", targetLanguage = "te"),
                SessionEntry(id = "2", sessionId = "1", sourceText = "I am fine.", translatedText = "Nenu baagunnanu.", speaker = "HOST", sourceLanguage = "te", targetLanguage = "en")
            ),
            onBack = {},
            onExportPdf = {},
            onExportText = {}
        )
    }
}




