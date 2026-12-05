package com.brewledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.BrewMath
import com.brewledger.app.data.BrewMode
import com.brewledger.app.data.CoffeeBeanEntity
import com.brewledger.app.data.DrinkType
import com.brewledger.app.data.ExtractionLevel
import com.brewledger.app.data.MilkType
import com.brewledger.app.data.PressureProfile
import com.brewledger.app.data.ShotStyle
import com.brewledger.app.ui.LedgerFilter
import com.brewledger.app.ui.LedgerMethodFilter
import com.brewledger.app.ui.LedgerUiState
import com.brewledger.app.ui.theme.DialedInGreen
import com.brewledger.app.ui.theme.GoldStarColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerHistoryScreen(
    allBrews: List<BrewEntryEntity>,
    filteredBrews: List<BrewEntryEntity>,
    beans: List<CoffeeBeanEntity>,
    uiState: LedgerUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LedgerFilter) -> Unit,
    onMethodFilterChange: (LedgerMethodFilter) -> Unit,
    onBeanFilterChange: (Long?) -> Unit,
    onToggleFavorite: (BrewEntryEntity) -> Unit,
    onToggleDialedIn: (BrewEntryEntity) -> Unit,
    onRepeatBrew: (BrewEntryEntity) -> Unit,
    onUpdateBrew: (BrewEntryEntity) -> Unit,
    onDeleteBrew: (BrewEntryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var inspectedBrew by remember { mutableStateOf<BrewEntryEntity?>(null) }

    val dialedInCount = allBrews.count { it.isDialedIn }
    val favoriteCount = allBrews.count { it.isFavorite }

    // Precompute previous shot for each entry of the same bean to display dial-in deltas
    val previousShotById = remember(allBrews) {
        val map = mutableMapOf<Long, BrewEntryEntity>()
        allBrews
            .groupBy { (it.coffeeBeanId ?: it.coffeeNameSnapshot).toString() + ":" + it.brewMethod }
            .values
            .forEach { beanShots ->
                val sortedOldestFirst = beanShots.sortedBy { it.createdAt }
                for (i in 1 until sortedOldestFirst.size) {
                    map[sortedOldestFirst[i].id] = sortedOldestFirst[i - 1]
                }
            }
        map
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryMetricTile("Total Brews", allBrews.size.toString(), Modifier.weight(1f))
                SummaryMetricTile("Dialed In", dialedInCount.toString(), Modifier.weight(1f))
                SummaryMetricTile("Favorites", favoriteCount.toString(), Modifier.weight(1f))
            }
        }

        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search beans, grind, aroma, tasting notes...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LedgerMethodFilter.entries.forEach { method ->
                        FilterChip(
                            selected = uiState.methodFilter == method,
                            onClick = { onMethodFilterChange(method) },
                            label = { Text(method.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.filter == LedgerFilter.ALL,
                        onClick = { onFilterChange(LedgerFilter.ALL) },
                        label = { Text("All Brews") }
                    )
                    FilterChip(
                        selected = uiState.filter == LedgerFilter.DIALED_IN,
                        onClick = { onFilterChange(LedgerFilter.DIALED_IN) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = DialedInGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Dialed In") }
                    )
                    FilterChip(
                        selected = uiState.filter == LedgerFilter.FAVORITES,
                        onClick = { onFilterChange(LedgerFilter.FAVORITES) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = GoldStarColor,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Favorites") }
                    )
                }

                if (beans.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.selectedBeanFilterId == null,
                            onClick = { onBeanFilterChange(null) },
                            label = { Text("All Beans") }
                        )
                        beans.forEach { bean ->
                            FilterChip(
                                selected = uiState.selectedBeanFilterId == bean.id,
                                onClick = {
                                    onBeanFilterChange(
                                        if (uiState.selectedBeanFilterId == bean.id) null else bean.id
                                    )
                                },
                                label = { Text(bean.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        }

        if (filteredBrews.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No matching shots yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Pull a shot in the Brew tab or adjust your filters to see past entries.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredBrews, key = { it.id }) { brew ->
                val deltas = previousShotById[brew.id]?.let { prev ->
                    BrewMath.computeShotDeltas(brew, prev)
                }.orEmpty()
                BrewLedgerCard(
                    brew = brew,
                    deltas = deltas,
                    onClick = { inspectedBrew = brew },
                    onToggleFavorite = { onToggleFavorite(brew) },
                    onToggleDialedIn = { onToggleDialedIn(brew) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    inspectedBrew?.let { entry ->
        val latestEntry = allBrews.firstOrNull { it.id == entry.id } ?: entry
        BrewDetailSheet(
            brew = latestEntry,
            onDismiss = { inspectedBrew = null },
            onRepeat = {
                inspectedBrew = null
                onRepeatBrew(latestEntry)
            },
            onSaveUpdated = { updated ->
                onUpdateBrew(updated)
                inspectedBrew = updated
            },
            onDelete = {
                inspectedBrew = null
                onDeleteBrew(latestEntry)
            }
        )
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BrewLedgerCard(
    brew: BrewEntryEntity,
    deltas: List<String>,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDialedIn: () -> Unit
) {
    val extraction = ExtractionLevel.fromNameOrDefault(brew.extractionLevel)
    val extractionTint = extractionColor(extraction)
    val mode = BrewMode.fromNameOrDefault(brew.brewMethod)
    val isFilter = mode == BrewMode.FILTER
    val style = ShotStyle.fromNameOrDefault(brew.shotStyle)
    val drink = DrinkType.fromNameOrDefault(brew.drinkType)
    val milk = MilkType.fromNameOrDefault(brew.milkType)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = if (brew.isDialedIn) 1.5.dp else 1.dp,
            color = if (brew.isDialedIn) DialedInGreen.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = brew.coffeeNameSnapshot,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (brew.roasterSnapshot.isNotBlank()) add(brew.roasterSnapshot)
                        if (isFilter) {
                            add(brew.dripper.ifBlank { "Filter" })
                            if (brew.pourCount > 0) add("${brew.pourCount} pours")
                        } else {
                            add(style.shortLabel)
                            if (drink.usesMilk) {
                                add(if (milk != MilkType.NONE) "${drink.label} (${milk.label})" else drink.label)
                            }
                        }
                        add(formatLedgerTimestamp(brew.createdAt))
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (brew.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Toggle favorite",
                        tint = if (brew.isFavorite) GoldStarColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleDialedIn,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (brew.isDialedIn) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                        contentDescription = "Toggle dialed in",
                        tint = if (brew.isDialedIn) DialedInGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Structured Ledger Metrics Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LedgerStatColumn("GRIND", brew.grindSize)
                    LedgerStatColumn(
                        if (isFilter) "DOSE → WATER" else "DOSE → YIELD",
                        "${BrewMath.formatGrams(brew.doseGrams)} → ${BrewMath.formatGrams(brew.yieldGrams)}"
                    )
                    LedgerStatColumn(
                        "TIME",
                        when {
                            isFilter -> BrewMath.formatMinSec(brew.timeSeconds)
                            brew.preInfusionSeconds >= 1.0 ->
                                "${BrewMath.formatSeconds(brew.preInfusionSeconds)}/${BrewMath.formatSeconds(brew.timeSeconds)}"
                            else -> BrewMath.formatSeconds(brew.timeSeconds)
                        }
                    )
                    LedgerStatColumn("TEMP", BrewMath.formatTemp(brew.temperatureCelsius))
                }
            }

            // Badges Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallBadge(
                    text = mode.label,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                SmallBadge(
                    text = BrewMath.formatRatio(brew.doseGrams, brew.yieldGrams),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                SmallBadge(
                    text = extraction.shortLabel,
                    containerColor = extractionTint.copy(alpha = 0.16f),
                    contentColor = extractionTint
                )
                brew.extractionYieldPercent?.let { ey ->
                    SmallBadge(
                        text = String.format(Locale.US, "EY %.1f%%", ey),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                if (brew.frozenDose) {
                    SmallBadge(
                        text = "Frozen",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (isFilter && brew.filterPaper.isNotBlank()) {
                    SmallBadge(
                        text = brew.filterPaper,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (brew.isDialedIn) {
                    SmallBadge(
                        text = "Dialed In ✓",
                        containerColor = DialedInGreen.copy(alpha = 0.16f),
                        contentColor = DialedInGreen
                    )
                }
            }

            // Dial-in progression delta pills vs. previous shot of the same bean
            if (deltas.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "vs prev:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    deltas.forEach { delta ->
                        SmallBadge(
                            text = delta,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (brew.tastingNotes.isNotBlank()) {
                Text(
                    text = "“${brew.tastingNotes}”",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LedgerStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrewDetailSheet(
    brew: BrewEntryEntity,
    onDismiss: () -> Unit,
    onRepeat: () -> Unit,
    onSaveUpdated: (BrewEntryEntity) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editedNotes by remember(brew.id, brew.tastingNotes) { mutableStateOf(brew.tastingNotes) }
    var editedCooledNotes by remember(brew.id, brew.cooledNotes) { mutableStateOf(brew.cooledNotes) }
    val extraction = ExtractionLevel.fromNameOrDefault(brew.extractionLevel)
    val style = ShotStyle.fromNameOrDefault(brew.shotStyle)
    val pressure = PressureProfile.fromNameOrDefault(brew.pressureProfile)
    val drink = DrinkType.fromNameOrDefault(brew.drinkType)
    val milk = MilkType.fromNameOrDefault(brew.milkType)
    val flowRate = BrewMath.flowRateGramsPerSec(brew.yieldGrams, brew.timeSeconds)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(brew.coffeeNameSnapshot, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = buildList {
                            if (brew.roasterSnapshot.isNotBlank()) add(brew.roasterSnapshot)
                            add(style.label)
                            add(pressure.label)
                            add(formatLedgerTimestamp(brew.createdAt))
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete shot",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Full metrics grid
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LedgerStatColumn("GRIND", brew.grindSize)
                        LedgerStatColumn("DOSE", BrewMath.formatGrams(brew.doseGrams))
                        LedgerStatColumn("YIELD", BrewMath.formatGrams(brew.yieldGrams))
                        LedgerStatColumn("RATIO", BrewMath.formatRatioDetailed(brew.doseGrams, brew.yieldGrams))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LedgerStatColumn("BLOOM", BrewMath.formatSeconds(brew.preInfusionSeconds))
                        LedgerStatColumn("TOTAL", BrewMath.formatSeconds(brew.timeSeconds))
                        LedgerStatColumn("FLOW", if (flowRate > 0.0) String.format(Locale.US, "%.1f g/s", flowRate) else "—")
                        LedgerStatColumn("TEMP", BrewMath.formatTemp(brew.temperatureCelsius))
                    }
                    if (brew.tdsPercent != null || brew.extractionYieldPercent != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            LedgerStatColumn("TASTE", extraction.shortLabel)
                            brew.tdsPercent?.let {
                                LedgerStatColumn("TDS", String.format(Locale.US, "%.1f%%", it))
                            }
                            brew.extractionYieldPercent?.let {
                                LedgerStatColumn("EY%", String.format(Locale.US, "%.1f%%", it))
                            }
                        }
                    }
                }
            }

            // 4D Sensory Profile if recorded
            if (brew.sweetness > 0 || brew.clarity > 0 || brew.acidity > 0 || brew.body > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LedgerStatColumn("SWEET", if (brew.sweetness > 0) "${brew.sweetness}/5" else "—")
                        LedgerStatColumn("CLARITY", if (brew.clarity > 0) "${brew.clarity}/5" else "—")
                        LedgerStatColumn("ACIDITY", if (brew.acidity > 0) "${brew.acidity}/5" else "—")
                        LedgerStatColumn("BODY", if (brew.body > 0) "${brew.body}/5" else "—")
                    }
                }
            }

            // Equipment, Water & Prep Snapshot
            val equipLines = buildList {
                if (drink.usesMilk) {
                    add("Drink: ${drink.label} (${milk.label})")
                }
                if (brew.machineSnapshot.isNotBlank()) add("Machine: ${brew.machineSnapshot}")
                if (brew.grinderSnapshot.isNotBlank()) add("Grinder: ${brew.grinderSnapshot}")
                if (brew.basketSnapshot.isNotBlank()) add("Basket: ${brew.basketSnapshot}")
                if (brew.waterSnapshot.isNotBlank()) add("Water: ${brew.waterSnapshot}")
                val prep = buildList {
                    if (brew.frozenDose) add("Frozen Dose")
                    if (brew.paperFilter) add("Bottom PF")
                    if (brew.puckScreen) add("Puck Screen")
                    brew.puckPrepTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
                }
                if (prep.isNotEmpty()) add("Prep: ${prep.joinToString(", ")}")
                if (brew.dryAromaNotes.isNotBlank()) add("Dry Aroma: ${brew.dryAromaNotes}")
            }
            if (equipLines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "SETUP & RITUAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    equipLines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            OutlinedTextField(
                value = editedNotes,
                onValueChange = { editedNotes = it },
                label = { Text("Hot Sip / Tasting Notes") },
                minLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = editedCooledNotes,
                onValueChange = { editedCooledNotes = it },
                label = { Text("Cooled Sip Evolution") },
                minLines = 1,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSaveUpdated(
                            brew.copy(
                                tastingNotes = editedNotes.trim(),
                                cooledNotes = editedCooledNotes.trim()
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Save Notes")
                }
                Button(
                    onClick = onRepeat,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Repeat Recipe")
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

private fun formatLedgerTimestamp(epochMillis: Long): String {
    val formatter = SimpleDateFormat("MMM d • HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}
