package com.brewledger.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CoffeeBeanDao {
    @Query("SELECT * FROM coffee_beans WHERE isArchived = 0 ORDER BY createdAt DESC")
    fun observeActiveBeans(): Flow<List<CoffeeBeanEntity>>

    @Query("SELECT * FROM coffee_beans ORDER BY isArchived ASC, createdAt DESC")
    fun observeAllBeans(): Flow<List<CoffeeBeanEntity>>

    @Query("SELECT COUNT(*) FROM coffee_beans")
    suspend fun countBeans(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bean: CoffeeBeanEntity): Long

    @Update
    suspend fun update(bean: CoffeeBeanEntity)

    @Delete
    suspend fun delete(bean: CoffeeBeanEntity)
}

@Dao
interface EquipmentDao {
    @Query("SELECT * FROM equipment_profiles ORDER BY isDefault DESC, id ASC LIMIT 1")
    fun observeDefaultEquipment(): Flow<EquipmentProfileEntity?>

    @Query("SELECT COUNT(*) FROM equipment_profiles")
    suspend fun countEquipment(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: EquipmentProfileEntity): Long

    @Update
    suspend fun update(profile: EquipmentProfileEntity)
}

@Dao
interface BrewEntryDao {
    @Query("SELECT * FROM brew_entries ORDER BY createdAt DESC")
    fun observeAllBrews(): Flow<List<BrewEntryEntity>>

    @Query("SELECT * FROM brew_entries WHERE coffeeBeanId = :beanId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestBrewForBean(beanId: Long): BrewEntryEntity?

    @Query("SELECT * FROM brew_entries WHERE coffeeBeanId = :beanId AND isDialedIn = 1 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getDialedInBrewForBean(beanId: Long): BrewEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: BrewEntryEntity): Long

    @Update
    suspend fun update(entry: BrewEntryEntity)

    @Delete
    suspend fun delete(entry: BrewEntryEntity)

    @Query("UPDATE brew_entries SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE brew_entries SET isDialedIn = :dialedIn WHERE id = :id")
    suspend fun setDialedIn(id: Long, dialedIn: Boolean)
}
