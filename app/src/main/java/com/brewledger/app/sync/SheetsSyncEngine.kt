package com.brewledger.app.sync

import com.brewledger.app.data.BrewEntryDao
import com.brewledger.app.data.BrewEntryEntity
import com.brewledger.app.data.CoffeeBeanDao
import com.brewledger.app.data.CoffeeBeanEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import java.time.ZoneId
import java.util.Locale

data class SyncStats(
    val pushed: Int = 0,
    val pulled: Int = 0,
    val deletedRemote: Int = 0,
    val deletedLocal: Int = 0,
    val conflictsResolvedLocal: Int = 0
) {
    fun formatSummary(): String {
        val parts = mutableListOf<String>()
        if (pushed > 0) parts += "↑$pushed pushed"
        if (pulled > 0) parts += "↓$pulled pulled"
        val totalDeleted = deletedRemote + deletedLocal
        if (totalDeleted > 0) parts += "$totalDeleted removed"
        if (conflictsResolvedLocal > 0) parts += "$conflictsResolvedLocal conflict(s) kept local"
        return if (parts.isEmpty()) "Up to date" else parts.joinToString(" • ")
    }
}

sealed class SyncOutcome {
    data class Success(val stats: SyncStats, val spreadsheetUrl: String) : SyncOutcome()
    data object Disabled : SyncOutcome()
    data object ReauthRequired : SyncOutcome()
    data object SpreadsheetMissing : SyncOutcome()
    data class RetryLater(val reason: String) : SyncOutcome()
    data class PermanentError(val reason: String) : SyncOutcome()
}

/**
 * Offline-first, 3-way hash-diff two-way sync engine between Room and Google Sheets.
 *
 * Syncs `Beans Shelf` first, then `Brew Log`, ensuring relational `coffeeBeanId` links
 * remain intact even for brews created or edited directly in Google Sheets.
 */
class SheetsSyncEngine(
    private val beanDao: CoffeeBeanDao,
    private val brewDao: BrewEntryDao,
    private val configStore: SyncConfigStore,
    private val tokenProvider: GoogleTokenProvider,
    private val sheetsApi: SheetsApi,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    private val mutex = Mutex()

    suspend fun sync(forceEvenIfDisabled: Boolean = false): SyncOutcome = mutex.withLock {
        val config = configStore.state.value
        if (!forceEvenIfDisabled && !config.isAutoSyncEnabled) {
            return SyncOutcome.Disabled
        }

        configStore.update { it.copy(syncStatus = SyncStatus.SYNCING, lastErrorMessage = null) }

        val token = when (val auth = tokenProvider.getAccessTokenSilently()) {
            is GoogleAuthResult.Authorized -> auth.accessToken
            is GoogleAuthResult.NeedsConsent -> {
                configStore.update {
                    it.copy(
                        syncStatus = SyncStatus.REAUTH_REQUIRED,
                        lastErrorMessage = "Google authorization required. Tap Reconnect to continue syncing."
                    )
                }
                return SyncOutcome.ReauthRequired
            }
            is GoogleAuthResult.Error -> {
                if (auth.isTransient) {
                    configStore.update {
                        it.copy(syncStatus = SyncStatus.OFFLINE_QUEUED, lastErrorMessage = auth.message)
                    }
                    return SyncOutcome.RetryLater(auth.message)
                } else {
                    configStore.update {
                        it.copy(syncStatus = SyncStatus.ERROR, lastErrorMessage = auth.message)
                    }
                    return SyncOutcome.PermanentError(auth.message)
                }
            }
        }

        return try {
            val now = clockMillis()

            // 1. Ensure workbook exists (auto-create & format on first sync)
            val (spreadsheetId, spreadsheetUrl, sheetIds) = ensureWorkbook(token, config)

            // 2. Read both data tabs in a single batchGet call
            val beansRange = "'${SyncRowMapper.TAB_BEANS_SHELF}'!A2:P"
            val brewsRange = "'${SyncRowMapper.TAB_BREW_LOG}'!A2:AM"
            val valuesMap = sheetsApi.batchGetValues(token, spreadsheetId, listOf(beansRange, brewsRange))
            val remoteBeanRows = valuesMap[beansRange].orEmpty()
            val remoteBrewRows = valuesMap[brewsRange].orEmpty()

            // 3. Two-way sync Beans Shelf first
            val beansSheetId = sheetIds[SyncRowMapper.TAB_BEANS_SHELF] ?: BrewWorkbookBuilder.SHEET_ID_BEANS_SHELF
            val beanStats = syncBeans(token, spreadsheetId, beansSheetId, remoteBeanRows, now)

            // 4. Two-way sync Brew Log second (with freshly synced bean lookup)
            val brewsSheetId = sheetIds[SyncRowMapper.TAB_BREW_LOG] ?: BrewWorkbookBuilder.SHEET_ID_BREW_LOG
            val brewStats = syncBrews(token, spreadsheetId, brewsSheetId, remoteBrewRows, now)

            val combined = SyncStats(
                pushed = beanStats.pushed + brewStats.pushed,
                pulled = beanStats.pulled + brewStats.pulled,
                deletedRemote = beanStats.deletedRemote + brewStats.deletedRemote,
                deletedLocal = beanStats.deletedLocal + brewStats.deletedLocal,
                conflictsResolvedLocal = beanStats.conflictsResolvedLocal + brewStats.conflictsResolvedLocal
            )

            configStore.update {
                it.copy(
                    spreadsheetId = spreadsheetId,
                    spreadsheetUrl = spreadsheetUrl,
                    lastSyncedAtMillis = now,
                    lastSyncSummary = combined.formatSummary(),
                    syncStatus = SyncStatus.IDLE,
                    lastErrorMessage = null
                )
            }
            SyncOutcome.Success(combined, spreadsheetUrl)
        } catch (e: AuthExpiredException) {
            configStore.update {
                it.copy(
                    syncStatus = SyncStatus.REAUTH_REQUIRED,
                    lastErrorMessage = e.message ?: "Google authorization expired."
                )
            }
            SyncOutcome.ReauthRequired
        } catch (e: SpreadsheetNotFoundException) {
            configStore.update {
                it.copy(
                    syncStatus = SyncStatus.SPREADSHEET_MISSING,
                    lastErrorMessage = "The linked spreadsheet was deleted or moved in Google Drive. Tap Recreate Sheet to create a new one."
                )
            }
            SyncOutcome.SpreadsheetMissing
        } catch (e: TransientSyncException) {
            configStore.update {
                it.copy(
                    syncStatus = SyncStatus.OFFLINE_QUEUED,
                    lastErrorMessage = e.message ?: "Offline — changes will sync automatically when connected."
                )
            }
            SyncOutcome.RetryLater(e.message ?: "Transient sync failure")
        } catch (e: Exception) {
            configStore.update {
                it.copy(
                    syncStatus = SyncStatus.ERROR,
                    lastErrorMessage = e.localizedMessage ?: "Unexpected sync error."
                )
            }
            SyncOutcome.PermanentError(e.localizedMessage ?: "Unexpected sync error")
        }
    }

    private suspend fun ensureWorkbook(
        token: String,
        config: SyncConfigState
    ): Triple<String, String, Map<String, Int>> {
        val existingId = config.spreadsheetId
        if (!existingId.isNullOrBlank()) {
            val meta = sheetsApi.getSpreadsheetMetadata(token, existingId)
            val url = config.spreadsheetUrl ?: "https://docs.google.com/spreadsheets/d/$existingId"
            return Triple(existingId, url, meta.sheetIdsByTitle)
        }

        val created = sheetsApi.createSpreadsheet(
            accessToken = token,
            createPayload = BrewWorkbookBuilder.buildCreateSpreadsheetPayload()
        )
        val setupRequests = BrewWorkbookBuilder.buildInitialSetupRequests(created.sheetIdsByTitle)
        sheetsApi.batchUpdate(token, created.spreadsheetId, setupRequests)

        configStore.update {
            it.copy(
                spreadsheetId = created.spreadsheetId,
                spreadsheetUrl = created.spreadsheetUrl,
                spreadsheetTitle = created.title
            )
        }
        return Triple(created.spreadsheetId, created.spreadsheetUrl, created.sheetIdsByTitle)
    }

    private data class RemoteBeanRow(
        val rowIndex0Based: Int,
        val entity: CoffeeBeanEntity,
        val hash: String,
        val hadBlankUuid: Boolean
    )

    private suspend fun syncBeans(
        token: String,
        spreadsheetId: String,
        sheetId: Int,
        remoteRows: List<List<String>>,
        now: Long
    ): SyncStats {
        val allLocalBeans = beanDao.getAllBeansIncludingDeleted()
        val allBrews = brewDao.getAllBrewsIncludingDeleted()
        val brewedBeanIds = allBrews.mapNotNull { it.coffeeBeanId }.toSet()

        val localByUuid = allLocalBeans.associateBy { it.syncUuid }

        // Parse remote rows
        val remoteByUuid = LinkedHashMap<String, RemoteBeanRow>()
        remoteRows.forEachIndexed { idx, row ->
            val rawUuid = row.getOrNull(SyncRowMapper.BEAN_COL_SYNC_ID).orEmpty().trim()
            val existing = localByUuid[rawUuid]
            val parsed = SyncRowMapper.fromBeanSheetRow(row, existing, zoneId, now) ?: return@forEachIndexed
            val hash = SyncRowMapper.computeBeanHash(parsed, zoneId)
            remoteByUuid[parsed.syncUuid] = RemoteBeanRow(
                rowIndex0Based = idx + 1, // row 0 is header
                entity = parsed,
                hash = hash,
                hadBlankUuid = rawUuid.isEmpty()
            )
        }

        // Only sync custom beans + catalog beans that are brewed, edited, deleted, or already in Sheet
        val eligibleLocalByUuid = allLocalBeans.filter { bean ->
            !bean.isSubstanceCatalog ||
                bean.lastSyncedAt != null ||
                bean.isDeleted ||
                bean.id in brewedBeanIds ||
                bean.updatedAt > bean.createdAt ||
                bean.syncUuid in remoteByUuid
        }.associateBy { it.syncUuid }

        val updateRequests = mutableListOf<JsonObject>()
        val deleteRowIndices = mutableListOf<Int>()
        val beansToAppend = mutableListOf<Pair<CoffeeBeanEntity, String>>()

        val roomInserts = mutableListOf<CoffeeBeanEntity>()
        val roomUpdates = mutableListOf<CoffeeBeanEntity>()
        val roomHardDeletes = mutableListOf<Long>()

        var pushed = 0
        var pulled = 0
        var deletedRemote = 0
        var deletedLocal = 0
        var conflicts = 0

        val allUuids = LinkedHashSet<String>().apply {
            addAll(eligibleLocalByUuid.keys)
            addAll(remoteByUuid.keys)
        }

        for (uuid in allUuids) {
            val local = eligibleLocalByUuid[uuid]
            val remote = remoteByUuid[uuid]

            when {
                local != null && local.isDeleted -> {
                    if (remote != null) {
                        deleteRowIndices += remote.rowIndex0Based
                        deletedRemote++
                    }
                    roomHardDeletes += local.id
                }

                local != null && remote == null -> {
                    val localHash = SyncRowMapper.computeBeanHash(local, zoneId)
                    if (local.lastSyncedAt != null && localHash == local.lastSyncedHash) {
                        // Removed in Google Sheets while unchanged locally -> pull delete
                        roomHardDeletes += local.id
                        deletedLocal++
                    } else {
                        beansToAppend += local to localHash
                        pushed++
                    }
                }

                local == null && remote != null -> {
                    roomInserts += remote.entity.copy(
                        lastSyncedAt = now,
                        lastSyncedHash = remote.hash
                    )
                    if (remote.hadBlankUuid) {
                        val rowNum1Based = remote.rowIndex0Based + 1
                        updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                            sheetId,
                            remote.rowIndex0Based,
                            SyncRowMapper.toBeanSheetCells(remote.entity, rowNum1Based, zoneId)
                        )
                    }
                    pulled++
                }

                local != null && remote != null -> {
                    val localHash = SyncRowMapper.computeBeanHash(local, zoneId)
                    val localChanged = local.lastSyncedHash == null || localHash != local.lastSyncedHash
                    val remoteChanged = local.lastSyncedHash != null && remote.hash != local.lastSyncedHash

                    when {
                        localHash == remote.hash -> {
                            if (local.lastSyncedAt == null || local.lastSyncedHash != localHash || local.updatedAt > local.lastSyncedAt) {
                                roomUpdates += local.copy(
                                    lastSyncedAt = maxOf(now, local.updatedAt),
                                    lastSyncedHash = localHash
                                )
                            }
                        }
                        localChanged && !remoteChanged -> {
                            val rowNum1Based = remote.rowIndex0Based + 1
                            updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                                sheetId,
                                remote.rowIndex0Based,
                                SyncRowMapper.toBeanSheetCells(local, rowNum1Based, zoneId)
                            )
                            roomUpdates += local.copy(
                                lastSyncedAt = maxOf(now, local.updatedAt),
                                lastSyncedHash = localHash
                            )
                            pushed++
                        }
                        !localChanged && remoteChanged -> {
                            roomUpdates += remote.entity.copy(
                                id = local.id,
                                lastSyncedAt = maxOf(now, remote.entity.updatedAt),
                                lastSyncedHash = remote.hash
                            )
                            pulled++
                        }
                        else -> {
                            // Simultaneous conflict: local app edit wins
                            val rowNum1Based = remote.rowIndex0Based + 1
                            updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                                sheetId,
                                remote.rowIndex0Based,
                                SyncRowMapper.toBeanSheetCells(local, rowNum1Based, zoneId)
                            )
                            roomUpdates += local.copy(
                                lastSyncedAt = maxOf(now, local.updatedAt),
                                lastSyncedHash = localHash
                            )
                            pushed++
                            conflicts++
                        }
                    }
                }
            }
        }

        // Batch Sheet mutations: updates first, then deletes (descending), then appends
        val batchRequests = mutableListOf<JsonObject>()
        batchRequests += updateRequests
        deleteRowIndices.sortedDescending().forEach { rowIdx ->
            batchRequests += BrewWorkbookBuilder.buildDeleteRowRequest(sheetId, rowIdx)
        }
        if (beansToAppend.isNotEmpty()) {
            val baseRowNumber = 2 + remoteRows.size - deleteRowIndices.size
            val appendCellRows = beansToAppend.mapIndexed { idx, (bean, _) ->
                SyncRowMapper.toBeanSheetCells(bean, baseRowNumber + idx, zoneId)
            }
            batchRequests += BrewWorkbookBuilder.buildAppendRowsRequest(sheetId, appendCellRows)
            beansToAppend.forEach { (bean, hash) ->
                roomUpdates += bean.copy(
                    lastSyncedAt = maxOf(now, bean.updatedAt),
                    lastSyncedHash = hash
                )
            }
        }

        if (batchRequests.isNotEmpty()) {
            sheetsApi.batchUpdate(token, spreadsheetId, batchRequests)
        }

        // Apply Room mutations only after remote write succeeds
        roomInserts.forEach { beanDao.insert(it) }
        roomUpdates.forEach { beanDao.update(it) }
        roomHardDeletes.forEach { beanDao.hardDeleteById(it) }

        return SyncStats(pushed, pulled, deletedRemote, deletedLocal, conflicts)
    }

    private data class RemoteBrewRow(
        val rowIndex0Based: Int,
        val entity: BrewEntryEntity,
        val hash: String,
        val hadBlankUuid: Boolean
    )

    private suspend fun syncBrews(
        token: String,
        spreadsheetId: String,
        sheetId: Int,
        remoteRows: List<List<String>>,
        now: Long
    ): SyncStats {
        val currentBeans = beanDao.getAllBeansIncludingDeleted().filter { !it.isDeleted }
        val beanById = currentBeans.associateBy { it.id }
        val beanBySyncUuid = currentBeans.associateBy { it.syncUuid }
        val beanByNameRoaster = currentBeans.associateBy {
            it.name.trim().lowercase(Locale.US) to it.roaster.trim().lowercase(Locale.US)
        }

        val allLocalBrews = brewDao.getAllBrewsIncludingDeleted()
        val localByUuid = allLocalBrews.associateBy { it.syncUuid }

        val remoteByUuid = LinkedHashMap<String, RemoteBrewRow>()
        remoteRows.forEachIndexed { idx, row ->
            val rawUuid = row.getOrNull(SyncRowMapper.BREW_COL_SYNC_ID).orEmpty().trim()
            val existing = localByUuid[rawUuid]
            val parsed = SyncRowMapper.fromBrewSheetRow(
                row = row,
                existingLocal = existing,
                beanBySyncUuid = beanBySyncUuid,
                beanByNameRoaster = beanByNameRoaster,
                zoneId = zoneId,
                nowMillis = now
            ) ?: return@forEachIndexed
            val hash = SyncRowMapper.computeBrewHash(parsed, zoneId)
            remoteByUuid[parsed.syncUuid] = RemoteBrewRow(
                rowIndex0Based = idx + 1,
                entity = parsed,
                hash = hash,
                hadBlankUuid = rawUuid.isEmpty()
            )
        }

        val updateRequests = mutableListOf<JsonObject>()
        val deleteRowIndices = mutableListOf<Int>()
        val brewsToAppend = mutableListOf<Pair<BrewEntryEntity, String>>()

        val roomInserts = mutableListOf<BrewEntryEntity>()
        val roomUpdates = mutableListOf<BrewEntryEntity>()
        val roomHardDeletes = mutableListOf<Long>()

        var pushed = 0
        var pulled = 0
        var deletedRemote = 0
        var deletedLocal = 0
        var conflicts = 0

        val allUuids = LinkedHashSet<String>().apply {
            addAll(localByUuid.keys)
            addAll(remoteByUuid.keys)
        }

        for (uuid in allUuids) {
            val local = localByUuid[uuid]
            val remote = remoteByUuid[uuid]

            when {
                local != null && local.isDeleted -> {
                    if (remote != null) {
                        deleteRowIndices += remote.rowIndex0Based
                        deletedRemote++
                    }
                    roomHardDeletes += local.id
                }

                local != null && remote == null -> {
                    val localHash = SyncRowMapper.computeBrewHash(local, zoneId)
                    if (local.lastSyncedAt != null && localHash == local.lastSyncedHash) {
                        // Deleted in Google Sheets while unchanged locally -> pull delete
                        roomHardDeletes += local.id
                        deletedLocal++
                    } else {
                        brewsToAppend += local to localHash
                        pushed++
                    }
                }

                local == null && remote != null -> {
                    roomInserts += remote.entity.copy(
                        lastSyncedAt = maxOf(now, remote.entity.updatedAt),
                        lastSyncedHash = remote.hash
                    )
                    if (remote.hadBlankUuid) {
                        val rowNum1Based = remote.rowIndex0Based + 1
                        val beanSyncId = remote.entity.coffeeBeanId?.let { beanById[it]?.syncUuid }.orEmpty()
                        updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                            sheetId,
                            remote.rowIndex0Based,
                            SyncRowMapper.toBrewSheetCells(remote.entity, rowNum1Based, beanSyncId, zoneId)
                        )
                    }
                    pulled++
                }

                local != null && remote != null -> {
                    val localHash = SyncRowMapper.computeBrewHash(local, zoneId)
                    val localChanged = local.lastSyncedHash == null || localHash != local.lastSyncedHash
                    val remoteChanged = local.lastSyncedHash != null && remote.hash != local.lastSyncedHash

                    when {
                        localHash == remote.hash -> {
                            if (local.lastSyncedAt == null || local.lastSyncedHash != localHash || local.updatedAt > local.lastSyncedAt) {
                                roomUpdates += local.copy(
                                    lastSyncedAt = maxOf(now, local.updatedAt),
                                    lastSyncedHash = localHash
                                )
                            }
                        }
                        localChanged && !remoteChanged -> {
                            val rowNum1Based = remote.rowIndex0Based + 1
                            val beanSyncId = local.coffeeBeanId?.let { beanById[it]?.syncUuid }.orEmpty()
                            updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                                sheetId,
                                remote.rowIndex0Based,
                                SyncRowMapper.toBrewSheetCells(local, rowNum1Based, beanSyncId, zoneId)
                            )
                            roomUpdates += local.copy(
                                lastSyncedAt = maxOf(now, local.updatedAt),
                                lastSyncedHash = localHash
                            )
                            pushed++
                        }
                        !localChanged && remoteChanged -> {
                            roomUpdates += remote.entity.copy(
                                id = local.id,
                                lastSyncedAt = maxOf(now, remote.entity.updatedAt),
                                lastSyncedHash = remote.hash
                            )
                            pulled++
                        }
                        else -> {
                            // Simultaneous conflict: local app edit wins
                            val rowNum1Based = remote.rowIndex0Based + 1
                            val beanSyncId = local.coffeeBeanId?.let { beanById[it]?.syncUuid }.orEmpty()
                            updateRequests += BrewWorkbookBuilder.buildUpdateRowRequest(
                                sheetId,
                                remote.rowIndex0Based,
                                SyncRowMapper.toBrewSheetCells(local, rowNum1Based, beanSyncId, zoneId)
                            )
                            roomUpdates += local.copy(
                                lastSyncedAt = maxOf(now, local.updatedAt),
                                lastSyncedHash = localHash
                            )
                            pushed++
                            conflicts++
                        }
                    }
                }
            }
        }

        val batchRequests = mutableListOf<JsonObject>()
        batchRequests += updateRequests
        deleteRowIndices.sortedDescending().forEach { rowIdx ->
            batchRequests += BrewWorkbookBuilder.buildDeleteRowRequest(sheetId, rowIdx)
        }
        if (brewsToAppend.isNotEmpty()) {
            val baseRowNumber = 2 + remoteRows.size - deleteRowIndices.size
            val appendCellRows = brewsToAppend.mapIndexed { idx, (brew, _) ->
                val beanSyncId = brew.coffeeBeanId?.let { beanById[it]?.syncUuid }.orEmpty()
                SyncRowMapper.toBrewSheetCells(brew, baseRowNumber + idx, beanSyncId, zoneId)
            }
            batchRequests += BrewWorkbookBuilder.buildAppendRowsRequest(sheetId, appendCellRows)
            brewsToAppend.forEach { (brew, hash) ->
                roomUpdates += brew.copy(
                    lastSyncedAt = maxOf(now, brew.updatedAt),
                    lastSyncedHash = hash
                )
            }
        }

        if (batchRequests.isNotEmpty()) {
            sheetsApi.batchUpdate(token, spreadsheetId, batchRequests)
        }

        roomInserts.forEach { brewDao.insert(it) }
        roomUpdates.forEach { brewDao.update(it) }
        roomHardDeletes.forEach { brewDao.hardDeleteById(it) }

        return SyncStats(pushed, pulled, deletedRemote, deletedLocal, conflicts)
    }
}
