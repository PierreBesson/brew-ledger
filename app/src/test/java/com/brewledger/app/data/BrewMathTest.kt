package com.brewledger.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewMathTest {

    @Test
    fun ratio_calculatesStandardEspressoRatio() {
        assertEquals(2.0, BrewMath.ratio(18.0, 36.0), 0.001)
        assertEquals("1 : 2.0", BrewMath.formatRatio(18.0, 36.0))
        assertEquals("1 : 2.22", BrewMath.formatRatioDetailed(18.0, 40.0))
    }

    @Test
    fun ratio_handlesZeroValuesSafely() {
        assertEquals(0.0, BrewMath.ratio(0.0, 36.0), 0.001)
        assertEquals("1 : —", BrewMath.formatRatio(0.0, 36.0))
    }

    @Test
    fun yieldForRatio_roundsToNearestTenth() {
        assertEquals(27.0, BrewMath.yieldForRatio(18.0, 1.5), 0.001)
        assertEquals(37.0, BrewMath.yieldForRatio(18.5, 2.0), 0.001)
        assertEquals(72.0, BrewMath.yieldForRatio(18.0, 4.0), 0.001)
    }

    @Test
    fun flowRate_calculatesGramsPerSecond() {
        assertEquals(1.5, BrewMath.flowRateGramsPerSec(36.0, 24.0), 0.001)
        assertEquals(0.0, BrewMath.flowRateGramsPerSec(36.0, 0.0), 0.001)
    }

    @Test
    fun extractionYieldPercent_calculatesCorrectly() {
        assertEquals(22.2, BrewMath.extractionYieldPercent(7.4, 18.0, 54.0)!!, 0.01)
        assertNull(BrewMath.extractionYieldPercent(null, 18.0, 54.0))
    }

    @Test
    fun formatters_trimTrailingZeroWhenWholeNumber() {
        assertEquals("18g", BrewMath.formatGrams(18.0))
        assertEquals("18.5g", BrewMath.formatGrams(18.5))
        assertEquals("28s", BrewMath.formatSeconds(28.0))
        assertEquals("28.4s", BrewMath.formatSeconds(28.4))
        assertEquals("93°C", BrewMath.formatTemp(93.0))
        assertEquals("93.5°C", BrewMath.formatTemp(93.5))
    }

    @Test
    fun effectiveDaysOffRoast_pausesWhileFrozen() {
        val roastDate = BrewMath.epochMillisForDaysAgo(28)
        val frozenDate = BrewMath.epochMillisForDaysAgo(7)
        assertEquals(
            21L,
            BrewMath.effectiveDaysOffRoast(roastDate, frozenDate, BeanStorageState.FROZEN)
        )
        assertEquals(
            28L,
            BrewMath.effectiveDaysOffRoast(roastDate, frozenDate, BeanStorageState.PEAK_OPEN)
        )
    }

    @Test
    fun computeShotDeltas_detectsKeyDialInChanges() {
        val prev = BrewEntryEntity(
            coffeeNameSnapshot = "Kenya SL28",
            grindSize = "14.5",
            doseGrams = 18.0,
            yieldGrams = 36.0,
            preInfusionSeconds = 4.0,
            timeSeconds = 27.0,
            temperatureCelsius = 93.0,
            frozenDose = false
        )
        val current = prev.copy(
            grindSize = "15.5",
            yieldGrams = 54.0,
            preInfusionSeconds = 18.0,
            frozenDose = true
        )
        val deltas = BrewMath.computeShotDeltas(current, prev)
        assertTrue(deltas.contains("Grind +1.0"))
        assertTrue(deltas.contains("Yield +18g"))
        assertTrue(deltas.contains("Bloom +14s"))
    }

    @Test
    fun enums_fallbackGracefullyOnUnknownName() {
        assertEquals(ExtractionLevel.BALANCED, ExtractionLevel.fromNameOrDefault("UNKNOWN"))
        assertEquals(RoastLevel.MEDIUM, RoastLevel.fromNameOrDefault("UNKNOWN"))
        assertEquals(ShotStyle.CLASSIC_9_BAR, ShotStyle.fromNameOrDefault("UNKNOWN"))
    }
}
