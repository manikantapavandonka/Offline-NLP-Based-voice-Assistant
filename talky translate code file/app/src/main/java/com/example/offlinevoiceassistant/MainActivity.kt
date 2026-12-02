package com.example.offlinevoiceassistant

import androidx.activity.viewModels
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.offlinevoiceassistant.ui.AppIcons
import com.example.offlinevoiceassistant.ui.AppNavGraph
import com.example.offlinevoiceassistant.ui.MainViewModel
import com.example.offlinevoiceassistant.ui.Screen
import com.example.offlinevoiceassistant.ui.modifiers.*
import com.example.offlinevoiceassistant.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import android.os.Build
import com.example.offlinevoiceassistant.ui.HomeScreen
import com.example.offlinevoiceassistant.data.PreferencesManager
import javax.inject.Inject
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.ui.platform.LocalContext

@dagger.hilt.android.AndroidEntryPoint
class MainActivity : ComponentActivity() {
    
    private val viewModel: MainViewModel by viewModels()
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        viewModel.onPermissionsResult(
            recordAudio = permissions[Manifest.permission.RECORD_AUDIO] ?: false,
            bluetooth = permissions[Manifest.permission.BLUETOOTH_CONNECT] ?: true
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            
            LaunchedEffect(Unit) {
                val permissionsToRequest = mutableListOf(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
                }
                requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
            }

            OfflineVoiceAssistantTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainContent(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun MainContent(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route ?: Screen.Home.route
    
    val snackbarHostState = remember { SnackbarHostState() }
    val isListening by viewModel.isListening.collectAsState()
    val context = LocalContext.current

    val window = (context as? ComponentActivity)?.window
    LaunchedEffect(isListening) {
        if (isListening) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collectLatest { message ->
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    val showBottomBar = remember(currentRoute) {
        currentRoute in listOf(
            Screen.Home.route,
            Screen.Translate.route,
            Screen.Languages.route, 
            Screen.Settings.route
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                FloatingNavigationBar(
                    currentRoute = currentRoute,
                    isListening = isListening,
                    onNavigate = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(bottom = 16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            AppNavGraph(
                navController = navController,
                viewModel = viewModel
            )
        }
    }
}

@Composable
fun FloatingNavigationBar(
    currentRoute: String,
    isListening: Boolean = false,
    onNavigate: (String) -> Unit
) {
    val items = remember { listOf("Home", "Translate", "Languages", "Settings") }
    val icons = remember {
        listOf(
            AppIcons.Mic,
            AppIcons.Translate,
            AppIcons.Language,
            Icons.Default.Settings
        )
    }
    val routes = remember {
        listOf(
            Screen.Home.route,
            Screen.Translate.route,
            Screen.Languages.route, 
            Screen.Settings.route
        )
    }

    val isDark = isSystemInDarkTheme()
    val navShape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .height(60.dp)
                .fillMaxWidth()
                .then(if (!isDark) Modifier.animatedBorder(3.dp, navShape) else Modifier),
            shape = navShape,
            color = MaterialTheme.colorScheme.surface, 
            border = if (isDark) BorderStroke(
                1.dp, 
                Color.White.copy(alpha = 0.12f)
            ) else null,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                routes.forEachIndexed { index, route ->
                    val isSelected = currentRoute == route
                    val isHomeTab = route == Screen.Home.route
                    val isLive = isHomeTab && isListening
                    
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onNavigate(route) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.8f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PrimaryModern.copy(alpha = 0.15f))
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            val iconScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.25f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "iconScale"
                            )

                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = icons[index],
                                    contentDescription = items[index],
                                    modifier = Modifier.size(24.dp).scale(iconScale),
                                    tint = if (isLive) PrimaryModern else if (isSelected) PrimaryModern else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = items[index],
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) PrimaryModern else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}
