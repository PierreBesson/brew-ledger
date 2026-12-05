package com.brewledger.app.sync

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewWorkbookBuilderTest {

    @Test
    fun createSpreadsheetPayload_definesAllFourStyledTabs() {
        val payload = BrewWorkbookBuilder.buildCreateSpreadsheetPayload()
        val title = payload["properties"]!!.jsonObject["title"]!!.jsonPrimitive.content
        assertEquals(BrewWorkbookBuilder.DEFAULT_TITLE, title)

        val sheets = payload["sheets"]!!.jsonArray
        assertEquals(4, sheets.size)

        val tabTitles = sheets.map {
            it.jsonObject["properties"]!!.jsonObject["title"]!!.jsonPrimitive.content
        }
        assertEquals(
            listOf(
                SyncRowMapper.TAB_DASHBOARD,
                SyncRowMapper.TAB_EXPLORER,
                SyncRowMapper.TAB_BREW_LOG,
                SyncRowMapper.TAB_BEANS_SHELF
            ),
            tabTitles
        )
    }

    @Test
    fun initialSetupRequests_includeChartsFiltersBandingConditionalFormattingAndValidation() {
        val sheetIds = mapOf(
            SyncRowMapper.TAB_DASHBOARD to BrewWorkbookBuilder.SHEET_ID_DASHBOARD,
            SyncRowMapper.TAB_EXPLORER to BrewWorkbookBuilder.SHEET_ID_EXPLORER,
            SyncRowMapper.TAB_BREW_LOG to BrewWorkbookBuilder.SHEET_ID_BREW_LOG,
            SyncRowMapper.TAB_BEANS_SHELF to BrewWorkbookBuilder.SHEET_ID_BEANS_SHELF
        )

        val requests = BrewWorkbookBuilder.buildInitialSetupRequests(sheetIds)
        val keys = requests.flatMap { it.keys }

        assertEquals(2, keys.count { it == "addChart" })
        assertEquals(2, keys.count { it == "setBasicFilter" })
        assertEquals(2, keys.count { it == "addBanding" })
        assertTrue("Expected conditional formatting rules", keys.count { it == "addConditionalFormatRule" } >= 10)
        assertEquals(1, keys.count { it == "setDataValidation" })

        val serialized = requests.joinToString("\n") { it.toString() }
        assertTrue(serialized.contains("BrewLog — Coffee Dial-In Dashboard"))
        assertTrue(serialized.contains("Dial-In Explorer"))
        assertTrue(serialized.contains("QUERY('Brew Log'"))
    }
}
