package com.brewledger.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CoffeeBeanEntity::class,
        EquipmentProfileEntity::class,
        BrewEntryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BrewLedgerDatabase : RoomDatabase() {
    abstract fun coffeeBeanDao(): CoffeeBeanDao
    abstract fun equipmentDao(): EquipmentDao
    abstract fun brewEntryDao(): BrewEntryDao

    companion object {
        @Volatile
        private var INSTANCE: BrewLedgerDatabase? = null

        fun getInstance(context: Context): BrewLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BrewLedgerDatabase::class.java,
                    "brew_ledger.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
