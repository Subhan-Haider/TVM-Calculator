package apps.subhanh.com.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import apps.subhanh.com.ui.components.TvmConfirmDialog
import apps.subhanh.com.ui.components.TvmDialogPrimaryButton
import apps.subhanh.com.ui.components.TvmDialogSecondaryButton
import apps.subhanh.com.ui.components.TvmDialogShell
import apps.subhanh.com.ui.components.TvmDialogTone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.data.CalculationExporter
import apps.subhanh.com.data.CalculationRecordEntity
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.ui.HistoryFilter
import apps.subhanh.com.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    records: List<CalculationRecordEntity>,
    searchQuery: String,
    filter: HistoryFilter,
    activeExam: ActiveExamSession?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onReopen: (CalculationRecordEntity) -> Unit,
    onShareRecord: (CalculationRecordEntity) -> Unit,
    onRename: (Long, String) -> Unit,
    onDuplicate: (CalculationRecordEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeExam?.isActive == true) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("history_exam_locked_view"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "History Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("Calculation History Locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Saved calculations, exporting, and sharing are disabled during an active Exam Mode session.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val context = LocalContext.current
    var inspectingRecord by remember { mutableStateOf<CalculationRecordEntity?>(null) }
    var renamingRecord by remember { mutableStateOf<CalculationRecordEntity?>(null) }
    var deletingRecord by remember { mutableStateOf<CalculationRecordEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            CalculationExporter.writeCsvToUri(context, uri, records)
                .onSuccess { onNotify("Exported ${records.size} calculations to CSV.") }
                .onFailure { onNotify("CSV export failed: ${it.message}") }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            CalculationExporter.writePdfToUri(context, uri, records)
                .onSuccess { onNotify("Exported ${records.size} calculations to PDF.") }
                .onFailure { onNotify("PDF export failed: ${it.message}") }
        }
    }

    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { onFilterChange(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("history_filter_${option.name.lowercase()}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val countLabel = when (filter) {
                HistoryFilter.ALL -> "${records.size} calculation${if (records.size == 1) "" else "s"}"
                HistoryFilter.SAVED -> "${records.size} saved calculation${if (records.size == 1) "" else "s"}"
                HistoryFilter.AUTO_HISTORY -> "${records.size} history item${if (records.size == 1) "" else "s"}"
            }
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (records.isNotEmpty()) {
                IconButton(onClick = { showClearConfirm = true }, modifier = Modifier.testTag("clear_history_button")) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear all history", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search calculations by title or result...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("history_search_input")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { csvLauncher.launch("tvm_pro_history.csv") },
                enabled = records.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("export_csv_button")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV")
            }
            OutlinedButton(
                onClick = { pdfLauncher.launch("tvm_pro_history.pdf") },
                enabled = records.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("export_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export PDF")
            }
        }

        if (records.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text("No saved calculations yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Compute any TVM Calculatorblem outside Exam Mode to save it locally here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectingRecord = record }
                            .testTag("history_item_${record.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = record.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (record.isSaved) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Saved",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = dateFmt.format(Date(record.updatedAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = record.summaryResult,
                                fontFamily = MonoFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = record.detailsText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { onShareRecord(record) },
                                    modifier = Modifier.size(38.dp).testTag("share_record_${record.id}")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share calculation", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        renamingRecord = record
                                        renameText = record.title
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDuplicate(record) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { deletingRecord = record },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingRecord?.let { rec ->
        TvmDialogShell(
            title = "Rename Calculation",
            subtitle = "Update the display title for this record",
            icon = Icons.Default.Edit,
            tone = TvmDialogTone.PRIMARY,
            onDismiss = { renamingRecord = null },
            maxWidthCap = 420.dp,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            actions = {
                TvmDialogSecondaryButton(
                    label = "Cancel",
                    onClick = { renamingRecord = null }
                )
                TvmDialogPrimaryButton(
                    label = "Save",
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRename(rec.id, renameText.trim())
                        }
                        renamingRecord = null
                    }
                )
            }
        ) {
            OutlinedTextField(
                value = renameText,
                onValueChange = { renameText = it.take(80) },
                label = { Text("Calculation Title") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    inspectingRecord?.let { rec ->
        val timingLabel = PaymentTiming.entries.find { it.name == rec.paymentTiming }?.displayName ?: rec.paymentTiming
        TvmDialogShell(
            title = rec.title,
            subtitle = dateFmt.format(Date(rec.updatedAt)),
            icon = Icons.Default.Calculate,
            tone = TvmDialogTone.SECONDARY,
            showCloseButton = true,
            onDismiss = { inspectingRecord = null },
            maxWidthCap = 460.dp,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            contentTestTag = "calculation_details_dialog",
            actions = {
                TvmDialogSecondaryButton(
                    label = "Close",
                    onClick = { inspectingRecord = null }
                )
                TvmDialogPrimaryButton(
                    label = "Open in Calculator",
                    testTag = "details_open_button",
                    onClick = {
                        inspectingRecord = null
                        onReopen(rec)
                    }
                )
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = rec.summaryResult,
                        fontFamily = MonoFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailValueRow("Present Value (PV)", NumberFormatter.format(rec.pv, 2))
                        DetailValueRow("Payments (PMT)", NumberFormatter.format(rec.pmt, 2))
                        DetailValueRow("Future Value (FV)", NumberFormatter.format(rec.fv, 2))
                        DetailValueRow("Interest Rate (%)", "${NumberFormatter.format(rec.iy, 4)}%")
                        DetailValueRow("Periods (N)", NumberFormatter.format(rec.n, 2))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        DetailValueRow("Payment Mode", timingLabel)
                    }
                }

                if (rec.detailsText.isNotBlank()) {
                    Text(
                        text = rec.detailsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }

                OutlinedButton(
                    onClick = { onShareRecord(rec) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("details_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share Calculation")
                }
            }
        }
    }

    deletingRecord?.let { rec ->
        TvmConfirmDialog(
            title = "Delete Calculation?",
            message = "This permanently removes \"${rec.title}\" from local storage.",
            confirmLabel = "Delete",
            isDestructive = true,
            icon = Icons.Default.DeleteOutline,
            confirmTag = "confirm_delete_record_btn",
            onConfirm = { onDelete(rec.id) },
            onDismiss = { deletingRecord = null }
        )
    }

    if (showClearConfirm) {
        TvmConfirmDialog(
            title = "Clear All Calculation History?",
            message = "This permanently deletes all locally saved TVM calculations and history entries.",
            confirmLabel = "Clear All",
            isDestructive = true,
            icon = Icons.Default.DeleteSweep,
            confirmTag = "confirm_clear_all_history_btn",
            onConfirm = onClearAll,
            onDismiss = { showClearConfirm = false }
        )
    }
}

@Composable
private fun DetailValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontFamily = MonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
