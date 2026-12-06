package com.brewledger.app.meticulous

import com.brewledger.app.data.PressureProfile
import com.brewledger.app.data.ShotProfileEntity
import com.brewledger.app.data.ShotTelemetryEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object MeticulousShotMapper {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    const val MAX_STORED_SAMPLES = 240
    const val FRESH_SHOT_WINDOW_MILLIS = 30L * 60L * 1000L // 30 minutes

    fun isFreshShot(
        shotTimestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = FRESH_SHOT_WINDOW_MILLIS
    ): Boolean {
        if (shotTimestampMillis <= 0L) return false
        val age = nowMillis - shotTimestampMillis
        // Allow up to 5 minutes of clock skew ahead, and up to windowMillis in the past
        return age in (-5L * 60L * 1000L)..windowMillis
    }

    /**
     * Parses either a Meticulous API HistoryEntry JSON or an exported `.shot.json` file.
     */
    fun parseShotFile(rawJson: String, defaultDoseGrams: Double = 18.0): Result<ParsedMeticulousShot> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.startsWith("{")) {
                "Selected file is not a valid Meticulous JSON shot log."
            }
            val root = json.parseToJsonElement(trimmed)
            require(root is JsonObject) { "Expected a JSON object in shot log." }

            // Handle wrapper `{ "history": [ ... ] }` if user selected a history export
            val entryElement = when {
                root.containsKey("history") && root["history"] is JsonArray -> {
                    val arr = root["history"] as JsonArray
                    require(arr.isNotEmpty()) { "History export contains no shots." }
                    arr.first()
                }
                else -> root
            }

            val entry = json.decodeFromJsonElement(MeticulousHistoryEntry.serializer(), entryElement)
            mapHistoryEntry(entry, defaultDoseGrams)
        }
    }

    fun mapHistoryEntry(
        entry: MeticulousHistoryEntry,
        defaultDoseGrams: Double = 18.0
    ): ParsedMeticulousShot {
        val rawPoints = entry.data.orEmpty()
        val points = rawPoints.mapNotNull { dp ->
            val timeSec = normalizeTimestampSeconds(dp.time, rawPoints.lastOrNull()?.time ?: 0L)
            ShotTelemetryPoint(
                t = round2(timeSec),
                p = round2(dp.shot.pressure ?: 0.0),
                f = round2(dp.shot.gravimetricFlow ?: dp.shot.flow ?: 0.0),
                w = round2(dp.shot.weight ?: 0.0),
                temp = dp.shot.temperature?.takeIf { it in 20.0..120.0 }?.let { round1(it) },
                s = dp.status.takeIf { it.isNotBlank() }
            )
        }

        val downsampled = downsample(points, MAX_STORED_SAMPLES)

        val totalTimeSec = points.lastOrNull()?.t?.takeIf { it > 0.0 } ?: 0.0
        val finalWeightG = points
            .map { it.w }
            .maxOrNull()
            ?.takeIf { it > 0.5 }
            ?: entry.profile?.finalWeight?.takeIf { it > 0.5 }
            ?: 36.0

        val preInfusionSec = estimatePreInfusionSeconds(points)
        val peakPressure = points.maxOfOrNull { it.p }?.takeIf { it > 0.0 }
        val peakFlow = points.maxOfOrNull { it.f }?.takeIf { it > 0.0 }
        val temps = points.mapNotNull { it.temp }
        val avgTemp = if (temps.isNotEmpty()) round1(temps.average()) else null

        val profile = entry.profile
        val resolvedTemp = profile?.temperature?.takeIf { it in 60.0..105.0 }
            ?: avgTemp
            ?: 93.0
        val resolvedProfileName = profile?.name?.takeIf { it.isNotBlank() }
            ?: entry.name.takeIf { it.isNotBlank() }
            ?: "Meticulous Shot"
        val resolvedAuthor = profile?.author.orEmpty()
        val pressureProfile = inferPressureProfile(profile, points, peakPressure)

        val profileJson = profile?.let { runCatching { json.encodeToString(it) }.getOrNull() }
        val samplesJson = json.encodeToString(downsampled)

        val timestampMillis = normalizeEpochMillis(entry.time)
        val shotId = entry.id.takeIf { it.isNotBlank() }
            ?: entry.dbKey?.toString()
            ?: entry.file?.takeIf { it.isNotBlank() }

        val telemetry = ShotTelemetryEntity(
            brewEntryId = 0L,
            meticulousShotId = shotId,
            profileName = resolvedProfileName,
            profileAuthor = resolvedAuthor,
            profileTemperatureC = profile?.temperature?.takeIf { it in 60.0..105.0 },
            profileFinalWeightG = profile?.finalWeight?.takeIf { it > 0.0 },
            profileJson = profileJson,
            samplesJson = samplesJson,
            peakPressureBar = peakPressure?.let { round1(it) },
            peakFlowMlPerSec = peakFlow?.let { round1(it) },
            avgTemperatureC = avgTemp
        )

        val mappedProfile = profile?.takeIf { it.name.isNotBlank() }?.let {
            mapProfileToEntity(it, defaultDoseGrams)
        }

        return ParsedMeticulousShot(
            shotId = shotId,
            timestampMillis = timestampMillis,
            profileName = resolvedProfileName,
            profileAuthor = resolvedAuthor,
            yieldGrams = round1(finalWeightG),
            timeSeconds = round1(totalTimeSec),
            preInfusionSeconds = round1(preInfusionSec),
            temperatureCelsius = round1(resolvedTemp),
            pressureProfile = pressureProfile,
            telemetry = telemetry,
            mappedProfile = mappedProfile
        )
    }

    fun mapProfileToEntity(
        profile: MeticulousProfile,
        defaultDoseGrams: Double = 18.0,
        sortOrder: Int = 200
    ): ShotProfileEntity {
        val safeDose = defaultDoseGrams.coerceAtLeast(10.0)
        val ratio = if (profile.finalWeight > 0.0) {
            round1((profile.finalWeight / safeDose).coerceIn(1.0, 6.0))
        } else {
            2.0
        }

        val description = profile.display?.shortDescription?.takeIf { it.isNotBlank() }
            ?: profile.display?.description?.takeIf { it.isNotBlank() }
            ?: buildString {
                if (profile.author.isNotBlank()) append("by ${profile.author} • ")
                append(String.format(Locale.US, "%.0f°C • %.0fg", profile.temperature, profile.finalWeight))
                if (profile.stages.isNotEmpty()) append(" • ${profile.stages.size} stages")
            }

        val pressure = inferPressureProfile(profile, emptyList(), null)
        val preInfusion = estimateProfilePreInfusionSeconds(profile)
        val profileKey = if (profile.id.isNotBlank()) {
            "METICULOUS_${profile.id}"
        } else {
            "METICULOUS_${profile.name.uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_")}"
        }
        val rawJson = runCatching { json.encodeToString(profile) }.getOrNull()

        return ShotProfileEntity(
            profileKey = profileKey,
            name = profile.name.trim(),
            description = description.trim(),
            defaultRatio = ratio,
            defaultPreInfusionSec = preInfusion,
            targetMinSec = 22.0,
            targetMaxSec = 38.0,
            defaultPressure = pressure.name,
            isBuiltIn = false,
            sortOrder = sortOrder,
            meticulousProfileId = profile.id.takeIf { it.isNotBlank() },
            meticulousProfileJson = rawJson
        )
    }

    fun decodeSamples(samplesJson: String): List<ShotTelemetryPoint> {
        if (samplesJson.isBlank() || samplesJson == "[]") return emptyList()
        return runCatching {
            json.decodeFromString<List<ShotTelemetryPoint>>(samplesJson)
        }.getOrDefault(emptyList())
    }

    fun parseProfileStages(profileJson: String?): List<ProfileStageSummary> {
        if (profileJson.isNullOrBlank()) return emptyList()
        val profile = runCatching {
            json.decodeFromString<MeticulousProfile>(profileJson)
        }.getOrNull() ?: return emptyList()

        return profile.stages.map { stage ->
            val unit = when (stage.type.lowercase(Locale.US)) {
                "pressure" -> "bar"
                "flow" -> "mL/s"
                "power" -> "%"
                else -> ""
            }
            val targetValues = stage.dynamics?.points.orEmpty().mapNotNull { pt ->
                pt.getOrNull(1)?.jsonPrimitive?.doubleOrNull
            }
            val targetSummary = when {
                targetValues.isEmpty() -> stage.type.replaceFirstChar { it.uppercase() }
                targetValues.size == 1 || abs(targetValues.first() - targetValues.last()) < 0.05 ->
                    String.format(Locale.US, "%.1f %s", targetValues.first(), unit).trim()
                else ->
                    String.format(Locale.US, "%.1f → %.1f %s", targetValues.first(), targetValues.last(), unit).trim()
            }
            val exitSummary = stage.exitTriggers.joinToString(" or ") { trigger ->
                val v = (trigger.value as? JsonPrimitive)?.content.orEmpty()
                val suffix = when (trigger.type.lowercase(Locale.US)) {
                    "time" -> "s"
                    "weight" -> "g"
                    "pressure" -> " bar"
                    "flow" -> " mL/s"
                    else -> ""
                }
                if (v.isNotBlank()) "${trigger.type} $v$suffix" else trigger.type
            }
            ProfileStageSummary(
                name = stage.name.ifBlank { stage.key.ifBlank { "Stage" } },
                type = stage.type,
                targetSummary = targetSummary,
                exitSummary = exitSummary
            )
        }
    }

    fun downsample(
        points: List<ShotTelemetryPoint>,
        maxPoints: Int = MAX_STORED_SAMPLES
    ): List<ShotTelemetryPoint> {
        if (points.size <= maxPoints || maxPoints < 2) return points
        val result = ArrayList<ShotTelemetryPoint>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
        for (i in 0 until maxPoints) {
            val idx = (i * step).roundToInt().coerceIn(0, points.lastIndex)
            result.add(points[idx])
        }
        return result
    }

    private fun normalizeTimestampSeconds(timeValue: Long, maxTimeValue: Long): Double {
        // Meticulous history stores timestamps in milliseconds (e.g. 28500 for 28.5s).
        // Guard against already-in-seconds exports where maxTimeValue <= 600.
        return if (maxTimeValue > 600L) {
            timeValue / 1000.0
        } else {
            timeValue.toDouble()
        }
    }

    private fun normalizeEpochMillis(epochValue: Double): Long {
        if (epochValue <= 0.0) return System.currentTimeMillis()
        // Meticulous `time` is Unix epoch seconds (e.g. 1.73e9); handle millis too.
        return if (epochValue < 10_000_000_000.0) {
            (epochValue * 1000.0).toLong()
        } else {
            epochValue.toLong()
        }
    }

    private fun estimatePreInfusionSeconds(points: List<ShotTelemetryPoint>): Double {
        if (points.isEmpty()) return 0.0
        // 1. Prefer first drop / scale weight >= 0.5g if weight curve is present
        val firstWeightPt = points.firstOrNull { it.w >= 0.5 }
        if (firstWeightPt != null && firstWeightPt.t > 0.0) {
            return firstWeightPt.t.coerceAtMost(points.last().t)
        }
        // 2. Fallback: end of any stage named preinfusion / bloom / fill
        val preStageLast = points.lastOrNull { pt ->
            val s = pt.s?.lowercase(Locale.US).orEmpty()
            s.contains("pre") || s.contains("bloom") || s.contains("fill") || s.contains("soak")
        }
        return preStageLast?.t ?: 0.0
    }

    private fun estimateProfilePreInfusionSeconds(profile: MeticulousProfile): Double {
        val preStage = profile.stages.firstOrNull { stage ->
            val n = stage.name.lowercase(Locale.US)
            n.contains("pre") || n.contains("bloom") || n.contains("fill") || n.contains("soak")
        } ?: return 4.0
        val timeTrigger = preStage.exitTriggers.firstOrNull { it.type.equals("time", ignoreCase = true) }
        return timeTrigger?.value?.jsonPrimitive?.doubleOrNull?.coerceIn(0.0, 60.0) ?: 6.0
    }

    private fun inferPressureProfile(
        profile: MeticulousProfile?,
        points: List<ShotTelemetryPoint>,
        peakPressureBar: Double?
    ): PressureProfile {
        val nameLower = profile?.name?.lowercase(Locale.US).orEmpty()
        val stageNames = profile?.stages.orEmpty().joinToString(" ") { it.name.lowercase(Locale.US) }
        val stageTypes = profile?.stages.orEmpty().map { it.type.lowercase(Locale.US) }

        return when {
            nameLower.contains("bloom") || stageNames.contains("bloom") -> PressureProfile.BLOOMING
            nameLower.contains("lever") || nameLower.contains("decline") || nameLower.contains("londinium") ->
                PressureProfile.LEVER_DECLINE
            stageTypes.isNotEmpty() && stageTypes.count { it == "flow" } > stageTypes.count { it == "pressure" } ->
                PressureProfile.FLOW_PROFILE
            peakPressureBar != null && peakPressureBar in 4.0..7.0 -> PressureProfile.BAR_6
            peakPressureBar != null && peakPressureBar > 7.0 -> PressureProfile.BAR_9
            else -> PressureProfile.FLOW_PROFILE
        }
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
