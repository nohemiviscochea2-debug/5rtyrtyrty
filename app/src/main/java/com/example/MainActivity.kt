package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.game.GameActivity
import com.example.ui.LaunchUiState
import com.example.ui.LauncherViewModel
import com.example.ui.components.LiveConsoleSheet
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.ControlsEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InstancesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.KubeLaunchTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary

private enum class LauncherTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    INSTANCES(R.string.nav_instances, Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy),
    ACCOUNTS(R.string.nav_accounts, Icons.Rounded.People, Icons.Outlined.PeopleOutline),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as KubeLaunchApp).container

        setContent {
            KubeLaunchTheme {
                val vm: LauncherViewModel = viewModel(factory = LauncherViewModel.Factory(container))
                KubeLaunchRoot(vm = vm)
            }
        }
    }
}

@Composable
private fun KubeLaunchRoot(vm: LauncherViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val instances by vm.instances.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val touchLayout by vm.touchLayout.collectAsStateWithLifecycle()
    val manifestState by vm.manifestState.collectAsStateWithLifecycle()
    val launchState by vm.launchState.collectAsStateWithLifecycle()
    val memoryInfo by vm.memoryInfo.collectAsStateWithLifecycle()
    val runtimes by vm.runtimes.collectAsStateWithLifecycle()
    val cacheSizeMb by vm.cacheSizeMb.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val feedbackBanner by vm.feedbackBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(LauncherTab.HOME) }
    var showConsoleSheet by remember { mutableStateOf(false) }
    var showControlsEditor by remember { mutableStateOf(false) }

    LaunchedEffect(feedbackBanner) {
        feedbackBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearFeedbackBanner()
        }
    }

    LaunchedEffect(launchState) {
        val state = launchState
        if (state is LaunchUiState.ReadyToLaunchGameActivity) {
            val intent = Intent(context, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_INSTANCE_NAME, state.instanceName)
                putExtra(GameActivity.EXTRA_NEEDS_NATIVE_RUNTIME, state.needsNativeRuntime)
                putExtra(GameActivity.EXTRA_REASON, state.reason)
            }
            context.startActivity(intent)
            vm.clearLaunchState()
        }
    }

    if (showControlsEditor) {
        ControlsEditorScreen(
            initialButtons = touchLayout,
            initialOpacity = settings.controlsOpacity,
            onOpacityChange = vm::updateControlsOpacity,
            onSaveLayout = vm::saveTouchLayout,
            onBack = { showControlsEditor = false }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        LauncherTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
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
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        LauncherTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        LauncherTab.HOME -> HomeScreen(
                            instances = instances,
                            accounts = accounts,
                            settings = settings,
                            manifestState = manifestState,
                            launchState = launchState,
                            memoryInfo = memoryInfo,
                            nativeStatus = vm.nativeStatus,
                            primaryAbi = vm.primaryAbi,
                            onSelectInstance = vm::selectActiveInstance,
                            onSelectAccount = vm::selectActiveAccount,
                            onPlayClick = vm::launchSelected,
                            onOpenConsole = { showConsoleSheet = true },
                            onOpenControlsEditor = { showControlsEditor = true },
                            onNavigateAccounts = { currentTab = LauncherTab.ACCOUNTS },
                            onNavigateInstances = { currentTab = LauncherTab.INSTANCES }
                        )

                        LauncherTab.INSTANCES -> InstancesScreen(
                            instances = instances,
                            activeInstanceId = settings.activeInstanceId,
                            manifestState = manifestState,
                            memoryInfo = memoryInfo,
                            getFolderPath = vm::getInstanceFolderPath,
                            onSelectInstance = { id ->
                                vm.selectActiveInstance(id)
                                currentTab = LauncherTab.HOME
                            },
                            onCreateInstance = vm::createInstance,
                            onUpdateInstance = vm::updateInstance,
                            onDeleteInstance = vm::deleteInstance,
                            onImportModpack = { uri -> vm.importModpack(context, uri) },
                            onRefreshManifest = vm::refreshManifest
                        )

                        LauncherTab.ACCOUNTS -> AccountsScreen(
                            accounts = accounts,
                            activeAccountId = settings.activeAccountId,
                            onSelectAccount = vm::selectActiveAccount,
                            onCreateAccount = vm::createLocalAccount,
                            onUpdateAccount = vm::updateLocalAccount,
                            onDuplicateAccount = vm::duplicateAccount,
                            onDeleteAccount = vm::deleteAccount
                        )

                        LauncherTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            memoryInfo = memoryInfo,
                            runtimes = runtimes,
                            cacheSizeMb = cacheSizeMb,
                            nativeStatus = vm.nativeStatus,
                            primaryAbi = vm.primaryAbi,
                            onSelectRenderer = vm::updateGlobalRenderer,
                            onResolutionScaleChange = vm::updateResolutionScale,
                            onMaxFpsChange = vm::updateMaxFps,
                            onRamChange = vm::updateAllocatedRam,
                            onSelectAudio = vm::updateAudioBackend,
                            onMouseSensitivityChange = vm::updateMouseSensitivity,
                            onControlsOpacityChange = vm::updateControlsOpacity,
                            on16KbCheckChange = vm::update16KbCheck,
                            onImportRuntime = vm::importRuntimeArchive,
                            onOpenControlsEditor = { showControlsEditor = true },
                            onClearCache = vm::clearCache
                        )
                    }
                }
            }
        }
    }

    if (showConsoleSheet) {
        LiveConsoleSheet(
            logs = logs,
            diagnosis = remember(logs) { vm.analyzeCurrentLogs() },
            onDismiss = { showConsoleSheet = false },
            onExportText = vm::exportLogs
        )
    }
}
