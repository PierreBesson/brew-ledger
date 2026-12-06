package com.brewledger.app.meticulous

import com.brewledger.app.data.PressureProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeticulousShotMapperTest {

    @Test
    fun parseShotFile_extractsMetricsTelemetryAndProfileStages() {
        val sampleJson = """
            {
              "id": "shot-abc-123",
              "db_key": 42,
              "time": 1735689600.0,
              "name": "Morning Pull",
              "profile": {
                "id": "prof-bloom-1",
                "name": "Blooming Espresso",
                "author": "Meticulous",
                "author_id": "auth-1",
                "temperature": 92.5,
                "final_weight": 45.0,
                "display": {
                  "shortDescription": "Long pre-infusion bloom for light roasts"
                },
                "stages": [
                  {
                    "name": "Preinfusion",
                    "key": "pre",
                    "type": "flow",
                    "dynamics": { "points": [[0, 4.0], [8, 4.0]], "over": "time", "interpolation": "linear" },
                    "exit_triggers": [{ "type": "time", "value": 8 }]
                  },
                  {
                    "name": "Extraction",
                    "key": "ext",
                    "type": "pressure",
                    "dynamics": { "points": [[0, 8.5], [20, 6.0]], "over": "time", "interpolation": "linear" },
                    "exit_triggers": [{ "type": "weight", "value": 45 }]
                  }
                ]
              },
              "data": [
                { "time": 0, "status": "Preinfusion", "shot": { "pressure": 0.2, "flow": 3.8, "weight": 0.0, "temperature": 92.4 } },
                { "time": 5000, "status": "Preinfusion", "shot": { "pressure": 2.0, "flow": 1.2, "weight": 0.2, "temperature": 92.5 } },
                { "time": 8000, "status": "Extraction", "shot": { "pressure": 6.5, "flow": 2.0, "weight": 1.4, "temperature": 92.6 } },
                { "time": 18000, "status": "Extraction", "shot": { "pressure": 8.6, "flow": 2.4, "weight": 22.0, "temperature": 92.5 } },
                { "time": 29500, "status": "Extraction", "shot": { "pressure": 6.1, "flow": 1.9, "weight": 45.2, "temperature": 92.2 } }
              ]
            }
        """.trimIndent()

        val result = MeticulousShotMapper.parseShotFile(sampleJson, defaultDoseGrams = 18.0)
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()

        assertEquals("shot-abc-123", parsed.shotId)
        assertEquals("Blooming Espresso", parsed.profileName)
        assertEquals("Meticulous", parsed.profileAuthor)
        assertEquals(45.2, parsed.yieldGrams, 0.05)
        assertEquals(29.5, parsed.timeSeconds, 0.05)
        assertEquals(8.0, parsed.preInfusionSeconds, 0.05)
        assertEquals(92.5, parsed.temperatureCelsius, 0.05)
        assertEquals(PressureProfile.BLOOMING, parsed.pressureProfile)
        assertEquals(8.6, parsed.telemetry.peakPressureBar!!, 0.05)
        assertEquals(3.8, parsed.telemetry.peakFlowMlPerSec!!, 0.05)

        val decodedSamples = MeticulousShotMapper.decodeSamples(parsed.telemetry.samplesJson)
        assertEquals(5, decodedSamples.size)
        assertEquals(29.5, decodedSamples.last().t, 0.01)

        val stages = MeticulousShotMapper.parseProfileStages(parsed.telemetry.profileJson)
        assertEquals(2, stages.size)
        assertEquals("Preinfusion", stages[0].name)
        assertEquals("4.0 mL/s", stages[0].targetSummary)
        assertEquals("8.5 → 6.0 bar", stages[1].targetSummary)

        val mappedProfile = parsed.mappedProfile
        assertNotNull(mappedProfile)
        assertEquals("prof-bloom-1", mappedProfile!!.meticulousProfileId)
        assertEquals(2.5, mappedProfile.defaultRatio, 0.05)
    }

    @Test
    fun downsample_capsLargeTimeSeriesWhilePreservingEndpoints() {
        val points = (0 until 1000).map { i ->
            ShotTelemetryPoint(
                t = i * 0.1,
                p = 9.0,
                f = 2.0,
                w = i * 0.04
            )
        }
        val reduced = MeticulousShotMapper.downsample(points, maxPoints = 200)
        assertEquals(200, reduced.size)
        assertEquals(0.0, reduced.first().t, 0.001)
        assertEquals(points.last().t, reduced.last().t, 0.001)
    }

    @Test
    fun parseShotFile_handlesHistoryWrapperAndRejectsInvalidJson() {
        val wrapped = """
            {
              "history": [
                {
                  "id": "wrapped-1",
                  "time": 1735689600.0,
                  "name": "Simple",
                  "data": [
                    { "time": 0, "status": "Fill", "shot": { "pressure": 0.5, "flow": 2.0, "weight": 0.0 } },
                    { "time": 24000, "status": "Brew", "shot": { "pressure": 6.0, "flow": 1.8, "weight": 36.0 } }
                  ]
                }
              ]
            }
        """.trimIndent()

        val ok = MeticulousShotMapper.parseShotFile(wrapped)
        assertTrue(ok.isSuccess)
        assertEquals("wrapped-1", ok.getOrThrow().shotId)
        assertEquals(36.0, ok.getOrThrow().yieldGrams, 0.05)

        val bad = MeticulousShotMapper.parseShotFile("not json at all")
        assertTrue(bad.isFailure)
    }

    @Test
    fun isFreshShot_acceptsRecentShotsAndRejectsStaleShots() {
        val now = 1_750_000_000_000L
        assertTrue(MeticulousShotMapper.isFreshShot(now - 60_000L, nowMillis = now)) // 1 min ago
        assertTrue(MeticulousShotMapper.isFreshShot(now - 25L * 60_000L, nowMillis = now)) // 25 min ago
        assertTrue(MeticulousShotMapper.isFreshShot(now + 60_000L, nowMillis = now)) // 1 min clock skew
        assertTrue(!MeticulousShotMapper.isFreshShot(now - 45L * 60_000L, nowMillis = now)) // 45 min ago
        assertTrue(!MeticulousShotMapper.isFreshShot(0L, nowMillis = now))
    }
}
