package com.example.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.DoctorScreen
import com.example.ui.screens.DslDetailsScreen
import com.example.ui.screens.SettingsWifiScreen
import com.example.ui.screens.SmartWebFallbackScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterLinkApp(
    viewModel: MainViewModel,
    useRail: Boolean = false
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val showWebFallback by viewModel.showWebFallback.collectAsStateWithLifecycle()
    val showDslDetails by viewModel.showDslDetails.collectAsStateWithLifecycle()
    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    val isOnWifi by viewModel.isOnWifi.collectAsStateWithLifecycle()
    val currentSsid by viewModel.currentSsid.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val savedProfiles by viewModel.savedProfiles.collectAsStateWithLifecycle()
    val recentSnapshots by viewModel.recentSnapshots.collectAsStateWithLifecycle()
    val dashboard by viewModel.activeDashboard.collectAsStateWithLifecycle()
    val analysis by viewModel.lineAnalysis.collectAsStateWithLifecycle()
    val doctorScanning by viewModel.doctorScanning.collectAsStateWithLifecycle()
    val doctorSteps by viewModel.doctorSteps.collectAsStateWithLifecycle()
    val doctorReport by viewModel.doctorReport.collectAsStateWithLifecycle()
    val hasWifiScanPermission by viewModel.hasWifiScanPermission.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val wifiScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.refreshWifiPermissionState()
        if (granted) {
            viewModel.runSlownessDiagnosis(includeWifiScan = true)
        } else {
            viewModel.showMessage("تم تخطي مسح القنوات؛ سيستمر باقي الفحص (البنق، DNS، الخط) بشكل طبيعي.")
            viewModel.runSlownessDiagnosis(includeWifiScan = false)
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (showWebFallback) {
        SmartWebFallbackScreen(
            credentials = credentials,
            onClose = { viewModel.closeWebFallback() },
            onIngestExtractedData = { map, url -> viewModel.ingestFromWebPortal(map, url) },
            onNotify = { viewModel.showMessage(it) }
        )
        return
    }

    if (showDslDetails) {
        BackHandler { viewModel.closeDslDetails() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("تفاصيل خط ADSL / VDSL", style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.closeDslDetails() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "العودة")
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                DslDetailsScreen(
                    data = dashboard,
                    analysis = analysis,
                    snapshots = recentSnapshots,
                    onGoToConnect = {
                        viewModel.closeDslDetails()
                        viewModel.selectTab(AppTab.CONNECT)
                    }
                )
            }
        }
        return
    }

    // Back from secondary tabs returns to Connect / Dashboard smoothly
    BackHandler(enabled = selectedTab != AppTab.CONNECT) {
        viewModel.selectTab(if (dashboard != null && selectedTab != AppTab.DASHBOARD) AppTab.DASHBOARD else AppTab.CONNECT)
    }

    val navItems = remember {
        listOf(
            Triple(AppTab.CONNECT, Icons.Filled.Router, Icons.Outlined.Router),
            Triple(AppTab.DASHBOARD, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
            Triple(AppTab.DOCTOR, Icons.Filled.Radar, Icons.Outlined.Radar),
            Triple(AppTab.DEVICES, Icons.Filled.Devices, Icons.Outlined.Devices),
            Triple(AppTab.WIFI, Icons.Filled.Wifi, Icons.Outlined.Wifi)
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useRail) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    navItems.forEach { (tab, filledIcon, outlinedIcon) ->
                        val isSelected = selectedTab == tab
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) filledIcon else outlinedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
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
            if (useRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    navItems.forEach { (tab, filledIcon, outlinedIcon) ->
                        val isSelected = selectedTab == tab
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) filledIcon else outlinedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (selectedTab) {
                    AppTab.CONNECT -> ConnectScreen(
                        credentials = credentials,
                        connectionState = connectionState,
                        isOnWifi = isOnWifi,
                        currentSsid = currentSsid,
                        savedProfiles = savedProfiles,
                        diagnosticLogs = diagnosticLogs,
                        onUpdateCredentials = viewModel::updateCredentials,
                        onDetectGateway = viewModel::refreshNetworkEnvironment,
                        onConnectAuto = viewModel::connectAuto,
                        onLaunchDemoPreview = viewModel::launchDemoPreview,
                        onOpenWebFallback = viewModel::openWebFallback,
                        onApplyProfile = viewModel::applySavedProfile,
                        onDeleteProfile = viewModel::deleteSavedProfile,
                        onClearLogs = viewModel::clearLogs,
                        onNotify = viewModel::showMessage
                    )
                    AppTab.DASHBOARD -> DashboardScreen(
                        data = dashboard,
                        analysis = analysis,
                        onGoToConnect = { viewModel.selectTab(AppTab.CONNECT) },
                        onRefresh = viewModel::refreshDashboard,
                        onReboot = viewModel::rebootRouter,
                        onOpenWebPortal = viewModel::openWebFallback,
                        onDisconnect = viewModel::disconnect,
                        onGoToDsl = { viewModel.openDslDetails() }
                    )
                    AppTab.DOCTOR -> DoctorScreen(
                        isScanning = doctorScanning,
                        liveSteps = doctorSteps,
                        report = doctorReport,
                        hasWifiPermission = hasWifiScanPermission,
                        isDemoMode = dashboard?.isDemoMode == true,
                        onRunFullDiagnosis = viewModel::runSlownessDiagnosis,
                        onRequestWifiScanPermission = {
                            wifiScanPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        onExecuteFix = { issue ->
                            viewModel.executeDoctorFix(issue) {
                                wifiScanPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        onCopyComplaint = {
                            viewModel.showMessage("تم نسخ شكوى الدعم الفني بالأرقام الدقيقة!")
                        }
                    )
                    AppTab.DEVICES -> DevicesScreen(
                        data = dashboard,
                        onSaveAlias = viewModel::saveDeviceAlias,
                        onToggleBlock = viewModel::toggleDeviceBlock,
                        onGoToConnect = { viewModel.selectTab(AppTab.CONNECT) },
                        onOpenWebPortal = viewModel::openWebFallback,
                        onNotify = viewModel::showMessage
                    )
                    AppTab.WIFI -> SettingsWifiScreen(
                        data = dashboard,
                        darkTheme = darkTheme,
                        onToggleDarkTheme = viewModel::toggleDarkTheme,
                        onUpdateWifi = viewModel::updateWifiConfig,
                        onApplyDnsPreset = viewModel::applyDnsPreset,
                        onOpenWebPortal = viewModel::openWebFallback
                    )
                }
            }
        }
    }
}
