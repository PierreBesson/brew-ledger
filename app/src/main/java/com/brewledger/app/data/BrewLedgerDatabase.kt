package com.brewledger.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CoffeeBeanEntity::class,
        EquipmentProfileEntity::class,
        BrewEntryEntity::class,
        ShotProfileEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class BrewLedgerDatabase : RoomDatabase() {
    abstract fun coffeeBeanDao(): CoffeeBeanDao
    abstract fun equipmentDao(): EquipmentDao
    abstract fun brewEntryDao(): BrewEntryDao
    abstract fun shotProfileDao(): ShotProfileDao

    companion object {
        @Volatile
        private var INSTANCE: BrewLedgerDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE coffee_beans ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE coffee_beans ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE coffee_beans ADD COLUMN lastSyncedAt INTEGER")
                db.execSQL("ALTER TABLE coffee_beans ADD COLUMN lastSyncedHash TEXT")
                db.execSQL("ALTER TABLE coffee_beans ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE coffee_beans
                    SET syncUuid = lower(
                        hex(randomblob(4)) || '-' ||
                        hex(randomblob(2)) || '-4' ||
                        substr(hex(randomblob(2)), 2) || '-' ||
                        substr('89ab', abs(random()) % 4 + 1, 1) ||
                        substr(hex(randomblob(2)), 2) || '-' ||
                        hex(randomblob(6))
                    ),
                    updatedAt = createdAt
                    WHERE syncUuid = ''
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_coffee_beans_syncUuid ON coffee_beans(syncUuid)"
                )

                db.execSQL("ALTER TABLE brew_entries ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE brew_entries ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE brew_entries ADD COLUMN lastSyncedAt INTEGER")
                db.execSQL("ALTER TABLE brew_entries ADD COLUMN lastSyncedHash TEXT")
                db.execSQL("ALTER TABLE brew_entries ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE brew_entries
                    SET syncUuid = lower(
                        hex(randomblob(4)) || '-' ||
                        hex(randomblob(2)) || '-4' ||
                        substr(hex(randomblob(2)), 2) || '-' ||
                        substr('89ab', abs(random()) % 4 + 1, 1) ||
                        substr(hex(randomblob(2)), 2) || '-' ||
                        hex(randomblob(6))
                    ),
                    updatedAt = createdAt
                    WHERE syncUuid = ''
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_brew_entries_syncUuid ON brew_entries(syncUuid)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS shot_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        profileKey TEXT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        defaultRatio REAL NOT NULL,
                        defaultPreInfusionSec REAL NOT NULL,
                        targetMinSec REAL NOT NULL,
                        targetMaxSec REAL NOT NULL,
                        defaultPressure TEXT NOT NULL,
                        isBuiltIn INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BrewLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BrewLedgerDatabase::class.java,
                    "brew_ledger.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
