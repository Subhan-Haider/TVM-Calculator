package apps.subhanh.com.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.data.UserSettings
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.TvmSolveResult
import apps.subhanh.com.ui.components.InterestAccumulationChart
import apps.subhanh.com.ui.components.TvmDialogPrimaryButton
import apps.subhanh.com.ui.components.TvmDialogSecondaryButton
import apps.subhanh.com.ui.components.TvmDialogShell
import apps.subhanh.com.ui.components.TvmDialogTone
import apps.subhanh.com.ui.theme.MonoFontFamily

@Composable
fun SaveCalculationDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onConfirmSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    TvmDialogShell(
        title = "Save Calculation",
        subtitle = "Store this calculation locally for quick access",
        icon = Icons.Default.BookmarkAdd,
        tone = TvmDialogTone.SECONDARY,
        onDismiss = onDismiss,
        maxWidthCap = 420.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        actions = {
            TvmDialogSecondaryButton(label = "Cancel", onClick = onDismiss)
            TvmDialogPrimaryButton(
                label = "Save",
                testTag = "confirm_save_button",
                onClick = {
                    onConfirmSave(name)
                    onDismiss()
                }
            )
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = { Text("Calculation Name") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_name_input")
        )
    }
}

@Composable
fun AmortizationScheduleScreen(
    result: TvmSolveResult,
    settings: UserSettings,
    decimals: Int,
    allowCharts: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        when (result) {
            is TvmSolveResult.Failure -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Amortization Schedule Unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = result.error.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Button(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("amortization_back_button")
                    ) {
                        Text("Back to Calculator")
                    }
                }
            }

            is TvmSolveResult.Success -> {
                if (result.schedule.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Amortization Schedule Available", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Enter a valid number of periods between 1 and 12,000 with loan or annuity values to generate a payment schedule.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onBack,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("amortization_back_button")
                        ) {
                            Text("Back to Calculator")
                        }
                    }
                    return
                }

                val style = settings.numberFormatStyle
                val f = { v: Double -> NumberFormatter.format(v, decimals.coerceAtMost(4), style) }

                // Summary Strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SummaryStat("Periods", "${result.schedule.size}")
                        SummaryStat("Total Paid", f(result.totalPayments))
                        SummaryStat("Total Interest", f(result.totalInterest))
                        SummaryStat("EAR", NumberFormatter.formatPercent(result.effectiveAnnualRate * 100.0, 2, style))
                    }
                }

                if (allowCharts && result.chartPoints.size >= 2) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        InterestAccumulationChart(
                            points = result.chartPoints,
                            decimals = decimals.coerceAtMost(2),
                            formatStyle = style,
                            primaryLegend = "Balance Trajectory",
                            secondaryLegend = "Cumulative Interest",
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Horizontally scrollable 6-column table with explicit finite width
                val hScroll = rememberScrollState()
                val tableWidth = 532.dp
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .horizontalScroll(hScroll)
                ) {
                    // Header row
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        modifier = Modifier.width(tableWidth)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            TableCell("Per", 44.dp, true, TextAlign.Start)
                            TableCell("Opening", 96.dp, true)
                            TableCell("Payment", 92.dp, true)
                            TableCell("Principal", 92.dp, true)
                            TableCell("Interest", 92.dp, true)
                            TableCell("Closing", 96.dp, true)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .width(tableWidth)
                            .weight(1f)
                            .testTag("amortization_table")
                    ) {
                        items(result.schedule, key = { it.period }) { row ->
                            Row(
                                modifier = Modifier
                                    .width(tableWidth)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TableCell("${row.period}", 44.dp, false, TextAlign.Start)
                                TableCell(f(row.beginningBalance), 96.dp, false)
                                TableCell(f(row.payment), 92.dp, false)
                                TableCell(f(row.principalChange), 92.dp, false)
                                TableCell(f(row.interest), 92.dp, false)
                                TableCell(f(row.endingBalance), 96.dp, false)
                            }
                            HorizontalDivider(
                                modifier = Modifier.width(tableWidth),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    isHeader: Boolean,
    align: TextAlign = TextAlign.End
) {
    Text(
        text = text,
        fontFamily = if (isHeader) MaterialTheme.typography.labelSmall.fontFamily else MonoFontFamily,
        fontSize = if (isHeader) 11.sp else 11.sp,
        fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier.width(width).padding(horizontal = 4.dp)
    )
}
