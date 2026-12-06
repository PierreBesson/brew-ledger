package com.brewledger.app.meticulous

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MeticulousConfigState(
    val isEnabled: Boolean = false,
    val baseUrl: String = "",
    val machineName: String = "",
    val autoFillOnShotComplete: Boolean = true,
    val lastConnectedAtMillis: Long? = null,
    val lastAutoFilledShotId: String? = null
)

interface MeticulousConfigStore {
    val state: StateFlow<MeticulousConfigState>
    fun update(transform: (MeticulousConfigState) -> MeticulousConfigState)
}

class MeticulousPreferences(context: Context) : MeticulousConfigStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(loadState())
    override val state: StateFlow<MeticulousConfigState> = _state.asStateFlow()

    override fun update(transform: (MeticulousConfigState) -> MeticulousConfigState) {
        synchronized(this) {
            val next = transform(_state.value)
            _state.value = next
            prefs.edit().putString(KEY_CONFIG, json.encodeToString(next)).apply()
        }
    }

    private fun loadState(): MeticulousConfigState {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return MeticulousConfigState()
        return try {
            json.decodeFromString<MeticulousConfigState>(raw)
        } catch (_: Exception) {
            MeticulousConfigState()
        }
    }

    companion object {
        private const val PREFS_FILE = "brew_ledger_meticulous_prefs"
        private const val KEY_CONFIG = "config_json"
    }
}
