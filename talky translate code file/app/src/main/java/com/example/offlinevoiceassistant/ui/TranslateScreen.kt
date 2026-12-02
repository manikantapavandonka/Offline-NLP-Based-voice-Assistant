package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.model.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import com.example.offlinevoiceassistant.model.LanguageModel
import com.example.offlinevoiceassistant.ui.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreen(
    viewModel: MainViewModel
) {
    val sourceLanguage by viewModel.sourceLanguage.collectAsState()
    val targetLanguage by viewModel.targetLanguage.collectAsState()
    val availableLanguages by viewModel.availableLanguages.collectAsState()
    val translateInputText by viewModel.translateInputText.collectAsState()
    val translateOutputText by viewModel.translateOutputText.collectAsState()
    val isPreparing by viewModel.isPreparing.collectAsState()
    val currentWordRange by viewModel.currentWordRange.collectAsState()
    val isTtsSpeaking by viewModel.isTtsSpeaking.collectAsState()

    TranslateScreenContent(
        sourceLanguage = sourceLanguage,
        targetLanguage = targetLanguage,
        inputText = translateInputText,
        outputText = translateOutputText,
        availableLanguages = availableLanguages,
        isTranslating = isPreparing,
        isSpeaking = isTtsSpeaking,
        currentWordRange = currentWordRange,
        getFlagForLanguage = { viewModel.getFlagForLanguage(it) },
        onSourceLangClick = { viewModel.setSourceLanguage(it) },
        onTargetLangClick = { viewModel.setTargetLanguage(it) },
        onInputChange = { viewModel.onTranslateInputChanged(it) },
        onTranslate = { viewModel.translateText() },
        onSpeakResult = { viewModel.speakTranslateResult() },
        onSwapLanguages = { viewModel.swapLanguages() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreenContent(
    sourceLanguage: String,
    targetLanguage: String,
    inputText: String,
    outputText: String,
    availableLanguages: List<LanguageModel>,
    isTranslating: Boolean,
    isSpeaking: Boolean,
    currentWordRange: Pair<Int, Int>?,
    getFlagForLanguage: (String) -> String,
    onSourceLangClick: (String) -> Unit,
    onTargetLangClick: (String) -> Unit,
    onInputChange: (String) -> Unit,
    onTranslate: () -> Unit,
    onSpeakResult: () -> Unit,
    onSwapLanguages: () -> Unit
) {
    var showSourceDialog by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "TEXT TRANSLATOR",
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp,
                        color = PrimaryModern,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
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

            // 1. Language Selectors
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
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
                    onClick = { if (!isTranslating) onSwapLanguages() },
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

            Spacer(modifier = Modifier.height(28.dp))

            // 2. Input Section
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.4f)
                    .shadow(4.dp, RoundedCornerShape(20.dp))
                    .animatedBorder(2.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = CardBackgroundNavy,
                border = null
            ) {
                Box(modifier = Modifier.padding(16.dp)) {
                    TextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        placeholder = { 
                            Column {
                                Text("Type your message here...", color = Color.Gray.copy(alpha = 0.5f), fontSize = 14.sp)
                                Text("Ex: meeru ela unnaru", color = Color.Gray.copy(alpha = 0.3f), fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        trailingIcon = {
                            if (inputText.isNotBlank()) {
                                IconButton(onClick = { onInputChange("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Clear text",
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. Translate Button
            Button(
                onClick = onTranslate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryModern
                ),
                enabled = inputText.isNotBlank() && !isTranslating
            ) {
                if (isTranslating) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("TRANSLATE NOW", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // 4. Output Section
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.55f)
                    .shadow(8.dp, RoundedCornerShape(24.dp))
                    .animatedBorder(2.5.dp, RoundedCornerShape(24.dp), durationMs = 1600),
                shape = RoundedCornerShape(24.dp),
                color = CardBackgroundNavy,
                border = null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "RESULT (${targetLanguage.uppercase()})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SecondaryModern,
                            letterSpacing = 1.sp
                        )
                        
                        if (outputText.isNotBlank()) {
                            val context = LocalContext.current
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("translation", outputText))
                                        Toast.makeText(context, "Mowa, copy chesesa!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy result",
                                        tint = SecondaryModern.copy(alpha = 0.5f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                
                                Spacer(modifier = Modifier.width(8.dp))

                                IconButton(
                                    onClick = onSpeakResult,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(
                                            if (isSpeaking) SecondaryModern else SecondaryModern.copy(alpha = 0.1f),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking) AppIcons.SoundOn else AppIcons.Sound,
                                        contentDescription = "Speak Result",
                                        tint = if (isSpeaking) Color.White else SecondaryModern,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = if (outputText.isBlank()) Alignment.Center else Alignment.TopStart
                    ) {
                        if (outputText.isBlank()) {
                            Text(
                                "Your translation will appear here!",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                // 🚀 Premium Highlight Logic: Word-Sync Color & Size Scale (Problem 6 Fix)
                                val annotatedString = remember(outputText, currentWordRange) {
                                    androidx.compose.ui.text.buildAnnotatedString {
                                        append(outputText)
                                        currentWordRange?.let { (start, end) ->
                                            if (start >= 0 && end <= outputText.length && start < end) {
                                                addStyle(
                                                    style = androidx.compose.ui.text.SpanStyle(
                                                        color = Color(0xFF00FFE7), // Vibrant Teal Hover
                                                        fontSize = 24.sp, // +2px Size Increase
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    start = start,
                                                    end = end
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = annotatedString,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = 22.sp,
                                        lineHeight = 30.sp
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

    // Dialogs
    if (showSourceDialog) {
        LanguageDialog(
            title = "Select Source Language",
            currentLanguageName = sourceLanguage,
            availableLanguages = availableLanguages,
            getFlag = getFlagForLanguage,
            onLanguageSelected = { model ->
                onSourceLangClick(model.name)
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
                onTargetLangClick(model.name)
                showTargetDialog = false
            },
            onDismiss = { showTargetDialog = false }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun TranslateScreenPreview() {
    OfflineVoiceAssistantTheme {
        TranslateScreenContent(
            sourceLanguage = "English",
            targetLanguage = "Telugu",
            inputText = "Hello",
            outputText = "నమస్కారం",
            availableLanguages = emptyList(),
            isTranslating = false,
            isSpeaking = false,
            currentWordRange = Pair(0, 4),
            getFlagForLanguage = { "🏳️" },
            onSourceLangClick = {},
            onTargetLangClick = {},
            onInputChange = {},
            onTranslate = {},
            onSpeakResult = {},
            onSwapLanguages = {}
        )
    }
}




