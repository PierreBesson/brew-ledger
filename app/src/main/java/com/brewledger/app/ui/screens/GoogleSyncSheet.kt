package com.brewledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brewledger.app.sync.SyncConfigState
import com.brewledger.app.sync.SyncStatus
import com.brewledger.app.ui.theme.DialedInGreen
import com.brewledger.app.ui.theme.ExtractionOverColor
import com.brewledger.app.ui.theme.ExtractionUnderColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleSyncSheet(
    syncConfig: SyncConfigState,
    pendingSyncCount: Int,
    onDismiss: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onReconnect: () -> Unit,
    onRecreateSpreadsheet: () -> Unit,
    onOpenSpreadsheet: (String) -> Unit,
    onDisconnect: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSyncing = syncConfig.syncStatus == SyncStatus.SYNCING

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = "Google Sheets Sync",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Optional two-way offline-first backup & dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SyncStatusPill(syncConfig = syncConfig, pendingCount = pendingSyncCount)
            }

            // Auto-Sync Opt-In Toggle Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Auto-Sync to Google Sheets",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (syncConfig.isAutoSyncEnabled) {
                                "Automatically syncs brews & beans when online and queues changes offline."
                            } else {
                                "Off by default. Enable to auto-create your BrewLog Dashboard spreadsheet."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = syncConfig.isAutoSyncEnabled,
                        enabled = !isSyncing,
                        onCheckedChange = onToggleAutoSync
                    )
                }
            }

            // Re-auth or Missing Spreadsheet warning banners
            if (syncConfig.syncStatus == SyncStatus.REAUTH_REQUIRED) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ExtractionOverColor)
                            Text(
                                text = "Google authorization needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = syncConfig.lastErrorMessage
                                ?: "Please reconnect your Google account to resume syncing.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = onReconnect) {
                            Text("Reconnect Google Account")
                        }
                    }
                }
            } else if (syncConfig.syncStatus == SyncStatus.SPREADSHEET_MISSING) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Spreadsheet not found in Google Drive",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "The previously linked workbook was deleted or moved. Create a fresh formatted workbook and push your local BrewLog history.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = onRecreateSpreadsheet, enabled = !isSyncing) {
                            Text("Recreate BrewLog Spreadsheet")
                        }
                    }
                }
            } else if (!syncConfig.lastErrorMessage.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = ExtractionUnderColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = syncConfig.lastErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Connected Spreadsheet & Sync Actions
            if (syncConfig.isAutoSyncEnabled || syncConfig.spreadsheetId != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = syncConfig.spreadsheetTitle ?: "BrewLog — Coffee Dial-In Ledger",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        val lastSyncLabel = syncConfig.lastSyncedAtMillis?.let { ts ->
                            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                            "Last synced ${fmt.format(Date(ts))}" +
                                (syncConfig.lastSyncSummary?.let { "  •  $it" }.orEmpty())
                        } ?: "Not synced yet"

                        Text(
                            text = lastSyncLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (pendingSyncCount > 0 && syncConfig.isAutoSyncEnabled) {
                            Text(
                                text = "$pendingSyncCount local change(s) queued — will sync automatically when online",
                                style = MaterialTheme.typography.labelMedium,
                                color = ExtractionUnderColor,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing && syncConfig.isAutoSyncEnabled,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Syncing…")
                                } else {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                            }

                            val url = syncConfig.spreadsheetUrl
                            if (!url.isNullOrBlank()) {
                                FilledTonalButton(
                                    onClick = { onOpenSpreadsheet(url) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Sheet")
                                }
                            }
                        }
                    }
                }
            }

            // Security & Workbook Info Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = DialedInGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Private & Offline-First by Design",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "• Least-privilege access (drive.file): BrewLog can only touch the spreadsheet it creates — never your other Google Drive files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• Works offline: Shots logged offline save locally right away and sync automatically once you reconnect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• 4-tab workbook: Dashboard (KPIs & charts), Dial-In Explorer (per-bean dropdown), Brew Log, and Beans Shelf with two-way sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (syncConfig.isAutoSyncEnabled || syncConfig.spreadsheetId != null) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDisconnect, enabled = !isSyncing) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect Google Sheets")
                    }
                    OutlinedButton(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SyncStatusPill(
    syncConfig: SyncConfigState,
    pendingCount: Int
) {
    val (label, icon, tint) = when {
        !syncConfig.isAutoSyncEnabled -> Triple("Off", Icons.Filled.CloudOff, MaterialTheme.colorScheme.onSurfaceVariant)
        syncConfig.syncStatus == SyncStatus.SYNCING -> Triple("Syncing", Icons.Filled.CloudSync, MaterialTheme.colorScheme.secondary)
        syncConfig.syncStatus == SyncStatus.REAUTH_REQUIRED -> Triple("Reconnect", Icons.Filled.WarningAmber, ExtractionOverColor)
        syncConfig.syncStatus == SyncStatus.SPREADSHEET_MISSING -> Triple("Missing", Icons.Filled.WarningAmber, ExtractionOverColor)
        syncConfig.syncStatus == SyncStatus.ERROR -> Triple("Error", Icons.Filled.ErrorOutline, ExtractionOverColor)
        syncConfig.syncStatus == SyncStatus.OFFLINE_QUEUED || pendingCount > 0 ->
            Triple(if (pendingCount > 0) "$pendingCount queued" else "Queued", Icons.Filled.CloudQueue, ExtractionUnderColor)
        syncConfig.lastSyncedAtMillis != null -> Triple("Synced", Icons.Filled.CloudDone, DialedInGreen)
        else -> Triple("Ready", Icons.Filled.CheckCircle, DialedInGreen)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
