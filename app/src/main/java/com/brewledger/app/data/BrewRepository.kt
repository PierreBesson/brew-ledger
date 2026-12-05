package com.brewledger.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class BrewRepository(
    private val beanDao: CoffeeBeanDao,
    private val equipmentDao: EquipmentDao,
    private val brewDao: BrewEntryDao,
    private val shotProfileDao: ShotProfileDao,
    private val substanceCatalogProvider: () -> List<CoffeeBeanEntity> = { emptyList() },
    private val onDataMutated: () -> Unit = {}
) {
    val activeBeans: Flow<List<CoffeeBeanEntity>> = beanDao.observeActiveBeans()
    val allBeans: Flow<List<CoffeeBeanEntity>> = beanDao.observeAllBeans()
    val defaultEquipment: Flow<EquipmentProfileEntity?> = equipmentDao.observeDefaultEquipment()
    val allBrews: Flow<List<BrewEntryEntity>> = brewDao.observeAllBrews()
    val shotProfiles: Flow<List<ShotProfileEntity>> = shotProfileDao.observeAllProfiles()
    val pendingSyncCount: Flow<Int> = combine(
        brewDao.observePendingBrewSyncCount(),
        beanDao.observePendingBeanSyncCount()
    ) { brews, beans -> brews + beans }

    suspend fun saveShotProfile(profile: ShotProfileEntity): Long {
        return if (profile.id == 0L) {
            shotProfileDao.insert(profile)
        } else {
            shotProfileDao.update(profile)
            profile.id
        }
    }

    suspend fun deleteShotProfile(profile: ShotProfileEntity) {
        shotProfileDao.delete(profile)
    }

    suspend fun saveBean(bean: CoffeeBeanEntity): Long {
        val now = System.currentTimeMillis()
        val id = if (bean.id == 0L) {
            beanDao.insert(bean.copy(updatedAt = now, isDeleted = false))
        } else {
            beanDao.update(bean.copy(updatedAt = now, isDeleted = false))
            bean.id
        }
        onDataMutated()
        return id
    }

    suspend fun deleteBean(bean: CoffeeBeanEntity) {
        if (bean.lastSyncedAt != null) {
            beanDao.softDelete(bean.id, System.currentTimeMillis())
        } else {
            beanDao.delete(bean)
        }
        onDataMutated()
    }

    suspend fun saveEquipment(profile: EquipmentProfileEntity): Long {
        return if (profile.id == 0L) {
            equipmentDao.insert(profile)
        } else {
            equipmentDao.update(profile)
            profile.id
        }
    }

    suspend fun logBrew(entry: BrewEntryEntity): Long {
        val now = System.currentTimeMillis()
        val id = brewDao.insert(entry.copy(updatedAt = now, isDeleted = false))
        onDataMutated()
        return id
    }

    suspend fun updateBrew(entry: BrewEntryEntity) {
        brewDao.update(entry.copy(updatedAt = System.currentTimeMillis()))
        onDataMutated()
    }

    suspend fun deleteBrew(entry: BrewEntryEntity) {
        if (entry.lastSyncedAt != null) {
            brewDao.softDelete(entry.id, System.currentTimeMillis())
        } else {
            brewDao.delete(entry)
        }
        onDataMutated()
    }

    suspend fun toggleFavorite(id: Long, favorite: Boolean) {
        brewDao.setFavorite(id, favorite, System.currentTimeMillis())
        onDataMutated()
    }

    suspend fun toggleDialedIn(id: Long, dialedIn: Boolean) {
        brewDao.setDialedIn(id, dialedIn, System.currentTimeMillis())
        onDataMutated()
    }

    suspend fun getLatestBrewForBean(beanId: Long): BrewEntryEntity? =
        brewDao.getLatestBrewForBean(beanId)

    suspend fun getDialedInBrewForBean(beanId: Long): BrewEntryEntity? =
        brewDao.getDialedInBrewForBean(beanId)

    suspend fun resetAllSyncMetadata() {
        brewDao.resetSyncMetadata()
        beanDao.resetSyncMetadata()
    }

    suspend fun seedInitialDataIfEmpty() {
        if (shotProfileDao.countProfiles() == 0) {
            ShotStyle.entries.forEachIndexed { idx, style ->
                shotProfileDao.insert(
                    ShotProfileEntity(
                        profileKey = style.name,
                        name = style.label,
                        description = style.description,
                        defaultRatio = style.defaultRatio,
                        defaultPreInfusionSec = style.defaultPreInfusionSec,
                        targetMinSec = style.targetMinSec,
                        targetMaxSec = style.targetMaxSec,
                        defaultPressure = style.defaultPressure.name,
                        isBuiltIn = true,
                        sortOrder = idx
                    )
                )
            }
        }

        if (equipmentDao.countEquipment() == 0) {
            equipmentDao.insert(
                EquipmentProfileEntity(
                    name = "Home Espresso Bar",
                    machine = "Profitec GO / Lever Flow",
                    grinder = "Niche Zero",
                    basket = "18g IMS Precision",
                    waterProfile = "Soft Remineralized (Low KH)",
                    waterTdsPpm = 45,
                    otherAccessories = "WDT tool, 58.5mm tamper, bottom paper filters",
                    isDefault = true
                )
            )
        }

        if (beanDao.countBeans() > 0) return

        substanceCatalogProvider().forEach { coffee ->
            beanDao.insert(coffee)
        }
    }
}
