package com.brewledger.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable
data class SavedPourStep(
    val startSeconds: Int,
    val targetGrams: Int,
    val note: String
)

class PourSchedulePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("brewlog_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadCustomSchedule(): List<SavedPourStep>? {
        val raw = prefs.getString(KEY_POUR_SCHEDULE, null) ?: return null
        return runCatching {
            val parsed = json.decodeFromString<List<SavedPourStep>>(raw)
            parsed.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun saveCustomSchedule(steps: List<SavedPourStep>) {
        val cleaned = steps
            .filter { it.targetGrams > 0 }
            .sortedBy { it.startSeconds }
        if (cleaned.isEmpty()) {
            clearCustomSchedule()
        } else {
            prefs.edit().putString(KEY_POUR_SCHEDULE, json.encodeToString(cleaned)).apply()
        }
    }

    fun clearCustomSchedule() {
        prefs.edit().remove(KEY_POUR_SCHEDULE).apply()
    }

    companion object {
        private const val KEY_POUR_SCHEDULE = "custom_pour_schedule_v1"

        fun defaultSubstanceSteps(): List<SavedPourStep> = listOf(
            SavedPourStep(0, 30, "Bloom • fast spiral"),
            SavedPourStep(30, 70, "Big horizontal spiral"),
            SavedPourStep(60, 110, "High agitation spiral"),
            SavedPourStep(90, 160, "Push to bed edges"),
            SavedPourStep(120, 200, "Final spiral • draw down 3:00–3:15")
        )

        /**
         * Builds the active [PourStep] list. If the user has saved a custom schedule,
         * scales its target weights proportionally to [totalWaterGrams] (so it matches
         * exact grams at the saved total and scales cleanly for larger/smaller brews).
         */
        fun resolveSchedule(
            totalWaterGrams: Double,
            pourCount: Int,
            customSteps: List<SavedPourStep>?
        ): List<PourStep> {
            if (customSteps.isNullOrEmpty()) {
                return BrewMath.buildJoachimPourSchedule(totalWaterGrams, pourCount)
            }
            val sorted = customSteps.sortedBy { it.startSeconds }
            val baseTotal = sorted.maxOf { it.targetGrams }.coerceAtLeast(1).toDouble()
            val water = totalWaterGrams.roundToInt().coerceAtLeast(30)
            var prev = 0
            return sorted.mapIndexed { idx, step ->
                val target = if (idx == sorted.lastIndex) {
                    water
                } else {
                    ((step.targetGrams.toDouble() / baseTotal) * water).roundToInt().coerceAtLeast(prev + 1)
                }
                val delta = (target - prev).coerceAtLeast(1)
                prev = target
                PourStep(
                    number = idx + 1,
                    startSeconds = step.startSeconds.coerceAtLeast(0),
                    targetGrams = target,
                    deltaGrams = delta,
                    note = step.note
                )
            }
        }
    }
}
