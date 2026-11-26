package apps.subhanh.com.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.engine.NumberFormatStyle
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.RateOfReturnEvaluation
import apps.subhanh.com.engine.RateOfReturnSummary
import apps.subhanh.com.engine.ReturnStatus
import apps.subhanh.com.ui.theme.LocalTvmColors
import apps.subhanh.com.ui.theme.MonoFontFamily

@Composable
fun RateOfReturnPanel(
    evaluation: RateOfReturnEvaluation,
    decimals: Int,
    formatStyle: NumberFormatStyle,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (evaluation) {
        is RateOfReturnEvaluation.Unavailable -> {
            RateOfReturnUnavailableCard(
                reason = evaluation.reason,
                modifier = modifier
            )
        }
        is RateOfReturnEvaluation.Available -> {
            RateOfReturnAvailableCard(
                summary = evaluation.summary,
                decimals = decimals,
                formatStyle = formatStyle,
                expanded = expanded,
                onToggleExpanded = onToggleExpanded,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun RateOfReturnUnavailableCard(
    reason: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("rate_of_return_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("rate_of_return_unavailable"),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Rate of Return - Not available",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                    modifier = Modifier.testTag("rate_of_return_unavailable_reason")
                )
            }
        }
    }
}

@Composable
private fun RateOfReturnAvailableCard(
    summary: RateOfReturnSummary,
    decimals: Int,
    formatStyle: NumberFormatStyle,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tvmColors = LocalTvmColors.current

    val accentColor: Color
    val badgeContainer: Color
    val badgeContent: Color
    val statusIcon = when (summary.status) {
        ReturnStatus.PROFIT -> {
            accentColor = tvmColors.positiveReturn
            badgeContainer = tvmColors.positiveReturnContainer
            badgeContent = tvmColors.onPositiveReturnContainer
            Icons.AutoMirrored.Filled.TrendingUp
        }
        ReturnStatus.LOSS -> {
            accentColor = MaterialTheme.colorScheme.error
            badgeContainer = MaterialTheme.colorScheme.errorContainer
            badgeContent = MaterialTheme.colorScheme.onErrorContainer
            Icons.AutoMirrored.Filled.TrendingDown
        }
        ReturnStatus.BREAK_EVEN -> {
            accentColor = MaterialTheme.colorScheme.onSurfaceVariant
            badgeContainer = MaterialTheme.colorScheme.surfaceVariant
            badgeContent = MaterialTheme.colorScheme.onSurfaceVariant
            Icons.AutoMirrored.Filled.TrendingFlat
        }
    }

    val formattedTotalReturn = formatSignedPercent(summary.totalReturnPercent, decimals, formatStyle)
    val formattedNetGain = formatSignedAmount(summary.netGainOrLoss, decimals, formatStyle)
    val formattedAnnualized = summary.annualizedReturnPercent?.let {
        formatSignedPercent(it, decimals, formatStyle)
    }
    val formattedEar = summary.effectiveAnnualRatePercent?.let {
        formatSignedPercent(it, decimals, formatStyle)
    }

    val compactSummary = buildString {
        append("$formattedTotalReturn total")
        if (formattedAnnualized != null) {
            append(" · $formattedAnnualized/yr")
        }
        append(" · $formattedNetGain")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("rate_of_return_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Collapsible Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("rate_of_return_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Rate of Return",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeContainer,
                            modifier = Modifier.testTag("ror_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = badgeContent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = summary.status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeContent,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (!expanded) {
                        Text(
                            text = compactSummary,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("ror_collapsed_summary")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) "Hide" else "Show",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Hide rate of return" else "Show rate of return",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Expandable Detail Breakdown
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(durationMillis = 180)) +
                    fadeIn(animationSpec = tween(durationMillis = 150)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 160)) +
                    fadeOut(animationSpec = tween(durationMillis = 120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .testTag("ror_expanded_content"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Row 1: Total Rate of Return & Net Gain / Loss
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReturnMetricTile(
                            label = "Total Return",
                            value = formattedTotalReturn,
                            valueColor = accentColor,
                            valueTag = "ror_total_return",
                            modifier = Modifier.weight(1f)
                        )
                        val netLabel = when (summary.status) {
                            ReturnStatus.PROFIT -> "Net Profit"
                            ReturnStatus.LOSS -> "Net Loss"
                            ReturnStatus.BREAK_EVEN -> "Net Profit / Loss"
                        }
                        ReturnMetricTile(
                            label = netLabel,
                            value = formattedNetGain,
                            valueColor = accentColor,
                            valueTag = "ror_net_gain",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2: Annualized Return & Effective Annual Rate (when applicable)
                    if (formattedAnnualized != null || formattedEar != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (formattedAnnualized != null) {
                                ReturnMetricTile(
                                    label = "Annualized Return",
                                    subtitle = summary.annualizedMethod?.label,
                                    value = formattedAnnualized,
                                    valueColor = accentColor,
                                    valueTag = "ror_annualized_return",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (formattedEar != null) {
                                val earSubtitle = summary.nominalAnnualRatePercent?.let { nom ->
                                    "vs. ${NumberFormatter.formatPercent(nom, decimals, formatStyle)} nominal"
                                } ?: "Effective annual"
                                ReturnMetricTile(
                                    label = "Effective Annual Rate",
                                    subtitle = earSubtitle,
                                    value = formattedEar,
                                    valueColor = accentColor,
                                    valueTag = "ror_ear",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Compact Capital Basis line (separates contributions from investment profit)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Invested ${NumberFormatter.format(summary.totalInvested, decimals, formatStyle)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Value ${NumberFormatter.format(summary.totalValueReceived, decimals, formatStyle)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReturnMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    valueTag: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(valueTag)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatSignedPercent(
    percent: Double,
    decimals: Int,
    style: NumberFormatStyle
): String {
    val clean = NumberFormatter.sanitizeZero(percent)
    val base = NumberFormatter.formatPercent(clean, decimals, style)
    return if (clean > 0.0 && !base.startsWith("+")) "+$base" else base
}

private fun formatSignedAmount(
    amount: Double,
    decimals: Int,
    style: NumberFormatStyle
): String {
    val clean = NumberFormatter.sanitizeZero(amount)
    val base = NumberFormatter.format(clean, decimals, style)
    return if (clean > 0.0 && !base.startsWith("+")) "+$base" else base
}
