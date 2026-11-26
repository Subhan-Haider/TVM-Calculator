package apps.subhanh.com.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

object NumberFormatter {

    private const val ZERO_SNAP_EPSILON = 1e-12

    fun sanitizeZero(value: Double): Double {
        if (!value.isFinite()) return value
        return if (abs(value) < ZERO_SNAP_EPSILON) 0.0 else value
    }

    fun format(
        value: Double,
        decimals: Int = 2,
        style: NumberFormatStyle = NumberFormatStyle.STANDARD
    ): String {
        if (value.isNaN()) return "NaN"
        if (value.isInfinite()) return if (value > 0) "+∞" else "-∞"

        val clampedDecimals = decimals.coerceIn(0, 12)
        val clean = sanitizeZero(value)

        // Use scientific notation only for extraordinarily large or tiny non-zero numbers
        if (clean != 0.0 && (abs(clean) >= 1e15 || abs(clean) < 10.0.pow(-(clampedDecimals + 4).coerceAtLeast(8)))) {
            return String.format(Locale.US, "%.${clampedDecimals.coerceAtMost(6)}E", clean)
        }

        val bd = BigDecimal.valueOf(clean).setScale(clampedDecimals, RoundingMode.HALF_UP)
        val normalized = if (bd.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO.setScale(clampedDecimals, RoundingMode.HALF_UP)
        } else {
            bd
        }

        val symbols = DecimalFormatSymbols(Locale.US).apply {
            when (style) {
                NumberFormatStyle.STANDARD -> {
                    groupingSeparator = ','
                    decimalSeparator = '.'
                }
                NumberFormatStyle.EUROPEAN -> {
                    groupingSeparator = '.'
                    decimalSeparator = ','
                }
                NumberFormatStyle.SPACE -> {
                    groupingSeparator = ' '
                    decimalSeparator = '.'
                }
                NumberFormatStyle.PLAIN -> {
                    decimalSeparator = '.'
                }
            }
        }

        val fractionPattern = if (clampedDecimals > 0) "." + "0".repeat(clampedDecimals) else ""
        val pattern = if (style == NumberFormatStyle.PLAIN) {
            "0$fractionPattern"
        } else {
            "#,##0$fractionPattern"
        }
        val df = DecimalFormat(pattern, symbols)
        df.isGroupingUsed = style != NumberFormatStyle.PLAIN
        return df.format(normalized)
    }

    fun formatPercent(
        percentValue: Double,
        decimals: Int = 2,
        style: NumberFormatStyle = NumberFormatStyle.STANDARD
    ): String = "${format(percentValue, decimals, style)}%"

    fun formatCompactInput(value: Double, maxDecimals: Int = 10): String {
        val clean = sanitizeZero(value)
        if (!clean.isFinite()) return "0"
        if (clean == 0.0) return "0"
        val bd = BigDecimal.valueOf(clean)
            .setScale(maxDecimals.coerceIn(0, 12), RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }
}
