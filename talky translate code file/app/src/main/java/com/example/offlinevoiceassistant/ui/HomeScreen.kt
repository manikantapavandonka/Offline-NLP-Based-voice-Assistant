package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.audio.*

import android.os.Build
import android.Manifest
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.offlinevoiceassistant.model.LanguageModel

import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel
) {
    val isBluetoothConnected = viewModel.isBluetoothConnected.collectAsState().value
    val appState = viewModel.appState.collectAsState().value
    val translatedText = viewModel.translatedText.collectAsState().value
    val transcriptText = viewModel.transcriptText.collectAsState().value
    val sourceLanguage = viewModel.sourceLanguage.collectAsState().value
    val targetLanguage = viewModel.targetLanguage.collectAsState().value
    val audioMode = viewModel.audioMode.collectAsState().value
    val availableLanguages = viewModel.availableLanguages.collectAsState().value
    val universalPkg = viewModel.universalModelPackage.collectAsState().value
    val systemHealth = viewModel.systemHealth.collectAsState().value
    val amplitude = viewModel.amplitude.collectAsState().value
    val isModelDownloaded = viewModel.isModelDownloaded.collectAsState().value
    val isPartial = viewModel.isPartial.collectAsState().value
    val isTwoWayModeActive = viewModel.isTwoWayModeActive.collectAsState().value
    val showAudioRouteDialog = viewModel.showRoutingPopup.collectAsState().value
    val showDownloadDialog = viewModel.showDownloadPopup.collectAsState().value
    val isAutoDownloading = viewModel.isAutoDownloading.collectAsState().value
    val currentWordRange = viewModel.currentWordRange.collectAsState().value
    val currentSpeakingSpeaker = viewModel.currentSpeakingSpeaker.collectAsState().value
    val uiEvent = viewModel.uiEvent

    HomeScreenContent(
        isBluetoothConnected = isBluetoothConnected,
        backendStatus = appState,
        targetLanguage = targetLanguage,
        translatedText = translatedText,
        transcriptText = transcriptText,
        isPartial = isPartial,
        sourceLanguage = sourceLanguage,
        audioMode = audioMode,
        availableLanguages = availableLanguages,
        universalPkg = universalPkg,
        uiEvent = uiEvent,
        getFlagForLanguage = { viewModel.getFlagForLanguage(it) },
        onSetSourceLanguage = { viewModel.setSourceLanguage(it) },
        onSetTargetLanguage = { viewModel.setTargetLanguage(it) },
        onSwapLanguages = { viewModel.swapLanguages() },
        onSetAudioMode = { viewModel.setAudioMode(it) },
        onDownloadUniversalModel = { viewModel.downloadWhisperModel() },
        onCancelUniversalModel = { viewModel.cancelWhisperDownload() },
        onDeleteUniversalModel = { viewModel.deleteWhisperModel() },
        onToggleSession = { viewModel.prepareAndStartSession(isTwoWay = isTwoWayModeActive) },
        onToggleTwoWayMode = { viewModel.toggleTwoWayMode() },
        downloadSpeed = viewModel.downloadSpeed.collectAsState().value,
        statusMessage = viewModel.modelDownloadStatus.collectAsState().value,
        systemHealth = systemHealth,
        amplitude = amplitude,
        lastError = viewModel.lastModelError.collectAsState().value,
        onRunManualDiagnostics = { viewModel.runManualDiagnostics() },
        onTestWhisperModel = { viewModel.testWhisperModelManual() },
        isModelDownloaded = isModelDownloaded,
        isTwoWayModeActive = isTwoWayModeActive,
        showAudioRouteDialog = showAudioRouteDialog,
        showDownloadDialog = showDownloadDialog,
        isAutoDownloading = isAutoDownloading,
        onOpenRoutingPopup = { viewModel.openRoutingPopup() },   // ✅ FIX: was missing!
        onOpenDownloadPopup = { viewModel.openDownloadPopup() },
        onDismissRoutingPopup = { viewModel.dismissRoutingPopup() },
        onDismissDownloadPopup = { viewModel.dismissDownloadPopup() },
        onOnboardingStepFinished = { viewModel.notifyPermissionsFinished(it) },
        currentWordRange = currentWordRange,
        currentSpeakingSpeaker = currentSpeakingSpeaker
    )
}

@Suppress("UNUSED_PARAMETER", "UNUSED_VARIABLE")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun HomeScreenContent(
    isBluetoothConnected: Boolean,
    backendStatus: BackendStatus,
    targetLanguage: String,
    translatedText: String,
    transcriptText: String,
    sourceLanguage: String,
    audioMode: AudioMode,
    availableLanguages: List<LanguageModel>,
    universalPkg: LanguagePackage?,
    uiEvent: kotlinx.coroutines.flow.SharedFlow<String>,
    getFlagForLanguage: (String) -> String,
    onSetSourceLanguage: (String) -> Unit,
    onSetTargetLanguage: (String) -> Unit,
    onSwapLanguages: () -> Unit = {},
    onSetAudioMode: (AudioMode) -> Unit,
    onDownloadUniversalModel: () -> Unit,
    onCancelUniversalModel: () -> Unit,
    onDeleteUniversalModel: () -> Unit,
    onToggleSession: () -> Unit,
    onToggleTwoWayMode: () -> Unit = {},
    isPartial: Boolean = false,
    isTwoWayModeActive: Boolean = false,
    downloadSpeed: String,
    statusMessage: String,
    systemHealth: SystemHealth,
    amplitude: Float,
    lastError: String? = null,
    onRunManualDiagnostics: () -> Unit = {},
    onTestWhisperModel: () -> Unit = {},
    isModelDownloaded: Boolean = false,
    showAudioRouteDialog: Boolean = false,
    showDownloadDialog: Boolean = false,
    onOpenRoutingPopup: () -> Unit = {},
    onOpenDownloadPopup: () -> Unit = {},
    onDismissRoutingPopup: () -> Unit = {},
    onDismissDownloadPopup: () -> Unit = {},
    onOnboardingStepFinished: (Boolean) -> Unit = {},
    isAutoDownloading: Boolean = false,
    currentWordRange: Pair<Int, Int>? = null,
    currentSpeakingSpeaker: String = ""
) {
    // 🚀 FIX: Universal display. User reported text NOT displaying when toggling/reversing.
    // We now always show the current transcript/translation regardless of mode.
    val displayTranscript = transcriptText
    val displayTranslation = translatedText
    val displayAmplitude = amplitude
    val localAppState = backendStatus
    
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSourceDialog by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showHealthDialog by remember { mutableStateOf(false) }

    val isSessionActive = backendStatus == BackendStatus.RUNNING

    val permissions = remember {
        mutableListOf(
            Manifest.permission.RECORD_AUDIO
        ).apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.READ_MEDIA_AUDIO)
            }
        }
    }

    val permissionsState = rememberMultiplePermissionsState(permissions = permissions)
    
    // UI state for missing components
    var showLangMissingDialog by remember { mutableStateOf<List<String>?>(null) }
    
    // 🔥 SEQUENTIAL ONBOARDING: Fixes ANR loop by checking state before launching requests
    var onboardingStage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var hasAskedAudioRoutingThisSession by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(permissionsState.allPermissionsGranted, isModelDownloaded, hasAskedAudioRoutingThisSession) {
        if (!permissionsState.allPermissionsGranted) {
            if (onboardingStage == 0) {
                 Log.d("ONBOARDING", "Stage 1: Launching Permissions")
                 onboardingStage = 1
                 permissionsState.launchMultiplePermissionRequest()
            }
        } else if (!isModelDownloaded) {
            if (onboardingStage <= 1) {
                 Log.d("ONBOARDING", "Stage 2: Launching Model Download")
                 onboardingStage = 2
                 onOpenDownloadPopup()
            }
        } else if (!hasAskedAudioRoutingThisSession) {
            if (onboardingStage <= 2) {
                 Log.d("ONBOARDING", "Stage 3: Launching Routing")
                 onboardingStage = 3
                 hasAskedAudioRoutingThisSession = true
                 onOpenRoutingPopup()
            }
        } else {
             Log.d("ONBOARDING", "All Stages Complete. Notifying backend.")
             onOnboardingStepFinished(true)
        }
    }

    LaunchedEffect(Unit) {
        uiEvent.collect { event ->
            when {
                event == "EVENT_NATIVE_ERROR" -> {
                    snackbarHostState.showSnackbar(
                        message = "System library error! Please restart the app.",
                        duration = SnackbarDuration.Long
                    )
                }
                event == "ACTION_OPEN_BLUETOOTH_SETTINGS" -> {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar("Could not open Bluetooth settings.")
                    }
                }
                event.startsWith("EVENT_LANG_PACKS_MISSING:") -> {
                    val langs = event.substringAfter(":").split("|")
                    showLangMissingDialog = langs
                }
                else -> {
                    snackbarHostState.showSnackbar(event)
                }
            }
        }
    }

    // Auto-prompt to download the universal model on startup has been removed to follow professional UX patterns.
    // Download is now triggered only when the user attempts to start a session.

    // Show Audio Route Selection Dialog when Universal Model becomes READY
    val universalStatus = universalPkg?.status
    // Auto-scroll logic for both boxes
    val transcriptScrollState = rememberScrollState()
    val translationScrollState = rememberScrollState()
    
    LaunchedEffect(displayTranscript) {
        if (displayTranscript.isNotBlank()) transcriptScrollState.animateScrollTo(transcriptScrollState.maxValue)
    }
    LaunchedEffect(displayTranslation) {
        if (displayTranslation.isNotBlank()) translationScrollState.animateScrollTo(translationScrollState.maxValue)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Talky Translate",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = PrimaryModern
                        )
                        Spacer(modifier = Modifier.weight(1f))

                        // Health/Diagnostics Icon
                        IconButton(onClick = { showHealthDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "System Status",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Universal Model Icon (Mowa's Check icon when ready)
                        IconButton(onClick = onOpenDownloadPopup) {
                            val status = if (isModelDownloaded) PackageStatus.READY else universalPkg?.status
                            val iconColor = when (status) {
                                PackageStatus.READY, PackageStatus.INSTALLED -> SuccessGreen
                                PackageStatus.DOWNLOADING, PackageStatus.EXTRACTING -> SecondaryModern
                                PackageStatus.FAILED -> ErrorRed
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            }
                            Icon(
                                imageVector = if (isModelDownloaded || status == PackageStatus.READY || status == PackageStatus.INSTALLED) Icons.Default.Check else AppIcons.Download,
                                contentDescription = "Universal Model Status",
                                tint = iconColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        // Audio Routing Icon (Strict Manual Selection UI)
                        IconButton(onClick = onOpenRoutingPopup) {
                            // 🚀 UI FIX: Icon MUST match manual selection (AudioMode) 
                            // as requested by USER, regardless of connection status.
                            val isManualBluetooth = audioMode == AudioMode.BLUETOOTH
                            val iconColor = if (isManualBluetooth) SecondaryModern else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            
                            Icon(
                                imageVector = if (isManualBluetooth) AppIcons.Bluetooth else AppIcons.Smartphone,
                                contentDescription = "Audio Routing",
                                tint = iconColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            

            // 2. Language Selection Row with Swap Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LanguageSelector(
                    label = "SOURCE",
                    language = sourceLanguage,
                    flag = getFlagForLanguage(sourceLanguage),
                    onClick = { showSourceDialog = true },
                    modifier = Modifier.weight(1f)
                )

                // Swap arrow indicator
                IconButton(
                    onClick = { onSwapLanguages() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = PrimaryModern.copy(alpha = 0.15f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "⇄",
                            fontSize = 18.sp,
                            color = PrimaryModern,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                LanguageSelector(
                    label = "TARGET",
                    language = targetLanguage,
                    flag = getFlagForLanguage(targetLanguage),
                    onClick = { showTargetDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action row with Mode Switch
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isTwoWayModeActive) "BI-DIRECTIONAL CONVERSATION" else "ONE-WAY TRANSLATION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    letterSpacing = 1.2.sp
                )
                
                // 🚀 Mode Toggle Button (Premium Integrated UI)
                TextButton(
                    onClick = onToggleTwoWayMode,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = if (isTwoWayModeActive) SecondaryModern.copy(alpha = 0.1f) else Color.Transparent
                    )
                ) {
                    Icon(
                        imageVector = if (isTwoWayModeActive) Icons.Default.Refresh else Icons.Default.Check,
                        contentDescription = "Toggle Mode",
                        tint = if (isTwoWayModeActive) SecondaryModern else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (isTwoWayModeActive) "TWO-WAY" else "ONE-WAY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isTwoWayModeActive) SecondaryModern else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                }
            }

            // --- SOURCE PANEL ---
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .animatedBorder(
                        borderWidth = if (currentSpeakingSpeaker == "SIDE_A") 3.dp else 2.dp,
                        shape = RoundedCornerShape(20.dp),
                        gradientColors = if (currentSpeakingSpeaker == "SIDE_A") listOf(PrimaryModern, Color.White) else listOf(MaterialTheme.colorScheme.outlineVariant)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = CardBackgroundNavy,
                border = null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    // Source language label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = getFlagForLanguage(sourceLanguage),
                            fontSize = 20.sp
                        )
                        Text(
                            text = sourceLanguage.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = "INPUT",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                letterSpacing = 0.8.sp
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(transcriptScrollState),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (displayTranscript.isBlank() && !isSessionActive)
                                "Speak now... \uD83C\uDF99\uFE0F" else displayTranscript,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = if (displayTranscript.isBlank())
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            else if (isPartial)
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- TARGET PANEL ---
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .shadow(10.dp, RoundedCornerShape(20.dp))
                    .animatedBorder(
                        borderWidth = if (currentSpeakingSpeaker == "SIDE_B") 3.5.dp else 2.5.dp,
                        shape = RoundedCornerShape(20.dp),
                        durationMs = 1600,
                        gradientColors = if (currentSpeakingSpeaker == "SIDE_B") listOf(SecondaryModern, Color.Cyan) else listOf(MaterialTheme.colorScheme.outlineVariant)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = CardBackgroundNavy,
                border = null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    // Target language label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = getFlagForLanguage(targetLanguage),
                            fontSize = 20.sp
                        )
                        Text(
                            text = targetLanguage.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SecondaryModern,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SecondaryModern.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "TRANSLATION",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryModern.copy(alpha = 0.8f),
                                letterSpacing = 0.8.sp
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = SecondaryModern.copy(alpha = 0.10f)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(translationScrollState),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = androidx.compose.ui.text.buildAnnotatedString {
                                if (displayTranslation.isBlank()) {
                                    append("Translation will appear here... ✨")
                                } else {
                                    append(displayTranslation)
                                    currentWordRange?.let { (start, end) ->
                                        if (start in 0..displayTranslation.length && end in 0..displayTranslation.length && start < end) {
                                            addStyle(
                                                style = androidx.compose.ui.text.SpanStyle(
                                                    color = Color.White,
                                                    background = SecondaryModern,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 19.sp,
                                                    shadow = androidx.compose.ui.graphics.Shadow(
                                                        color = Color.Black.copy(alpha = 0.5f),
                                                        offset = androidx.compose.ui.geometry.Offset(1f, 1f),
                                                        blurRadius = 4f
                                                    )
                                                ),
                                                start = start,
                                                end = end
                                            )
                                        }
                                    }
                                }
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = if (displayTranslation.isBlank())
                                SecondaryModern.copy(alpha = 0.35f)
                            else if (isPartial)
                                SecondaryModern.copy(alpha = 0.6f)
                            else
                                SecondaryModern
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Voice Visualizer
            if (isSessionActive) {
                VoiceVisualizer(
                    amplitude = displayAmplitude,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 32.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(52.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 5. Unified Start Session Button
            UnifiedSessionButton(
                appState = localAppState,
                isAutoDownloading = isAutoDownloading,
                onClick = {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) onToggleSession()
                    else permissionsState.launchMultiplePermissionRequest()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (showSourceDialog) {
        LanguageDialog(
            title = "Select Source Language",
            currentLanguageName = sourceLanguage,
            availableLanguages = availableLanguages,
            getFlag = getFlagForLanguage,
            onLanguageSelected = { model ->
                onSetSourceLanguage(model.name)
                showSourceDialog = false
            },
            onDismiss = { showSourceDialog = false }
        )
    }

    if (showTargetDialog) {
        LanguageDialog(
            title = "Select Target Language",
            currentLanguageName = targetLanguage,
            availableLanguages = availableLanguages,
            getFlag = getFlagForLanguage,
            onLanguageSelected = { model ->
                onSetTargetLanguage(model.name)
                showTargetDialog = false
            },
            onDismiss = { showTargetDialog = false }
        )
    }

    if (showDownloadDialog) {
        WhisperDownloadDialog(
            pkg = universalPkg?.copy(status = if (isModelDownloaded) PackageStatus.READY else universalPkg.status),
            downloadSpeed = downloadSpeed,
            statusMessage = statusMessage,
            lastError = lastError,
            onDownload = onDownloadUniversalModel,
            onCancel = onCancelUniversalModel,
            onDelete = onDeleteUniversalModel,
            onDismiss = onDismissDownloadPopup
        )
    }

    if (showAudioRouteDialog) {
        AudioRouteSelectionDialog(
            currentMode = audioMode,
            onSetMode = { mode ->
                onSetAudioMode(mode)
                onDismissRoutingPopup()
            },
            onDismiss = onDismissRoutingPopup
        )
    }

    if (showHealthDialog) {
        AlertDialog(
            onDismissRequest = { showHealthDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = PrimaryModern)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("System Health Status", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text("System Readiness:", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(16.dp))
                    SystemHealthSummary(
                        health = systemHealth,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("Manual System Diagnostics", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    OutlinedButton(
                        onClick = onTestWhisperModel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animatedBorder(2.dp, RoundedCornerShape(50.dp)),
                        border = null
                    ) {
                        Text("Verifying Whisper Model", color = SecondaryModern)
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Button(
                        onClick = onRunManualDiagnostics,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryModern)
                    ) {
                        Text("Run Full Pipeline Test (STT -> TL -> TTS)")
                    }
                }
            },
            confirmButton = { },
            dismissButton = {
                TextButton(onClick = { showHealthDialog = false }) {
                    Text("CLOSE", color = Color.Gray)
                }
            }
        )
    }
}


@Composable
fun AudioRouteSelectionDialog(
    currentMode: AudioMode,
    onSetMode: (AudioMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = SecondaryModern)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Audio Routing", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Select your audio device:", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))

                Surface(
                    onClick = { onSetMode(AudioMode.DEVICE) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentMode == AudioMode.DEVICE) 
                        SecondaryModern.copy(alpha = 0.15f) 
                    else 
                        SurfaceNavy.copy(alpha = 0.9f),
                    border = if (currentMode == AudioMode.DEVICE) 
                        BorderStroke(1.5.dp, SecondaryModern) 
                    else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("📱", fontSize = 24.sp, modifier = Modifier.alpha(if (currentMode == AudioMode.DEVICE) 1f else 0.7f))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Phone Mode", 
                                fontWeight = FontWeight.Bold,
                                color = if (currentMode == AudioMode.DEVICE) SecondaryModern else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Phone mic + Loud speaker", 
                                style = MaterialTheme.typography.bodySmall, 
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        if (currentMode == AudioMode.DEVICE) {
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Default.Check, null, tint = SecondaryModern, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Surface(
                    onClick = { onSetMode(AudioMode.BLUETOOTH) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentMode == AudioMode.BLUETOOTH) 
                        SecondaryModern.copy(alpha = 0.15f) 
                    else 
                        SurfaceNavy.copy(alpha = 0.9f),
                    border = if (currentMode == AudioMode.BLUETOOTH) 
                        BorderStroke(1.5.dp, SecondaryModern) 
                    else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("🎧", fontSize = 24.sp, modifier = Modifier.alpha(if (currentMode == AudioMode.BLUETOOTH) 1f else 0.7f))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Bluetooth Mode", 
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentMode == AudioMode.BLUETOOTH) SecondaryModern else MaterialTheme.colorScheme.onSurface
                                )
                                if (currentMode == AudioMode.BLUETOOTH) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = SecondaryModern.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            "AUTO ✓",
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SecondaryModern,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                            Text(
                                "Earpod mic + Earpod speaker", 
                                style = MaterialTheme.typography.bodySmall, 
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                if (currentMode == AudioMode.BLUETOOTH) {
                            Icon(Icons.Default.Check, null, tint = SecondaryModern, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Auto-routing info note
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SecondaryModern.copy(alpha = 0.07f)
                ) {
                    Text(
                        "💡 Connect your Earpods to automatically switch to Bluetooth mode. Disconnecting them will revert gracefully to Phone mode.",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE", color = Color.Gray) } }
    )
}

@Composable
fun WhisperDownloadDialog(
    pkg: LanguagePackage?,
    downloadSpeed: String,
    statusMessage: String,
    lastError: String?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Download, null, tint = PrimaryModern)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Universal Whisper Model", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                pkg?.let {
                    Text(text = "Whisper Base Q5", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Offline speech-to-text engine required for voice translations.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(24.dp))

                    val status = it.status
                    when (status) {
                        PackageStatus.READY, PackageStatus.INSTALLED -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Check, null, tint = SuccessGreen, modifier = Modifier.size(56.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("✅ Model Downloaded", color = SuccessGreen, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                Spacer(Modifier.height(4.dp))
                                Text("Ready for Translation", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(Modifier.height(24.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                                Spacer(Modifier.height(16.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Status:", fontSize = 12.sp, color = Color.Gray)
                                    Text("Whisper Engine: READY ✅", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("File Size:", fontSize = 12.sp, color = Color.Gray)
                                    Text("~57 MB", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        PackageStatus.DOWNLOADING -> {
                            val animatedProgress by animateFloatAsState(targetValue = it.downloadProgress ?: 0f, label = "p")
                            LinearProgressIndicator(progress = { animatedProgress }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), color = SecondaryModern, trackColor = SecondaryModern.copy(alpha = 0.1f))
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${(animatedProgress * 100).toInt()}% Done", fontSize = 12.sp)
                                Text(downloadSpeed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        PackageStatus.EXTRACTING -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                CircularProgressIndicator(modifier = Modifier.size(40.dp), color = SecondaryModern)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = if (statusMessage.isNotBlank()) statusMessage else "Processing model...",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        PackageStatus.FAILED -> {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text("Model download failed.", color = ErrorRed, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                // Show the specific error from the model manager (e.g. Storage Full or 404)
                                Text(
                                    text = lastError ?: "Please check your network connection and try again.",
                                    fontSize = 13.sp,
                                    color = ErrorRed.copy(alpha = 0.8f)
                                )
                            }
                        }
                        else -> {
                            Text("A high-accuracy offline Speech-to-Text model is required for fast and accurate voice recognition without the internet.")
                        }
                    }
                }
            }
        },
        confirmButton = {
            pkg?.let {
                when (it.status) {
                    PackageStatus.NOT_DOWNLOADED, PackageStatus.FAILED -> { Button(onClick = onDownload, colors = ButtonDefaults.buttonColors(containerColor = PrimaryModern)) { Text("DOWNLOAD") } }
                    PackageStatus.DOWNLOADING -> { Button(onClick = onCancel, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text("STOP") } }
                    PackageStatus.READY, PackageStatus.INSTALLED -> { Button(onClick = onDelete, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text("DELETE") } }
                    else -> {}
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE", color = Color.Gray) } }
    )
}




