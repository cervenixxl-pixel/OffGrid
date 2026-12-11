package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AppDestination
import com.example.data.BessCatalog
import com.example.data.GridAlertNotifier
import com.example.data.HardwareLinkUiState
import com.example.data.OpenBotConsensusAction
import com.example.data.OpenBotUiState
import com.example.data.RfqExportFormat
import com.example.data.RfqExporter
import com.example.data.RfqMetadata
import com.example.data.VoltGridFirestoreRepository
import com.example.data.VoltGridUiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutFromVoltGrid
import com.example.ui.components.ContainerBessPickerSheet
import com.example.ui.components.ExportRfqSheet
import com.example.ui.components.HardwareLinkActions
import com.example.ui.components.HardwareLinkSheet
import com.example.ui.components.SampledDrawableImage
import com.example.ui.components.WeatherWarningBanner
import com.example.ui.screens.AgentRulesScreen
import com.example.ui.screens.ContainerBessScreen
import com.example.ui.screens.LiveGridScreen
import com.example.ui.screens.MarketsScreen
import com.example.ui.screens.OpenBotTabScreen
import com.example.ui.screens.ProfitLedgerScreen
import com.example.ui.theme.BodyFontFamily
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Toggle back to true to re-enable mandatory Google Sign-In and Firebase Firestore cloud sync.
private const val GOOGLE_AUTH_ENABLED = false
private const val LOCAL_SESSION_KEY = "local_session"

@Composable
fun VoltGridApp() {
    if (!GOOGLE_AUTH_ENABLED) {
        key(LOCAL_SESSION_KEY) {
            VoltGridWorkspace(user = null)
        }
        return
    }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            VoltGridWorkspace(user = user)
        }
    }
}

@Composable
private fun VoltGridWorkspace(
    user: FirebaseUser?
) {
    val sessionKey = user?.uid ?: LOCAL_SESSION_KEY
    val viewModel: VoltGridViewModel = viewModel(key = "voltgrid_$sessionKey")
    val hardwareLinkViewModel: HardwareLinkViewModel = viewModel(key = "hardware_link_$sessionKey")
    val openBotViewModel: OpenBotViewModel = viewModel(
        key = "openbot_$sessionKey",
        factory = viewModelFactory {
            initializer { OpenBotViewModel() }
        }
    )
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingNotificationToggle by remember { mutableStateOf<String?>(null) }
    var showHardwareLinkSheet by remember { mutableStateOf(false) }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openBotState by openBotViewModel.uiState.collectAsStateWithLifecycle()
    val hardwareState by hardwareLinkViewModel.uiState.collectAsStateWithLifecycle()

    val hardwareActions = remember(hardwareLinkViewModel, viewModel) {
        HardwareLinkActions(
            onRefreshStatus = hardwareLinkViewModel::refreshStatus,
            onRefreshNetwork = hardwareLinkViewModel::refreshNetworkStatus,
            onToggleBmsFilter = hardwareLinkViewModel::toggleBmsFilter,
            onStartBleScan = hardwareLinkViewModel::startBleScan,
            onStopBleScan = hardwareLinkViewModel::stopBleScan,
            onConnectBle = hardwareLinkViewModel::connectBle,
            onDisconnectBle = hardwareLinkViewModel::disconnectBle,
            onApplySocToDesk = viewModel::applyHardwareSoc,
            onSelectModbusPreset = hardwareLinkViewModel::selectModbusPreset,
            onHostChange = hardwareLinkViewModel::updateHost,
            onPortChange = hardwareLinkViewModel::updatePort,
            onUnitIdChange = hardwareLinkViewModel::updateUnitId,
            onStartAddressChange = hardwareLinkViewModel::updateStartAddress,
            onRegisterCountChange = hardwareLinkViewModel::updateRegisterCount,
            onSelectDiscoveredHost = hardwareLinkViewModel::selectDiscoveredHost,
            onScanLan = hardwareLinkViewModel::scanLocalLan,
            onStopLanScan = hardwareLinkViewModel::stopLanScan,
            onPollModbusNow = hardwareLinkViewModel::pollModbusNow,
            onToggleAutoPoll = hardwareLinkViewModel::toggleAutoPoll,
            onDisconnectWifi = hardwareLinkViewModel::disconnectWifi
        )
    }

    // Initialize Firestore only when authenticated with Google, off the main thread after Frame 1
    // commits so cold-start SQLite/gRPC setup cannot stall MainActivity's initial SurfaceSyncGroup.
    var firestoreDb by remember(sessionKey) { mutableStateOf<FirebaseFirestore?>(null) }
    var syncState by remember(sessionKey) { mutableStateOf(CloudSyncUiState()) }
    var activeCloudSyncVm by remember(sessionKey) { mutableStateOf<CloudSyncViewModel?>(null) }

    LaunchedEffect(user?.uid) {
        if (user == null) {
            firestoreDb = null
            activeCloudSyncVm = null
            return@LaunchedEffect
        }
        withFrameNanos { }
        val appContext = context.applicationContext
        val databaseId = appContext.getString(R.string.firestore_database_id)
        firestoreDb = withContext(Dispatchers.IO) {
            FirebaseFirestore.getInstance(databaseId)
        }
    }

    val readyDb = firestoreDb
    if (user != null && readyDb != null) {
        CloudSyncEffectHost(
            uid = user.uid,
            user = user,
            db = readyDb,
            state = state,
            openBotState = openBotState,
            viewModel = viewModel,
            openBotViewModel = openBotViewModel,
            onSyncViewModelReady = { activeCloudSyncVm = it },
            onSyncStateChanged = { syncState = it }
        )
    }

    fun applyOpenBotConsensus(consensus: OpenBotConsensusAction, markInBus: Boolean) {
        viewModel.setBuyTrigger(consensus.recommendedBuyTriggerRon)
        viewModel.setSellTrigger(consensus.recommendedSellTriggerRon)
        viewModel.setSocFloor(consensus.recommendedSocFloorPercent)
        viewModel.toggleNegativePriceGuard(consensus.negativePriceGuard)
        viewModel.toggleSolarSmartCharge(consensus.solarSmartCharge)
        viewModel.executeManualGridOverride(consensus.dispatchAction)
        if (markInBus) {
            openBotViewModel.markConsensusApplied()
        }
        scope.launch {
            snackbarHostState.showSnackbar(
                "OpenBot applied ${consensus.dispatchAction.label} (Buy ≤ ${Formatters.number(consensus.recommendedBuyTriggerRon, 2)} / Sell ≥ ${Formatters.number(consensus.recommendedSellTriggerRon, 2)})"
            )
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationPermissionDenied(!granted)
        when (pendingNotificationToggle) {
            "neg_pzu" -> viewModel.setNotifyNegativePzu(true)
            "emergency_freq" -> viewModel.setNotifyEmergencyFreq(true)
        }
        pendingNotificationToggle = null
    }

    fun requestOrToggleAlert(key: String, enable: Boolean, apply: (Boolean) -> Unit) {
        if (!enable) {
            apply(false)
            return
        }
        if (GridAlertNotifier.hasNotificationPermission(context)) {
            viewModel.setNotificationPermissionDenied(false)
            GridAlertNotifier.ensureChannel(context)
            apply(true)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingNotificationToggle = key
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            apply(true)
        }
    }

    BackHandler(enabled = state.selectedTab != AppDestination.LIVE_GRID) {
        viewModel.selectTab(AppDestination.LIVE_GRID)
    }

    LaunchedEffect(state.statusBannerMessage) {
        val message = state.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusBanner()
    }

    LaunchedEffect(state.pendingAlert) {
        val alert = state.pendingAlert ?: return@LaunchedEffect
        GridAlertNotifier.postAlert(context, alert)
        viewModel.consumePendingAlert()
        snackbarHostState.showSnackbar("${alert.title}: ${alert.message}")
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                VoltGridTopBar(
                    slotLabel = state.currentSlot.timeLabel,
                    tickRunning = state.tickRunning,
                    isSignedIn = user != null,
                    userDisplayName = user?.displayName ?: user?.email ?: "Operator",
                    userEmail = user?.email,
                    syncState = syncState,
                    hardwareState = hardwareState,
                    onOpenHardwareLink = {
                        hardwareLinkViewModel.refreshStatus()
                        showHardwareLinkSheet = true
                    },
                    onSyncNow = {
                        activeCloudSyncVm?.scheduleConfigSync(state, openBotState, immediate = true)
                    },
                    onSignOut = {
                        signOutFromVoltGrid(CredentialManager.create(context), scope)
                    },
                    onExportRfqClick = { viewModel.setShowExportRfq(true) }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    VoltGridBottomBar(
                        selected = state.selectedTab,
                        onSelect = viewModel::selectTab
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    VoltGridNavigationRail(
                        selected = state.selectedTab,
                        onSelect = viewModel::selectTab
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 1040.dp)
                            .fillMaxWidth()
                    ) {
                        WeatherWarningBanner(
                            advisory = state.activeWeatherAdvisory,
                            emergencyBackupActive = state.emergencyBackupActive,
                            dismissed = state.weatherAlertDismissed,
                            onEngageBackup = viewModel::engageEmergencyBackup,
                            onExitBackup = viewModel::exitEmergencyBackup,
                            onDismiss = viewModel::dismissWeatherBanner
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            DestinationContent(
                                state = state,
                                openBotState = openBotState,
                                hardwareState = hardwareState,
                                hardwareActions = hardwareActions,
                                viewModel = viewModel,
                                openBotViewModel = openBotViewModel,
                                onApplyOpenBotConsensus = { consensus, markInBus ->
                                    applyOpenBotConsensus(consensus, markInBus)
                                },
                                onClearOpenBotFrames = {
                                    openBotViewModel.clearTranscript()
                                    activeCloudSyncVm?.clearCloudOpenBotFrames()
                                },
                                onResetSession = {
                                    viewModel.resetSession()
                                    activeCloudSyncVm?.clearCloudLedger(viewModel.uiState.value.ledger)
                                    activeCloudSyncVm?.scheduleConfigSync(
                                        viewModel.uiState.value,
                                        openBotViewModel.uiState.value,
                                        immediate = true
                                    )
                                },
                                onToggleNotifyNegativePzu = { enabled ->
                                    requestOrToggleAlert("neg_pzu", enabled, viewModel::setNotifyNegativePzu)
                                },
                                onToggleNotifyEmergencyFreq = { enabled ->
                                    requestOrToggleAlert("emergency_freq", enabled, viewModel::setNotifyEmergencyFreq)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHardwareLinkSheet) {
        HardwareLinkSheet(
            state = hardwareState,
            actions = hardwareActions,
            onDismiss = { showHardwareLinkSheet = false }
        )
    }

    if (state.showContainerPickerSheet) {
        ContainerBessPickerSheet(
            activeProfileId = state.activeProfile.id,
            eurRonRate = state.telemetry.eurRonRate,
            onSelect = viewModel::selectProfile,
            onDismiss = { viewModel.setShowContainerPicker(false) }
        )
    }

    if (state.showExportRfqSheet) {
        var exportFormat by remember { mutableStateOf(RfqExportFormat.PDF) }
        var rfqMetadata by remember { mutableStateOf(RfqMetadata.createDefault()) }
        var isExporting by remember { mutableStateOf(false) }

        val fileName = remember(state.activeProfile.id, rfqMetadata.rfqReference, exportFormat) {
            RfqExporter.suggestedFileName(state, rfqMetadata, exportFormat)
        }
        val jsonPreview = remember(
            state.activeProfile,
            state.marketModel,
            state.strategyPreset,
            state.buyTriggerRon,
            state.sellTriggerRon,
            state.socFloorPercent,
            state.negativePriceGuardEnabled,
            state.profitability,
            state.telemetry.eurRonRate,
            rfqMetadata
        ) {
            RfqExporter.buildJson(state, rfqMetadata)
        }

        fun saveToUri(uri: android.net.Uri, format: RfqExportFormat) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Unable to open destination file")
                        out.use { stream ->
                            when (format) {
                                RfqExportFormat.PDF -> RfqExporter.writePdf(state, rfqMetadata, stream)
                                RfqExportFormat.JSON -> RfqExporter.writeJson(state, rfqMetadata, stream)
                            }
                        }
                    }
                }
                isExporting = false
                if (result.isSuccess) {
                    viewModel.setShowExportRfq(false)
                    snackbarHostState.showSnackbar("Saved ${format.label}: $fileName")
                } else {
                    snackbarHostState.showSnackbar("Export failed: ${result.exceptionOrNull()?.message ?: "unknown error"}")
                }
            }
        }

        val createPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(RfqExportFormat.PDF.mimeType)
        ) { uri ->
            if (uri != null) saveToUri(uri, RfqExportFormat.PDF)
        }

        val createJsonLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(RfqExportFormat.JSON.mimeType)
        ) { uri ->
            if (uri != null) saveToUri(uri, RfqExportFormat.JSON)
        }

        ExportRfqSheet(
            state = state,
            selectedFormat = exportFormat,
            metadata = rfqMetadata,
            fileName = fileName,
            jsonPreview = jsonPreview,
            isExporting = isExporting,
            onSelectFormat = { exportFormat = it },
            onMetadataChange = { rfqMetadata = it },
            onCopyJson = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("VoltGrid RO RFQ JSON", jsonPreview))
                scope.launch {
                    snackbarHostState.showSnackbar("JSON RFQ copied to clipboard")
                }
            },
            onSaveFile = {
                when (exportFormat) {
                    RfqExportFormat.PDF -> createPdfLauncher.launch(fileName)
                    RfqExportFormat.JSON -> createJsonLauncher.launch(fileName)
                }
            },
            onShareFile = {
                scope.launch {
                    isExporting = true
                    val uriResult = runCatching {
                        withContext(Dispatchers.IO) {
                            RfqExporter.writeShareableTempUri(context, state, rfqMetadata, exportFormat)
                        }
                    }
                    isExporting = false
                    uriResult.onSuccess { uri ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = exportFormat.mimeType
                            putExtra(Intent.EXTRA_SUBJECT, "VoltGrid RO RFQ (${rfqMetadata.rfqReference}) — ${state.activeProfile.shortSpec}")
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Attached VoltGrid RO ${exportFormat.label} for ${state.activeProfile.title} (${state.activeProfile.shortSpec})."
                            )
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri(fileName, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(sendIntent, "Share ${exportFormat.label}").apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(chooser)
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar("Unable to prepare file: ${err.message ?: "unknown error"}")
                    }
                }
            },
            onDismiss = { viewModel.setShowExportRfq(false) }
        )
    }
}

@Composable
private fun CloudSyncEffectHost(
    uid: String,
    user: FirebaseUser,
    db: FirebaseFirestore,
    state: VoltGridUiState,
    openBotState: OpenBotUiState,
    viewModel: VoltGridViewModel,
    openBotViewModel: OpenBotViewModel,
    onSyncViewModelReady: (CloudSyncViewModel) -> Unit,
    onSyncStateChanged: (CloudSyncUiState) -> Unit
) {
    val cloudSyncViewModel: CloudSyncViewModel = viewModel(
        key = "cloud_sync_$uid",
        factory = viewModelFactory {
            initializer {
                CloudSyncViewModel(VoltGridFirestoreRepository(db), uid)
            }
        }
    )

    val syncState by cloudSyncViewModel.syncState.collectAsStateWithLifecycle()
    val remoteConfigState by cloudSyncViewModel.remoteConfig.collectAsStateWithLifecycle()
    val remoteLedgerState by cloudSyncViewModel.remoteLedger.collectAsStateWithLifecycle()
    val remoteFramesState by cloudSyncViewModel.remoteOpenBotFrames.collectAsStateWithLifecycle()

    var configHydrated by remember(uid) { mutableStateOf(false) }
    var ledgerSeeded by remember(uid) { mutableStateOf(false) }

    LaunchedEffect(cloudSyncViewModel) {
        onSyncViewModelReady(cloudSyncViewModel)
    }

    LaunchedEffect(syncState) {
        onSyncStateChanged(syncState)
    }

    LaunchedEffect(uid) {
        cloudSyncViewModel.seedKnownLedgerIds(viewModel.uiState.value.ledger)
        ledgerSeeded = true
        cloudSyncViewModel.registerUserProfile(user)
    }

    LaunchedEffect(remoteConfigState) {
        if (!configHydrated && remoteConfigState is CloudStreamState.Success) {
            val remoteDoc = (remoteConfigState as CloudStreamState.Success).data
            if (remoteDoc != null) {
                viewModel.hydrateFromCloudConfig(remoteDoc)
                openBotViewModel.hydrateCloudPreferences(
                    neutralLocked = remoteDoc.neutralConditionsLocked,
                    autoApply = remoteDoc.autoApplyConsensus
                )
                cloudSyncViewModel.markInitialConfigHydrated(
                    viewModel.uiState.value,
                    openBotViewModel.uiState.value
                )
            } else {
                cloudSyncViewModel.markInitialConfigHydrated(
                    viewModel.uiState.value,
                    openBotViewModel.uiState.value
                )
                cloudSyncViewModel.scheduleConfigSync(
                    viewModel.uiState.value,
                    openBotViewModel.uiState.value,
                    immediate = true
                )
            }
            configHydrated = true
        }
    }

    LaunchedEffect(remoteLedgerState) {
        val success = remoteLedgerState as? CloudStreamState.Success ?: return@LaunchedEffect
        cloudSyncViewModel.seedKnownLedgerIds(success.data)
        viewModel.mergeCloudLedger(success.data)
    }

    LaunchedEffect(remoteFramesState) {
        val success = remoteFramesState as? CloudStreamState.Success ?: return@LaunchedEffect
        cloudSyncViewModel.seedKnownFrameIds(success.data)
        openBotViewModel.mergeCloudFrames(success.data)
    }

    LaunchedEffect(
        configHydrated,
        state.activeProfile.id,
        state.marketModel,
        state.strategyPreset,
        state.buyTriggerRon,
        state.sellTriggerRon,
        state.socFloorPercent,
        state.agentEnabled,
        state.negativePriceGuardEnabled,
        state.autoTradeEquitiesEnabled,
        state.solarRegion,
        state.skyCondition,
        state.solarSmartChargeEnabled,
        state.currentSocPercent,
        state.gridSessionPnlRon,
        state.realizedEquityPnlRon,
        openBotState.neutralConditionsLocked,
        openBotState.autoApplyConsensus
    ) {
        if (configHydrated) {
            cloudSyncViewModel.scheduleConfigSync(state, openBotState)
        }
    }

    LaunchedEffect(ledgerSeeded, state.ledger) {
        if (ledgerSeeded && configHydrated) {
            cloudSyncViewModel.syncNewLedgerEntries(state.ledger)
        }
    }

    LaunchedEffect(configHydrated, openBotState.messages) {
        if (configHydrated) {
            cloudSyncViewModel.syncNewOpenBotFrames(openBotState.messages)
        }
    }
}

@Composable
private fun DestinationContent(
    state: VoltGridUiState,
    openBotState: OpenBotUiState,
    hardwareState: HardwareLinkUiState,
    hardwareActions: HardwareLinkActions,
    viewModel: VoltGridViewModel,
    openBotViewModel: OpenBotViewModel,
    onApplyOpenBotConsensus: (OpenBotConsensusAction, Boolean) -> Unit,
    onClearOpenBotFrames: () -> Unit,
    onResetSession: () -> Unit,
    onToggleNotifyNegativePzu: (Boolean) -> Unit,
    onToggleNotifyEmergencyFreq: (Boolean) -> Unit
) {
    Crossfade(
        targetState = state.selectedTab,
        label = "tab_crossfade"
    ) { tab ->
        when (tab) {
            AppDestination.LIVE_GRID -> LiveGridScreen(
                state = state,
                onSelectApartment = { viewModel.selectProfile(BessCatalog.apartment30Profile) },
                onSelectSingleHouse = { viewModel.selectProfile(BessCatalog.singleHouseProfile) },
                onOpenAgentDesk = { viewModel.selectTab(AppDestination.AGENT_RULES) },
                onOpenContainerPicker = { viewModel.selectTab(AppDestination.CONTAINERS) },
                onToggleTick = viewModel::toggleTickRunning,
                onRefreshFeed = { viewModel.refreshLiveFeed(silentIfOffline = false) },
                onInspectSlot = viewModel::selectChartSlot,
                onSelectSolarRegion = viewModel::selectSolarRegion,
                onSelectSkyCondition = viewModel::selectSkyCondition,
                onToggleSolarSmartCharge = viewModel::toggleSolarSmartCharge,
                onToggleAutoBackupOnWeather = viewModel::setAutoBackupOnWeather,
                onManualOverride = viewModel::executeManualGridOverride,
                onStepQuarterHour = viewModel::stepQuarterHour,
                onRun24hCycle = viewModel::runFull24hCycle
            )

            AppDestination.CONTAINERS -> ContainerBessScreen(
                state = state,
                hardwareState = hardwareState,
                hardwareActions = hardwareActions,
                onSelectContainer = viewModel::selectProfile,
                onSelectMarketModel = viewModel::selectMarketModel,
                onOpenInLiveGrid = { container ->
                    viewModel.selectProfile(container)
                    viewModel.selectTab(AppDestination.LIVE_GRID)
                },
                onExportContainerRfq = { container ->
                    viewModel.selectProfile(container)
                    viewModel.setShowExportRfq(true)
                },
                onSelectCoolingMode = viewModel::setContainerCoolingMode,
                onTargetTempChange = viewModel::setContainerTargetTemp,
                onMaxCRateChange = viewModel::setContainerMaxCRate,
                onDerateTempChange = viewModel::setContainerDerateTemp,
                onToggleActiveBalancing = viewModel::toggleContainerActiveBalancing,
                onTogglePreCool = viewModel::toggleContainerPreCool,
                onToggleFireInterlock = viewModel::toggleContainerFireInterlock,
                onToggleRackIsolation = viewModel::toggleContainerRackIsolation,
                onRestoreAllRacks = viewModel::restoreAllContainerRacks,
                onResetContainerConfig = viewModel::resetContainerConfig
            )

            AppDestination.OPENBOT -> OpenBotTabScreen(
                gridState = state,
                openBotState = openBotState,
                onRunCycle = { quickPrompt ->
                    openBotViewModel.runCycle(
                        snapshotProvider = { viewModel.uiState.value },
                        onAutoApply = { consensus -> onApplyOpenBotConsensus(consensus, false) },
                        overrideDirective = quickPrompt
                    )
                },
                onApplyConsensus = { consensus -> onApplyOpenBotConsensus(consensus, true) },
                onToggleNeutralConditions = openBotViewModel::toggleNeutralConditions,
                onToggleAutoApply = openBotViewModel::toggleAutoApply,
                onToggleAutoLoop = { enabled ->
                    openBotViewModel.toggleAutoLoop(
                        enabled = enabled,
                        snapshotProvider = { viewModel.uiState.value },
                        onAutoApply = { consensus -> onApplyOpenBotConsensus(consensus, false) }
                    )
                },
                onDirectiveChange = openBotViewModel::setDirectiveInput,
                onSelectFilter = openBotViewModel::setFilter,
                onClearTranscript = onClearOpenBotFrames,
                onDismissError = openBotViewModel::dismissError
            )

            AppDestination.AGENT_RULES -> AgentRulesScreen(
                state = state,
                onSelectProfile = viewModel::selectProfile,
                onOpenContainerPicker = { viewModel.selectTab(AppDestination.CONTAINERS) },
                onSelectMarketModel = viewModel::selectMarketModel,
                onToggleAgent = viewModel::toggleAgentEnabled,
                onSelectPreset = viewModel::applyStrategyPreset,
                onBuyTriggerChange = viewModel::setBuyTrigger,
                onSellTriggerChange = viewModel::setSellTrigger,
                onSocFloorChange = viewModel::setSocFloor,
                onToggleNegativeGuard = viewModel::toggleNegativePriceGuard,
                onToggleAutoEquities = viewModel::toggleAutoTradeEquities,
                onToggleNotifyNegativePzu = onToggleNotifyNegativePzu,
                onToggleNotifyEmergencyFreq = onToggleNotifyEmergencyFreq,
                onExitEmergencyBackup = viewModel::exitEmergencyBackup,
                onManualOverride = viewModel::executeManualGridOverride,
                onStepQuarterHour = viewModel::stepQuarterHour,
                onRun24hCycle = viewModel::runFull24hCycle,
                onReset = onResetSession
            )

            AppDestination.MARKETS -> MarketsScreen(
                state = state,
                onRefreshFeed = { viewModel.refreshLiveFeed(silentIfOffline = false) },
                onBuyEquity = { viewModel.executePaperEquityBuy(it) },
                onCloseEquity = { viewModel.closePaperEquityPosition(it) }
            )

            AppDestination.PROFIT_LEDGER -> ProfitLedgerScreen(
                state = state
            )
        }
    }
}

@Composable
private fun VoltGridTopBar(
    slotLabel: String,
    tickRunning: Boolean,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String?,
    syncState: CloudSyncUiState,
    hardwareState: HardwareLinkUiState,
    onOpenHardwareLink: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onExportRfqClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val syncIcon = when (syncState.status) {
        CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
        CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
        CloudSyncStatus.ERROR -> Icons.Filled.CloudOff
    }
    val syncTint = when (syncState.status) {
        CloudSyncStatus.SYNCED -> MaterialTheme.colorScheme.secondary
        CloudSyncStatus.SYNCING -> MaterialTheme.colorScheme.tertiary
        CloudSyncStatus.ERROR -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                SampledDrawableImage(
                    resId = R.drawable.ic_voltgrid_logo_1796975995190,
                    contentDescription = stringResource(R.string.cd_brand_logo),
                    maxDimensionPx = 160,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                )
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = if (tickRunning) "● $slotLabel" else slotLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tickRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val linkIcon = when {
                    hardwareState.isBleConnected -> Icons.Filled.BluetoothConnected
                    hardwareState.isWifiConnected -> Icons.Filled.Wifi
                    else -> Icons.Outlined.SettingsInputAntenna
                }
                val linkTint = when {
                    hardwareState.isBleConnected -> MaterialTheme.colorScheme.secondary
                    hardwareState.isWifiConnected -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                IconButton(
                    onClick = onOpenHardwareLink,
                    modifier = Modifier.testTag("hardware_link_button")
                ) {
                    Icon(
                        imageVector = linkIcon,
                        contentDescription = stringResource(R.string.cd_hardware_link),
                        tint = linkTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isSignedIn) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("account_menu_button")
                        ) {
                            Icon(
                                imageVector = syncIcon,
                                contentDescription = stringResource(R.string.cd_account_menu),
                                tint = syncTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = userDisplayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = syncState.lastSyncedLabel?.let {
                                        "${syncState.status.label} · $it"
                                    } ?: syncState.errorMessage ?: syncState.status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = syncTint,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_sync_now)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSyncNow()
                                },
                                modifier = Modifier.testTag("sync_now_button")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_sign_out)) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = onExportRfqClick,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("export_rfq_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileUpload,
                        contentDescription = stringResource(R.string.cd_export_rfq),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_export_rfq),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun VoltGridBottomBar(
    selected: AppDestination,
    onSelect: (AppDestination) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .selectableGroup()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppDestination.entries.forEach { dest ->
                    val isSelected = dest == selected
                    val tint = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val interactionSource = remember(dest) { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 56.dp)
                            .testTag("nav_${dest.route}")
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelect(dest) },
                                role = Role.Tab,
                                interactionSource = interactionSource,
                                indication = LocalIndication.current
                            )
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconFor(dest, isSelected),
                                contentDescription = dest.accessibilityLabel,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = BodyFontFamily,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoltGridNavigationRail(
    selected: AppDestination,
    onSelect: (AppDestination) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets.navigationBars,
        modifier = Modifier.fillMaxHeight()
    ) {
        Spacer(modifier = Modifier.size(12.dp))
        AppDestination.entries.forEach { dest ->
            val isSelected = dest == selected
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(dest) },
                modifier = Modifier.testTag("rail_${dest.route}"),
                icon = {
                    Icon(
                        imageVector = iconFor(dest, isSelected),
                        contentDescription = dest.accessibilityLabel
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

private fun iconFor(destination: AppDestination, selected: Boolean): ImageVector {
    return when (destination) {
        AppDestination.LIVE_GRID -> if (selected) Icons.Filled.Bolt else Icons.Outlined.Bolt
        AppDestination.CONTAINERS -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
        AppDestination.OPENBOT -> if (selected) Icons.Filled.Hub else Icons.Outlined.Hub
        AppDestination.AGENT_RULES -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
        AppDestination.MARKETS -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
        AppDestination.PROFIT_LEDGER -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
    }
}
