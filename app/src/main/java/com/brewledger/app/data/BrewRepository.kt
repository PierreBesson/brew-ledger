package com.brewledger.app.data

import kotlinx.coroutines.flow.Flow

class BrewRepository(
    private val beanDao: CoffeeBeanDao,
    private val equipmentDao: EquipmentDao,
    private val brewDao: BrewEntryDao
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
        if (beanDao.countBeans() > 0) return

        val now = System.currentTimeMillis()
        val hour = 3_600_000L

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

        val kenyaId = beanDao.insert(
            CoffeeBeanEntity(
                name = "Kirinyaga Kamwangi SL28",
                roaster = "Substance Café Paris",
                origin = "Kenya",
                altitude = "1,900m",
                roastLevel = RoastLevel.ULTRA_LIGHT.name,
                roastDateEpochMillis = BrewMath.epochMillisForDaysAgo(28),
                storageState = BeanStorageState.FROZEN.name,
                frozenDateEpochMillis = BrewMath.epochMillisForDaysAgo(7),
                variety = "SL28 & SL34",
                process = "Washed",
                tastingNotes = "Blackcurrant, hibiscus, bergamot, cane sugar",
                comments = "Rested 3 weeks then vacuum-frozen in 18g doses. Incredible as a Substance Bloom 1:3.",
                createdAt = now - 72 * hour
            )
        )

        val ethiopiaId = beanDao.insert(
            CoffeeBeanEntity(
                name = "Guji Hambela Natural",
                roaster = "Wildcard Coffee Roasters",
                origin = "Ethiopia",
                altitude = "2,100m",
                roastLevel = RoastLevel.MEDIUM_LIGHT.name,
                roastDateEpochMillis = BrewMath.epochMillisForDaysAgo(16),
                storageState = BeanStorageState.PEAK_OPEN.name,
                variety = "Heirloom",
                process = "Natural",
                tastingNotes = "Blueberry jam, cheesecake, jasmine",
                comments = "Amazing as a straight espresso or cortado with freeze-distilled milk.",
                createdAt = now - 48 * hour
            )
        )

        // Dial-in progression for Ultra-Light Kenya SL28 (shows delta pills!)
        brewDao.insert(
            BrewEntryEntity(
                coffeeBeanId = kenyaId,
                coffeeNameSnapshot = "Kirinyaga Kamwangi SL28",
                roasterSnapshot = "Substance Café Paris",
                shotStyle = ShotStyle.CLASSIC_9_BAR.name,
                pressureProfile = PressureProfile.BAR_9.name,
                drinkType = DrinkType.ESPRESSO.name,
                milkType = MilkType.NONE.name,
                grindSize = "14.5",
                doseGrams = 18.0,
                yieldGrams = 36.0,
                preInfusionSeconds = 4.0,
                timeSeconds = 27.0,
                temperatureCelsius = 93.0,
                paperFilter = false,
                puckScreen = true,
                frozenDose = false,
                puckPrepTags = "WDT",
                extractionLevel = ExtractionLevel.UNDER.name,
                sweetness = 2,
                clarity = 3,
                acidity = 5,
                body = 4,
                isFavorite = false,
                isDialedIn = false,
                dryAromaNotes = "Fresh hibiscus and red berry",
                tastingNotes = "Too sharp and tight at 1:2. Needs longer bloom and higher ratio.",
                cooledNotes = "Still punchy acidity, sweetness feels locked up.",
                machineSnapshot = "Profitec GO / Lever Flow",
                grinderSnapshot = "Niche Zero",
                basketSnapshot = "18g IMS Precision",
                waterSnapshot = "Soft Remineralized (Low KH) • 45 ppm",
                createdAt = now - 36 * hour
            )
        )

        brewDao.insert(
            BrewEntryEntity(
                coffeeBeanId = kenyaId,
                coffeeNameSnapshot = "Kirinyaga Kamwangi SL28",
                roasterSnapshot = "Substance Café Paris",
                shotStyle = ShotStyle.SUBSTANCE_BLOOMING.name,
                pressureProfile = PressureProfile.BLOOMING.name,
                drinkType = DrinkType.ESPRESSO.name,
                milkType = MilkType.NONE.name,
                grindSize = "15.5",
                doseGrams = 18.0,
                yieldGrams = 54.0,
                preInfusionSeconds = 18.0,
                timeSeconds = 44.0,
                temperatureCelsius = 94.0,
                paperFilter = true,
                puckScreen = true,
                frozenDose = true,
                puckPrepTags = "WDT,Hog",
                extractionLevel = ExtractionLevel.BALANCED.name,
                sweetness = 5,
                clarity = 5,
                acidity = 4,
                body = 3,
                isFavorite = true,
                isDialedIn = true,
                dryAromaNotes = "Blackcurrant jam & bergamot blossom",
                tastingNotes = "Stirred well — explosive clarity and juicy cassis sweetness.",
                cooledNotes = "Opens into silky hibiscus tea and cane sugar finish as it cools.",
                tdsPercent = 7.4,
                extractionYieldPercent = 22.2,
                machineSnapshot = "Profitec GO / Lever Flow",
                grinderSnapshot = "Niche Zero",
                basketSnapshot = "18g IMS Precision",
                waterSnapshot = "Soft Remineralized (Low KH) • 45 ppm",
                createdAt = now - 16 * hour
            )
        )

        // Natural Ethiopia Cortado with Freeze-Distilled Milk
        brewDao.insert(
            BrewEntryEntity(
                coffeeBeanId = ethiopiaId,
                coffeeNameSnapshot = "Guji Hambela Natural",
                roasterSnapshot = "Wildcard Coffee Roasters",
                shotStyle = ShotStyle.CLASSIC_9_BAR.name,
                pressureProfile = PressureProfile.LEVER_DECLINE.name,
                drinkType = DrinkType.CORTADO.name,
                milkType = MilkType.FREEZE_DISTILLED.name,
                grindSize = "14.5",
                doseGrams = 18.0,
                yieldGrams = 38.0,
                preInfusionSeconds = 8.0,
                timeSeconds = 30.0,
                temperatureCelsius = 93.0,
                paperFilter = true,
                puckScreen = true,
                frozenDose = false,
                puckPrepTags = "WDT",
                extractionLevel = ExtractionLevel.BALANCED.name,
                sweetness = 5,
                clarity = 4,
                acidity = 3,
                body = 5,
                isFavorite = true,
                isDialedIn = true,
                dryAromaNotes = "Ripe blueberry and sweet cream",
                tastingNotes = "Blueberry cheesecake in a cup — dessert-sweet with freeze-distilled milk.",
                cooledNotes = "Silky texture holds all the way to the last sip.",
                machineSnapshot = "Profitec GO / Lever Flow",
                grinderSnapshot = "Niche Zero",
                basketSnapshot = "18g IMS Precision",
                waterSnapshot = "Soft Remineralized (Low KH) • 45 ppm",
                createdAt = now - 4 * hour
            )
        )
    }
}
