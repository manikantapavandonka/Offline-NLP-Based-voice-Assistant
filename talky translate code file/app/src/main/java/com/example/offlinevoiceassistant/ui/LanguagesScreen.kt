package com.example.offlinevoiceassistant.ui

import com.example.offlinevoiceassistant.model.*

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagesScreen(
    viewModel: LanguagesViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onLanguageSelected: (String) -> Unit
) {
    val mlkitPackages by viewModel.availablePackages.collectAsState()
    
    LanguagesScreenContent(
        packages = mlkitPackages,
        onBack = onBack,
        onLanguageSelected = onLanguageSelected,
        onDownload = { id -> viewModel.downloadPackage(id) },
        onCancelDownload = { viewModel.cancelDownload(it) },
        onDeleteTranslationModel = { id -> viewModel.deletePackage(id) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagesScreenContent(
    packages: List<LanguagePackage>,
    onBack: () -> Unit,
    onLanguageSelected: (String) -> Unit,
    onDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteTranslationModel: (String) -> Unit
) {
    var packageToDelete by remember { mutableStateOf<LanguagePackage?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredPackages = if (searchQuery.isBlank()) packages
        else packages.filter { it.name.contains(searchQuery, ignoreCase = true) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { 
                    Text(
                        "LANGUAGE PACKAGES", 
                        fontWeight = FontWeight.ExtraBold, 
                        letterSpacing = 1.sp
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                placeholder = { Text("Search languages...", color = Color.Gray) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color.Gray)
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
            ) {
                items(filteredPackages, key = { it.id }) { pkg ->
                    TranslationModelItem(
                        pkg = pkg,
                        onDownload = { onDownload(pkg.id) },
                        onCancel = { onCancelDownload(pkg.id) },
                        onDeleteRequest = { packageToDelete = pkg },
                        onSelect = { onLanguageSelected(pkg.name) }
                    )
                }
            }
        }
    }

    if (packageToDelete != null) {
        AlertDialog(
            onDismissRequest = { packageToDelete = null },
            title = { Text("Delete ${packageToDelete?.name}?", fontWeight = FontWeight.Bold) },
            text = { Text("Offline model will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        packageToDelete?.let { onDeleteTranslationModel(it.id) }
                        packageToDelete = null
                    }
                ) { Text("DELETE", color = ErrorRed) }
            },
            dismissButton = {
                TextButton(onClick = { packageToDelete = null }) { Text("CANCEL") }
            }
        )
    }
}


@Preview(showBackground = true)
@Composable
fun LanguagesScreenPreview() {
    OfflineVoiceAssistantTheme {
        LanguagesScreenContent(
            packages = listOf(
                LanguagePackage("en", "English", "🇺🇸", status = PackageStatus.INSTALLED, translationStatus = PackageStatus.INSTALLED, modelUrl = "", dirName = "en"),
                LanguagePackage("te", "Telugu", "🇮🇳", status = PackageStatus.NOT_DOWNLOADED, translationStatus = PackageStatus.NOT_DOWNLOADED, modelUrl = "", dirName = "te"),
                LanguagePackage("hi", "Hindi", "🇮🇳", status = PackageStatus.DOWNLOADING, translationStatus = PackageStatus.DOWNLOADING, downloadProgress = 0.45f, modelUrl = "", dirName = "hi")
            ),
            onBack = {},
            onLanguageSelected = {},
            onDownload = {},
            onCancelDownload = {},
            onDeleteTranslationModel = {}
        )
    }
}

@Composable
fun TranslationModelItem(
    pkg: LanguagePackage,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDeleteRequest: () -> Unit,
    onSelect: () -> Unit
) {
    val status = pkg.translationStatus
    val isInstalled = status == PackageStatus.INSTALLED
    val isDownloading = status == PackageStatus.DOWNLOADING
    val isExtracting = status == PackageStatus.EXTRACTING

    // Optimized Card structure
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardBackgroundNavy
        ),
        // Add animated rotating border for installed packages
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isInstalled)
                    Modifier.animatedBorder(2.dp, RoundedCornerShape(16.dp))
                else
                    Modifier.animatedBorder(1.5.dp, RoundedCornerShape(16.dp), durationMs = 3000)
            )
            .clickable(enabled = isInstalled) { onSelect() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Status Icon Box removed to clean up redundant globes
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pkg.flagEmoji} ${pkg.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            isInstalled -> "Ready for Offline"
                            isDownloading -> "Downloading... ${(pkg.downloadProgress?.times(100))?.toInt() ?: 0}%"
                            isExtracting -> "Installing..."
                            status == PackageStatus.FAILED -> "Download Failed"
                            else -> "Available Offline"
                        },
                        color = if (isInstalled) SecondaryModern else Color.Gray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                // Action controls
                when (status) {
                    PackageStatus.NOT_DOWNLOADED -> {
                        IconButton(
                            onClick = onDownload,
                            modifier = Modifier.background(PrimaryModern, CircleShape).size(30.dp)
                        ) {
                            Icon(AppIcons.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    PackageStatus.DOWNLOADING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                progress = { pkg.downloadProgress ?: 0f },
                                modifier = Modifier.size(20.dp),
                                color = SecondaryModern,
                                strokeWidth = 2.dp
                            )
                            IconButton(onClick = onCancel) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    PackageStatus.EXTRACTING -> {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SecondaryModern, strokeWidth = 2.dp)
                    }
                    PackageStatus.INSTALLED, PackageStatus.READY -> {
                        IconButton(onClick = onDeleteRequest) {
                            Icon(
                                imageVector = AppIcons.Delete, 
                                contentDescription = "Delete model", 
                                tint = ErrorRed.copy(alpha = 0.8f), 
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    PackageStatus.FAILED -> {
                        IconButton(onClick = onDownload) {
                            Icon(Icons.Default.Settings, contentDescription = "Retry", tint = Color.Gray)
                        }
                    }
                }
            }
            
            // Minimal progress bar
            if (isDownloading) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { pkg.downloadProgress ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape),
                    color = SecondaryModern
                )
            }
        }
    }
}



