package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DatasetImportHistory
import com.example.data.model.VehicleDatasetBackup
import com.example.data.util.ImportValidationReport
import com.example.data.util.ReconciliationReport
import com.example.data.util.ReplacementCompletionReport
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTimestamp(millis: Long): String {
    return try {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(millis))
    } catch (_: Exception) {
        millis.toString()
    }
}

/**
 * Displays the complete Pre-Import Validation & Staging Report before replacing active data.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportValidationReportCard(
    report: ImportValidationReport,
    isProcessing: Boolean,
    onValidateClick: () -> Unit,
    onBackupClick: () -> Unit,
    onReplaceConfirmClick: () -> Unit
) {
    var showConfirmReplaceDialog by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (report.isReadyForReplacement) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_validation_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (report.isReadyForReplacement) Icons.Default.VerifiedUser else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (report.isReadyForReplacement) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Pre-Import Validation Report",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Source: ${report.sourceFileName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (report.isReadyForReplacement) SuccessGreen.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (report.isReadyForReplacement) "READY" else "BLOCKED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (report.isReadyForReplacement) SuccessGreen else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (report.blockingErrors.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Replacement Stopped — Blocking Issues:",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        report.blockingErrors.forEach { err ->
                            Text(
                                text = "• $err",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Key Counts Grid
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricChip("Extracted", "${report.totalExtracted}")
                MetricChip("Validated", "${report.validatedCompleteCount}")
                MetricChip("Manual Review", "${report.manualReviewRecords.size}")
                MetricChip("Incomplete", "${report.incompleteRecords.size}")
                MetricChip("Blank/NA Contact", "${report.blankOrNaContactCount}")
                MetricChip("Multi-Vehicle", "${report.multiVehicleRecordsCount}")
                MetricChip("Dup Vehicles", "${report.duplicateVehicleTokens.size}")
                MetricChip("Dup Emp Nos", "${report.duplicateTeamMemberNumbers.size}")
                MetricChip("Empty Rows Skipped", "${report.emptyRowsSkipped}")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Text(
                text = "Coverage: ${report.pageCoverageSummary}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Six PDF Blocks: ${report.blockCountsSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Vehicle Categories: ${report.categoryCountsSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Leading Zeros Preserved: ${report.leadingZeroVehicleCount} vehicles, ${report.leadingZeroMemberNoCount} employee IDs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Records Requiring Manual Review (e.g. Page 152, Page 150, etc.)
            if (report.manualReviewRecords.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Records Flagged for Manual Verification (${report.manualReviewRecords.size}):",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        report.manualReviewRecords.take(12).forEach { rec ->
                            Text(
                                text = "• Page ${rec.pageNumber} [${rec.vehicleCategory.ifBlank { "VEH" }}] ${rec.rawVehicleNumber} (${rec.teamMemberName.ifBlank { "No Name" }}): ${rec.reviewNotes}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Action Buttons: Validate, Backup Existing, Safe Replace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onValidateClick,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("validate_staged_records_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Validate", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onBackupClick,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("backup_existing_data_button")
                ) {
                    Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Backup Now", fontSize = 12.sp)
                }
            }

            Button(
                onClick = { showConfirmReplaceDialog = true },
                enabled = !isProcessing && report.isReadyForReplacement,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("replace_existing_dataset_button")
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "BACKUP & REPLACE ALL MASTER DATA (${report.totalExtracted})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (showConfirmReplaceDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmReplaceDialog = false },
            title = { Text("Replace Master Vehicle Dataset?") },
            text = {
                Text(
                    "This will:\n" +
                        "1. Create & verify a restorable backup of all current vehicle records.\n" +
                        "2. Safely delete old vehicle master records in an atomic transaction.\n" +
                        "3. Import all ${report.totalExtracted} validated records from '${report.sourceFileName}'.\n" +
                        "4. Verify every imported record (automatic rollback on any error).\n\n" +
                        "Login accounts, permissions, Bus Routes, Help Desk, AI Assistant, and Theme preferences will NOT be modified."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmReplaceDialog = false
                        onReplaceConfirmClick()
                    },
                    modifier = Modifier.testTag("confirm_replace_dataset_button")
                ) {
                    Text("Confirm Safe Replace")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmReplaceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ReplacementCompletionReportCard(report: ReplacementCompletionReport) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SuccessGreen.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("replacement_completion_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Final Import Completion Report",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = SuccessGreen
                )
            }
            Text("• Source PDF: ${report.sourceFileName}", style = MaterialTheme.typography.bodySmall)
            Text("• Completed At: ${formatTimestamp(report.completedAt)}", style = MaterialTheme.typography.bodySmall)
            Text("• Extracted: ${report.extractedCount} | Imported: ${report.importedCount} | Verified: ${report.verifiedCount}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
            Text("• Incomplete Core Rows: ${report.incompleteCount} | Manual Review Flagged: ${report.reviewRequiredCount} | Empty Skipped: ${report.skippedCount}", style = MaterialTheme.typography.bodySmall)
            Text("• Preserved Duplicates: ${report.duplicateVehicleCount} vehicle tokens, ${report.duplicateMemberCount} emp IDs", style = MaterialTheme.typography.bodySmall)
            Text("• Blocks: ${report.blockCountsSummary}", style = MaterialTheme.typography.bodySmall)
            Text("• Categories: ${report.categoryCountsSummary} (${report.pageCoverage})", style = MaterialTheme.typography.bodySmall)
            if (report.backupId != null) {
                Text(
                    text = "• Previous Dataset Backup: #${report.backupId} (${report.previousRecordCount} records preserved & restorable)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun BackupsAndHistorySection(
    backups: List<VehicleDatasetBackup>,
    history: List<DatasetImportHistory>,
    isProcessing: Boolean,
    onCreateBackupClick: () -> Unit,
    onRestoreBackupClick: (Long) -> Unit
) {
    var pendingRestoreBackup by remember { mutableStateOf<VehicleDatasetBackup?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Backups & Restore Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backups_section_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Backups & Restore Previous Dataset",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = onCreateBackupClick,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("create_manual_backup_button")
                    ) {
                        Text("Create Backup")
                    }
                }

                if (backups.isEmpty()) {
                    Text(
                        text = "No backups stored yet. A verified backup is created automatically before every replacement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    backups.take(5).forEach { backup ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Backup #${backup.id} • ${backup.recordCount} records",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = backup.sourceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatTimestamp(backup.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { pendingRestoreBackup = backup },
                                    enabled = !isProcessing,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("restore_backup_${backup.id}")
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Restore", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Import History Audit Log Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_history_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Import History (${history.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (history.isEmpty()) {
                    Text(
                        text = "No import history entries recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    history.take(8).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.sourceFileName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (entry.status == "COMPLETED") SuccessGreen.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = "${entry.operationType} • ${entry.status}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                            color = if (entry.status == "COMPLETED") SuccessGreen else MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = formatTimestamp(entry.importedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Extracted: ${entry.totalExtracted} • Imported: ${entry.totalImported} • Verified: ${entry.verifiedCount} • Review: ${entry.reviewRequiredCount} • Skipped: ${entry.skippedCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entry.categoryCountsSummary.isNotBlank()) {
                                    Text(
                                        text = "${entry.categoryCountsSummary} (${entry.pageCoverage})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRestoreBackup?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingRestoreBackup = null },
            title = { Text("Restore Backup #${backup.id}?") },
            text = {
                Text(
                    "Restore ${backup.recordCount} vehicle records saved on ${formatTimestamp(backup.createdAt)}? " +
                        "This replaces the active vehicle master dataset inside a verified transaction."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = backup.id
                        pendingRestoreBackup = null
                        onRestoreBackupClick(id)
                    }
                ) {
                    Text("Restore Dataset")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreBackup = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReconciliationReportCard(report: ReconciliationReport) {
    var expandedDetails by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reconciliation_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.CompareArrows,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Old vs New PDF Reconciliation Report",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Old: ${report.oldTotalCount} → New: ${report.newTotalCount} → Reconciled: ${report.reconciledTotalCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = { expandedDetails = !expandedDetails },
                    modifier = Modifier.testTag("toggle_reconciliation_details_button")
                ) {
                    Text(if (expandedDetails) "Hide" else "Details", fontSize = 12.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expandedDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expandedDetails) "Collapse details" else "Expand details",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricChip("In Both PDFs", "${report.matchedEmployees.size}")
                MetricChip("New Employees", "${report.newlyAddedEmployees.size}")
                MetricChip("Added Vehicles", "${report.newlyAddedVehicles.size}")
                MetricChip("Multi-Vehicle", "${report.multiVehicleEmployees.size}")
                MetricChip("Changed Veh", "${report.changedVehicleAssignments.size}")
                MetricChip("Moved Pg/Cat", "${report.changedPageOrCategoryAssignments.size}")
                MetricChip("Removed/Missing", "${report.missingOrRemovedAssignments.size}")
                MetricChip("Conflicts", "${report.conflictingRecords.size}")
                MetricChip("Review Flagged", "${report.manualReviewRecords.size}")
            }

            AnimatedVisibility(visible = expandedDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    if (report.newlyAddedEmployees.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Newly Added Employees (${report.newlyAddedEmployees.size})",
                            lines = report.newlyAddedEmployees.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] #${it.teamMemberNumber.ifBlank { "-" }} ${it.teamMemberName} — ${it.newVehicleNumber} (${it.department})"
                            }
                        )
                    }
                    if (report.newlyAddedVehicles.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Newly Added Vehicles (${report.newlyAddedVehicles.size})",
                            lines = report.newlyAddedVehicles.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] #${it.teamMemberNumber} ${it.teamMemberName}: ${it.summary}"
                            }
                        )
                    }
                    if (report.changedVehicleAssignments.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Changed Vehicle Assignments (${report.changedVehicleAssignments.size})",
                            lines = report.changedVehicleAssignments.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] #${it.teamMemberNumber} ${it.teamMemberName}: ${it.oldVehicleNumber} → ${it.newVehicleNumber}"
                            }
                        )
                    }
                    if (report.changedPageOrCategoryAssignments.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Changed Page / VEH Category (${report.changedPageOrCategoryAssignments.size})",
                            lines = report.changedPageOrCategoryAssignments.take(15).map {
                                "• #${it.teamMemberNumber} ${it.teamMemberName}: ${it.summary}"
                            }
                        )
                    }
                    if (report.missingOrRemovedAssignments.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Removed / Potentially Missing (${report.missingOrRemovedAssignments.size})",
                            lines = report.missingOrRemovedAssignments.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] ${it.summary}"
                            }
                        )
                    }
                    if (report.conflictingRecords.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Conflicting Information (${report.conflictingRecords.size})",
                            lines = report.conflictingRecords.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] #${it.teamMemberNumber}: ${it.reason}"
                            }
                        )
                    }
                    if (report.manualReviewRecords.isNotEmpty()) {
                        ReconciliationBucketList(
                            title = "Manual Verification Required (${report.manualReviewRecords.size})",
                            lines = report.manualReviewRecords.take(15).map {
                                "• P${it.pageNumber} [${it.vehicleCategory}] ${it.rawVehicleNumber} (${it.teamMemberName.ifBlank { "No Name" }}): ${it.reviewNotes}"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReconciliationBucketList(title: String, lines: List<String>) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label: ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
