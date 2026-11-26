package apps.subhanh.com.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.engine.ChartPoint
import apps.subhanh.com.engine.NumberFormatStyle
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.TimelineEntry
import apps.subhanh.com.ui.theme.LocalTvmColors
import apps.subhanh.com.ui.theme.MonoFontFamily
import kotlin.math.abs

@Composable
fun InterestAccumulationChart(
    points: List<ChartPoint>,
    decimals: Int,
    formatStyle: NumberFormatStyle,
    primaryLegend: String = "Principal",
    secondaryLegend: String = "Cumulative Interest",
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        Text(
            text = "Enter valid periods (N > 0) to visualize accumulation trajectory.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(12.dp)
        )
        return
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val interestColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxVal = points.maxOf { maxOf(it.totalValue, it.principalComponent, it.interestComponent) }.coerceAtLeast(1e-6)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = primaryColor, label = primaryLegend)
            LegendDot(color = interestColor, label = secondaryLegend)
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .semantics { contentDescription = "Interest and balance accumulation line chart" }
        ) {
            val padLeft = 12f
            val padRight = 12f
            val padTop = 12f
            val padBottom = 16f
            val w = (size.width - padLeft - padRight).coerceAtLeast(1f)
            val h = (size.height - padTop - padBottom).coerceAtLeast(1f)

            // Horizontal guide lines
            for (g in 0..4) {
                val y = padTop + h * (g / 4f)
                drawLine(gridColor, Offset(padLeft, y), Offset(padLeft + w, y), strokeWidth = 1f)
            }

            val totalPath = Path()
            val fillPath = Path()
            val interestPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = padLeft + (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * w
                val yTotal = padTop + h - ((pt.totalValue / maxVal).toFloat().coerceIn(0f, 1f)) * h
                val yInterest = padTop + h - ((pt.interestComponent / maxVal).toFloat().coerceIn(0f, 1f)) * h

                if (idx == 0) {
                    totalPath.moveTo(x, yTotal)
                    fillPath.moveTo(x, padTop + h)
                    fillPath.lineTo(x, yTotal)
                    interestPath.moveTo(x, yInterest)
                } else {
                    totalPath.lineTo(x, yTotal)
                    fillPath.lineTo(x, yTotal)
                    interestPath.lineTo(x, yInterest)
                }
                if (idx == points.lastIndex) {
                    fillPath.lineTo(x, padTop + h)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.28f), primaryColor.copy(alpha = 0.02f)),
                    startY = padTop,
                    endY = padTop + h
                )
            )
            drawPath(
                path = totalPath,
                color = primaryColor,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
            drawPath(
                path = interestPath,
                color = interestColor,
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )

            // Highlight final value dot
            val lastX = padLeft + w
            val lastY = padTop + h - ((points.last().totalValue / maxVal).toFloat().coerceIn(0f, 1f)) * h
            drawCircle(color = primaryColor, radius = 8f, center = Offset(lastX, lastY))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Start: ${points.first().label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Peak: ${NumberFormatter.format(maxVal, decimals, formatStyle)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "End: ${points.last().label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CashFlowTimelineView(
    entries: List<TimelineEntry>,
    decimals: Int,
    formatStyle: NumberFormatStyle,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    val tvmColors = LocalTvmColors.current
    val maxCf = entries.maxOfOrNull { abs(it.cashFlow) }?.coerceAtLeast(1e-6) ?: 1.0

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(tvmColors.cashInflow, "Inflow (+)")
            LegendDot(tvmColors.cashOutflow, "Outflow (−)")
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            entries.forEach { entry ->
                val isPositive = entry.cashFlow >= 0.0
                val isZero = abs(entry.cashFlow) < 1e-9
                val barColor = when {
                    isZero -> MaterialTheme.colorScheme.outline
                    isPositive -> tvmColors.cashInflow
                    else -> tvmColors.cashOutflow
                }
                val normHeight = ((abs(entry.cashFlow) / maxCf).toFloat().coerceIn(0.15f, 1f) * 34f).dp

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.width(104.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = entry.periodLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        // Visual directional bar (up for inflow, down for outflow)
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .fillMaxWidth(),
                            contentAlignment = if (isPositive) Alignment.BottomCenter else Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(if (isZero) 4.dp else normHeight)
                                    .background(barColor, RoundedCornerShape(4.dp))
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = (if (entry.cashFlow > 0) "+" else "") + NumberFormatter.format(entry.cashFlow, decimals.coerceAtMost(2), formatStyle),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = barColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entry.annotation.isNotBlank()) {
                            Text(
                                text = entry.annotation,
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
        }
    }
}

@Composable
fun ScenarioBarChart(
    points: List<ChartPoint>,
    decimals: Int,
    formatStyle: NumberFormatStyle,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val maxVal = points.maxOf { maxOf(it.principalComponent, it.interestComponent) }.coerceAtLeast(1e-6)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(primaryColor, "Solved Value |x|")
            LegendDot(tertiaryColor, "Total Interest |I|")
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .semantics { contentDescription = "Scenario comparison bar chart" }
        ) {
            val groupWidth = size.width / points.size
            val barWidth = (groupWidth * 0.28f).coerceAtMost(48f)
            val maxH = size.height - 16f

            points.forEachIndexed { idx, pt ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val h1 = ((pt.principalComponent / maxVal).toFloat().coerceIn(0.02f, 1f)) * maxH
                val h2 = ((pt.interestComponent / maxVal).toFloat().coerceIn(0.02f, 1f)) * maxH

                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(centerX - barWidth - 4f, size.height - h1),
                    size = Size(barWidth, h1),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = tertiaryColor,
                    topLeft = Offset(centerX + 4f, size.height - h2),
                    size = Size(barWidth, h2),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(pt.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        NumberFormatter.format(pt.principalComponent, decimals.coerceAtMost(2), formatStyle),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
