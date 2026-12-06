package com.brewledger.app.sync

import com.brewledger.app.data.BrewEntryDao
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.CoffeeBeanDao
import com.brewledger.app.data.CoffeeBeanEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SheetsSyncEngineTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun firstSync_autoCreatesWorkbookAndPushesLocalBrewsAndCustomBeansOnly() = runTest {
        val beanDao = FakeCoffeeBeanDao()
        val brewDao = FakeBrewEntryDao()
        val configStore = InMemorySyncConfigStore(SyncConfigState(isAutoSyncEnabled = true))
        val sheetsApi = FakeSheetsApi()

        // Untouched catalog bean should NOT be pushed; custom bean + brewed catalog bean SHOULD
        val untouchedCatalog = CoffeeBeanEntity(
            id = 1L, name = "Catalog Untouched", isSubstanceCatalog = true,
            createdAt = 1000L, updatedAt = 1000L, syncUuid = "bean-cat-1"
        )
        val customBean = CoffeeBeanEntity(
            id = 2L, name = "Ethiopia Guji", roaster = "Substance", isSubstanceCatalog = false,
            createdAt = 2000L, updatedAt = 2000L, syncUuid = "bean-custom-1"
        )
        beanDao.insert(untouchedCatalog)
        beanDao.insert(customBean)

        val brew = BrewEntryEntity(
            id = 10L, coffeeBeanId = 2L, coffeeNameSnapshot = "Ethiopia Guji", roasterSnapshot = "Substance",
            grindSize = "17.0", doseGrams = 20.0, yieldGrams = 54.0, timeSeconds = 28.0,
            createdAt = 1_760_000_040_000L, syncUuid = "brew-1"
        )
        brewDao.insert(brew)

        val engine = SheetsSyncEngine(
            beanDao = beanDao,
            brewDao = brewDao,
            configStore = configStore,
            tokenProvider = FakeTokenProvider(GoogleAuthResult.Authorized("token-1")),
            sheetsApi = sheetsApi,
            clockMillis = { 5_000L },
            zoneId = utc
        )

        val outcome = engine.sync()
        assertTrue(outcome is SyncOutcome.Success)
        val stats = (outcome as SyncOutcome.Success).stats
        assertEquals(2, stats.pushed) // 1 custom bean + 1 brew
        assertEquals(0, stats.pulled)
        assertEquals(1, sheetsApi.createCount)
        assertNotNull(configStore.state.value.spreadsheetId)
        assertEquals(1, sheetsApi.beanRows.size)
        assertEquals(1, sheetsApi.brewRows.size)

        // Second sync with no changes must be a complete no-op (no duplicates)
        val second = engine.sync() as SyncOutcome.Success
        assertEquals(0, second.stats.pushed)
        assertEquals(0, second.stats.pulled)
        assertEquals(1, sheetsApi.brewRows.size)
    }

    @Test
    fun twoWaySync_pullsRemoteSheetEditAndNewManualRowAndPushesLocalDelete() = runTest {
        val beanDao = FakeCoffeeBeanDao()
        val brewDao = FakeBrewEntryDao()
        val configStore = InMemorySyncConfigStore(SyncConfigState(isAutoSyncEnabled = true))
        val sheetsApi = FakeSheetsApi()

        val brew1 = BrewEntryEntity(
            id = 1L, coffeeNameSnapshot = "Kenya AA", grindSize = "16.5",
            doseGrams = 18.0, yieldGrams = 45.0, timeSeconds = 27.0,
            tastingNotes = "Initial note", createdAt = 1_760_000_040_000L, syncUuid = "brew-1"
        )
        val brew2 = BrewEntryEntity(
            id = 2L, coffeeNameSnapshot = "Brazil Santos", grindSize = "17.5",
            doseGrams = 18.0, yieldGrams = 36.0, timeSeconds = 26.0,
            createdAt = 1_760_003_640_000L, syncUuid = "brew-2"
        )
        brewDao.insert(brew1)
        brewDao.insert(brew2)

        val engine = SheetsSyncEngine(
            beanDao = beanDao,
            brewDao = brewDao,
            configStore = configStore,
            tokenProvider = FakeTokenProvider(GoogleAuthResult.Authorized("token-1")),
            sheetsApi = sheetsApi,
            clockMillis = { 10_000L },
            zoneId = utc
        )

        // Initial push
        engine.sync()
        assertEquals(2, sheetsApi.brewRows.size)

        // 1) User edits brew1's tasting notes & Favorite directly in Google Sheets
        sheetsApi.brewRows[0][31] = "Edited in Google Sheets!"
        sheetsApi.brewRows[0][29] = "TRUE"

        // 2) User manually adds a brand-new row in Google Sheets with blank Sync ID
        val manualRow = MutableList(SyncRowMapper.BREW_HEADERS.size) { "" }.apply {
            this[0] = "2026-06-01"
            this[1] = "09:15"
            this[2] = "Panama Geisha"
            this[4] = "Filter"
            this[9] = "19.0"
            this[10] = "12"
            this[11] = "200"
            this[14] = "190"
            this[16] = "91"
            this[31] = "Jasmine bomb"
        }
        sheetsApi.brewRows.add(manualRow)

        // 3) User deletes brew2 offline in the app (soft-delete tombstone)
        brewDao.softDelete(2L, 12_000L)

        // Sync again when back online
        val res = engine.sync() as SyncOutcome.Success
        assertEquals(2, res.stats.pulled) // brew1 edit + new Panama Geisha row
        assertEquals(1, res.stats.deletedRemote) // brew2 deleted from Sheet

        val localBrews = brewDao.getAllBrewsIncludingDeleted()
        assertEquals(2, localBrews.size)
        val updatedBrew1 = localBrews.first { it.syncUuid == "brew-1" }
        assertEquals("Edited in Google Sheets!", updatedBrew1.tastingNotes)
        assertTrue(updatedBrew1.isFavorite)

        val pulledGeisha = localBrews.first { it.coffeeNameSnapshot == "Panama Geisha" }
        assertEquals("Jasmine bomb", pulledGeisha.tastingNotes)
        assertTrue(pulledGeisha.syncUuid.isNotBlank())
        // UUID was written back to the Sheet row!
        assertTrue(sheetsApi.brewRows.any { it[SyncRowMapper.BREW_COL_SYNC_ID] == pulledGeisha.syncUuid })
        // brew-2 was removed from the Sheet!
        assertTrue(sheetsApi.brewRows.none { it[SyncRowMapper.BREW_COL_SYNC_ID] == "brew-2" })
    }

    @Test
    fun simultaneousConflict_prefersLocalEditAndReportsConflict() = runTest {
        val beanDao = FakeCoffeeBeanDao()
        val brewDao = FakeBrewEntryDao()
        val configStore = InMemorySyncConfigStore(SyncConfigState(isAutoSyncEnabled = true))
        val sheetsApi = FakeSheetsApi()

        brewDao.insert(
            BrewEntryEntity(
                id = 1L, coffeeNameSnapshot = "Colombia Huila", grindSize = "17.0",
                doseGrams = 20.0, yieldGrams = 50.0, timeSeconds = 29.0,
                tastingNotes = "Original", createdAt = 1_760_000_040_000L, syncUuid = "brew-conflict"
            )
        )

        val engine = SheetsSyncEngine(
            beanDao = beanDao,
            brewDao = brewDao,
            configStore = configStore,
            tokenProvider = FakeTokenProvider(GoogleAuthResult.Authorized("token")),
            sheetsApi = sheetsApi,
            clockMillis = { 20_000L },
            zoneId = utc
        )
        engine.sync()

        // Edit both locally AND remotely between syncs
        val currentLocal = brewDao.getBySyncUuid("brew-conflict")!!
        brewDao.update(currentLocal.copy(tastingNotes = "Local phone edit", updatedAt = 25_000L))
        sheetsApi.brewRows[0][31] = "Remote browser edit"

        val res = engine.sync() as SyncOutcome.Success
        assertEquals(1, res.stats.conflictsResolvedLocal)
        assertEquals("Local phone edit", sheetsApi.brewRows[0][31])
        assertEquals("Local phone edit", brewDao.getBySyncUuid("brew-conflict")!!.tastingNotes)
    }

    @Test
    fun remoteDelete_deletesUnchangedLocalBrew() = runTest {
        val beanDao = FakeCoffeeBeanDao()
        val brewDao = FakeBrewEntryDao()
        val configStore = InMemorySyncConfigStore(SyncConfigState(isAutoSyncEnabled = true))
        val sheetsApi = FakeSheetsApi()

        brewDao.insert(
            BrewEntryEntity(
                id = 1L, coffeeNameSnapshot = "Rwanda Bourbon", grindSize = "17.0",
                doseGrams = 18.0, yieldGrams = 40.0, timeSeconds = 28.0,
                createdAt = 1_760_000_040_000L, syncUuid = "brew-del"
            )
        )

        val engine = SheetsSyncEngine(
            beanDao = beanDao,
            brewDao = brewDao,
            configStore = configStore,
            tokenProvider = FakeTokenProvider(GoogleAuthResult.Authorized("token")),
            sheetsApi = sheetsApi,
            clockMillis = { 30_000L },
            zoneId = utc
        )
        engine.sync()

        // User removes row directly in Google Sheets
        sheetsApi.brewRows.clear()

        val res = engine.sync() as SyncOutcome.Success
        assertEquals(1, res.stats.deletedLocal)
        assertTrue(brewDao.getAllBrewsIncludingDeleted().isEmpty())
    }

    @Test
    fun errorHandling_mapsTransientAuthAndMissingSpreadsheetCleanly() = runTest {
        val beanDao = FakeCoffeeBeanDao()
        val brewDao = FakeBrewEntryDao()
        val configStore = InMemorySyncConfigStore(
            SyncConfigState(isAutoSyncEnabled = true, spreadsheetId = "sheet-123")
        )

        val transientApi = FakeSheetsApi().apply { nextError = TransientSyncException("Offline") }
        val transientEngine = SheetsSyncEngine(
            beanDao, brewDao, configStore,
            FakeTokenProvider(GoogleAuthResult.Authorized("token")),
            transientApi, { 1L }, utc
        )
        assertTrue(transientEngine.sync() is SyncOutcome.RetryLater)
        assertEquals(SyncStatus.OFFLINE_QUEUED, configStore.state.value.syncStatus)

        val authApi = FakeSheetsApi().apply { nextError = AuthExpiredException("401") }
        val authEngine = SheetsSyncEngine(
            beanDao, brewDao, configStore,
            FakeTokenProvider(GoogleAuthResult.Authorized("token")),
            authApi, { 2L }, utc
        )
        assertEquals(SyncOutcome.ReauthRequired, authEngine.sync())
        assertEquals(SyncStatus.REAUTH_REQUIRED, configStore.state.value.syncStatus)

        val missingApi = FakeSheetsApi().apply { nextError = SpreadsheetNotFoundException("404") }
        val missingEngine = SheetsSyncEngine(
            beanDao, brewDao, configStore,
            FakeTokenProvider(GoogleAuthResult.Authorized("token")),
            missingApi, { 3L }, utc
        )
        assertEquals(SyncOutcome.SpreadsheetMissing, missingEngine.sync())
        assertEquals(SyncStatus.SPREADSHEET_MISSING, configStore.state.value.syncStatus)
    }

    // ---- Test Fakes ----

    private class InMemorySyncConfigStore(initial: SyncConfigState) : SyncConfigStore {
        private val _state = MutableStateFlow(initial)
        override val state: StateFlow<SyncConfigState> = _state.asStateFlow()
        override fun update(transform: (SyncConfigState) -> SyncConfigState) {
            _state.value = transform(_state.value)
        }
        override fun clearConnection() {
            _state.value = SyncConfigState()
        }
    }

    private class FakeTokenProvider(private val result: GoogleAuthResult) : GoogleTokenProvider {
        override suspend fun getAccessTokenSilently(): GoogleAuthResult = result
    }

    private class FakeSheetsApi : SheetsApi {
        var createCount = 0
        var nextError: Exception? = null
        val beanRows = mutableListOf<MutableList<String>>()
        val brewRows = mutableListOf<MutableList<String>>()

        override suspend fun createSpreadsheet(accessToken: String, createPayload: JsonObject): CreatedSpreadsheet {
            nextError?.let { throw it }
            createCount++
            return CreatedSpreadsheet(
                spreadsheetId = "fake-sheet-$createCount",
                spreadsheetUrl = "https://docs.google.com/spreadsheets/d/fake-sheet-$createCount",
                title = BrewWorkbookBuilder.DEFAULT_TITLE,
                sheetIdsByTitle = mapOf(
                    SyncRowMapper.TAB_DASHBOARD to BrewWorkbookBuilder.SHEET_ID_DASHBOARD,
                    SyncRowMapper.TAB_EXPLORER to BrewWorkbookBuilder.SHEET_ID_EXPLORER,
                    SyncRowMapper.TAB_BREW_LOG to BrewWorkbookBuilder.SHEET_ID_BREW_LOG,
                    SyncRowMapper.TAB_BEANS_SHELF to BrewWorkbookBuilder.SHEET_ID_BEANS_SHELF
                )
            )
        }

        override suspend fun getSpreadsheetMetadata(accessToken: String, spreadsheetId: String): SpreadsheetMetadata {
            nextError?.let { throw it }
            return SpreadsheetMetadata(
                spreadsheetId = spreadsheetId,
                title = BrewWorkbookBuilder.DEFAULT_TITLE,
                sheetIdsByTitle = mapOf(
                    SyncRowMapper.TAB_DASHBOARD to BrewWorkbookBuilder.SHEET_ID_DASHBOARD,
                    SyncRowMapper.TAB_EXPLORER to BrewWorkbookBuilder.SHEET_ID_EXPLORER,
                    SyncRowMapper.TAB_BREW_LOG to BrewWorkbookBuilder.SHEET_ID_BREW_LOG,
                    SyncRowMapper.TAB_BEANS_SHELF to BrewWorkbookBuilder.SHEET_ID_BEANS_SHELF
                )
            )
        }

        override suspend fun batchGetValues(
            accessToken: String,
            spreadsheetId: String,
            ranges: List<String>
        ): Map<String, List<List<String>>> {
            nextError?.let { throw it }
            val result = LinkedHashMap<String, List<List<String>>>()
            ranges.forEach { range ->
                result[range] = when {
                    range.contains(SyncRowMapper.TAB_BEANS_SHELF) -> beanRows.map { it.toList() }
                    range.contains(SyncRowMapper.TAB_BREW_LOG) -> brewRows.map { it.toList() }
                    else -> emptyList()
                }
            }
            return result
        }

        override suspend fun batchUpdate(
            accessToken: String,
            spreadsheetId: String,
            requests: List<JsonObject>
        ) {
            nextError?.let { throw it }
            requests.forEach { req ->
                when {
                    req.containsKey("appendCells") -> {
                        val append = req["appendCells"]!!.jsonObject
                        val sheetId = append["sheetId"]!!.jsonPrimitive.int
                        val target = targetList(sheetId) ?: return@forEach
                        append["rows"]!!.jsonArray.forEach { rowElem ->
                            target.add(extractRowStrings(rowElem.jsonObject))
                        }
                    }
                    req.containsKey("updateCells") -> {
                        val upd = req["updateCells"]!!.jsonObject
                        val start = upd["start"]!!.jsonObject
                        val sheetId = start["sheetId"]!!.jsonPrimitive.int
                        val rowIndex0 = start["rowIndex"]!!.jsonPrimitive.int
                        if (rowIndex0 == 0) return@forEach // header row
                        val target = targetList(sheetId) ?: return@forEach
                        val dataIdx = rowIndex0 - 1
                        val newRow = extractRowStrings(upd["rows"]!!.jsonArray[0].jsonObject)
                        if (dataIdx in target.indices) {
                            target[dataIdx] = newRow
                        }
                    }
                    req.containsKey("deleteDimension") -> {
                        val range = req["deleteDimension"]!!.jsonObject["range"]!!.jsonObject
                        val sheetId = range["sheetId"]!!.jsonPrimitive.int
                        val startIndex = range["startIndex"]!!.jsonPrimitive.int
                        val target = targetList(sheetId) ?: return@forEach
                        val dataIdx = startIndex - 1
                        if (dataIdx in target.indices) {
                            target.removeAt(dataIdx)
                        }
                    }
                }
            }
        }

        private fun targetList(sheetId: Int): MutableList<MutableList<String>>? = when (sheetId) {
            BrewWorkbookBuilder.SHEET_ID_BEANS_SHELF -> beanRows
            BrewWorkbookBuilder.SHEET_ID_BREW_LOG -> brewRows
            else -> null
        }

        private fun extractRowStrings(rowObj: JsonObject): MutableList<String> {
            return rowObj["values"]!!.jsonArray.map { cellElem ->
                val v = cellElem.jsonObject["userEnteredValue"]!!.jsonObject
                when {
                    v.containsKey("stringValue") -> v["stringValue"]!!.jsonPrimitive.content
                    v.containsKey("numberValue") -> v["numberValue"]!!.jsonPrimitive.content
                    v.containsKey("boolValue") -> if (v["boolValue"]!!.jsonPrimitive.content == "true") "TRUE" else "FALSE"
                    else -> ""
                }
            }.toMutableList()
        }
    }

    private class FakeCoffeeBeanDao : CoffeeBeanDao {
        private val items = MutableStateFlow<List<CoffeeBeanEntity>>(emptyList())
        private var nextId = 1L

        override fun observeActiveBeans(): Flow<List<CoffeeBeanEntity>> =
            items.map { list -> list.filter { !it.isArchived && !it.isDeleted } }

        override fun observeAllBeans(): Flow<List<CoffeeBeanEntity>> =
            items.map { list -> list.filter { !it.isDeleted } }

        override suspend fun getAllBeansIncludingDeleted(): List<CoffeeBeanEntity> = items.value

        override suspend fun getBySyncUuid(syncUuid: String): CoffeeBeanEntity? =
            items.value.firstOrNull { it.syncUuid == syncUuid }

        override suspend fun countBeans(): Int = items.value.count { !it.isDeleted }

        override fun observePendingBeanSyncCount(): Flow<Int> = items.map { 0 }

        override suspend fun insert(bean: CoffeeBeanEntity): Long {
            val id = if (bean.id == 0L) nextId++ else {
                nextId = maxOf(nextId, bean.id + 1)
                bean.id
            }
            val saved = bean.copy(id = id)
            items.value = items.value.filterNot { it.id == id } + saved
            return id
        }

        override suspend fun update(bean: CoffeeBeanEntity) {
            items.value = items.value.map { if (it.id == bean.id) bean else it }
        }

        override suspend fun delete(bean: CoffeeBeanEntity) {
            items.value = items.value.filterNot { it.id == bean.id }
        }

        override suspend fun softDelete(id: Long, updatedAt: Long) {
            items.value = items.value.map { if (it.id == id) it.copy(isDeleted = true, updatedAt = updatedAt) else it }
        }

        override suspend fun hardDeleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun resetSyncMetadata() {
            items.value = items.value.map { it.copy(lastSyncedAt = null, lastSyncedHash = null) }
        }
    }

    private class FakeBrewEntryDao : BrewEntryDao {
        private val items = MutableStateFlow<List<BrewEntryEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAllBrews(): Flow<List<BrewEntryEntity>> =
            items.map { list -> list.filter { !it.isDeleted } }

        override suspend fun getAllBrewsIncludingDeleted(): List<BrewEntryEntity> = items.value

        override suspend fun getBySyncUuid(syncUuid: String): BrewEntryEntity? =
            items.value.firstOrNull { it.syncUuid == syncUuid }

        override suspend fun getByMeticulousShotId(shotId: String): BrewEntryEntity? =
            items.value.firstOrNull { it.meticulousShotId == shotId && !it.isDeleted }

        override suspend fun getAllMeticulousShotIds(): List<String> =
            items.value.filter { !it.isDeleted }.mapNotNull { it.meticulousShotId }

        override fun observePendingBrewSyncCount(): Flow<Int> = items.map { 0 }

        override suspend fun getLatestBrewForBean(beanId: Long): BrewEntryEntity? =
            items.value.filter { it.coffeeBeanId == beanId && !it.isDeleted }.maxByOrNull { it.createdAt }

        override suspend fun getDialedInBrewForBean(beanId: Long): BrewEntryEntity? =
            items.value.filter { it.coffeeBeanId == beanId && it.isDialedIn && !it.isDeleted }.maxByOrNull { it.createdAt }

        override suspend fun insert(entry: BrewEntryEntity): Long {
            val id = if (entry.id == 0L) nextId++ else {
                nextId = maxOf(nextId, entry.id + 1)
                entry.id
            }
            val saved = entry.copy(id = id)
            items.value = items.value.filterNot { it.id == id } + saved
            return id
        }

        override suspend fun update(entry: BrewEntryEntity) {
            items.value = items.value.map { if (it.id == entry.id) entry else it }
        }

        override suspend fun delete(entry: BrewEntryEntity) {
            items.value = items.value.filterNot { it.id == entry.id }
        }

        override suspend fun softDelete(id: Long, updatedAt: Long) {
            items.value = items.value.map { if (it.id == id) it.copy(isDeleted = true, updatedAt = updatedAt) else it }
        }

        override suspend fun hardDeleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun setFavorite(id: Long, favorite: Boolean, updatedAt: Long) {
            items.value = items.value.map { if (it.id == id) it.copy(isFavorite = favorite, updatedAt = updatedAt) else it }
        }

        override suspend fun setDialedIn(id: Long, dialedIn: Boolean, updatedAt: Long) {
            items.value = items.value.map { if (it.id == id) it.copy(isDialedIn = dialedIn, updatedAt = updatedAt) else it }
        }

        override suspend fun resetSyncMetadata() {
            items.value = items.value.map { it.copy(lastSyncedAt = null, lastSyncedHash = null) }
        }
    }
}
