package com.brewledger.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.brewledger.app.data.BrewMode
import com.brewledger.app.sync.GoogleAuthManager
import com.brewledger.app.sync.GoogleAuthResult
import com.brewledger.app.sync.SyncStatus
import com.brewledger.app.ui.BrewLedgerViewModel
import com.brewledger.app.ui.components.PortafilterIcon
import com.brewledger.app.ui.screens.BaristaGuideScreen
import com.brewledger.app.ui.screens.BeansAndGearScreen
import com.brewledger.app.ui.screens.BrewTrackerScreen
import com.brewledger.app.ui.screens.GoogleSyncSheet
import com.brewledger.app.ui.screens.LedgerHistoryScreen
import com.brewledger.app.ui.theme.BrewLedgerTheme
import com.brewledger.app.ui.theme.DialedInGreen
import com.brewledger.app.ui.theme.ExtractionOverColor
import com.brewledger.app.ui.theme.ExtractionUnderColor
import kotlinx.coroutines.launch

enum class BrewTab(val label: String, val icon: ImageVector) {
    BREW("Brew", Icons.Filled.Timer),
    LEDGER("Log", Icons.Filled.History),
    BEANS("Beans", Icons.Filled.Coffee),
    GUIDE("Guide", Icons.AutoMirrored.Filled.MenuBook)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as BrewLedgerApplication
        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkThemeOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
            val useDarkTheme = darkThemeOverride ?: systemDark

            BrewLedgerTheme(darkTheme = useDarkTheme) {
                val viewModel: BrewLedgerViewModel = viewModel(
                    factory = BrewLedgerViewModel.Factory(
                        repository = app.repository,
                        syncConfigStore = app.syncPreferences,
                        syncEngine = app.sheetsSyncEngine,
                        syncScheduler = app.syncScheduler
                    )
                )
                BrewLedgerApp(
                    viewModel = viewModel,
                    googleAuthManager = app.googleAuthManager,
                    isDarkTheme = useDarkTheme,
                    onToggleTheme = { darkThemeOverride = !useDarkTheme }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrewLedgerApp(
    viewModel: BrewLedgerViewModel,
    googleAuthManager: GoogleAuthManager,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(BrewTab.BREW) }
    var showSyncSheet by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val activeBeans by viewModel.activeBeans.collectAsStateWithLifecycle()
    val allBeans by viewModel.allBeans.collectAsStateWithLifecycle()
    val equipment by viewModel.equipment.collectAsStateWithLifecycle()
    val allBrews by viewModel.allBrews.collectAsStateWithLifecycle()
    val filteredBrews by viewModel.filteredBrews.collectAsStateWithLifecycle()
    val activeBrew by viewModel.activeBrew.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val syncConfig by viewModel.syncConfig.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()

    val authConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            when (val res = googleAuthManager.handleAuthorizationResultIntent(activityResult.data)) {
                is GoogleAuthResult.Authorized -> viewModel.enableAutoSyncAfterAuth()
                is GoogleAuthResult.Error -> viewModel.reportSyncError(res.message)
                is GoogleAuthResult.NeedsConsent -> viewModel.reportSyncError("Additional Google consent required.")
            }
        } else {
            viewModel.reportSyncError("Google Sheets authorization was cancelled.")
        }
    }

    fun startGoogleAuthFlow() {
        coroutineScope.launch {
            when (val res = googleAuthManager.requestAuthorization()) {
                is GoogleAuthResult.Authorized -> viewModel.enableAutoSyncAfterAuth()
                is GoogleAuthResult.NeedsConsent -> {
                    val req = IntentSenderRequest.Builder(res.pendingIntent.intentSender).build()
                    authConsentLauncher.launch(req)
                }
                is GoogleAuthResult.Error -> viewModel.reportSyncError(res.message)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncOnForegroundIfEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    if (showSyncSheet) {
        GoogleSyncSheet(
            syncConfig = syncConfig,
            pendingSyncCount = pendingSyncCount,
            onDismiss = { showSyncSheet = false },
            onToggleAutoSync = { enabled ->
                if (enabled) startGoogleAuthFlow() else viewModel.disableAutoSync()
            },
            onSyncNow = { viewModel.triggerManualSync(showSnackbarOnSuccess = true) },
            onReconnect = { startGoogleAuthFlow() },
            onRecreateSpreadsheet = { viewModel.recreateSpreadsheet() },
            onOpenSpreadsheet = { url ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                    viewModel.reportSyncError("No browser or Google Sheets app found to open link.")
                }
            },
            onDisconnect = { viewModel.disconnectGoogleSheets() }
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (selectedTab == BrewTab.BREW) {
                        val isFilter = activeBrew.brewMode == BrewMode.FILTER
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (!isFilter) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setBrewMode(BrewMode.ESPRESSO) }
                                ) {
                                    Icon(
                                        imageVector = PortafilterIcon,
                                        contentDescription = "Espresso mode",
                                        tint = if (!isFilter) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .size(16.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isFilter) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setBrewMode(BrewMode.FILTER) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FilterAlt,
                                        contentDescription = "Filter mode",
                                        tint = if (isFilter) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                title = {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when (selectedTab) {
                                BrewTab.BREW -> "BrewLog"
                                BrewTab.LEDGER -> "Past Brews"
                                BrewTab.BEANS -> "Beans & Gear"
                                BrewTab.GUIDE -> "Dial-In Guide"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (selectedTab == BrewTab.BREW) {
                            Text(
                                text = activeBrew.brewMode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSyncSheet = true }) {
                        val (syncIcon, syncTint, badgeColor) = when {
                            !syncConfig.isAutoSyncEnabled -> Triple(
                                Icons.Filled.CloudOff,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                null
                            )
                            syncConfig.syncStatus == SyncStatus.SYNCING -> Triple(
                                Icons.Filled.CloudSync,
                                MaterialTheme.colorScheme.secondary,
                                null
                            )
                            syncConfig.syncStatus == SyncStatus.REAUTH_REQUIRED ||
                                syncConfig.syncStatus == SyncStatus.SPREADSHEET_MISSING ||
                                syncConfig.syncStatus == SyncStatus.ERROR -> Triple(
                                Icons.Filled.CloudOff,
                                ExtractionOverColor,
                                ExtractionOverColor
                            )
                            syncConfig.syncStatus == SyncStatus.OFFLINE_QUEUED || pendingSyncCount > 0 -> Triple(
                                Icons.Filled.CloudQueue,
                                ExtractionUnderColor,
                                ExtractionUnderColor
                            )
                            else -> Triple(
                                Icons.Filled.CloudDone,
                                DialedInGreen,
                                null
                            )
                        }
                        BadgedBox(
                            badge = {
                                if (badgeColor != null) {
                                    Badge(containerColor = badgeColor)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = syncIcon,
                                contentDescription = "Google Sheets Sync",
                                tint = syncTint
                            )
                        }
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Toggle light or dark theme"
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                BrewTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            BrewTab.BREW -> {
                val shotProfiles by viewModel.shotProfiles.collectAsStateWithLifecycle()
                BrewTrackerScreen(
                    state = activeBrew,
                    beans = activeBeans,
                    shotProfiles = shotProfiles,
                    onSelectBean = { bean -> viewModel.selectBeanForBrewing(bean) },
                    onNavigateToBeans = { selectedTab = BrewTab.BEANS },
                    onSelectShotProfile = viewModel::selectShotProfile,
                    onSaveShotProfile = viewModel::saveShotProfile,
                    onDeleteShotProfile = viewModel::deleteShotProfile,
                    onSelectPressureProfile = viewModel::selectPressureProfile,
                onSelectDrinkType = viewModel::selectDrinkType,
                onSelectMilkType = viewModel::selectMilkType,
                onSelectFilterDripper = viewModel::selectFilterDripper,
                onSelectFilterPaper = viewModel::selectFilterPaper,
                onUpdatePourCount = viewModel::updatePourCount,
                onUpdateGrindSize = viewModel::updateGrindSize,
                onStepGrindSize = viewModel::stepGrindSize,
                onUpdateDose = viewModel::updateDose,
                onUpdateYield = viewModel::updateYield,
                onApplyRatio = viewModel::applyTargetRatio,
                onUpdatePreInfusion = viewModel::updatePreInfusionSeconds,
                onUpdateTime = viewModel::updateTimeSeconds,
                onUpdateTemp = viewModel::updateTemperature,
                onToggleFrozenDose = viewModel::toggleFrozenDose,
                onTogglePuckPrepTag = viewModel::togglePuckPrepTag,
                onSelectExtraction = viewModel::setExtractionLevel,
                onApplySuggestedTweak = viewModel::applySuggestedTweak,
                onSetSensoryScore = viewModel::setSensoryScore,
                onToggleFavorite = viewModel::toggleActiveFavorite,
                onToggleDialedIn = viewModel::toggleActiveDialedIn,
                onUpdateDryAroma = viewModel::updateDryAromaNotes,
                onUpdateNotes = viewModel::updateTastingNotes,
                onUpdateCooledNotes = viewModel::updateCooledNotes,
                onUpdateTds = viewModel::updateTdsInput,
                onPrimaryTimerAction = viewModel::primaryTimerAction,
                onStopTimer = viewModel::stopShotTimer,
                onResetTimer = viewModel::resetShotTimer,
                onDismissStirReminder = viewModel::dismissStirReminder,
                onGoToEvaluation = viewModel::goToEvaluation,
                onGoToExtraction = viewModel::goToExtraction,
                onLogShot = {
                    viewModel.logCurrentShot {
                        selectedTab = BrewTab.LEDGER
                    }
                },
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            )
            }

            BrewTab.LEDGER -> LedgerHistoryScreen(
                allBrews = allBrews,
                filteredBrews = filteredBrews,
                beans = allBeans,
                uiState = ledgerState,
                onSearchChange = viewModel::updateLedgerSearch,
                onFilterChange = viewModel::setLedgerFilter,
                onMethodFilterChange = viewModel::setLedgerMethodFilter,
                onBeanFilterChange = viewModel::setLedgerBeanFilter,
                onToggleFavorite = viewModel::toggleBrewFavorite,
                onToggleDialedIn = viewModel::toggleBrewDialedIn,
                onRepeatBrew = { entry ->
                    viewModel.loadBrewIntoTracker(entry)
                    selectedTab = BrewTab.BREW
                },
                onUpdateBrew = viewModel::updateBrewEntry,
                onDeleteBrew = viewModel::deleteBrewEntry,
                modifier = Modifier.padding(innerPadding)
            )

            BrewTab.BEANS -> BeansAndGearScreen(
                beans = allBeans,
                brews = allBrews,
                equipment = equipment,
                onBrewWithBean = { bean ->
                    viewModel.selectBeanForBrewing(bean, autoLoadRecipe = true)
                    selectedTab = BrewTab.BREW
                },
                onSaveBean = viewModel::saveBean,
                onDeleteBean = viewModel::deleteBean,
                onSaveEquipment = viewModel::saveEquipment,
                modifier = Modifier.padding(innerPadding)
            )

            BrewTab.GUIDE -> BaristaGuideScreen(
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}
