package com.apexstudio.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.amimport.AmProjectImporter

/**
 * Honest, plain-language account of an import: what came in, what was
 * matched approximately, and what was left out — with counts and
 * names, so nobody is misled about what the new project contains.
 * Long lists are capped on screen with the remaining count stated.
 */
@Composable
internal fun AmImportReportDialog(
    projectName: String,
    report: AmProjectImporter.ImportReport,
    onOpenProject: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Project brought in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "'$projectName' was saved as a new project. " +
                        "Nothing you already had was changed."
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        ReportSectionTitle(
                            "Brought in (${report.importedCount})"
                        )
                    }
                    items(report.imported.take(MAX_SHOWN)) { entry ->
                        Text("• $entry", style = MaterialTheme.typography.bodySmall)
                    }
                    if (report.importedCount > MAX_SHOWN) {
                        item {
                            Text(
                                "• …and ${report.importedCount - MAX_SHOWN} more",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (report.approximatedCount > 0) {
                        item {
                            ReportSectionTitle(
                                "Matched approximately (${report.approximatedCount})"
                            )
                        }
                        items(report.approximated.take(MAX_SHOWN)) { entry ->
                            Text("• $entry", style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.approximatedCount > MAX_SHOWN) {
                            item {
                                Text(
                                    "• …and ${report.approximatedCount - MAX_SHOWN} more",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    if (report.skippedCount > 0) {
                        item {
                            ReportSectionTitle("Left out (${report.skippedCount})")
                        }
                        items(report.skipped.take(MAX_SHOWN)) { entry ->
                            Text("• $entry", style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.skippedCount > MAX_SHOWN) {
                            item {
                                Text(
                                    "• …and ${report.skippedCount - MAX_SHOWN} more",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenProject) { Text("Open project") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun ReportSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp)
    )
}

private const val MAX_SHOWN = 40
