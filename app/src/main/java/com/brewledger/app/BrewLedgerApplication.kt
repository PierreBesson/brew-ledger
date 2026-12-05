package com.brewledger.app

import android.app.Application
import com.brewledger.app.data.BrewLedgerDatabase
import com.brewledger.app.data.BrewRepository
import com.brewledger.app.data.SubstanceCatalogLoader

class BrewLedgerApplication : Application() {
    val database: BrewLedgerDatabase by lazy {
        BrewLedgerDatabase.getInstance(this)
    }

    val repository: BrewRepository by lazy {
        BrewRepository(
            beanDao = database.coffeeBeanDao(),
            equipmentDao = database.equipmentDao(),
            brewDao = database.brewEntryDao(),
            substanceCatalogProvider = { SubstanceCatalogLoader.loadFromAssets(this) }
        )
    }
}
