package com.brewledger.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewMathTest {

    @Test
    fun ratio_calculatesStandardEspressoRatio() {
        assertEquals(2.7, BrewMath.ratio(20.0, 54.0), 0.001)
        assertEquals("1 : 2.7", BrewMath.formatRatio(20.0, 54.0))
        assertEquals("1 : 2.70", BrewMath.formatRatioDetailed(20.0, 54.0))
    }

    @Test
    fun ratio_handlesZeroValuesSafely() {
        assertEquals(0.0, BrewMath.ratio(0.0, 36.0), 0.001)
        assertEquals("1 : —", BrewMath.formatRatio(0.0, 36.0))
    }

    @Test
    fun yieldForRatio_roundsToNearestTenth() {
        assertEquals(27.0, BrewMath.yieldForRatio(18.0, 1.5), 0.001)
        assertEquals(54.0, BrewMath.yieldForRatio(20.0, 2.7), 0.001)
        assertEquals(200.0, BrewMath.yieldForRatio(12.0, 200.0 / 12.0), 0.1)
    }

    @Test
    fun buildJoachimPourSchedule_matchesSubstanceFivePourRecipe() {
        val steps = BrewMath.buildJoachimPourSchedule(200.0, 5)
        assertEquals(5, steps.size)
        assertEquals(listOf(0, 30, 60, 90, 120), steps.map { it.startSeconds })
        assertEquals(listOf(30, 70, 110, 160, 200), steps.map { it.targetGrams })
        assertEquals(listOf(30, 40, 40, 50, 40), steps.map { it.deltaGrams })
    }

    @Test
    fun formatMinSec_formatsFilterTimesCleanly() {
        assertEquals("0:30", BrewMath.formatMinSec(30.0))
        assertEquals("3:10", BrewMath.formatMinSec(190.0))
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
        assertEquals("91°C", BrewMath.formatTemp(91.0))
        assertEquals("91.5°C", BrewMath.formatTemp(91.5))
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
            coffeeNameSnapshot = "Ethiopia Bedaye",
            grindSize = "17.0",
            doseGrams = 20.0,
            yieldGrams = 54.0,
            preInfusionSeconds = 18.0,
            timeSeconds = 28.0,
            temperatureCelsius = 91.0,
            frozenDose = false
        )
        val current = prev.copy(
            grindSize = "16.5",
            yieldGrams = 60.0,
            preInfusionSeconds = 20.0,
            frozenDose = true
        )
        val deltas = BrewMath.computeShotDeltas(current, prev)
        assertTrue(deltas.contains("Grind -0.5"))
        assertTrue(deltas.contains("Yield +6g"))
        assertTrue(deltas.contains("Bloom +2s"))
    }

    @Test
    fun brewAdvisor_catchesSlowSourEspressoChanneling() {
        val reco = BrewAdvisor.advise(
            mode = BrewMode.ESPRESSO,
            level = ExtractionLevel.UNDER,
            timeSeconds = 48.0,
            targetMinSec = 25.0,
            targetMaxSec = 40.0,
            doseGrams = 20.0,
            yieldGrams = 54.0,
            temperatureCelsius = 91.0,
            pourCount = 0,
            grindSize = "17.0"
        )
        assertTrue(reco.advice.contains("channeling", ignoreCase = true))
        assertEquals(SuggestedTweak.GrindDelta(0.5), reco.action)
    }

    @Test
    fun brewAdvisor_suggestsFinerForFastSourFilter() {
        val reco = BrewAdvisor.advise(
            mode = BrewMode.FILTER,
            level = ExtractionLevel.UNDER,
            timeSeconds = 140.0,
            targetMinSec = 175.0,
            targetMaxSec = 200.0,
            doseGrams = 12.0,
            yieldGrams = 200.0,
            temperatureCelsius = 91.0,
            pourCount = 5,
            grindSize = "19.0"
        )
        assertEquals(SuggestedTweak.GrindDelta(-0.5), reco.action)
    }

    @Test
    fun brewAdvisor_suggestsFewerPoursForOnTimeBitterFilter() {
        val reco = BrewAdvisor.advise(
            mode = BrewMode.FILTER,
            level = ExtractionLevel.OVER,
            timeSeconds = 190.0,
            targetMinSec = 175.0,
            targetMaxSec = 200.0,
            doseGrams = 12.0,
            yieldGrams = 200.0,
            temperatureCelsius = 91.0,
            pourCount = 5,
            grindSize = "19.0"
        )
        assertEquals(SuggestedTweak.PourCountDelta(-1), reco.action)
    }

    @Test
    fun enums_fallbackGracefullyOnUnknownName() {
        assertEquals(ExtractionLevel.BALANCED, ExtractionLevel.fromNameOrDefault("UNKNOWN"))
        assertEquals(RoastLevel.MEDIUM, RoastLevel.fromNameOrDefault("UNKNOWN"))
        assertEquals(ShotStyle.SUBSTANCE_BLOOMING, ShotStyle.fromNameOrDefault("UNKNOWN"))
        assertEquals(BrewMode.ESPRESSO, BrewMode.fromNameOrDefault("UNKNOWN"))
    }
}
