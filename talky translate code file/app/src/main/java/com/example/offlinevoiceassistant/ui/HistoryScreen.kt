package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.offlinevoiceassistant.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onSessionClick: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val sessions by viewModel.sessions.collectAsState()
    
    HistoryScreenContent(
        sessions = sessions,
        onBack = onBack,
        onSessionClick = onSessionClick,
        onDeleteSessions = { viewModel.deleteSessions(it.toList().mapNotNull { id -> sessions.find { s -> s.id == id } }) },
        onFavoriteToggle = { viewModel.toggleFavorite(it) },
        onRenameSession = { session, name -> viewModel.renameSession(session, name) },
        onDeleteSession = { viewModel.deleteSession(it) }
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HistoryScreenContent(
    sessions: List<TranslationSession>,
    onBack: () -> Unit,
    onSessionClick: (String) -> Unit,
    onDeleteSessions: (Set<String>) -> Unit,
    onFavoriteToggle: (TranslationSession) -> Unit,
    onRenameSession: (TranslationSession, String) -> Unit,
    onDeleteSession: (TranslationSession) -> Unit
) {
    var sessionToRename by remember { mutableStateOf<TranslationSession?>(null) }
    var newName by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Favorites, 2 = One-Way, 3 = Two-Way
    
    var selectedSessionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedSessionIds.isNotEmpty()

    val filteredSessions = when (selectedTab) {
        1 -> sessions.filter { it.isFavorite }
        2 -> sessions.filter { it.type == "ONE_WAY" }
        3 -> sessions.filter { it.type == "TWO_WAY" }
        else -> sessions
    }

    fun toggleSelection(sessionId: String) {
        val current = selectedSessionIds.toMutableSet()
        if (current.contains(sessionId)) {
            current.remove(sessionId)
        } else {
            current.add(sessionId)
        }
        selectedSessionIds = current
    }

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedSessionIds.size} Selected", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                    navigationIcon = {
                        IconButton(onClick = { selectedSessionIds = emptySet() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Selection", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            onDeleteSessions(selectedSessionIds)
                            selectedSessionIds = emptySet()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Selected", tint = MaterialTheme.colorScheme.error)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                )
            } else {
                Column {
                    TopAppBar(
                        title = { Text("HISTORY", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                    )
                    
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = SecondaryModern,
                        edgePadding = 16.dp, 
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("All", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { 
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Favorites", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal) 
                                }
                            }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("One-Way", fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal) }
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text("Two-Way", fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp, top = 16.dp)
        ) {
            if (filteredSessions.isEmpty()) {
                item {
                    val emptyText = when(selectedTab) {
                        1 -> "No favorite sessions yet. Star some!"
                        2 -> "No one-way sessions found."
                        3 -> "No two-way sessions found."
                        else -> "No translation history yet."
                    }
                    Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Text(emptyText, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
            } else {
                items(filteredSessions, key = { it.id }) { session ->
                    val isSelected = selectedSessionIds.contains(session.id)
                    
                    HistoryItem(
                        session = session,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onClick = { 
                            if (isSelectionMode) {
                                toggleSelection(session.id)
                            } else {
                                onSessionClick(session.id)
                            }
                        },
                        onLongClick = {
                            if (!isSelectionMode) {
                                toggleSelection(session.id) 
                            }
                        },
                        onFavoriteToggle = { onFavoriteToggle(session) },
                        onRenameRequest = {
                            sessionToRename = session
                            newName = session.name
                            showRenameDialog = true
                        },
                        onDelete = { onDeleteSession(session) }
                    )
                }
            }
        }
    }

    if (showRenameDialog && sessionToRename != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Session") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("New Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    sessionToRename?.let { onRenameSession(it, newName) }
                    showRenameDialog = false
                }) {
                    Text("SAVE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
}


@Preview(showBackground = true)
@Composable
fun HistoryScreenPreview() {
    OfflineVoiceAssistantTheme {
        HistoryScreenContent(
            sessions = listOf(
                TranslationSession(id = "1", name = "Lunch with Mowa", sourceLanguage = "English", targetLanguage = "Telugu", type = "TWO_WAY", startTime = System.currentTimeMillis()),
                TranslationSession(id = "2", name = "Casual Chat", sourceLanguage = "Hindi", targetLanguage = "English", type = "ONE_WAY", startTime = System.currentTimeMillis() - 86400000, isFavorite = true)
            ),
            onBack = {},
            onSessionClick = {},
            onDeleteSessions = {},
            onFavoriteToggle = {},
            onRenameSession = { _, _ -> },
            onDeleteSession = {}
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HistoryItem(
    session: TranslationSession,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onRenameRequest: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()) }
    val typeIcon = if (session.type == "TWO_WAY") "⇄" else "→"
    
    // Selection highlight is applied via Box content


    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
             // Override specific styling for selection if needed, but GlassCard handles its own background usually. 
             // We might need to wrap content or pass params if GlassCard supports it.
             // Assuming GlassCard is a wrapper around Surface/Card.
    ) {
        // Selection Overlay/Background
        Box(
            modifier = Modifier
                .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Checkbox for selection mode
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onClick() }, // Letting the row click handle it
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = session.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (session.isFavorite) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(16.dp).padding(start = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Language pair
                    Text(
                        text = "${getFlagEmoji(session.sourceLanguage)} ${session.sourceLanguage} $typeIcon ${getFlagEmoji(session.targetLanguage)} ${session.targetLanguage}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SecondaryModern
                    )
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Date and translation count
                    Text(
                        text = "${dateFormatter.format(Date(session.startTime))} • ${session.translationCount} translations",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                
                // Hide normal actions in selection mode to prevent accidental clicks
                if (!isSelectionMode) {
                    Row {
                        IconButton(onClick = onFavoriteToggle) {
                            Icon(
                                if (session.isFavorite) Icons.Default.Star else AppIcons.StarBorder,
                                contentDescription = "Favorite",
                                tint = if (session.isFavorite) Color(0xFFFFD700) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                        }
                        
                        var showMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { 
                                        showMenu = false
                                        onRenameRequest() 
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = Color.Red) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
                                    onClick = { 
                                        showMenu = false
                                        onDelete() 
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}



