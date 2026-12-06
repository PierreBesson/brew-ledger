package com.brewledger.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.brewledger.app.data.BeanStorageState
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.BrewMath
import com.brewledger.app.data.BrewMode
import com.brewledger.app.data.BrewRepository
import com.brewledger.app.data.CoffeeBeanEntity
import com.brewledger.app.data.DrinkType
import com.brewledger.app.data.EquipmentProfileEntity
import com.brewledger.app.data.ExtractionLevel
import com.brewledger.app.data.FilterDripper
import com.brewledger.app.data.FilterPaper
import com.brewledger.app.data.MilkType
import com.brewledger.app.data.PressureProfile
import com.brewledger.app.data.ShotProfileEntity
import com.brewledger.app.data.ShotStyle
import com.brewledger.app.data.SuggestedTweak
import com.brewledger.app.sync.SheetsSyncEngine
import com.brewledger.app.sync.SyncConfigState
import com.brewledger.app.sync.SyncConfigStore
import com.brewledger.app.sync.SyncOutcome
import com.brewledger.app.sync.SyncStatus
import com.brewledger.app.sync.SyncWorkScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

enum class LedgerFilter {
    ALL, FAVORITES, DIALED_IN
}

enum class LedgerMethodFilter(val label: String) {
    ALL("All Methods"),
    ESPRESSO("Espresso"),
    FILTER("Filter")
}

enum class TimerPhase {
    IDLE, PRE_INFUSION, EXTRACTING, DONE
}

enum class BrewStep {
    EXTRACTION, EVALUATION
}

data class ActiveBrewState(
    val brewMode: BrewMode = BrewMode.ESPRESSO,
    val brewStep: BrewStep = BrewStep.EXTRACTION,
    val selectedBeanId: Long? = null,
    val customCoffeeName: String = "",
    val shotStyle: ShotStyle = ShotStyle.SUBSTANCE_BLOOMING,
    val selectedProfileKey: String = ShotStyle.SUBSTANCE_BLOOMING.name,
    val selectedProfileName: String = ShotStyle.SUBSTANCE_BLOOMING.label,
    val selectedProfileDescription: String = ShotStyle.SUBSTANCE_BLOOMING.description,
    val targetMinSec: Double = ShotStyle.SUBSTANCE_BLOOMING.targetMinSec,
    val targetMaxSec: Double = ShotStyle.SUBSTANCE_BLOOMING.targetMaxSec,
    val ringScaleMaxSec: Double = ShotStyle.SUBSTANCE_BLOOMING.ringScaleMaxSec,
    val pressureProfile: PressureProfile = PressureProfile.BLOOMING,
    val drinkType: DrinkType = DrinkType.ESPRESSO,
    val milkType: MilkType = MilkType.FRESH_WHOLE,
    val filterDripper: FilterDripper = FilterDripper.HARIO_V60_01,
    val filterPaper: FilterPaper = FilterPaper.CAFEC_ABACA,
    val pourCount: Int = 5,
    val grindSize: String = "17.0",
    val doseGrams: Double = 20.0,
    val yieldGrams: Double = 54.0,
    val preInfusionSeconds: Double = 18.0,
    val timeSeconds: Double = 28.0,
    val temperatureCelsius: Double = 91.0,
    val frozenDose: Boolean = false,
    val puckPrepTags: Set<String> = setOf("Hog"),
    val extractionLevel: ExtractionLevel = ExtractionLevel.BALANCED,
    val sweetness: Int = 0,
    val clarity: Int = 0,
    val acidity: Int = 0,
    val body: Int = 0,
    val isFavorite: Boolean = false,
    val isDialedIn: Boolean = false,
    val dryAromaNotes: String = "",
    val tastingNotes: String = "",
    val cooledNotes: String = "",
    val tdsInput: String = "",
    val timerPhase: TimerPhase = TimerPhase.IDLE,
    val timerElapsedMillis: Long = 0L,
    val showStirReminder: Boolean = false,
    val loadedFromLabel: String? = null
) {
    val isTimerRunning: Boolean
        get() = timerPhase == TimerPhase.PRE_INFUSION || timerPhase == TimerPhase.EXTRACTING

    val parsedTds: Double?
        get() = tdsInput.replace(',', '.').toDoubleOrNull()

    val computedEyPercent: Double?
        get() = BrewMath.extractionYieldPercent(parsedTds, doseGrams, yieldGrams)
}

data class LedgerUiState(
    val searchQuery: String = "",
    val filter: LedgerFilter = LedgerFilter.ALL,
    val methodFilter: LedgerMethodFilter = LedgerMethodFilter.ALL,
    val selectedBeanFilterId: Long? = null
)

class BrewLedgerViewModel(
    private val repository: BrewRepository,
    private val syncConfigStore: SyncConfigStore? = null,
    private val syncEngine: SheetsSyncEngine? = null,
    private val syncScheduler: SyncWorkScheduler? = null
) : ViewModel() {

    val activeBeans: StateFlow<List<CoffeeBeanEntity>> = repository.activeBeans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allBeans: StateFlow<List<CoffeeBeanEntity>> = repository.allBeans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val equipment: StateFlow<EquipmentProfileEntity?> = repository.defaultEquipment
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allBrews: StateFlow<List<BrewEntryEntity>> = repository.allBrews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shotProfiles: StateFlow<List<ShotProfileEntity>> = repository.shotProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncConfig: StateFlow<SyncConfigState> = syncConfigStore?.state
        ?: MutableStateFlow(SyncConfigState()).asStateFlow()

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _activeBrew = MutableStateFlow(ActiveBrewState())
    val activeBrew: StateFlow<ActiveBrewState> = _activeBrew.asStateFlow()

    private val _ledgerState = MutableStateFlow(LedgerUiState())
    val ledgerState: StateFlow<LedgerUiState> = _ledgerState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val filteredBrews: StateFlow<List<BrewEntryEntity>> = combine(
        allBrews,
        _ledgerState
    ) { brews, filterState ->
        brews.filter { brew ->
            val matchesFilter = when (filterState.filter) {
                LedgerFilter.ALL -> true
                LedgerFilter.FAVORITES -> brew.isFavorite
                LedgerFilter.DIALED_IN -> brew.isDialedIn
            }
            val brewMode = BrewMode.fromNameOrDefault(brew.brewMethod)
            val matchesMethod = when (filterState.methodFilter) {
                LedgerMethodFilter.ALL -> true
                LedgerMethodFilter.ESPRESSO -> brewMode == BrewMode.ESPRESSO
                LedgerMethodFilter.FILTER -> brewMode == BrewMode.FILTER
            }
            val matchesBean = filterState.selectedBeanFilterId == null ||
                brew.coffeeBeanId == filterState.selectedBeanFilterId
            val query = filterState.searchQuery.trim().lowercase()
            val matchesQuery = query.isEmpty() ||
                brew.coffeeNameSnapshot.lowercase().contains(query) ||
                com.brewledger.app.ui.i18n.BeanLocalizer.allSearchableTextFor(brew.coffeeNameSnapshot)
                    .lowercase().contains(query) ||
                brew.roasterSnapshot.lowercase().contains(query) ||
                brew.tastingNotes.lowercase().contains(query) ||
                brew.dryAromaNotes.lowercase().contains(query) ||
                brew.cooledNotes.lowercase().contains(query) ||
                brew.grindSize.lowercase().contains(query)
            matchesFilter && matchesMethod && matchesBean && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var timerJob: Job? = null
    private var timerBaseMillis: Long = 0L

    init {
        viewModelScope.launch {
            repository.seedInitialDataIfEmpty()
            activeBeans.collect { beans ->
                if (_activeBrew.value.selectedBeanId == null && beans.isNotEmpty()) {
                    selectBeanForBrewing(beans.first(), autoLoadRecipe = true)
                }
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun toggleBrewMode() {
        val next = if (_activeBrew.value.brewMode == BrewMode.ESPRESSO) {
            BrewMode.FILTER
        } else {
            BrewMode.ESPRESSO
        }
        setBrewMode(next)
    }

    fun setBrewMode(mode: BrewMode) {
        if (_activeBrew.value.brewMode == mode) return
        stopTimerInternal(resetElapsed = true)
        if (mode == BrewMode.FILTER) {
            // Joachim Morceau's Substance Café V60 defaults: 12g / 200g / 91°C / 5 pours / 3:00-3:15
            _activeBrew.update {
                it.copy(
                    brewMode = BrewMode.FILTER,
                    grindSize = "19.0",
                    doseGrams = 12.0,
                    yieldGrams = 200.0,
                    temperatureCelsius = 91.0,
                    pourCount = 5,
                    timeSeconds = 190.0,
                    filterDripper = FilterDripper.HARIO_V60_01,
                    filterPaper = FilterPaper.CAFEC_ABACA,
                    showStirReminder = false,
                    loadedFromLabel = "V60 preset • 12g / 200g • 5 pours"
                )
            }
        } else {
            // User's preferred Substance Bloom espresso defaults
            _activeBrew.update {
                it.copy(
                    brewMode = BrewMode.ESPRESSO,
                    shotStyle = ShotStyle.SUBSTANCE_BLOOMING,
                    pressureProfile = PressureProfile.BLOOMING,
                    drinkType = DrinkType.ESPRESSO,
                    grindSize = "17.0",
                    doseGrams = 20.0,
                    yieldGrams = 54.0,
                    preInfusionSeconds = 18.0,
                    timeSeconds = 28.0,
                    temperatureCelsius = 91.0,
                    showStirReminder = false,
                    loadedFromLabel = "Substance Bloom espresso defaults"
                )
            }
        }
    }

    fun selectBeanForBrewing(bean: CoffeeBeanEntity, autoLoadRecipe: Boolean = true) {
        viewModelScope.launch {
            val currentMode = _activeBrew.value.brewMode
            val dialedIn = if (autoLoadRecipe) repository.getDialedInBrewForBean(bean.id) else null
            val latest = if (autoLoadRecipe && dialedIn == null) {
                repository.getLatestBrewForBean(bean.id)
            } else {
                null
            }
            val candidate = dialedIn ?: latest
            val template = candidate?.takeIf { BrewMode.fromNameOrDefault(it.brewMethod) == currentMode }

            stopTimerInternal(resetElapsed = true)

            if (template != null) {
                applyTemplateToState(template, bean.id, bean.name, if (dialedIn != null) "Loaded Dialed-In recipe" else "Loaded last brew")
            } else {
                val isFrozenBag = BeanStorageState.fromNameOrDefault(bean.storageState) == BeanStorageState.FROZEN
                if (currentMode == BrewMode.FILTER) {
                    _activeBrew.update {
                        it.copy(
                            selectedBeanId = bean.id,
                            customCoffeeName = bean.name,
                            grindSize = "19.0",
                            doseGrams = 12.0,
                            yieldGrams = 200.0,
                            temperatureCelsius = 91.0,
                            pourCount = 5,
                            timeSeconds = 190.0,
                            frozenDose = isFrozenBag,
                            dryAromaNotes = "",
                            tastingNotes = "",
                            cooledNotes = "",
                            tdsInput = "",
                            sweetness = 0,
                            clarity = 0,
                            acidity = 0,
                            body = 0,
                            isFavorite = false,
                            isDialedIn = false,
                            showStirReminder = false,
                            loadedFromLabel = "V60 preset • 12g / 200g • 5 pours"
                        )
                    }
                } else {
                    _activeBrew.update {
                        it.copy(
                            selectedBeanId = bean.id,
                            customCoffeeName = bean.name,
                            shotStyle = ShotStyle.SUBSTANCE_BLOOMING,
                            pressureProfile = PressureProfile.BLOOMING,
                            drinkType = DrinkType.ESPRESSO,
                            grindSize = "17.0",
                            doseGrams = 20.0,
                            yieldGrams = 54.0,
                            preInfusionSeconds = 18.0,
                            timeSeconds = 28.0,
                            temperatureCelsius = 91.0,
                            frozenDose = isFrozenBag,
                            dryAromaNotes = "",
                            tastingNotes = "",
                            cooledNotes = "",
                            tdsInput = "",
                            sweetness = 0,
                            clarity = 0,
                            acidity = 0,
                            body = 0,
                            isFavorite = false,
                            isDialedIn = false,
                            showStirReminder = false,
                            loadedFromLabel = "Substance Bloom preset • 20g → 54g • 91°C"
                        )
                    }
                }
            }
        }
    }

    private fun applyTemplateToState(
        entry: BrewEntryEntity,
        beanId: Long?,
        coffeeName: String,
        label: String
    ) {
        val parsedTags = entry.puckPrepTags
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val entryMode = BrewMode.fromNameOrDefault(entry.brewMethod)
        _activeBrew.update {
            it.copy(
                brewStep = BrewStep.EXTRACTION,
                brewMode = entryMode,
                selectedBeanId = beanId,
                customCoffeeName = coffeeName,
                shotStyle = ShotStyle.fromNameOrDefault(entry.shotStyle),
                pressureProfile = PressureProfile.fromNameOrDefault(entry.pressureProfile),
                drinkType = DrinkType.fromNameOrDefault(entry.drinkType),
                milkType = MilkType.fromNameOrDefault(entry.milkType)
                    .takeIf { m -> m != MilkType.NONE } ?: MilkType.FRESH_WHOLE,
                filterDripper = FilterDripper.fromNameOrDefault(entry.dripper),
                filterPaper = FilterPaper.fromNameOrDefault(entry.filterPaper),
                pourCount = if (entry.pourCount > 0) entry.pourCount else 5,
                grindSize = entry.grindSize,
                doseGrams = entry.doseGrams,
                yieldGrams = entry.yieldGrams,
                preInfusionSeconds = entry.preInfusionSeconds,
                timeSeconds = entry.timeSeconds,
                temperatureCelsius = entry.temperatureCelsius,
                frozenDose = entry.frozenDose,
                puckPrepTags = parsedTags,
                extractionLevel = ExtractionLevel.fromNameOrDefault(entry.extractionLevel),
                sweetness = 0,
                clarity = 0,
                acidity = 0,
                body = 0,
                isFavorite = false,
                isDialedIn = false,
                dryAromaNotes = "",
                tastingNotes = "",
                cooledNotes = "",
                tdsInput = "",
                showStirReminder = false,
                loadedFromLabel = label
            )
        }
    }

    fun loadBrewIntoTracker(entry: BrewEntryEntity) {
        stopTimerInternal(resetElapsed = true)
        applyTemplateToState(entry, entry.coffeeBeanId, entry.coffeeNameSnapshot, "Loaded from Ledger")
        _snackbarMessage.value = "Recipe loaded into Brew tracker"
    }

    fun selectShotStyle(style: ShotStyle) {
        _activeBrew.update { state ->
            state.copy(
                shotStyle = style,
                selectedProfileKey = style.name,
                selectedProfileName = style.label,
                selectedProfileDescription = style.description,
                targetMinSec = style.targetMinSec,
                targetMaxSec = style.targetMaxSec,
                ringScaleMaxSec = style.ringScaleMaxSec,
                pressureProfile = style.defaultPressure,
                yieldGrams = BrewMath.yieldForRatio(state.doseGrams, style.defaultRatio),
                preInfusionSeconds = style.defaultPreInfusionSec
            )
        }
    }

    fun selectShotProfile(profile: ShotProfileEntity) {
        _activeBrew.update { state ->
            state.copy(
                shotStyle = ShotStyle.fromNameOrDefault(profile.profileKey),
                selectedProfileKey = profile.profileKey,
                selectedProfileName = profile.name,
                selectedProfileDescription = profile.description,
                targetMinSec = profile.targetMinSec,
                targetMaxSec = profile.targetMaxSec,
                ringScaleMaxSec = profile.ringScaleMaxSec,
                pressureProfile = PressureProfile.fromNameOrDefault(profile.defaultPressure),
                yieldGrams = BrewMath.yieldForRatio(state.doseGrams, profile.defaultRatio),
                preInfusionSeconds = profile.defaultPreInfusionSec
            )
        }
    }

    fun saveShotProfile(profile: ShotProfileEntity, selectAfterSave: Boolean = true) {
        viewModelScope.launch {
            val id = repository.saveShotProfile(profile)
            val saved = profile.copy(id = id)
            if (selectAfterSave || _activeBrew.value.selectedProfileKey == saved.profileKey) {
                selectShotProfile(saved)
            }
            _snackbarMessage.value = if (profile.id == 0L) {
                "Added profile \"${saved.name}\""
            } else {
                "Updated profile \"${saved.name}\""
            }
        }
    }

    fun deleteShotProfile(profile: ShotProfileEntity) {
        if (profile.isBuiltIn) return
        viewModelScope.launch {
            repository.deleteShotProfile(profile)
            if (_activeBrew.value.selectedProfileKey == profile.profileKey) {
                val fallback = shotProfiles.value.firstOrNull { it.id != profile.id }
                if (fallback != null) {
                    selectShotProfile(fallback)
                } else {
                    selectShotStyle(ShotStyle.SUBSTANCE_BLOOMING)
                }
            }
            _snackbarMessage.value = "Deleted profile \"${profile.name}\""
        }
    }

    fun selectPressureProfile(profile: PressureProfile) {
        _activeBrew.update { it.copy(pressureProfile = profile) }
    }

    fun selectDrinkType(drink: DrinkType) {
        _activeBrew.update { it.copy(drinkType = drink) }
    }

    fun selectMilkType(milk: MilkType) {
        _activeBrew.update { it.copy(milkType = milk) }
    }

    fun selectFilterDripper(dripper: FilterDripper) {
        _activeBrew.update { it.copy(filterDripper = dripper) }
    }

    fun selectFilterPaper(paper: FilterPaper) {
        _activeBrew.update { it.copy(filterPaper = paper) }
    }

    fun updatePourCount(count: Int) {
        _activeBrew.update { it.copy(pourCount = count.coerceIn(1, 8)) }
    }

    fun updateGrindSize(value: String) {
        _activeBrew.update { it.copy(grindSize = value) }
    }

    fun stepGrindSize(delta: Double) {
        val current = _activeBrew.value.grindSize.toDoubleOrNull()
        if (current != null) {
            val next = (((current + delta).coerceAtLeast(0.0)) * 10.0).roundToInt() / 10.0
            _activeBrew.update { it.copy(grindSize = String.format(Locale.US, "%.1f", next)) }
        }
    }

    fun updateDose(grams: Double) {
        val clamped = ((grams.coerceIn(5.0, 50.0)) * 10.0).roundToInt() / 10.0
        _activeBrew.update { it.copy(doseGrams = clamped) }
    }

    fun updateYield(grams: Double) {
        val maxYield = if (_activeBrew.value.brewMode == BrewMode.FILTER) 1000.0 else 180.0
        val clamped = ((grams.coerceIn(5.0, maxYield)) * 10.0).roundToInt() / 10.0
        _activeBrew.update { it.copy(yieldGrams = clamped) }
    }

    fun applyTargetRatio(ratio: Double) {
        _activeBrew.update { state ->
            state.copy(yieldGrams = BrewMath.yieldForRatio(state.doseGrams, ratio))
        }
    }

    fun updatePreInfusionSeconds(seconds: Double) {
        val clamped = ((seconds.coerceIn(0.0, 90.0)) * 10.0).roundToInt() / 10.0
        _activeBrew.update { state ->
            state.copy(
                preInfusionSeconds = clamped,
                timeSeconds = state.timeSeconds.coerceAtLeast(clamped)
            )
        }
    }

    fun updateTimeSeconds(seconds: Double) {
        val maxSec = if (_activeBrew.value.brewMode == BrewMode.FILTER) 600.0 else 180.0
        val clamped = ((seconds.coerceIn(0.0, maxSec)) * 10.0).roundToInt() / 10.0
        _activeBrew.update {
            it.copy(
                timeSeconds = clamped,
                timerElapsedMillis = (clamped * 1000L).toLong()
            )
        }
    }

    fun updateTemperature(celsius: Double) {
        val clamped = ((celsius.coerceIn(80.0, 100.0)) * 2.0).roundToInt() / 2.0
        _activeBrew.update { it.copy(temperatureCelsius = clamped) }
    }

    fun toggleFrozenDose() {
        _activeBrew.update { it.copy(frozenDose = !it.frozenDose) }
    }

    fun togglePuckPrepTag(tag: String) {
        _activeBrew.update { state ->
            val updated = if (tag in state.puckPrepTags) {
                state.puckPrepTags - tag
            } else {
                state.puckPrepTags + tag
            }
            state.copy(puckPrepTags = updated)
        }
    }

    fun setExtractionLevel(level: ExtractionLevel) {
        _activeBrew.update { it.copy(extractionLevel = level) }
    }

    fun applySuggestedTweak(tweak: SuggestedTweak, label: String) {
        val state = _activeBrew.value
        when (tweak) {
            is SuggestedTweak.GrindDelta -> stepGrindSize(tweak.delta)
            is SuggestedTweak.YieldDelta -> updateYield(state.yieldGrams + tweak.deltaGrams)
            is SuggestedTweak.TempDelta -> updateTemperature(state.temperatureCelsius + tweak.deltaCelsius)
            is SuggestedTweak.BloomDelta -> updatePreInfusionSeconds(state.preInfusionSeconds + tweak.deltaSeconds)
            is SuggestedTweak.PourCountDelta -> updatePourCount(state.pourCount + tweak.deltaPours)
        }
        _snackbarMessage.value = "Applied: $label"
    }

    fun setSensoryScore(dimension: String, score: Int) {
        _activeBrew.update { state ->
            when (dimension) {
                "sweetness" -> state.copy(sweetness = if (state.sweetness == score) 0 else score)
                "clarity" -> state.copy(clarity = if (state.clarity == score) 0 else score)
                "acidity" -> state.copy(acidity = if (state.acidity == score) 0 else score)
                "body" -> state.copy(body = if (state.body == score) 0 else score)
                else -> state
            }
        }
    }

    fun toggleActiveFavorite() {
        _activeBrew.update { it.copy(isFavorite = !it.isFavorite) }
    }

    fun toggleActiveDialedIn() {
        _activeBrew.update { it.copy(isDialedIn = !it.isDialedIn) }
    }

    fun updateDryAromaNotes(notes: String) {
        _activeBrew.update { it.copy(dryAromaNotes = notes) }
    }

    fun updateTastingNotes(notes: String) {
        _activeBrew.update { it.copy(tastingNotes = notes) }
    }

    fun updateCooledNotes(notes: String) {
        _activeBrew.update { it.copy(cooledNotes = notes) }
    }

    fun updateTdsInput(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '.' || it == ',' }
        if (cleaned.length <= 5) {
            _activeBrew.update { it.copy(tdsInput = cleaned) }
        }
    }

    fun dismissStirReminder() {
        _activeBrew.update { it.copy(showStirReminder = false) }
    }

    fun primaryTimerAction() {
        val state = _activeBrew.value
        if (state.brewMode == BrewMode.FILTER) {
            if (state.isTimerRunning) {
                stopShotTimer()
            } else {
                startFilterTimer()
            }
            return
        }

        when (state.timerPhase) {
            TimerPhase.IDLE, TimerPhase.DONE -> startPreInfusionTimer()
            TimerPhase.PRE_INFUSION -> markFirstDrop()
            TimerPhase.EXTRACTING -> stopShotTimer()
        }
    }

    private fun startFilterTimer() {
        val startOffset = if (_activeBrew.value.timerPhase == TimerPhase.DONE) 0L else _activeBrew.value.timerElapsedMillis
        timerBaseMillis = System.currentTimeMillis() - startOffset
        _activeBrew.update {
            it.copy(
                timerPhase = TimerPhase.EXTRACTING,
                timerElapsedMillis = startOffset,
                timeSeconds = ((startOffset / 100.0).roundToInt()) / 10.0,
                showStirReminder = false
            )
        }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val elapsed = System.currentTimeMillis() - timerBaseMillis
                val seconds = ((elapsed / 100.0).roundToInt()) / 10.0
                _activeBrew.update { state ->
                    state.copy(
                        timerElapsedMillis = elapsed,
                        timeSeconds = seconds
                    )
                }
                delay(100L)
            }
        }
    }

    private fun startPreInfusionTimer() {
        val startOffset = if (_activeBrew.value.timerPhase == TimerPhase.DONE) 0L else _activeBrew.value.timerElapsedMillis
        timerBaseMillis = System.currentTimeMillis() - startOffset
        _activeBrew.update {
            it.copy(
                timerPhase = TimerPhase.PRE_INFUSION,
                timerElapsedMillis = startOffset,
                preInfusionSeconds = 0.0,
                timeSeconds = 0.0,
                showStirReminder = false
            )
        }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val elapsed = System.currentTimeMillis() - timerBaseMillis
                val seconds = ((elapsed / 100.0).roundToInt()) / 10.0
                _activeBrew.update { state ->
                    state.copy(
                        timerElapsedMillis = elapsed,
                        timeSeconds = seconds,
                        preInfusionSeconds = if (state.timerPhase == TimerPhase.PRE_INFUSION) {
                            seconds
                        } else {
                            state.preInfusionSeconds
                        }
                    )
                }
                delay(100L)
            }
        }
    }

    fun markFirstDrop() {
        if (_activeBrew.value.timerPhase != TimerPhase.PRE_INFUSION) return
        _activeBrew.update { state ->
            state.copy(
                timerPhase = TimerPhase.EXTRACTING,
                preInfusionSeconds = state.timeSeconds
            )
        }
    }

    fun stopShotTimer() {
        timerJob?.cancel()
        timerJob = null
        _activeBrew.update {
            it.copy(
                timerPhase = TimerPhase.DONE,
                showStirReminder = it.timeSeconds >= 5.0
            )
        }
    }

    fun resetShotTimer() {
        stopTimerInternal(resetElapsed = true)
        _activeBrew.update {
            it.copy(
                preInfusionSeconds = if (it.brewMode == BrewMode.ESPRESSO) 0.0 else it.preInfusionSeconds,
                timeSeconds = 0.0,
                showStirReminder = false
            )
        }
    }

    private fun stopTimerInternal(resetElapsed: Boolean) {
        timerJob?.cancel()
        timerJob = null
        _activeBrew.update {
            it.copy(
                timerPhase = TimerPhase.IDLE,
                timerElapsedMillis = if (resetElapsed) 0L else it.timerElapsedMillis
            )
        }
    }

    fun goToEvaluation() {
        if (_activeBrew.value.isTimerRunning) {
            stopShotTimer()
        }
        _activeBrew.update {
            it.copy(
                brewStep = BrewStep.EVALUATION,
                showStirReminder = it.timeSeconds >= 5.0
            )
        }
    }

    fun goToExtraction() {
        _activeBrew.update { it.copy(brewStep = BrewStep.EXTRACTION) }
    }

    fun logCurrentShot(onLogged: () -> Unit = {}) {
        val state = _activeBrew.value
        val selectedBean = allBeans.value.firstOrNull { it.id == state.selectedBeanId }
        val equip = equipment.value
        val isFilter = state.brewMode == BrewMode.FILTER

        stopTimerInternal(resetElapsed = true)

        val waterLabel = buildList {
            equip?.waterProfile?.takeIf { it.isNotBlank() }?.let { add(it) }
            equip?.waterTdsPpm?.let { add("$it ppm") }
        }.joinToString(" • ")

        val entry = BrewEntryEntity(
            coffeeBeanId = selectedBean?.id,
            coffeeNameSnapshot = selectedBean?.name ?: state.customCoffeeName.ifBlank { "House Coffee" },
            roasterSnapshot = selectedBean?.roaster.orEmpty(),
            brewMethod = state.brewMode.name,
            shotStyle = if (ShotStyle.entries.any { it.name == state.selectedProfileKey }) {
                state.selectedProfileKey
            } else {
                state.selectedProfileName.ifBlank { state.shotStyle.name }
            },
            pressureProfile = state.pressureProfile.name,
            drinkType = if (isFilter) DrinkType.ESPRESSO.name else state.drinkType.name,
            milkType = if (!isFilter && state.drinkType.usesMilk) state.milkType.name else MilkType.NONE.name,
            pourCount = if (isFilter) state.pourCount else 0,
            dripper = if (isFilter) state.filterDripper.label else "",
            filterPaper = if (isFilter) state.filterPaper.label else "",
            grindSize = state.grindSize.ifBlank { "—" },
            doseGrams = state.doseGrams,
            yieldGrams = state.yieldGrams,
            preInfusionSeconds = if (isFilter) 30.0 else state.preInfusionSeconds,
            timeSeconds = state.timeSeconds,
            temperatureCelsius = state.temperatureCelsius,
            paperFilter = false,
            puckScreen = false,
            frozenDose = state.frozenDose,
            puckPrepTags = if (isFilter) "High Agitation Spirals" else state.puckPrepTags.joinToString(","),
            extractionLevel = state.extractionLevel.name,
            sweetness = state.sweetness,
            clarity = state.clarity,
            acidity = state.acidity,
            body = state.body,
            isFavorite = state.isFavorite,
            isDialedIn = state.isDialedIn,
            dryAromaNotes = state.dryAromaNotes.trim(),
            tastingNotes = state.tastingNotes.trim(),
            cooledNotes = state.cooledNotes.trim(),
            tdsPercent = state.parsedTds,
            extractionYieldPercent = state.computedEyPercent,
            machineSnapshot = if (isFilter) state.filterDripper.label else equip?.machine.orEmpty(),
            grinderSnapshot = equip?.grinder.orEmpty(),
            basketSnapshot = if (isFilter) state.filterPaper.label else equip?.basket.orEmpty(),
            waterSnapshot = waterLabel,
            createdAt = System.currentTimeMillis()
        )

        viewModelScope.launch {
            repository.logBrew(entry)
            _activeBrew.value = if (isFilter) {
                ActiveBrewState(
                    brewMode = BrewMode.FILTER,
                    brewStep = BrewStep.EXTRACTION,
                    selectedBeanId = selectedBean?.id,
                    customCoffeeName = selectedBean?.name ?: state.customCoffeeName,
                    grindSize = "19.0",
                    doseGrams = 12.0,
                    yieldGrams = 200.0,
                    temperatureCelsius = 91.0,
                    pourCount = 5,
                    timeSeconds = 190.0,
                    filterDripper = FilterDripper.HARIO_V60_01,
                    filterPaper = FilterPaper.CAFEC_ABACA,
                    loadedFromLabel = "V60 preset • 12g / 200g • 5 pours"
                )
            } else {
                ActiveBrewState(
                    brewMode = BrewMode.ESPRESSO,
                    brewStep = BrewStep.EXTRACTION,
                    selectedBeanId = selectedBean?.id,
                    customCoffeeName = selectedBean?.name ?: state.customCoffeeName,
                    loadedFromLabel = "Substance Bloom preset • 20g → 54g • 91°C"
                )
            }
            _snackbarMessage.value = when {
                entry.isDialedIn -> "Dialed-in ${state.brewMode.label.lowercase()} saved ✓"
                isFilter -> "Filter brew saved to BrewLog"
                else -> "Espresso shot saved to BrewLog"
            }
            onLogged()
        }
    }

    fun updateLedgerSearch(query: String) {
        _ledgerState.update { it.copy(searchQuery = query) }
    }

    fun setLedgerFilter(filter: LedgerFilter) {
        _ledgerState.update { it.copy(filter = filter) }
    }

    fun setLedgerMethodFilter(methodFilter: LedgerMethodFilter) {
        _ledgerState.update { it.copy(methodFilter = methodFilter) }
    }

    fun setLedgerBeanFilter(beanId: Long?) {
        _ledgerState.update { it.copy(selectedBeanFilterId = beanId) }
    }

    fun toggleBrewFavorite(entry: BrewEntryEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(entry.id, !entry.isFavorite)
        }
    }

    fun toggleBrewDialedIn(entry: BrewEntryEntity) {
        viewModelScope.launch {
            repository.toggleDialedIn(entry.id, !entry.isDialedIn)
        }
    }

    fun updateBrewEntry(entry: BrewEntryEntity) {
        viewModelScope.launch {
            repository.updateBrew(entry)
            _snackbarMessage.value = "BrewLog entry updated"
        }
    }

    fun deleteBrewEntry(entry: BrewEntryEntity) {
        viewModelScope.launch {
            repository.deleteBrew(entry)
            _snackbarMessage.value = "Brew removed from BrewLog"
        }
    }

    fun saveBean(bean: CoffeeBeanEntity, selectForBrewing: Boolean = false) {
        viewModelScope.launch {
            val id = repository.saveBean(bean)
            val saved = bean.copy(id = id)
            if (selectForBrewing || _activeBrew.value.selectedBeanId == null) {
                selectBeanForBrewing(saved, autoLoadRecipe = false)
            }
            _snackbarMessage.value = if (bean.id == 0L) "Added ${bean.name}" else "Updated ${bean.name}"
        }
    }

    fun deleteBean(bean: CoffeeBeanEntity) {
        viewModelScope.launch {
            repository.deleteBean(bean)
            _snackbarMessage.value = "Removed ${bean.name}"
        }
    }

    fun saveEquipment(profile: EquipmentProfileEntity) {
        viewModelScope.launch {
            repository.saveEquipment(profile)
            _snackbarMessage.value = "Equipment & water profile saved"
        }
    }

    // ---- Google Sheets Auto-Sync Actions ----

    fun enableAutoSyncAfterAuth() {
        syncConfigStore?.update {
            it.copy(
                isAutoSyncEnabled = true,
                syncStatus = SyncStatus.IDLE,
                lastErrorMessage = null
            )
        }
        syncScheduler?.schedulePeriodicSync()
        triggerManualSync(showSnackbarOnSuccess = true)
    }

    fun disableAutoSync() {
        syncScheduler?.cancelAllSyncWork()
        syncConfigStore?.update {
            it.copy(
                isAutoSyncEnabled = false,
                syncStatus = SyncStatus.DISABLED,
                lastErrorMessage = null
            )
        }
        _snackbarMessage.value = "Google Sheets auto-sync paused"
    }

    fun reportSyncError(message: String) {
        syncConfigStore?.update {
            it.copy(
                syncStatus = if (it.isAutoSyncEnabled) SyncStatus.ERROR else SyncStatus.DISABLED,
                lastErrorMessage = message
            )
        }
        _snackbarMessage.value = message
    }

    fun triggerManualSync(showSnackbarOnSuccess: Boolean = true) {
        val engine = syncEngine ?: return
        viewModelScope.launch {
            when (val outcome = engine.sync(forceEvenIfDisabled = true)) {
                is SyncOutcome.Success -> {
                    if (showSnackbarOnSuccess) {
                        _snackbarMessage.value = "Google Sheets synced: ${outcome.stats.formatSummary()}"
                    }
                }
                SyncOutcome.ReauthRequired -> {
                    _snackbarMessage.value = "Google authorization needed to sync"
                }
                SyncOutcome.SpreadsheetMissing -> {
                    _snackbarMessage.value = "Linked spreadsheet missing — tap Recreate Sheet"
                }
                is SyncOutcome.RetryLater -> {
                    syncScheduler?.enqueueImmediateSync()
                    if (showSnackbarOnSuccess) {
                        _snackbarMessage.value = "Offline — queued to sync automatically when online"
                    }
                }
                is SyncOutcome.PermanentError -> {
                    _snackbarMessage.value = outcome.reason
                }
                SyncOutcome.Disabled -> Unit
            }
        }
    }

    fun syncOnForegroundIfEnabled() {
        val config = syncConfig.value
        if (!config.isAutoSyncEnabled) return
        if (config.syncStatus == SyncStatus.REAUTH_REQUIRED ||
            config.syncStatus == SyncStatus.SPREADSHEET_MISSING ||
            config.syncStatus == SyncStatus.SYNCING
        ) {
            return
        }
        syncScheduler?.enqueueImmediateSync()
    }

    fun recreateSpreadsheet() {
        viewModelScope.launch {
            repository.resetAllSyncMetadata()
            syncConfigStore?.update {
                it.copy(
                    spreadsheetId = null,
                    spreadsheetUrl = null,
                    spreadsheetTitle = null,
                    syncStatus = SyncStatus.IDLE,
                    lastErrorMessage = null
                )
            }
            triggerManualSync(showSnackbarOnSuccess = true)
        }
    }

    fun disconnectGoogleSheets() {
        viewModelScope.launch {
            syncScheduler?.cancelAllSyncWork()
            repository.resetAllSyncMetadata()
            syncConfigStore?.clearConnection()
            _snackbarMessage.value = "Disconnected from Google Sheets (your spreadsheet remains in Drive)"
        }
    }

    class Factory(
        private val repository: BrewRepository,
        private val syncConfigStore: SyncConfigStore? = null,
        private val syncEngine: SheetsSyncEngine? = null,
        private val syncScheduler: SyncWorkScheduler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrewLedgerViewModel(
                repository = repository,
                syncConfigStore = syncConfigStore,
                syncEngine = syncEngine,
                syncScheduler = syncScheduler
            ) as T
        }
    }
}
