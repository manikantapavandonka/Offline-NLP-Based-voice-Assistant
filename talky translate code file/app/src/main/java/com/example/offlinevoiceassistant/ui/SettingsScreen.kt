package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.Composable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.example.offlinevoiceassistant.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val speechRate by viewModel.speechRate.collectAsState()
    val pitch by viewModel.pitch.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val selectedVoice by viewModel.selectedVoice.collectAsState()
    val isSpeaking by viewModel.isTtsSpeaking.collectAsState()
    val whisperStatus by viewModel.whisperStatus.collectAsState()
    val isWhisperReady by viewModel.isWhisperEngineReady.collectAsState()
    val isTransliterationEnabled by viewModel.isTransliterationEnabled.collectAsState()

    SettingsScreenContent(
        speechRate = speechRate,
        pitch = pitch,
        themeMode = themeMode,
        selectedVoice = selectedVoice,
        isSpeaking = isSpeaking,
        whisperStatus = whisperStatus,
        isWhisperReady = isWhisperReady,
        isTransliterationEnabled = isTransliterationEnabled,
        onBack = onBack,
        onNavigateToHistory = onNavigateToHistory,
        onSetSpeechRate = { viewModel.setSpeechRate(it) },
        onSetPitch = { viewModel.setPitch(it) },
        onSetTtsVoice = { viewModel.setTtsVoice(it) },
        onPlayTestVoice = { viewModel.playTestVoice() },
        onSaveVoiceSettings = { viewModel.saveVoiceSettings() },
        onSetThemeMode = { viewModel.setThemeMode(it) },
        onToggleTransliteration = { viewModel.toggleTransliteration(it) },
        onClearAllHistory = { viewModel.clearAllHistory() },
        onRunDiagnostics = { viewModel.runTranslatorDiagnostics() },
        onRunWhisperDiagnostics = { viewModel.runWhisperDiagnostics() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
    speechRate: Float,
    pitch: Float,
    themeMode: ThemeMode,
    selectedVoice: TtsVoice,
    isSpeaking: Boolean,
    whisperStatus: ModelStatus,
    isWhisperReady: Boolean,
    isTransliterationEnabled: Boolean,
    onBack: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetTtsVoice: (TtsVoice) -> Unit,
    onPlayTestVoice: () -> Unit,
    onSaveVoiceSettings: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleTransliteration: (Boolean) -> Unit,
    onClearAllHistory: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onRunWhisperDiagnostics: () -> Unit
) {
    // Determine gradient based on theme mode for smooth transition
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    
    val bgColors = if (isDark) {
        listOf(MaterialTheme.colorScheme.background, Color.Black.copy(alpha = 0.8f))
    } else {
        listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = bgColors))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("SETTINGS", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp)
                    .verticalScroll(scrollState)
            ) {
                Spacer(modifier = Modifier.height(32.dp))
                // Unified Voice Personalization Section
                Text(
                    "Voice Personalization",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        // Voice Selection (Male/Female)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VoiceOption(
                                label = "Male Voice",
                                isSelected = selectedVoice == TtsVoice.MALE,
                                onClick = { onSetTtsVoice(TtsVoice.MALE) },
                                modifier = Modifier.weight(1f)
                            )
                            VoiceOption(
                                label = "Female Voice",
                                isSelected = selectedVoice == TtsVoice.FEMALE,
                                onClick = { onSetTtsVoice(TtsVoice.FEMALE) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Speech Rate Slider
                        CompactSlider(
                            title = "Speech Rate",
                            value = speechRate,
                            onValueChange = { onSetSpeechRate(it) },
                            valueRange = 0.5f..2.0f,
                            label = "${"%.1f".format(speechRate)}x"
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        // Pitch Slider
                        CompactSlider(
                            title = "Voice Pitch",
                            value = pitch,
                            onValueChange = { onSetPitch(it) },
                            valueRange = 0.5f..2.0f,
                            label = "${"%.1f".format(pitch)}"
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                            val scale by infiniteTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = if (isSpeaking) 1.05f else 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(800, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "scale"
                            )

                            Button(
                                onClick = { onPlayTestVoice() },
                                modifier = Modifier.weight(1f).graphicsLayer(scaleX = scale, scaleY = scale),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSpeaking) TertiaryModern.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f),
                                    contentColor = if (isSpeaking) TertiaryModern else MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.Close else AppIcons.Mic, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (isSpeaking) "STOP VOICE" else "TEST VOICE", 
                                    fontWeight = FontWeight.Bold, 
                                    fontSize = 13.sp
                                )
                            }

                            Button(
                                onClick = { onSaveVoiceSettings() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SecondaryModern,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("SAVE", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // NEW: Keyboard & Input Section
                Text(
                    "Keyboard & Input",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Transliteration Keyboard",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                "English typing → Target script",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = isTransliterationEnabled,
                            onCheckedChange = onToggleTransliteration,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SecondaryModern,
                                checkedTrackColor = SecondaryModern.copy(alpha = 0.3f),
                                uncheckedThumbColor = Color.Gray,
                                uncheckedTrackColor = Color.Gray.copy(alpha = 0.1f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // NEW: Data & History Section
                Text(
                    "Data & History",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToHistory() }
                ) {
                    Row(
                        modifier = Modifier
                            .padding(20.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = null,
                            tint = TertiaryModern,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                "View Session History",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Manage your past translations",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack, // Using back as 'next'
                            contentDescription = null,
                            tint = Color.Gray.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp).rotate(180f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                var showClearDialog by remember { mutableStateOf(false) }
                if (showClearDialog) {
                    AlertDialog(
                        onDismissRequest = { showClearDialog = false },
                        title = { Text("Clear All History?", fontWeight = FontWeight.Bold) },
                        text = { Text("This will permanently delete ALL recorded sessions. Use with caution.") },
                        confirmButton = {
                            TextButton(onClick = {
                                onClearAllHistory()
                                showClearDialog = false
                            }) {
                                Text("CLEAR ALL", color = Color.Red, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearDialog = false }) {
                                Text("CANCEL", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    )
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearDialog = true }
                ) {
                    Row(
                        modifier = Modifier
                            .padding(20.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = Color.Red.copy(alpha = 0.6f),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                "Clear All History",
                                color = Color.Red.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Permanently wipe everything",
                                color = Color.Red.copy(alpha = 0.4f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Theme Setting
                Text(
                    "App Theme",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                ThemeSelector(
                    currentTheme = themeMode,
                    onThemeSelected = { onSetThemeMode(it) }
                )

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    "About",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "Talky Translate is an earpods-based application designed for seamless real-time voice translation. Built with high-performance ML and DL models, it ensures your conversations remain private and accessible anywhere.",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = TertiaryModern, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("100% Offline & Private", color = TertiaryModern, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    "Specifications",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        SpecItem("ASR Engine", "Offline Whisper Engine", Icons.Default.Info)
                        SpecItem("Translator", "Google ML Kit (Offline V2)", Icons.Default.Settings)
                        SpecItem("TTS Engine", "Native System TTS", AppIcons.Mic)
                        SpecItem("Database", "Room Architecture (SQLite)", Icons.AutoMirrored.Filled.List)
                        SpecItem("Security", "100% On-Device Processing", Icons.Default.Lock)
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // 🧠 Diagnostic Section
                Text(
                    "System Diagnostics",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRunDiagnostics() }
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = SuccessGreen)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("Verify Translation Engine", fontWeight = FontWeight.Bold)
                            Text("Run batch tests for all languages", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .clickable { onRunWhisperDiagnostics() }
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Mic, contentDescription = null, tint = TertiaryModern)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("Verify Whisper Engine", fontWeight = FontWeight.Bold)
                            Text("Check model file, size & load test", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }

                // 🧠 STEP 6: Whisper Model Status UI
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    "Whisper Model Status",
                    color = SecondaryModern,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        val hasFile = whisperStatus == ModelStatus.READY || whisperStatus == ModelStatus.VERIFYING
                        StatusRow("Model File Exists", hasFile)
                        StatusRow("File Integrity Verified", whisperStatus == ModelStatus.READY)
                        StatusRow("Engine Ready", isWhisperReady)
                    }
                }

                // Removed 'Design and Developed by' section as per user request
                
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "Version 1.0.0",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    OfflineVoiceAssistantTheme {
        SettingsScreenContent(
            speechRate = 1.0f,
            pitch = 1.0f,
            themeMode = ThemeMode.DARK,
            selectedVoice = TtsVoice.FEMALE,
            isSpeaking = false,
            onBack = {},
            onNavigateToHistory = {},
            onSetSpeechRate = {},
            onSetPitch = {},
            onSetTtsVoice = {},
            onPlayTestVoice = {},
            onSaveVoiceSettings = {},
            onSetThemeMode = {},
            onClearAllHistory = {},
            onRunDiagnostics = {},
            onRunWhisperDiagnostics = {},
            whisperStatus = ModelStatus.READY,
            isWhisperReady = true,
            isTransliterationEnabled = false,
            onToggleTransliteration = {}
        )
    }
}

@Composable
fun StatusRow(label: String, isOk: Boolean) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isOk) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            tint = if (isOk) SuccessGreen else ErrorRed,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
    }
}

@Composable
fun VoiceOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isSelected) SecondaryModern else CardBackgroundNavy
    val textColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = textColor,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun ThemeSelector(
    currentTheme: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeOption(
                label = "Light",
                isSelected = currentTheme == ThemeMode.LIGHT,
                onClick = { onThemeSelected(ThemeMode.LIGHT) },
                modifier = Modifier.weight(1f)
            )
            ThemeOption(
                label = "Dark",
                isSelected = currentTheme == ThemeMode.DARK,
                onClick = { onThemeSelected(ThemeMode.DARK) },
                modifier = Modifier.weight(1f)
            )
            ThemeOption(
                label = "System",
                isSelected = currentTheme == ThemeMode.SYSTEM,
                onClick = { onThemeSelected(ThemeMode.SYSTEM) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ThemeOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isSelected) SecondaryModern else CardBackgroundNavy
    val textColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = textColor,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun CompactSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, 
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), 
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(label, color = SecondaryModern, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.height(32.dp),
            colors = SliderDefaults.colors(
                thumbColor = SecondaryModern,
                activeTrackColor = SecondaryModern,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            )
        )
    }
}

@Composable
fun PersonalizationSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    icon: ImageVector,
    label: String
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = TertiaryModern
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.weight(1f))
                Text(label, color = SecondaryModern, fontWeight = FontWeight.Bold)
            }
            
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                modifier = Modifier.padding(top = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = SecondaryModern,
                    activeTrackColor = SecondaryModern,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                )
            )
        }
    }
}

@Composable
fun SpecItem(label: String, value: String, icon: ImageVector) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TertiaryModern,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            fontSize = 13.sp,
            modifier = Modifier.width(100.dp)
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}



