package com.brewledger.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.brewledger.app.data.BrewMode
import com.brewledger.app.ui.BrewLedgerViewModel
import com.brewledger.app.ui.components.PortafilterIcon
import com.brewledger.app.ui.screens.BaristaGuideScreen
import com.brewledger.app.ui.screens.BeansAndGearScreen
import com.brewledger.app.ui.screens.BrewTrackerScreen
import com.brewledger.app.ui.screens.LedgerHistoryScreen
import com.brewledger.app.ui.theme.BrewLedgerTheme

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
                    factory = BrewLedgerViewModel.Factory(app.repository)
                )
                BrewLedgerApp(
                    viewModel = viewModel,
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
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(BrewTab.BREW) }
    val snackbarHostState = remember { SnackbarHostState() }

    val activeBeans by viewModel.activeBeans.collectAsStateWithLifecycle()
    val allBeans by viewModel.allBeans.collectAsStateWithLifecycle()
    val equipment by viewModel.equipment.collectAsStateWithLifecycle()
    val allBrews by viewModel.allBrews.collectAsStateWithLifecycle()
    val filteredBrews by viewModel.filteredBrews.collectAsStateWithLifecycle()
    val activeBrew by viewModel.activeBrew.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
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
            BrewTab.BREW -> BrewTrackerScreen(
                state = activeBrew,
                beans = activeBeans,
                onSelectBean = { bean -> viewModel.selectBeanForBrewing(bean) },
                onNavigateToBeans = { selectedTab = BrewTab.BEANS },
                onSelectShotStyle = viewModel::selectShotStyle,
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
                onLogShot = viewModel::logCurrentShot,
                modifier = Modifier.padding(innerPadding)
            )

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
