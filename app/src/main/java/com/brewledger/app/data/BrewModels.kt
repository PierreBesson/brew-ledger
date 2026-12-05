package com.brewledger.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ExtractionLevel(
    val label: String,
    val shortLabel: String,
    val hint: String
) {
    UNDER(
        label = "Under-Extracted",
        shortLabel = "Sour",
        hint = "Sharp, hollow, or watery. Try a longer bloom, higher ratio (1:2.5–1:3), or finer grind."
    ),
    SLIGHTLY_UNDER(
        label = "Slightly Under",
        shortLabel = "Bright",
        hint = "Lively but slightly thin. Extend yield by 2–4g or add a few seconds of pre-infusion."
    ),
    BALANCED(
        label = "Balanced",
        shortLabel = "Sweet Spot",
        hint = "Sweet, transparent, and structured. Stir well, taste as it cools, and mark Dialed In!"
    ),
    SLIGHTLY_OVER(
        label = "Slightly Over",
        shortLabel = "Dry",
        hint = "Slightly dry or roasty finish. Grind a touch coarser, lower peak pressure, or shorten yield."
    ),
    OVER(
        label = "Over-Extracted",
        shortLabel = "Bitter",
        hint = "Bitter, astringent, or choked. Coarsen grind, drop to 6 bar / turbo flow, or lower temp 1–2°C."
    );

    companion object {
        fun fromNameOrDefault(name: String): ExtractionLevel =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

enum class RoastLevel(
    val label: String,
    val recommendedTempC: Double,
    val recommendedRestLabel: String
) {
    ULTRA_LIGHT("Ultra-Light", 94.0, "Rest 3–6 weeks"),
    LIGHT("Light", 93.5, "Rest 2–4 weeks"),
    MEDIUM_LIGHT("Medium-Light", 93.0, "Rest 10–21 days"),
    MEDIUM("Medium", 92.0, "Rest 7–14 days"),
    MEDIUM_DARK("Medium-Dark", 90.5, "Rest 5–12 days"),
    DARK("Dark", 89.0, "Rest 5–10 days");

    companion object {
        fun fromNameOrDefault(name: String): RoastLevel =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class ShotStyle(
    val label: String,
    val shortLabel: String,
    val targetMinSec: Double,
    val targetMaxSec: Double,
    val ringScaleMaxSec: Double,
    val defaultRatio: Double,
    val defaultPreInfusionSec: Double,
    val defaultPressure: PressureProfile,
    val description: String
) {
    CLASSIC_9_BAR(
        label = "Classic 9-Bar",
        shortLabel = "Classic",
        targetMinSec = 24.0,
        targetMaxSec = 34.0,
        ringScaleMaxSec = 40.0,
        defaultRatio = 2.0,
        defaultPreInfusionSec = 4.0,
        defaultPressure = PressureProfile.BAR_9,
        description = "Balanced 1:2 body in 24–34s."
    ),
    SUBSTANCE_BLOOMING(
        label = "Substance Bloom",
        shortLabel = "Bloom",
        targetMinSec = 35.0,
        targetMaxSec = 60.0,
        ringScaleMaxSec = 65.0,
        defaultRatio = 3.0,
        defaultPreInfusionSec = 18.0,
        defaultPressure = PressureProfile.BLOOMING,
        description = "Long pre-infusion bloom + high clarity 1:2.5–1:3+."
    ),
    TURBO(
        label = "Turbo Shot",
        shortLabel = "Turbo",
        targetMinSec = 14.0,
        targetMaxSec = 22.0,
        ringScaleMaxSec = 30.0,
        defaultRatio = 2.5,
        defaultPreInfusionSec = 3.0,
        defaultPressure = PressureProfile.BAR_6,
        description = "Coarser grind, 6 bar, juicy fast pull in 14–22s."
    ),
    FILTER_CONCENTRATE(
        label = "Filter Concentrate",
        shortLabel = "Concentrate",
        targetMinSec = 25.0,
        targetMaxSec = 50.0,
        ringScaleMaxSec = 60.0,
        defaultRatio = 4.0,
        defaultPreInfusionSec = 15.0,
        defaultPressure = PressureProfile.FLOW_PROFILE,
        description = "High-ratio 1:3.5–1:4+ soup/concentrate for ultra-lights."
    );

    companion object {
        fun fromNameOrDefault(name: String): ShotStyle =
            entries.firstOrNull { it.name == name } ?: CLASSIC_9_BAR
    }
}

enum class PressureProfile(val label: String) {
    BAR_9("9 bar"),
    BAR_6("6 bar"),
    LEVER_DECLINE("Lever Decline"),
    BLOOMING("Blooming"),
    FLOW_PROFILE("Flow Profile");

    companion object {
        fun fromNameOrDefault(name: String): PressureProfile =
            entries.firstOrNull { it.name == name } ?: BAR_9
    }
}

enum class BeanStorageState(val label: String) {
    RESTING("Resting"),
    PEAK_OPEN("Peak / Open"),
    FROZEN("Frozen");

    companion object {
        fun fromNameOrDefault(name: String): BeanStorageState =
            entries.firstOrNull { it.name == name } ?: PEAK_OPEN
    }
}

enum class DrinkType(val label: String, val usesMilk: Boolean) {
    ESPRESSO("Espresso", false),
    CORTADO("Cortado", true),
    FLAT_WHITE("Flat White", true),
    MILK_DRINK("Milk Drink", true);

    companion object {
        fun fromNameOrDefault(name: String): DrinkType =
            entries.firstOrNull { it.name == name } ?: ESPRESSO
    }
}

enum class MilkType(val label: String) {
    NONE("None"),
    FRESH_WHOLE("Fresh Whole"),
    FREEZE_DISTILLED("Freeze-Distilled"),
    OAT("Oat"),
    OTHER("Other");

    companion object {
        fun fromNameOrDefault(name: String): MilkType =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

object BrewMath {
    fun ratio(doseGrams: Double, yieldGrams: Double): Double {
        if (doseGrams <= 0.0 || yieldGrams <= 0.0) return 0.0
        return yieldGrams / doseGrams
    }

    fun formatRatio(doseGrams: Double, yieldGrams: Double): String {
        val r = ratio(doseGrams, yieldGrams)
        if (r <= 0.0) return "1 : —"
        return String.format(Locale.US, "1 : %.1f", r)
    }

    fun formatRatioDetailed(doseGrams: Double, yieldGrams: Double): String {
        val r = ratio(doseGrams, yieldGrams)
        if (r <= 0.0) return "1 : —"
        return String.format(Locale.US, "1 : %.2f", r)
    }

    fun yieldForRatio(doseGrams: Double, targetRatio: Double): Double {
        return ((doseGrams * targetRatio) * 10.0).roundToInt() / 10.0
    }

    fun flowRateGramsPerSec(yieldGrams: Double, timeSeconds: Double): Double {
        if (yieldGrams <= 0.0 || timeSeconds <= 0.0) return 0.0
        return yieldGrams / timeSeconds
    }

    fun extractionYieldPercent(tdsPercent: Double?, doseGrams: Double, yieldGrams: Double): Double? {
        if (tdsPercent == null || tdsPercent <= 0.0 || doseGrams <= 0.0 || yieldGrams <= 0.0) return null
        val ey = (yieldGrams * tdsPercent) / doseGrams
        return (ey * 10.0).roundToInt() / 10.0
    }

    fun formatGrams(value: Double): String {
        return if (value % 1.0 == 0.0) {
            String.format(Locale.US, "%.0fg", value)
        } else {
            String.format(Locale.US, "%.1fg", value)
        }
    }

    fun formatSeconds(seconds: Double): String {
        return if (seconds % 1.0 == 0.0) {
            String.format(Locale.US, "%.0fs", seconds)
        } else {
            String.format(Locale.US, "%.1fs", seconds)
        }
    }

    fun formatTemp(celsius: Double): String {
        return if (celsius % 1.0 == 0.0) {
            String.format(Locale.US, "%.0f°C", celsius)
        } else {
            String.format(Locale.US, "%.1f°C", celsius)
        }
    }

    fun daysOffRoast(
        roastDateEpochMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (roastDateEpochMillis == null) return null
        val zone = ZoneId.systemDefault()
        val roastDate = Instant.ofEpochMilli(roastDateEpochMillis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(roastDate, today).coerceAtLeast(0)
    }

    fun effectiveDaysOffRoast(
        roastDateEpochMillis: Long?,
        frozenDateEpochMillis: Long?,
        storageState: BeanStorageState,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (roastDateEpochMillis == null) return null
        val endMillis = if (storageState == BeanStorageState.FROZEN && frozenDateEpochMillis != null) {
            frozenDateEpochMillis
        } else {
            nowMillis
        }
        return daysOffRoast(roastDateEpochMillis, endMillis)
    }

    fun epochMillisForDaysAgo(daysAgo: Long): Long {
        val date = LocalDate.now().minusDays(daysAgo)
        return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun computeShotDeltas(current: BrewEntryEntity, previous: BrewEntryEntity): List<String> {
        val deltas = mutableListOf<String>()

        val curGrind = current.grindSize.toDoubleOrNull()
        val prevGrind = previous.grindSize.toDoubleOrNull()
        if (curGrind != null && prevGrind != null && abs(curGrind - prevGrind) >= 0.05) {
            val diff = curGrind - prevGrind
            val sign = if (diff > 0) "+" else ""
            deltas.add(String.format(Locale.US, "Grind %s%.1f", sign, diff))
        } else if (current.grindSize != previous.grindSize) {
            deltas.add("Grind ${previous.grindSize}→${current.grindSize}")
        }

        val doseDiff = current.doseGrams - previous.doseGrams
        if (abs(doseDiff) >= 0.05) {
            val sign = if (doseDiff > 0) "+" else ""
            deltas.add(String.format(Locale.US, "Dose %s%.1fg", sign, doseDiff))
        }

        val yieldDiff = current.yieldGrams - previous.yieldGrams
        if (abs(yieldDiff) >= 0.5) {
            val sign = if (yieldDiff > 0) "+" else ""
            deltas.add(String.format(Locale.US, "Yield %s%.0fg", sign, yieldDiff))
        }

        val piDiff = current.preInfusionSeconds - previous.preInfusionSeconds
        if (abs(piDiff) >= 1.0) {
            val sign = if (piDiff > 0) "+" else ""
            deltas.add(String.format(Locale.US, "Bloom %s%.0fs", sign, piDiff))
        }

        val tempDiff = current.temperatureCelsius - previous.temperatureCelsius
        if (abs(tempDiff) >= 0.4) {
            val sign = if (tempDiff > 0) "+" else ""
            deltas.add(String.format(Locale.US, "Temp %s%.1f°C", sign, tempDiff))
        }

        if (current.frozenDose != previous.frozenDose) {
            deltas.add(if (current.frozenDose) "+Frozen" else "-Frozen")
        }

        if (current.paperFilter != previous.paperFilter) {
            deltas.add(if (current.paperFilter) "+PF" else "-PF")
        }

        return deltas.take(4)
    }
}
