package com.brewledger.app.data

import android.content.Context

interface BrewModeStore {
    fun load(): BrewMode
    fun save(mode: BrewMode)
}

class BrewModePreferences(context: Context) : BrewModeStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): BrewMode {
        val raw = prefs.getString(KEY_LAST_BREW_MODE, null) ?: return BrewMode.ESPRESSO
        return BrewMode.fromNameOrDefault(raw)
    }

    override fun save(mode: BrewMode) {
        prefs.edit().putString(KEY_LAST_BREW_MODE, mode.name).apply()
    }

    companion object {
        private const val PREFS_NAME = "brewlog_prefs"
        private const val KEY_LAST_BREW_MODE = "last_brew_mode"
    }
}
