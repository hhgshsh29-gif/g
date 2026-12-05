package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BridgeTab
import com.example.ui.BridgeViewModel
import com.example.ui.screens.AgentsDocScreen
import com.example.ui.screens.BridgeDashboardScreen
import com.example.ui.screens.BridgePromptsOverlay
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.PonteLocalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PonteLocalTheme {
                val vm: BridgeViewModel = viewModel()
                val runtimeState by vm.runtimeState.collectAsStateWithLifecycle()

                // Protect screen against screenshots/recording whenever token is revealed
                LaunchedEffect(runtimeState.isTokenRevealed) {
                    if (runtimeState.isTokenRevealed) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                PonteLocalRoot(viewModel = vm)
            }
        }
    }
}

private data class NavDestination(
    val tab: BridgeTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PonteLocalRoot(viewModel: BridgeViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val authorizedFolders by viewModel.authorizedFolders.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val hardwarePermissions by viewModel.hardwarePermissions.collectAsStateWithLifecycle()
    val osPermissions by viewModel.osPermissions.collectAsStateWithLifecycle()
    val isTorchOn by viewModel.isTorchOn.collectAsStateWithLifecycle()
    val activePrompt by viewModel.activePrompt.collectAsStateWithLifecycle()
    val agentsMarkdown by viewModel.agentsMarkdown.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val blockedCount by viewModel.securityBlockedCount.collectAsStateWithLifecycle()
    val activeModuleCount by viewModel.activeModuleCount.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOsPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // BackHandler returns to Dashboard from secondary tabs
    BackHandler(enabled = selectedTab != BridgeTab.DASHBOARD) {
        viewModel.selectTab(BridgeTab.DASHBOARD)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshOsPermissions()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshOsPermissions()
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshOsPermissions()
    }

    val openSafFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.addSafFolder(uri)
        }
    }

    val exportAgentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            viewModel.exportAgentsMarkdown(uri)
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(BridgeTab.DASHBOARD, R.string.nav_bridge, Icons.Filled.Hub, Icons.Outlined.Hub, "nav_tab_dashboard"),
            NavDestination(BridgeTab.PERMISSIONS, R.string.nav_permissions, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_tab_permissions"),
            NavDestination(BridgeTab.AGENTS, R.string.nav_agents, Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_tab_agents"),
            NavDestination(BridgeTab.HISTORY, R.string.nav_history, Icons.Filled.History, Icons.Outlined.History, "nav_tab_history")
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(text = stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(text = stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)

                    when (selectedTab) {
                        BridgeTab.DASHBOARD -> BridgeDashboardScreen(
                            runtimeState = runtimeState,
                            accessibilityConnected = accessibilityConnected,
                            folderCount = authorizedFolders.size,
                            activeModuleCount = activeModuleCount,
                            historyCount = historyEntries.size,
                            blockedCount = blockedCount,
                            onToggleBridge = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !osPermissions.notificationsGranted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.toggleBridge(enable)
                            },
                            onStopAll = { viewModel.stopAllEmergency() },
                            onCopyToken = { viewModel.copySessionToken() },
                            onRotateToken = { viewModel.rotateToken() },
                            onToggleTokenVisibility = { viewModel.setTokenRevealed(it) },
                            onCopyAgentsMd = { viewModel.copyAgentsMarkdown() },
                            onNavigateTab = { viewModel.selectTab(it) },
                            modifier = contentModifier
                        )

                        BridgeTab.PERMISSIONS -> PermissionsScreen(
                            accessibilityConnected = accessibilityConnected,
                            folders = authorizedFolders,
                            hardwarePermissions = hardwarePermissions,
                            osPermissions = osPermissions,
                            isTorchOn = isTorchOn,
                            onOpenAccessibilitySettings = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }.onFailure {
                                    viewModel.showMessage("Não foi possível abrir as configurações de Acessibilidade.")
                                }
                            },
                            onAddSafFolder = { openSafFolderLauncher.launch(null) },
                            onRevokeSafFolder = { viewModel.revokeSafFolder(it) },
                            onToggleSensors = { viewModel.setAllowSensors(it) },
                            onToggleLocation = { enable ->
                                viewModel.setAllowLocation(enable)
                                if (enable && !osPermissions.locationGranted) {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                }
                            },
                            onRequestLocationPermission = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                )
                            },
                            onToggleTorch = { enable ->
                                viewModel.setAllowTorch(enable)
                                if (enable && !osPermissions.cameraGranted) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onRequestCameraPermission = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = contentModifier
                        )

                        BridgeTab.AGENTS -> AgentsDocScreen(
                            markdown = agentsMarkdown,
                            onCopyAgentsMd = { viewModel.copyAgentsMarkdown() },
                            onExportAgentsMd = { exportAgentsLauncher.launch("AGENTS.md") },
                            modifier = contentModifier
                        )

                        BridgeTab.HISTORY -> HistoryScreen(
                            entries = historyEntries,
                            onClearHistory = { viewModel.clearHistory() },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    BridgePromptsOverlay(
        activePrompt = activePrompt,
        onFileConfirmDecision = { approved -> viewModel.approveActiveFileConfirmation(approved) },
        onThreeOptionSelect = { idx -> viewModel.selectActiveDialogOption(idx) }
    )
}
