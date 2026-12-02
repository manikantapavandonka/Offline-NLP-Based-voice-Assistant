package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.model.*

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.offlinevoiceassistant.model.LanguageModel
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = modifier.animatedBorder(2.dp, shape),
        shape = shape,
        color = CardBackgroundNavy,
        border = null // border fully controlled by animatedBorder modifier
    ) {
        content()
    }
}

@Composable
fun LanguageSelector(
    label: String,
    language: String,
    modifier: Modifier = Modifier,
    flag: String = "🏳️",
    onClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(14.dp)

    Surface(
        onClick = onClick,
        shape = shape,
        color = CardBackgroundNavy,
        border = null,
        modifier = modifier
            .height(52.dp) // Fixed height to prevent excessive vertical space
            .clip(shape)
            .shadow(if (isDark) 0.dp else 2.dp, shape)
            .animatedBorder(1.5.dp, shape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = flag,
                fontSize = 20.sp
            )
            
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = label,
                    fontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    lineHeight = 10.sp
                )
                Text(
                    text = language,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun LanguageDialog(
    title: String,
    currentLanguageName: String,
    availableLanguages: List<LanguageModel>,
    getFlag: (String) -> String = { "🏳️" },
    onLanguageSelected: (LanguageModel) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    
    val filteredLanguages = androidx.compose.runtime.remember(searchQuery, availableLanguages) {
        if (searchQuery.isBlank()) availableLanguages
        else availableLanguages.filter { it.name.contains(searchQuery, ignoreCase = true) || it.code.contains(searchQuery, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
        containerColor = MaterialTheme.colorScheme.surface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        text = {
            Column {
                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    placeholder = { Text("Search language...", color = Color.Gray, fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color.Gray)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SecondaryModern,
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
                
                if (filteredLanguages.isEmpty()) {
                     Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                         Text("No languages found", color = Color.Gray)
                     }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp) // Limit height to keep dialog sane
                    ) {
                        items(filteredLanguages) { lang ->
                            val isSelected = currentLanguageName == lang.name
                            Surface(
                                onClick = { onLanguageSelected(lang) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp)),
                                color = if (isSelected) PrimaryModern.copy(alpha = 0.2f) else Color.Transparent,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${getFlag(lang.name)} ${lang.name}",
                                            color = if (isSelected) SecondaryModern else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 18.sp
                                        )
                                        Text(
                                            text = when {
                                                lang.isDownloaded -> "Ready"
                                                lang.downloadProgress > 0f -> "Downloading ${(lang.downloadProgress * 100).toInt()}%"
                                                else -> "Not downloaded"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = when {
                                                lang.isDownloaded -> SuccessGreen
                                                lang.downloadProgress > 0f -> SecondaryModern
                                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            }
                                        )
                                    }
                                    
                                    if (lang.isDownloaded) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Ready",
                                            tint = SuccessGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else if (lang.downloadProgress > 0f) {
                                        CircularProgressIndicator(
                                            progress = { lang.downloadProgress },
                                            modifier = Modifier.size(20.dp),
                                            color = SecondaryModern,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.Download,
                                            contentDescription = "Download required",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = SecondaryModern)
            }
        }
    )
}

@Composable
fun AcademicStatusCard(state: BackendStatus) {
    val shape = RoundedCornerShape(12.dp)
    
    Surface(
        shape = shape,
        color = CardBackgroundNavy,
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .animatedBorder(2.dp, shape)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(
                        when (state) {
                            BackendStatus.IDLE -> Color.Gray
                            BackendStatus.DOWNLOADED -> Color.Yellow
                            BackendStatus.LOADING -> Color.Cyan
                            BackendStatus.READY -> Color.Blue
                            BackendStatus.RUNNING -> Color.Green
                            BackendStatus.ERROR -> Color.Red
                        },
                        CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "System State: ${state.name}",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun VoiceVisualizer(
    amplitude: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 32, // Increased count for smoother look
    barWidth: Dp = 4.dp
) {
    // Two colors only: Red and Blue
    val activeGradient = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFF1742), // Red
                Color(0xFF2979FF), // Blue
                Color(0xFFFF1742)  // Red (to loop smoothly)
            )
        )
    }
    val idleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)

    // 🚀 VISUALIZER SMOOTHNESS FIX: 
    // High-frequency (50Hz) amplitude streams conflict with Compose `spring` physics, creating a stuck/forceful look.
    // A fast `tween` smoothly glides between values without velocity resetting!
    val smoothedAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 100, easing = FastOutLinearInEasing),
        label = "amplitude"
    )

    // Continuous wave animation for idle state
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        
        // Calculate spacing
        val totalBarWidth = barWidth.toPx()
        val gap = (width - (barCount * totalBarWidth)) / (barCount - 1).coerceAtLeast(1)
        
        for (i in 0 until barCount) {
            val progress = i.toFloat() / (barCount - 1)
            
            // Gaussian window for the "wave" shape (taller in middle)
            val window = exp(-4f * (progress - 0.5f) * (progress - 0.5f))
            
            // Idle wave movement
            val wave = sin(phase + progress * 2 * PI.toFloat()) * 0.1f
            
            // Combine smoothed amplitude with window and wave
            // Base height + (amplitude * window) + wave
            val barHeightPercent = 0.1f + (smoothedAmp * 0.8f * window) + (wave * window)
            
            val actualBarHeight = (barHeightPercent * height).coerceAtLeast(totalBarWidth) // Min height is width (dot)
            
            val x = i * (totalBarWidth + gap)
            val y = centerY - (actualBarHeight / 2f)
            
            val isActive = smoothedAmp > 0.05f
            
            drawRoundRect(
                brush = if (isActive) activeGradient else SolidColor(idleColor),
                topLeft = Offset(x, y),
                size = Size(totalBarWidth, actualBarHeight),
                cornerRadius = CornerRadius(totalBarWidth / 2f)
            )
        }
    }
}

@Composable
fun AudioSelectionDialog(
    onBluetoothSelected: () -> Unit,
    onDeviceSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Text(
                "Choose Audio Input Method", 
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            ) 
        },
        containerColor = CardBackgroundNavy,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        icon = { Icon(AppIcons.Mic, contentDescription = null, tint = SecondaryModern) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Please select how you want to capture and hear audio. This is required to start your translation session.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(24.dp))
                
                // Bluetooth Button
                Button(
                    onClick = onBluetoothSelected,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryModern),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(AppIcons.Bluetooth, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Connect / Use Bluetooth", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(16.dp))

                
                // Device Button
                OutlinedButton(
                    onClick = onDeviceSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animatedBorder(2.dp, RoundedCornerShape(12.dp)),
                    border = null,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(AppIcons.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Use Device Audio", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = Color.Gray)
            }
        }
    )
}

@Composable
fun SystemHealthSummary(
    health: SystemHealth,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.height(44.dp),
        cornerRadius = 22.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HealthIndicator(label = "MIC", isOk = health.micOk)
            HealthIndicator(label = "STT", isOk = health.sttOk)
            HealthIndicator(label = "TL", isOk = health.translationOk)
            HealthIndicator(label = "TTS", isOk = health.ttsOk)
        }
    }
}

@Composable
private fun HealthIndicator(
    label: String,
    isOk: Boolean
) {
    val color = if (isOk) Color(0xFF4CAF50) else Color(0xFFF44336)
    val nameColor = if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.7f)
    
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
                .shadow(elevation = 2.dp, shape = CircleShape)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = nameColor
        )
    }
}

@Composable
fun TranscriptItem(
    sourceText: String,
    translatedText: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    val alignment = if (isPrimary) Alignment.Start else Alignment.End
    
    val backgroundColor = if (isPrimary) {
        CardBackgroundNavy.copy(alpha = 0.9f) // Deep Navy highlight
    } else {
        CardBackgroundNavy
    }
    
    // Updated radius to 16dp per user's "Perfect UI" spec
    val cornerRadius = 16.dp
    val bubbleShape = if (isPrimary)
        RoundedCornerShape(topStart = 0.dp, topEnd = cornerRadius, bottomEnd = cornerRadius, bottomStart = cornerRadius)
    else
        RoundedCornerShape(topStart = cornerRadius, topEnd = 0.dp, bottomEnd = cornerRadius, bottomStart = cornerRadius)

    Column(
        modifier = modifier.padding(bottom = 8.dp).fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f) // Wider for better reading space
                .background(backgroundColor, bubbleShape)
                .padding(12.dp) // Reduced padding per user request
        ) {
            Text(
                text = if (isPrimary) "USER (INPUT)" else "HOST (OUTPUT)",
                fontSize = 12.sp, // Clearer label
                fontWeight = FontWeight.ExtraBold,
                color = if (isPrimary) SecondaryModern else TertiaryModern,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Text(
                text = sourceText,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                lineHeight = 24.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            )
            Text(
                text = translatedText,
                fontSize = 22.sp, // Larger translation text for comfort
                color = if (isPrimary) SecondaryModern else TertiaryModern,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Type here..."
) {
    val shape = RoundedCornerShape(24.dp)
    
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(4.dp, shape)
            .animatedBorder(2.dp, shape),
        shape = shape,
        color = CardBackgroundNavy,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(placeholder, color = Color.Gray, fontSize = 14.sp) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSend = { onSend() }
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp)
            )
            
            if (value.isNotBlank()) {
                IconButton(
                    onClick = onSend,
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            Brush.linearGradient(listOf(SecondaryModern, PrimaryModern)),
                            CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Check, // Using Check as a "send/translate" icon
                        contentDescription = "Translate",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedSessionButton(
    appState: BackendStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isAutoDownloading: Boolean = false
) {
    val isRunning = appState == BackendStatus.RUNNING
    val isReady = appState == BackendStatus.READY || appState == BackendStatus.DOWNLOADED
    val isLoading = appState == BackendStatus.LOADING || isAutoDownloading
    
    val canClick = isReady || isRunning || isLoading || !isAutoDownloading
    
    val buttonColor = when {
        isRunning -> ErrorRed
        isLoading -> SecondaryModern.copy(alpha = 0.8f) 
        isReady -> SecondaryModern // Blue for Ready
        else -> Color.DarkGray.copy(alpha = 0.6f) // Dull color for missing
    }
    
    val contentColor = if (canClick) Color.White else Color.White.copy(alpha = 0.5f)
    
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRunning || isLoading) 1.05f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Surface(
        onClick = { if (canClick) onClick() },
        modifier = modifier
            .graphicsLayer(scaleX = pulseScale, scaleY = pulseScale)
            .shadow(if (canClick) 8.dp else 2.dp, RoundedCornerShape(20.dp))
            .animatedBorder(
                borderWidth = 2.dp, 
                shape = RoundedCornerShape(20.dp), 
                durationMs = if (isRunning) 1200 else 2000
            ),
        shape = RoundedCornerShape(20.dp),
        color = buttonColor,
        contentColor = contentColor,
        border = null
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = when {
                            isRunning -> Icons.Default.Close
                            isReady -> AppIcons.Mic
                            else -> AppIcons.Download
                        },
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = contentColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = when {
                        isRunning -> "STOP SESSION"
                        isAutoDownloading -> "PREPARING..."
                        isLoading -> "INITIALIZING..."
                        isReady -> "START SESSION"
                        else -> "DOWNLOAD MODELS"
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 1.sp,
                    color = contentColor
                )
            }
        }
    }
}




