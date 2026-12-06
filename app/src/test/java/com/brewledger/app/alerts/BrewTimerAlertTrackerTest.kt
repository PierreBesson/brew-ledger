package com.brewledger.app.alerts

import com.brewledger.app.data.PourSchedulePreferences
import com.brewledger.app.data.SavedPourStep
import com.brewledger.app.ui.TimerPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewTimerAlertTrackerTest {

    @Test
    fun filterTicks_fireP1Immediately_countdown321_p2At30s_noDuplicates() {
        val schedule = PourSchedulePreferences.resolveSchedule(200.0, 5, null)
        val tracker = BrewTimerAlertTracker()
        val fired = mutableListOf<Pair<Int, BrewAlertEvent>>()

        // Simulate 100ms ticks from 0.0s to 32.0s
        for (tenth in 0..320) {
            val sec = tenth / 10.0
            val events = tracker.evaluateFilterTick(sec, schedule, targetDrawdownSeconds = 180.0)
            events.forEach { fired.add(tenth to it) }
        }

        // P1 starts at 0.0s
        val stageStarts = fired.filter { it.second is BrewAlertEvent.FilterStageStart }
        assertEquals(2, stageStarts.size)
        assertEquals(1, (stageStarts[0].second as BrewAlertEvent.FilterStageStart).step.number)
        assertEquals(0, stageStarts[0].first)
        assertEquals(2, (stageStarts[1].second as BrewAlertEvent.FilterStageStart).step.number)
        assertEquals(300, stageStarts[1].first)

        // Countdown ticks: 3, 2, 1 exactly once each before P2 (30s)
        val ticks = fired.mapNotNull { it.second as? BrewAlertEvent.CountdownTick }.map { it.secondsRemaining }
        assertEquals(listOf(3, 2, 1), ticks)
    }

    @Test
    fun espressoTicks_fireBloomStart_countdown_bloomEnd_andTargetReached() {
        val tracker = BrewTimerAlertTracker()
        val allEvents = mutableListOf<BrewAlertEvent>()

        // 0.0s -> 19.0s in PRE_INFUSION (configured bloom = 18.0s)
        for (tenth in 0..190) {
            val sec = tenth / 10.0
            allEvents += tracker.evaluateEspressoTick(
                elapsedSeconds = sec,
                phase = TimerPhase.PRE_INFUSION,
                configuredBloomSeconds = 18.0,
                targetMaxSeconds = 30.0
            )
        }
        // 19.1s -> 31.0s in EXTRACTING
        for (tenth in 191..310) {
            val sec = tenth / 10.0
            allEvents += tracker.evaluateEspressoTick(
                elapsedSeconds = sec,
                phase = TimerPhase.EXTRACTING,
                configuredBloomSeconds = 18.0,
                targetMaxSeconds = 30.0
            )
        }

        assertEquals(1, allEvents.count { it is BrewAlertEvent.EspressoBloomStart })
        assertEquals(1, allEvents.count { it is BrewAlertEvent.EspressoBloomEnd })
        assertEquals(1, allEvents.count { it is BrewAlertEvent.EspressoTargetReached })
        val ticks = allEvents.filterIsInstance<BrewAlertEvent.CountdownTick>().map { it.secondsRemaining }
        assertEquals(listOf(3, 2, 1), ticks)
    }

    @Test
    fun customPourSchedule_scalesProportionallyWithTotalWater() {
        val custom = listOf(
            SavedPourStep(0, 40, "Bloom"),
            SavedPourStep(45, 120, "Main"),
            SavedPourStep(90, 200, "Finish")
        )
        val scaled = PourSchedulePreferences.resolveSchedule(300.0, 3, custom)
        assertEquals(3, scaled.size)
        assertEquals(60, scaled[0].targetGrams)
        assertEquals(180, scaled[1].targetGrams)
        assertEquals(300, scaled[2].targetGrams)
        assertTrue(scaled.all { it.deltaGrams > 0 })
    }
}
