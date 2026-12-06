package com.brewledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.brewledger.app.data.BeanStorageState
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.BrewMath
import com.brewledger.app.data.CoffeeBeanEntity
import com.brewledger.app.data.EquipmentProfileEntity
import com.brewledger.app.data.PourSchedulePreferences
import com.brewledger.app.data.RoastLevel
import com.brewledger.app.data.SavedPourStep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import com.brewledger.app.meticulous.DiscoveredMachine
import com.brewledger.app.meticulous.MeticulousConfigState
import com.brewledger.app.meticulous.MeticulousConnectionStatus
import com.brewledger.app.meticulous.MeticulousLiveState
import com.brewledger.app.ui.components.FlavorTagIcon
import com.brewledger.app.ui.components.ProcessTagIcon
import com.brewledger.app.ui.i18n.BeanLocalizer
import com.brewledger.app.ui.i18n.LocalStrings
import com.brewledger.app.ui.i18n.roastLevelLabel
import com.brewledger.app.ui.i18n.storageStateLabel
import com.brewledger.app.ui.theme.DialedInGreen
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeansAndGearScreen(
    beans: List<CoffeeBeanEntity>,
    brews: List<BrewEntryEntity>,
    equipment: EquipmentProfileEntity?,
    customPourSchedule: List<SavedPourStep>?,
    scrollToPourScheduleTrigger: Int,
    onSavePourSchedule: (List<SavedPourStep>) -> Unit,
    onResetPourSchedule: () -> Unit,
    onBrewWithBean: (CoffeeBeanEntity) -> Unit,
    onSaveBean: (CoffeeBeanEntity, Boolean) -> Unit,
    onDeleteBean: (CoffeeBeanEntity) -> Unit,
    onSaveEquipment: (EquipmentProfileEntity) -> Unit,
    meticulousConfig: MeticulousConfigState = MeticulousConfigState(),
    meticulousLiveState: MeticulousLiveState = MeticulousLiveState(),
    discoveredMachines: List<DiscoveredMachine> = emptyList(),
    isScanningMachines: Boolean = false,
    isLoadingMeticulous: Boolean = false,
    meticulousTestMessage: String? = null,
    onToggleMeticulousEnabled: (Boolean) -> Unit = {},
    onToggleMeticulousAutoFill: (Boolean) -> Unit = {},
    onSaveMeticulousUrl: (String, String?) -> Unit = { _, _ -> },
    onTestMeticulousConnection: (String) -> Unit = {},
    onStartMeticulousScan: () -> Unit = {},
    onStopMeticulousScan: () -> Unit = {},
    onSyncMeticulousProfiles: () -> Unit = {},
    onOpenMeticulousImport: () -> Unit = {},
    onPickMeticulousShotFile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val listState = rememberLazyListState()
    var editingBean by remember { mutableStateOf<CoffeeBeanEntity?>(null) }
    var isCreatingNewBean by remember { mutableStateOf(false) }

    var editableSchedule by remember(customPourSchedule, strings.language) {
        mutableStateOf(
            (customPourSchedule ?: PourSchedulePreferences.defaultSubstanceSteps())
                .map {
                    Triple(
                        it.startSeconds.toString(),
                        it.targetGrams.toString(),
                        BeanLocalizer.localizePourNote(it.note, strings.language)
                    )
                }
        )
    }

    var machine by remember(equipment?.id, equipment?.machine) { mutableStateOf(equipment?.machine.orEmpty()) }
    var grinder by remember(equipment?.id, equipment?.grinder) { mutableStateOf(equipment?.grinder.orEmpty()) }
    var basket by remember(equipment?.id, equipment?.basket) { mutableStateOf(equipment?.basket.orEmpty()) }
    var waterProfile by remember(equipment?.id, equipment?.waterProfile) {
        mutableStateOf(equipment?.waterProfile.orEmpty())
    }
    var waterTds by remember(equipment?.id, equipment?.waterTdsPpm) {
        mutableStateOf(equipment?.waterTdsPpm?.toString().orEmpty())
    }
    var accessories by remember(equipment?.id, equipment?.otherAccessories) {
        mutableStateOf(equipment?.otherAccessories.orEmpty())
    }

    var beanSearchQuery by remember { mutableStateOf("") }
    var selectedProcessFilter by remember { mutableStateOf<String?>(null) }
    var selectedFlavorFilter by remember { mutableStateOf<String?>(null) }
    var dialedInOnly by remember { mutableStateOf(false) }

    val dialedInBeanIds = remember(brews) {
        brews.filter { it.isDialedIn }.mapNotNull { it.coffeeBeanId }.toSet()
    }

    val availableProcesses = remember(beans, strings.language) {
        val present = beans.map { BeanLocalizer.localize(it, strings.language).processCategory }.toSet()
        listOf("washed", "natural", "hybrid", "honey").filter { it in present }
    }
    val availableFlavors = remember(beans, strings.language) {
        val present = beans.map { BeanLocalizer.localize(it, strings.language).flavorProfile }.toSet()
        listOf("floral", "fruity", "chocolate").filter { it in present }
    }

    val filteredBeans = remember(
        beans,
        beanSearchQuery,
        selectedProcessFilter,
        selectedFlavorFilter,
        dialedInOnly,
        dialedInBeanIds,
        strings.language
    ) {
        val q = beanSearchQuery.trim().lowercase(Locale.ROOT)
        beans.filter { bean ->
            val localized = BeanLocalizer.localize(bean, strings.language)
            val matchesProcess = selectedProcessFilter == null || localized.processCategory == selectedProcessFilter
            val matchesFlavor = selectedFlavorFilter == null || localized.flavorProfile == selectedFlavorFilter
            val matchesDialedIn = !dialedInOnly || bean.id in dialedInBeanIds
            val matchesQuery = q.isEmpty() ||
                BeanLocalizer.allSearchableTextFor(bean.name).lowercase(Locale.ROOT).contains(q) ||
                localized.name.lowercase(Locale.ROOT).contains(q) ||
                localized.roaster.lowercase(Locale.ROOT).contains(q) ||
                localized.origin.lowercase(Locale.ROOT).contains(q) ||
                localized.process.lowercase(Locale.ROOT).contains(q) ||
                localized.variety.lowercase(Locale.ROOT).contains(q) ||
                localized.tastingNotes.lowercase(Locale.ROOT).contains(q) ||
                bean.roaster.lowercase(Locale.ROOT).contains(q) ||
                bean.origin.lowercase(Locale.ROOT).contains(q) ||
                bean.tastingNotes.lowercase(Locale.ROOT).contains(q)
            matchesProcess && matchesFlavor && matchesDialedIn && matchesQuery
        }
    }

    val customBeans = remember(filteredBeans) { filteredBeans.filter { !it.isSubstanceCatalog } }
    val substanceBeans = remember(filteredBeans) { filteredBeans.filter { it.isSubstanceCatalog } }
    val hasActiveBeanFilter = beanSearchQuery.isNotBlank() ||
        selectedProcessFilter != null ||
        selectedFlavorFilter != null ||
        dialedInOnly

    LaunchedEffect(scrollToPourScheduleTrigger) {
        if (scrollToPourScheduleTrigger > 0) {
            val totalItems = listState.layoutInfo.totalItemsCount
            if (totalItems > 0) {
                listState.animateScrollToItem((totalItems - 2).coerceAtLeast(0))
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.coffeeShelfTitle, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = strings.coffeeShelfSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        isCreatingNewBean = true
                        editingBean = CoffeeBeanEntity(
                            name = "",
                            roastDateEpochMillis = System.currentTimeMillis(),
                            isSubstanceCatalog = false
                        )
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.addBeanCta)
                }
            }
        }

        // Top Search & Filter Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = beanSearchQuery,
                    onValueChange = { beanSearchQuery = it },
                    placeholder = { Text(strings.searchBeansPlaceholder) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (beanSearchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { beanSearchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = strings.clearFiltersCta)
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedProcessFilter == null && selectedFlavorFilter == null && !dialedInOnly,
                        onClick = {
                            selectedProcessFilter = null
                            selectedFlavorFilter = null
                            dialedInOnly = false
                        },
                        label = { Text(strings.filterAllMethods) }
                    )

                    if (dialedInBeanIds.isNotEmpty()) {
                        FilterChip(
                            selected = dialedInOnly,
                            onClick = { dialedInOnly = !dialedInOnly },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(strings.dialedInLabel) }
                        )
                    }

                    availableProcesses.forEach { proc ->
                        val label = BeanLocalizer.processCategoryLabel(proc, strings.language)
                        if (label.isNotBlank()) {
                            FilterChip(
                                selected = selectedProcessFilter == proc,
                                onClick = {
                                    selectedProcessFilter = if (selectedProcessFilter == proc) null else proc
                                },
                                leadingIcon = { ProcessTagIcon(proc, size = 14.dp) },
                                label = { Text(label) }
                            )
                        }
                    }

                    availableFlavors.forEach { flavor ->
                        val label = BeanLocalizer.flavorProfileLabel(flavor, strings.language)
                        if (label.isNotBlank()) {
                            FilterChip(
                                selected = selectedFlavorFilter == flavor,
                                onClick = {
                                    selectedFlavorFilter = if (selectedFlavorFilter == flavor) null else flavor
                                },
                                leadingIcon = { FlavorTagIcon(flavor, size = 14.dp) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        if (hasActiveBeanFilter && customBeans.isEmpty() && substanceBeans.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.noMatchingBeansTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                beanSearchQuery = ""
                                selectedProcessFilter = null
                                selectedFlavorFilter = null
                                dialedInOnly = false
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(strings.clearFiltersCta)
                        }
                    }
                }
            }
        }

        if (customBeans.isNotEmpty()) {
            items(customBeans, key = { it.id }) { bean ->
                val beanBrews = brews.filter { it.coffeeBeanId == bean.id }
                val dialedIn = beanBrews.firstOrNull { it.isDialedIn }
                BeanLedgerCard(
                    bean = bean,
                    shotCount = beanBrews.size,
                    dialedInBrew = dialedIn,
                    onBrewClick = { onBrewWithBean(bean) },
                    onEditClick = {
                        isCreatingNewBean = false
                        editingBean = bean
                    }
                )
            }
        }

        if (substanceBeans.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (customBeans.isNotEmpty()) 6.dp else 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.substanceCoffeesTitle,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${substanceBeans.size} ${strings.lotsSuffix}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            items(substanceBeans, key = { it.id }) { bean ->
                val beanBrews = brews.filter { it.coffeeBeanId == bean.id }
                val dialedIn = beanBrews.firstOrNull { it.isDialedIn }
                BeanLedgerCard(
                    bean = bean,
                    shotCount = beanBrews.size,
                    dialedInBrew = dialedIn,
                    onBrewClick = { onBrewWithBean(bean) },
                    onEditClick = {
                        isCreatingNewBean = false
                        editingBean = bean
                    }
                )
            }
        }

        // Equipment & Water Chemistry Setup
        item {
            Spacer(Modifier.height(6.dp))
            Text(strings.equipmentAndWaterTitle, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = strings.equipmentSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = machine,
                        onValueChange = { machine = it },
                        label = { Text(strings.espressoMachineLabel) },
                        placeholder = { Text("e.g., Profitec GO, Decent, Meticulous") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = grinder,
                        onValueChange = { grinder = it },
                        label = { Text(strings.grinderLabel) },
                        placeholder = { Text("e.g., Niche Zero, EK43, Lagom P100") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = basket,
                        onValueChange = { basket = it },
                        label = { Text(strings.basketLabel) },
                        placeholder = { Text("e.g., 18g VST, 20g IMS Precision") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.WaterDrop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "WATER CHEMISTRY (KEY FOR CLARITY)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = waterProfile,
                            onValueChange = { waterProfile = it },
                            label = { Text("Water Recipe") },
                            placeholder = { Text("Soft Low-KH / TWW") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.5f)
                        )
                        OutlinedTextField(
                            value = waterTds,
                            onValueChange = { if (it.length <= 4) waterTds = it.filter(Char::isDigit) },
                            label = { Text("TDS ppm") },
                            placeholder = { Text("45") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    OutlinedTextField(
                        value = accessories,
                        onValueChange = { accessories = it },
                        label = { Text("Prep & Tools (WDT, Hog, Dripper)") },
                        placeholder = { Text("e.g., WDT, Hog tool, V60, CAFEC Abaca") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveEquipment(
                                (equipment ?: EquipmentProfileEntity()).copy(
                                    machine = machine.trim(),
                                    grinder = grinder.trim(),
                                    basket = basket.trim(),
                                    waterProfile = waterProfile.trim(),
                                    waterTdsPpm = waterTds.toIntOrNull(),
                                    otherAccessories = accessories.trim(),
                                    isDefault = true
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.saveEquipmentCta)
                    }
                }
            }
        }

        // Opt-In Meticulous Espresso Integration (collapsed to a single switch when disabled)
        item(key = "meticulous-integration") {
            MeticulousSettingsCard(
                config = meticulousConfig,
                liveState = meticulousLiveState,
                discoveredMachines = discoveredMachines,
                isScanning = isScanningMachines,
                isLoading = isLoadingMeticulous,
                testMessage = meticulousTestMessage,
                onToggleEnabled = onToggleMeticulousEnabled,
                onToggleAutoFill = onToggleMeticulousAutoFill,
                onSaveUrl = onSaveMeticulousUrl,
                onTestConnection = onTestMeticulousConnection,
                onStartScan = onStartMeticulousScan,
                onStopScan = onStopMeticulousScan,
                onSyncProfiles = onSyncMeticulousProfiles,
                onOpenImport = onOpenMeticulousImport,
                onPickShotFile = onPickMeticulousShotFile
            )
        }

        // Filter Pour Schedule Editor
        item(key = "pour-schedule-editor") {
            Spacer(Modifier.height(6.dp))
            Text(strings.pourScheduleTitle, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = strings.pourScheduleSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    editableSchedule.forEachIndexed { idx, (secStr, gramsStr, noteStr) ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "P${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (editableSchedule.size > 1) {
                                    IconButton(
                                        onClick = {
                                            editableSchedule = editableSchedule.filterIndexed { i, _ -> i != idx }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = strings.deleteLabel,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = secStr,
                                    onValueChange = { v ->
                                        val clean = v.filter(Char::isDigit).take(4)
                                        editableSchedule = editableSchedule.toMutableList().also {
                                            it[idx] = Triple(clean, gramsStr, noteStr)
                                        }
                                    },
                                    label = { Text(strings.stepTimeSecLabel) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.75f)
                                )
                                OutlinedTextField(
                                    value = gramsStr,
                                    onValueChange = { v ->
                                        val clean = v.filter(Char::isDigit).take(4)
                                        editableSchedule = editableSchedule.toMutableList().also {
                                            it[idx] = Triple(secStr, clean, noteStr)
                                        }
                                    },
                                    label = { Text(strings.stepTargetGramsLabel) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.9f)
                                )
                                OutlinedTextField(
                                    value = noteStr,
                                    onValueChange = { v ->
                                        editableSchedule = editableSchedule.toMutableList().also {
                                            it[idx] = Triple(secStr, gramsStr, v)
                                        }
                                    },
                                    label = { Text(strings.stepNoteLabel) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.4f)
                                )
                            }
                            if (idx < editableSchedule.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val lastSec = editableSchedule.lastOrNull()?.first?.toIntOrNull() ?: 0
                                val lastGrams = editableSchedule.lastOrNull()?.second?.toIntOrNull() ?: 0
                                editableSchedule = editableSchedule + Triple(
                                    (lastSec + 30).toString(),
                                    (lastGrams + 40).toString(),
                                    "Spiral pour"
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.addPourStepCta)
                        }
                        OutlinedButton(
                            onClick = {
                                editableSchedule = PourSchedulePreferences.defaultSubstanceSteps()
                                    .map { Triple(it.startSeconds.toString(), it.targetGrams.toString(), it.note) }
                                onResetPourSchedule()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.resetScheduleCta)
                        }
                    }

                    Button(
                        onClick = {
                            val parsed = editableSchedule.mapNotNull { (secStr, gramsStr, noteStr) ->
                                val sec = secStr.toIntOrNull() ?: 0
                                val grams = gramsStr.toIntOrNull() ?: return@mapNotNull null
                                if (grams <= 0) return@mapNotNull null
                                SavedPourStep(
                                    startSeconds = sec.coerceAtLeast(0),
                                    targetGrams = grams,
                                    note = noteStr.trim().ifBlank { "Spiral pour" }
                                )
                            }
                            if (parsed.isNotEmpty()) {
                                onSavePourSchedule(parsed)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.saveScheduleCta)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    editingBean?.let { beanToEdit ->
        BeanEditorSheet(
            initialBean = beanToEdit,
            isNew = isCreatingNewBean,
            onDismiss = { editingBean = null },
            onSave = { updated ->
                onSaveBean(updated, isCreatingNewBean)
                editingBean = null
            },
            onDelete = if (!isCreatingNewBean) {
                {
                    onDeleteBean(beanToEdit)
                    editingBean = null
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun BeanLedgerCard(
    bean: CoffeeBeanEntity,
    shotCount: Int,
    dialedInBrew: BrewEntryEntity?,
    onBrewClick: () -> Unit,
    onEditClick: () -> Unit
) {
    val strings = LocalStrings.current
    val localized = BeanLocalizer.localize(bean, strings.language)
    val roast = RoastLevel.fromNameOrDefault(bean.roastLevel)
    val storage = BeanStorageState.fromNameOrDefault(bean.storageState)
    val effectiveDays = BrewMath.effectiveDaysOffRoast(
        bean.roastDateEpochMillis,
        bean.frozenDateEpochMillis,
        storage
    )

    val daysSinceRoastLabel = BeanLocalizer.roastAgeLabel(effectiveDays, storage, strings.language)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(localized.name, style = MaterialTheme.typography.titleLarge)
                    val subtitle = buildList {
                        if (localized.roaster.isNotBlank()) add(localized.roaster)
                        if (localized.origin.isNotBlank()) add(localized.origin)
                        if (bean.altitude.isNotBlank()) add(bean.altitude)
                    }.joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Filled.Edit, contentDescription = strings.editLabel)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Process pill comes BEFORE flavor profile pill
                if (localized.process.isNotBlank()) {
                    BeanInfoPill(
                        text = localized.process,
                        leadingIcon = if (localized.processCategory.isNotBlank()) {
                            {
                                com.brewledger.app.ui.components.ProcessTagIcon(
                                    processCategory = localized.processCategory
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
                val flavorLabel = BeanLocalizer.flavorProfileLabel(localized.flavorProfile, strings.language)
                if (flavorLabel.isNotBlank()) {
                    BeanInfoPill(
                        text = flavorLabel,
                        leadingIcon = {
                            com.brewledger.app.ui.components.FlavorTagIcon(
                                flavorProfile = localized.flavorProfile
                            )
                        }
                    )
                }
                BeanInfoPill(
                    text = if (storage == BeanStorageState.FROZEN) "❄ ${strings.storageStateLabel(storage)}"
                    else strings.storageStateLabel(storage),
                    highlighted = storage == BeanStorageState.FROZEN
                )
                BeanInfoPill(strings.roastLevelLabel(roast))
                if (localized.variety.isNotBlank()) BeanInfoPill(localized.variety)
                BeanInfoPill("$shotCount ${if (shotCount == 1) strings.brewSingular else strings.brewPlural}")
            }

            if (localized.tastingNotes.isNotBlank()) {
                Text(
                    text = "${strings.notesLabel}: ${localized.tastingNotes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (dialedInBrew != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DialedInGreen.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, DialedInGreen.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = DialedInGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${strings.dialedInLabel}: ${strings.grindLabel} ${dialedInBrew.grindSize} • " +
                                "${BrewMath.formatGrams(dialedInBrew.doseGrams)} → " +
                                "${BrewMath.formatGrams(dialedInBrew.yieldGrams)} · " +
                                BrewMath.formatSeconds(dialedInBrew.timeSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = DialedInGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = daysSinceRoastLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    onClick = onBrewClick,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.LocalCafe, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(BeanLocalizer.brewThisBeanLabel(strings.language))
                }
            }
        }
    }
}

@Composable
private fun BeanInfoPill(
    text: String,
    highlighted: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            leadingIcon?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BeanEditorSheet(
    initialBean: CoffeeBeanEntity,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (CoffeeBeanEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initialBean.name) }
    var roaster by remember { mutableStateOf(initialBean.roaster) }
    var origin by remember { mutableStateOf(initialBean.origin) }
    var altitude by remember { mutableStateOf(initialBean.altitude) }
    var roastLevel by remember { mutableStateOf(RoastLevel.fromNameOrDefault(initialBean.roastLevel)) }
    var storageState by remember { mutableStateOf(BeanStorageState.fromNameOrDefault(initialBean.storageState)) }
    var variety by remember { mutableStateOf(initialBean.variety) }
    var process by remember { mutableStateOf(initialBean.process) }
    var tastingNotes by remember { mutableStateOf(initialBean.tastingNotes) }
    var comments by remember { mutableStateOf(initialBean.comments) }
    var roastDateMillis by remember { mutableStateOf(initialBean.roastDateEpochMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isNew) "Add Coffee Bean" else "Edit Coffee Bean",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete bean",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Coffee Name *") },
                placeholder = { Text("e.g., Ethiopia Bedaye") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = roaster,
                onValueChange = { roaster = it },
                label = { Text("Roaster") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = origin,
                    onValueChange = { origin = it },
                    label = { Text("Origin") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = altitude,
                    onValueChange = { altitude = it },
                    label = { Text("Altitude") },
                    placeholder = { Text("1,900m") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = process,
                    onValueChange = { process = it },
                    label = { Text("Process") },
                    placeholder = { Text("Washed / Natural") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = variety,
                    onValueChange = { variety = it },
                    label = { Text("Variety") },
                    placeholder = { Text("Geisha / Heirloom") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "ROAST LEVEL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoastLevel.entries.forEach { level ->
                    FilterChip(
                        selected = roastLevel == level,
                        onClick = { roastLevel = level },
                        label = { Text(level.label) }
                    )
                }
            }

            Text(
                text = "STORAGE STATE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BeanStorageState.entries.forEach { state ->
                    FilterChip(
                        selected = storageState == state,
                        onClick = { storageState = state },
                        leadingIcon = if (state == BeanStorageState.FROZEN) {
                            { Icon(Icons.Filled.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        label = { Text(state.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Roast Date Picker Field
            val calculatedDays = BrewMath.daysOffRoast(roastDateMillis)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showDatePicker = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Roast Date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = roastDateMillis?.let { formatRoastDate(it) } ?: "Tap to pick roast date",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (roastDateMillis != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (calculatedDays != null) {
                            Text(
                                text = if (calculatedDays == 0L) "Roasted today"
                                else "$calculatedDays ${if (calculatedDays == 1L) "day" else "days"} since roast",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    if (roastDateMillis != null) {
                        IconButton(onClick = { roastDateMillis = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear roast date")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = tastingNotes,
                onValueChange = { tastingNotes = it },
                label = { Text("Bag Tasting Notes") },
                placeholder = { Text("e.g., Jasmine, peach, bergamot") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = comments,
                onValueChange = { comments = it },
                label = { Text("Comments") },
                minLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        if (trimmedName.isNotEmpty()) {
                            val now = System.currentTimeMillis()
                            val frozenAt = if (storageState == BeanStorageState.FROZEN) {
                                initialBean.frozenDateEpochMillis ?: now
                            } else {
                                null
                            }
                            onSave(
                                initialBean.copy(
                                    name = trimmedName,
                                    roaster = roaster.trim(),
                                    origin = origin.trim(),
                                    altitude = altitude.trim(),
                                    roastLevel = roastLevel.name,
                                    storageState = storageState.name,
                                    frozenDateEpochMillis = frozenAt,
                                    roastDateEpochMillis = roastDateMillis,
                                    variety = variety.trim(),
                                    process = process.trim(),
                                    tastingNotes = tastingNotes.trim(),
                                    comments = comments.trim()
                                )
                            )
                        }
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isNew) "Save Bean" else "Update Bean")
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = roastDateMillis?.let { localMillisToUtcPickerMillis(it) }
            ?: System.currentTimeMillis()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            roastDateMillis = utcPickerMillisToLocalStartOfDay(utcMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun formatRoastDate(epochMillis: Long): String {
    val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
}

private fun localMillisToUtcPickerMillis(localMillis: Long): Long {
    val localDate = Instant.ofEpochMilli(localMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

private fun utcPickerMillisToLocalStartOfDay(utcMillis: Long): Long {
    val utcDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return utcDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

@Composable
private fun MeticulousSettingsCard(
    config: MeticulousConfigState,
    liveState: MeticulousLiveState,
    discoveredMachines: List<DiscoveredMachine>,
    isScanning: Boolean,
    isLoading: Boolean,
    testMessage: String?,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleAutoFill: (Boolean) -> Unit,
    onSaveUrl: (String, String?) -> Unit,
    onTestConnection: (String) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSyncProfiles: () -> Unit,
    onOpenImport: () -> Unit,
    onPickShotFile: () -> Unit
) {
    var addressInput by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
    val isConnected = liveState.status == MeticulousConnectionStatus.CONNECTED ||
        liveState.status == MeticulousConnectionStatus.EXTRACTING

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = if (config.isEnabled && isConnected) 1.5.dp else 1.dp,
            color = if (config.isEnabled && isConnected) {
                DialedInGreen.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sensors,
                        contentDescription = null,
                        tint = if (config.isEnabled && isConnected) DialedInGreen else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Meticulous Espresso",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                !config.isEnabled -> "Optional Wi-Fi auto-fill & shot graphs"
                                isConnected -> "Connected • ${liveState.machineName.ifBlank { config.machineName.ifBlank { config.baseUrl } }}"
                                config.baseUrl.isNotBlank() -> config.machineName.ifBlank { config.baseUrl }
                                else -> "Enter machine IP or scan local Wi-Fi"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (config.isEnabled && isConnected) DialedInGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = config.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            AnimatedVisibility(visible = config.isEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            label = { Text("Machine IP / Hostname") },
                            placeholder = { Text("192.168.1.50 or meticulous.local") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (isScanning) onStopScan() else onStartScan() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.WifiFind, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanning) "Stop Scan" else "Scan Wi-Fi", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onSaveUrl(addressInput, null)
                                onTestConnection(addressInput)
                            },
                            enabled = addressInput.isNotBlank() && !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isLoading) "Testing…" else "Test & Save", maxLines = 1)
                        }
                    }

                    if (discoveredMachines.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "DISCOVERED ON LOCAL WI-FI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            discoveredMachines.forEach { machine ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            addressInput = machine.baseUrl
                                            onSaveUrl(machine.baseUrl, machine.name)
                                            onTestConnection(machine.baseUrl)
                                            onStopScan()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = machine.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = machine.baseUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "Use",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!testMessage.isNullOrBlank()) {
                        Text(
                            text = testMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testMessage.startsWith("Connected")) DialedInGreen else MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-fill Brew tab after shots",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Captures yield, time, temp, profile & shot graph",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.autoFillOnShotComplete,
                            onCheckedChange = onToggleAutoFill
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onSyncProfiles,
                            enabled = config.baseUrl.isNotBlank() && !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sync Profiles", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onOpenImport,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Import Logs", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onPickShotFile,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Local .shot.json File")
                    }
                }
            }
        }
    }
}
