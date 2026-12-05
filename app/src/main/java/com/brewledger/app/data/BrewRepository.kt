package com.brewledger.app.data

import kotlinx.coroutines.flow.Flow

class BrewRepository(
    private val beanDao: CoffeeBeanDao,
    private val equipmentDao: EquipmentDao,
    private val brewDao: BrewEntryDao,
    private val substanceCatalogProvider: () -> List<CoffeeBeanEntity> = { emptyList() }
) {
    val activeBeans: Flow<List<CoffeeBeanEntity>> = beanDao.observeActiveBeans()
    val allBeans: Flow<List<CoffeeBeanEntity>> = beanDao.observeAllBeans()
    val defaultEquipment: Flow<EquipmentProfileEntity?> = equipmentDao.observeDefaultEquipment()
    val allBrews: Flow<List<BrewEntryEntity>> = brewDao.observeAllBrews()

    suspend fun saveBean(bean: CoffeeBeanEntity): Long {
        return if (bean.id == 0L) {
            beanDao.insert(bean)
        } else {
            beanDao.update(bean)
            bean.id
        }
    }

    suspend fun deleteBean(bean: CoffeeBeanEntity) = beanDao.delete(bean)

    suspend fun saveEquipment(profile: EquipmentProfileEntity): Long {
        return if (profile.id == 0L) {
            equipmentDao.insert(profile)
        } else {
            equipmentDao.update(profile)
            profile.id
        }
    }

    suspend fun logBrew(entry: BrewEntryEntity): Long = brewDao.insert(entry)

    suspend fun updateBrew(entry: BrewEntryEntity) = brewDao.update(entry)

    suspend fun deleteBrew(entry: BrewEntryEntity) = brewDao.delete(entry)

    suspend fun toggleFavorite(id: Long, favorite: Boolean) = brewDao.setFavorite(id, favorite)

    suspend fun toggleDialedIn(id: Long, dialedIn: Boolean) = brewDao.setDialedIn(id, dialedIn)

    suspend fun getLatestBrewForBean(beanId: Long): BrewEntryEntity? =
        brewDao.getLatestBrewForBean(beanId)

    suspend fun getDialedInBrewForBean(beanId: Long): BrewEntryEntity? =
        brewDao.getDialedInBrewForBean(beanId)

    suspend fun seedInitialDataIfEmpty() {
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
