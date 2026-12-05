package com.brewledger.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.brewledger.app.data.BeanStorageState
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.BrewMath
import com.brewledger.app.data.BrewRepository
import com.brewledger.app.data.CoffeeBeanEntity
import com.brewledger.app.data.DrinkType
import com.brewledger.app.data.EquipmentProfileEntity
import com.brewledger.app.data.ExtractionLevel
import com.brewledger.app.data.MilkType
import com.brewledger.app.data.PressureProfile
import com.brewledger.app.data.RoastLevel
import com.brewledger.app.data.ShotStyle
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

enum class TimerPhase {
    IDLE, PRE_INFUSION, EXTRACTING, DONE
}

data class ActiveBrewState(
    val selectedBeanId: Long? = null,
    val customCoffeeName: String = "",
    val shotStyle: ShotStyle = ShotStyle.CLASSIC_9_BAR,
    val pressureProfile: PressureProfile = PressureProfile.BAR_9,
    val drinkType: DrinkType = DrinkType.ESPRESSO,
    val milkType: MilkType = MilkType.FRESH_WHOLE,
    val grindSize: String = "15.0",
    val doseGrams: Double = 18.0,
    val yieldGrams: Double = 36.0,
    val preInfusionSeconds: Double = 4.0,
    val timeSeconds: Double = 28.0,
    val temperatureCelsius: Double = 93.0,
    val paperFilter: Boolean = false,
    val puckScreen: Boolean = true,
    val frozenDose: Boolean = false,
    val puckPrepTags: Set<String> = setOf("WDT"),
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
    val selectedBeanFilterId: Long? = null
)

class BrewLedgerViewModel(
    private val repository: BrewRepository
) : ViewModel() {

    val activeBeans: StateFlow<List<CoffeeBeanEntity>> = repository.activeBeans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allBeans: StateFlow<List<CoffeeBeanEntity>> = repository.allBeans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val equipment: StateFlow<EquipmentProfileEntity?> = repository.defaultEquipment
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allBrews: StateFlow<List<BrewEntryEntity>> = repository.allBrews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
            val matchesBean = filterState.selectedBeanFilterId == null ||
                brew.coffeeBeanId == filterState.selectedBeanFilterId
            val query = filterState.searchQuery.trim().lowercase()
            val matchesQuery = query.isEmpty() ||
                brew.coffeeNameSnapshot.lowercase().contains(query) ||
                brew.roasterSnapshot.lowercase().contains(query) ||
                brew.tastingNotes.lowercase().contains(query) ||
                brew.dryAromaNotes.lowercase().contains(query) ||
                brew.cooledNotes.lowercase().contains(query) ||
                brew.grindSize.lowercase().contains(query)
            matchesFilter && matchesBean && matchesQuery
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

    fun selectBeanForBrewing(bean: CoffeeBeanEntity, autoLoadRecipe: Boolean = true) {
        viewModelScope.launch {
            val dialedIn = if (autoLoadRecipe) repository.getDialedInBrewForBean(bean.id) else null
            val latest = if (autoLoadRecipe && dialedIn == null) {
                repository.getLatestBrewForBean(bean.id)
            } else {
                null
            }
            val template = dialedIn ?: latest

            stopTimerInternal(resetElapsed = true)

            if (template != null) {
                val parsedTags = template.puckPrepTags
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                _activeBrew.update {
                    it.copy(
                        selectedBeanId = bean.id,
                        customCoffeeName = bean.name,
                        shotStyle = ShotStyle.fromNameOrDefault(template.shotStyle),
                        pressureProfile = PressureProfile.fromNameOrDefault(template.pressureProfile),
                        drinkType = DrinkType.fromNameOrDefault(template.drinkType),
                        milkType = MilkType.fromNameOrDefault(template.milkType)
                            .takeIf { m -> m != MilkType.NONE } ?: MilkType.FRESH_WHOLE,
                        grindSize = template.grindSize,
                        doseGrams = template.doseGrams,
                        yieldGrams = template.yieldGrams,
                        preInfusionSeconds = template.preInfusionSeconds,
                        timeSeconds = template.timeSeconds,
                        temperatureCelsius = template.temperatureCelsius,
                        paperFilter = template.paperFilter,
                        puckScreen = template.puckScreen,
                        frozenDose = template.frozenDose,
                        puckPrepTags = parsedTags,
                        extractionLevel = ExtractionLevel.BALANCED,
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
                        loadedFromLabel = if (dialedIn != null) "Loaded Dialed-In recipe" else "Loaded last shot"
                    )
                }
            } else {
                val roast = RoastLevel.fromNameOrDefault(bean.roastLevel)
                val isFrozenBag = BeanStorageState.fromNameOrDefault(bean.storageState) == BeanStorageState.FROZEN
                val suggestedStyle = if (roast == RoastLevel.ULTRA_LIGHT || roast == RoastLevel.LIGHT) {
                    ShotStyle.SUBSTANCE_BLOOMING
                } else {
                    ShotStyle.CLASSIC_9_BAR
                }
                _activeBrew.update {
                    it.copy(
                        selectedBeanId = bean.id,
                        customCoffeeName = bean.name,
                        shotStyle = suggestedStyle,
                        pressureProfile = suggestedStyle.defaultPressure,
                        yieldGrams = BrewMath.yieldForRatio(it.doseGrams, suggestedStyle.defaultRatio),
                        preInfusionSeconds = suggestedStyle.defaultPreInfusionSec,
                        temperatureCelsius = roast.recommendedTempC,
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
                        loadedFromLabel = "Fresh bag — ${roast.label} (${suggestedStyle.shortLabel} preset)"
                    )
                }
            }
        }
    }

    fun loadBrewIntoTracker(entry: BrewEntryEntity) {
        stopTimerInternal(resetElapsed = true)
        val parsedTags = entry.puckPrepTags
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        _activeBrew.update {
            it.copy(
                selectedBeanId = entry.coffeeBeanId,
                customCoffeeName = entry.coffeeNameSnapshot,
                shotStyle = ShotStyle.fromNameOrDefault(entry.shotStyle),
                pressureProfile = PressureProfile.fromNameOrDefault(entry.pressureProfile),
                drinkType = DrinkType.fromNameOrDefault(entry.drinkType),
                milkType = MilkType.fromNameOrDefault(entry.milkType)
                    .takeIf { m -> m != MilkType.NONE } ?: MilkType.FRESH_WHOLE,
                grindSize = entry.grindSize,
                doseGrams = entry.doseGrams,
                yieldGrams = entry.yieldGrams,
                preInfusionSeconds = entry.preInfusionSeconds,
                timeSeconds = entry.timeSeconds,
                temperatureCelsius = entry.temperatureCelsius,
                paperFilter = entry.paperFilter,
                puckScreen = entry.puckScreen,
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
                loadedFromLabel = "Loaded from Ledger"
            )
        }
        _snackbarMessage.value = "Recipe loaded into Brew tracker"
    }

    fun selectShotStyle(style: ShotStyle) {
        _activeBrew.update { state ->
            state.copy(
                shotStyle = style,
                pressureProfile = style.defaultPressure,
                yieldGrams = BrewMath.yieldForRatio(state.doseGrams, style.defaultRatio),
                preInfusionSeconds = style.defaultPreInfusionSec
            )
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
        val clamped = ((grams.coerceIn(5.0, 40.0)) * 10.0).roundToInt() / 10.0
        _activeBrew.update { it.copy(doseGrams = clamped) }
    }

    fun updateYield(grams: Double) {
        val clamped = ((grams.coerceIn(5.0, 180.0)) * 10.0).roundToInt() / 10.0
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
        val clamped = ((seconds.coerceIn(0.0, 180.0)) * 10.0).roundToInt() / 10.0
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

    fun togglePaperFilter() {
        _activeBrew.update { it.copy(paperFilter = !it.paperFilter) }
    }

    fun togglePuckScreen() {
        _activeBrew.update { it.copy(puckScreen = !it.puckScreen) }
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

    /**
     * 2-stage timer:
     * IDLE / DONE -> Start Pre-Infusion / Bloom
     * PRE_INFUSION -> Mark First Drop (switches to Extracting)
     * EXTRACTING -> Stop Shot (shows Substance stir & cool reminder)
     */
    fun primaryTimerAction() {
        when (_activeBrew.value.timerPhase) {
            TimerPhase.IDLE, TimerPhase.DONE -> startPreInfusionTimer()
            TimerPhase.PRE_INFUSION -> markFirstDrop()
            TimerPhase.EXTRACTING -> stopShotTimer()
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
                preInfusionSeconds = 0.0,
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

    fun logCurrentShot() {
        val state = _activeBrew.value
        val selectedBean = allBeans.value.firstOrNull { it.id == state.selectedBeanId }
        val equip = equipment.value

        stopTimerInternal(resetElapsed = true)

        val waterLabel = buildList {
            equip?.waterProfile?.takeIf { it.isNotBlank() }?.let { add(it) }
            equip?.waterTdsPpm?.let { add("$it ppm") }
        }.joinToString(" • ")

        val entry = BrewEntryEntity(
            coffeeBeanId = selectedBean?.id,
            coffeeNameSnapshot = selectedBean?.name ?: state.customCoffeeName.ifBlank { "House Espresso" },
            roasterSnapshot = selectedBean?.roaster.orEmpty(),
            shotStyle = state.shotStyle.name,
            pressureProfile = state.pressureProfile.name,
            drinkType = state.drinkType.name,
            milkType = if (state.drinkType.usesMilk) state.milkType.name else MilkType.NONE.name,
            grindSize = state.grindSize.ifBlank { "—" },
            doseGrams = state.doseGrams,
            yieldGrams = state.yieldGrams,
            preInfusionSeconds = state.preInfusionSeconds,
            timeSeconds = state.timeSeconds,
            temperatureCelsius = state.temperatureCelsius,
            paperFilter = state.paperFilter,
            puckScreen = state.puckScreen,
            frozenDose = state.frozenDose,
            puckPrepTags = state.puckPrepTags.joinToString(","),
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
            machineSnapshot = equip?.machine.orEmpty(),
            grinderSnapshot = equip?.grinder.orEmpty(),
            basketSnapshot = equip?.basket.orEmpty(),
            waterSnapshot = waterLabel,
            createdAt = System.currentTimeMillis()
        )

        viewModelScope.launch {
            repository.logBrew(entry)
            _activeBrew.update {
                it.copy(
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
                    timerElapsedMillis = 0L,
                    showStirReminder = false,
                    loadedFromLabel = "Shot logged • ready for next pull"
                )
            }
            _snackbarMessage.value = if (entry.isDialedIn) {
                "Dialed-in shot saved to Ledger ✓"
            } else {
                "Shot logged to Ledger"
            }
        }
    }

    fun updateLedgerSearch(query: String) {
        _ledgerState.update { it.copy(searchQuery = query) }
    }

    fun setLedgerFilter(filter: LedgerFilter) {
        _ledgerState.update { it.copy(filter = filter) }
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
            _snackbarMessage.value = "Ledger entry updated"
        }
    }

    fun deleteBrewEntry(entry: BrewEntryEntity) {
        viewModelScope.launch {
            repository.deleteBrew(entry)
            _snackbarMessage.value = "Shot removed from Ledger"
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

    class Factory(private val repository: BrewRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrewLedgerViewModel(repository) as T
        }
    }
}
