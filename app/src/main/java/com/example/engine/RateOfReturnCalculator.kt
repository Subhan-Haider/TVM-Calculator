package apps.subhanh.com.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p

enum class ReturnStatus(val label: String) {
    PROFIT("Profit"),
    LOSS("Loss"),
    BREAK_EVEN("Break-even")
}

enum class AnnualizedReturnMethod(val label: String) {
    CAGR("CAGR"),
    MONEY_WEIGHTED("Money-weighted IRR")
}

data class RateOfReturnInput(
    val pv: Double?,
    val pmt: Double?,
    val fv: Double?,
    val rate: Double?,
    val n: Double?,
    val py: Double,
    val cy: Double,
    val rateFrequency: Double = 1.0,
    val rateType: InterestRateType = InterestRateType.NOMINAL,
    val paymentTiming: PaymentTiming = PaymentTiming.END
)

data class RateOfReturnSummary(
    val totalReturnPercent: Double,
    val annualizedReturnPercent: Double?,
    val annualizedMethod: AnnualizedReturnMethod?,
    val effectiveAnnualRatePercent: Double?,
    val nominalAnnualRatePercent: Double?,
    val netGainOrLoss: Double,
    val totalInvested: Double,
    val totalValueReceived: Double,
    val status: ReturnStatus
)

sealed class RateOfReturnEvaluation {
    data class Available(val summary: RateOfReturnSummary) : RateOfReturnEvaluation()
    data class Unavailable(val reason: String) : RateOfReturnEvaluation()
}

/**
 * Automatic, UI-free Rate of Return analyzer for Basic and Advanced TVM inputs.
 *
 * Sign convention (standard TVM):
 *   Outflows (capital invested / contributions) are negative (-).
 *   Inflows (ending value / distributions received) are positive (+).
 *
 * Ordinary loan scenarios (PV > 0 with repayments PMT < 0 or FV < 0) and
 * ambiguous multi-sign-change cash flows return null so misleading metrics are never shown.
 */
object RateOfReturnCalculator {

    private const val EPS = 1e-12
    private const val ZERO_RATE_TOL = 1e-12
    private const val MAX_LOG_ANNUAL = 16.0 // caps annualized return below ~8.8e8% to avoid overflow/garbage
    private const val MAX_DISPLAY_PERCENT = 1e7

    fun calculate(input: RateOfReturnInput): RateOfReturnSummary? =
        (evaluate(input) as? RateOfReturnEvaluation.Available)?.summary

    fun evaluate(input: RateOfReturnInput): RateOfReturnEvaluation {
        if (!input.py.isFinite() || input.py <= 0.0 ||
            !input.cy.isFinite() || input.cy <= 0.0 ||
            !input.rateFrequency.isFinite() || input.rateFrequency <= 0.0
        ) {
            return RateOfReturnEvaluation.Unavailable("Valid payment and compounding frequencies are required.")
        }

        if ((input.pv != null && !input.pv.isFinite()) ||
            (input.pmt != null && !input.pmt.isFinite()) ||
            (input.fv != null && !input.fv.isFinite()) ||
            (input.rate != null && !input.rate.isFinite()) ||
            (input.n != null && !input.n.isFinite())
        ) {
            return RateOfReturnEvaluation.Unavailable("Enter valid numeric values to calculate returns.")
        }

        val pvIn = input.pv
        val pmtIn = input.pmt
        val fvIn = input.fv
        val rateIn = input.rate
        val nIn = input.n

        if (nIn != null && nIn <= 0.0) {
            return RateOfReturnEvaluation.Unavailable("Requires a positive number of periods.")
        }

        // Special case: lump-sum with PV and FV only (no N, PMT, or RATE -> total return & net profit/loss only)
        if (pvIn != null && fvIn != null && pmtIn == null && rateIn == null && nIn == null) {
            if (pvIn < -EPS && fvIn >= -EPS) {
                val summary = buildLumpSumWithoutHorizon(
                    totalInvested = -pvIn,
                    totalReceived = fvIn.coerceAtLeast(0.0)
                )
                return if (summary != null) {
                    RateOfReturnEvaluation.Available(summary)
                } else {
                    RateOfReturnEvaluation.Unavailable("Enter valid investment cash flows to calculate return.")
                }
            }
            return RateOfReturnEvaluation.Unavailable(classifyUnavailableCashFlows(pvIn, 0.0, fvIn))
        }

        // Resolve a complete (pv, pmt, fv, n) cash-flow set when sufficient information is present
        val resolved = resolveCashFlows(
            pv = pvIn,
            pmt = pmtIn,
            fv = fvIn,
            rate = rateIn,
            n = nIn,
            py = input.py,
            cy = input.cy,
            rateFrequency = input.rateFrequency,
            rateType = input.rateType,
            paymentTiming = input.paymentTiming
        ) ?: return RateOfReturnEvaluation.Unavailable(
            diagnoseUnresolvedInputs(pvIn, pmtIn, fvIn, rateIn, nIn)
        )

        val (pv, pmt, fv, n) = resolved
        if (!pv.isFinite() || !pmt.isFinite() || !fv.isFinite() || !n.isFinite() || n <= 0.0) {
            return RateOfReturnEvaluation.Unavailable("Requires a positive number of periods.")
        }

        val hasPv = abs(pv) > EPS
        val hasPmt = abs(pmt) > EPS
        val hasFv = abs(fv) > EPS
        if (!hasPv && !hasPmt && !hasFv) {
            return RateOfReturnEvaluation.Unavailable("Enter investment cash flows to calculate return.")
        }

        // Classify investment pattern & strictly exclude ordinary loans / ambiguous cash flows
        val totalInvested: Double
        val totalReceived: Double
        val isLumpSum: Boolean

        when {
            // Pattern 1: Lump-sum investment (PV < 0, PMT == 0, FV >= 0)
            !hasPmt -> {
                if (pv >= -EPS || fv < -EPS) {
                    return RateOfReturnEvaluation.Unavailable(classifyUnavailableCashFlows(pv, pmt, fv))
                }
                totalInvested = -pv
                totalReceived = fv.coerceAtLeast(0.0)
                isLumpSum = true
            }

            // Pattern 2: Accumulation / periodic contributions (PV <= 0, PMT < 0, FV >= 0)
            // Note: PV > 0 with PMT < 0 is an ordinary loan and is intentionally excluded here.
            pmt < -EPS -> {
                if (pv > EPS || fv < -EPS) {
                    return RateOfReturnEvaluation.Unavailable(classifyUnavailableCashFlows(pv, pmt, fv))
                }
                // Require positive FV unless user explicitly entered FV = 0
                if (fv <= EPS && fvIn == null) {
                    return RateOfReturnEvaluation.Unavailable("Enter a positive future value to calculate investment return.")
                }
                totalInvested = (-pv).coerceAtLeast(0.0) + (-pmt) * n
                totalReceived = fv.coerceAtLeast(0.0)
                isLumpSum = false
            }

            // Pattern 3: Upfront investment with periodic income / withdrawals (PV < 0, PMT > 0, FV >= 0)
            else -> {
                if (pv >= -EPS || fv < -EPS) {
                    return RateOfReturnEvaluation.Unavailable(classifyUnavailableCashFlows(pv, pmt, fv))
                }
                totalInvested = -pv
                totalReceived = pmt * n + fv.coerceAtLeast(0.0)
                isLumpSum = false
            }
        }

        if (!totalInvested.isFinite() || !totalReceived.isFinite() || totalInvested <= EPS) {
            return RateOfReturnEvaluation.Unavailable("Enter a negative initial investment or contribution.")
        }

        val rawNetGain = totalReceived - totalInvested
        val zeroTol = maxOf(1e-7, totalInvested * 1e-9)
        val isBreakEven = abs(rawNetGain) <= zeroTol
        val netGain = if (isBreakEven) 0.0 else NumberFormatter.sanitizeZero(rawNetGain)
        val totalReturnPercent = if (isBreakEven) 0.0 else NumberFormatter.sanitizeZero((netGain / totalInvested) * 100.0)

        if (!totalReturnPercent.isFinite() || abs(totalReturnPercent) > MAX_DISPLAY_PERCENT) {
            return RateOfReturnEvaluation.Unavailable("Calculated return exceeds displayable bounds.")
        }

        val status = when {
            isBreakEven -> ReturnStatus.BREAK_EVEN
            netGain > 0.0 -> ReturnStatus.PROFIT
            else -> ReturnStatus.LOSS
        }

        val years = n / input.py
        var annualizedPct: Double? = null
        var annualizedMethod: AnnualizedReturnMethod? = null
        var earPct: Double? = null
        var periodicRateForCheck: Double? = null

        if (years.isFinite() && years > 1e-9) {
            if (isLumpSum) {
                if (isBreakEven) {
                    annualizedPct = 0.0
                    annualizedMethod = AnnualizedReturnMethod.CAGR
                    earPct = 0.0
                    periodicRateForCheck = 0.0
                } else if (totalReceived > EPS) {
                    val logRatio = ln(totalReceived / totalInvested)
                    val logAnnual = logRatio / years
                    if (logAnnual.isFinite() && abs(logAnnual) <= MAX_LOG_ANNUAL) {
                        val cagr = expm1(logAnnual) * 100.0
                        if (cagr.isFinite() && abs(cagr) <= MAX_DISPLAY_PERCENT) {
                            val clean = NumberFormatter.sanitizeZero(cagr)
                            annualizedPct = clean
                            annualizedMethod = AnnualizedReturnMethod.CAGR
                            earPct = clean
                            periodicRateForCheck = expm1(logRatio / n)
                        }
                    }
                }
            } else {
                val periodicIrr = if (isBreakEven) {
                    0.0
                } else {
                    resolvePeriodicIrr(
                        pv = pv,
                        pmt = pmt,
                        fv = fv,
                        n = n,
                        hintRate = rateIn,
                        py = input.py,
                        cy = input.cy,
                        rateFrequency = input.rateFrequency,
                        rateType = input.rateType,
                        paymentTiming = input.paymentTiming
                    )
                }
                if (periodicIrr != null && periodicIrr.isFinite() && 1.0 + periodicIrr > EPS) {
                    val logEar = input.py * ln1p(periodicIrr)
                    if (logEar.isFinite() && abs(logEar) <= MAX_LOG_ANNUAL) {
                        val mwrrAnnual = expm1(logEar) * 100.0
                        if (mwrrAnnual.isFinite() && abs(mwrrAnnual) <= MAX_DISPLAY_PERCENT) {
                            val clean = NumberFormatter.sanitizeZero(mwrrAnnual)
                            annualizedPct = clean
                            annualizedMethod = AnnualizedReturnMethod.MONEY_WEIGHTED
                            earPct = clean
                            periodicRateForCheck = periodicIrr
                        }
                    }
                }
            }
        }

        // Distinguish nominal annual rate vs effective annual return when the entered nominal rate matches the cash flows
        val nominalAnnualPct = if (
            rateIn != null &&
            input.rateType == InterestRateType.NOMINAL &&
            earPct != null &&
            periodicRateForCheck != null
        ) {
            val ratePeriodic = TvmSolver.effectiveRatePerPayment(
                enteredRatePercent = rateIn,
                py = input.py,
                cy = input.cy,
                rateFrequency = input.rateFrequency,
                rateType = input.rateType
            ).getOrNull()
            if (ratePeriodic != null && abs(ratePeriodic - periodicRateForCheck) <= 1e-4) {
                val annNom = NumberFormatter.sanitizeZero(rateIn * input.rateFrequency)
                if (annNom.isFinite() && abs(annNom - earPct) > 1e-4) annNom else null
            } else null
        } else null

        return RateOfReturnEvaluation.Available(
            RateOfReturnSummary(
                totalReturnPercent = totalReturnPercent,
                annualizedReturnPercent = annualizedPct,
                annualizedMethod = annualizedMethod,
                effectiveAnnualRatePercent = earPct,
                nominalAnnualRatePercent = nominalAnnualPct,
                netGainOrLoss = netGain,
                totalInvested = totalInvested,
                totalValueReceived = totalReceived,
                status = status
            )
        )
    }

    private fun diagnoseUnresolvedInputs(
        pv: Double?,
        pmt: Double?,
        fv: Double?,
        rate: Double?,
        n: Double?
    ): String {
        val enteredCount = listOfNotNull(pv, pmt, fv, rate, n).size
        if (enteredCount == 0) {
            return "Enter investment values (negative PV/PMT and positive FV) to calculate return."
        }
        if (pv != null && pv > EPS && ((pmt != null && pmt < -EPS) || (fv != null && fv < -EPS))) {
            return "Not applicable to loan repayment cash flows."
        }
        return if (enteredCount < 3) {
            "Enter investment cash flows and periods to calculate return."
        } else {
            "Current cash flows do not form a valid investment scenario."
        }
    }

    private fun classifyUnavailableCashFlows(pv: Double, pmt: Double, fv: Double): String {
        // Ordinary loan: borrower receives positive PV and repays via negative PMT or negative FV
        if (pv > EPS && (pmt < -EPS || fv < -EPS)) {
            return "Not applicable to loan repayment cash flows."
        }
        // Same-sign cash flows (all positive or all negative)
        val nonZero = listOf(pv, pmt, fv).filter { abs(it) > EPS }
        if (nonZero.isNotEmpty() && (nonZero.all { it > 0.0 } || nonZero.all { it < 0.0 })) {
            return "Enter outflows as negative (−) and inflows as positive (+)."
        }
        return "Cash flows do not represent a standard investment return."
    }

    private fun buildLumpSumWithoutHorizon(
        totalInvested: Double,
        totalReceived: Double
    ): RateOfReturnSummary? {
        if (totalInvested <= EPS || !totalInvested.isFinite() || !totalReceived.isFinite()) return null
        val rawNetGain = totalReceived - totalInvested
        val zeroTol = maxOf(1e-7, totalInvested * 1e-9)
        val isBreakEven = abs(rawNetGain) <= zeroTol
        val netGain = if (isBreakEven) 0.0 else NumberFormatter.sanitizeZero(rawNetGain)
        val totalReturnPercent = if (isBreakEven) 0.0 else NumberFormatter.sanitizeZero((netGain / totalInvested) * 100.0)
        if (!totalReturnPercent.isFinite() || abs(totalReturnPercent) > MAX_DISPLAY_PERCENT) return null
        val status = when {
            isBreakEven -> ReturnStatus.BREAK_EVEN
            netGain > 0.0 -> ReturnStatus.PROFIT
            else -> ReturnStatus.LOSS
        }
        return RateOfReturnSummary(
            totalReturnPercent = totalReturnPercent,
            annualizedReturnPercent = null,
            annualizedMethod = null,
            effectiveAnnualRatePercent = null,
            nominalAnnualRatePercent = null,
            netGainOrLoss = netGain,
            totalInvested = totalInvested,
            totalValueReceived = totalReceived,
            status = status
        )
    }

    private data class ResolvedCashFlows(
        val pv: Double,
        val pmt: Double,
        val fv: Double,
        val n: Double
    )

    private fun resolveCashFlows(
        pv: Double?,
        pmt: Double?,
        fv: Double?,
        rate: Double?,
        n: Double?,
        py: Double,
        cy: Double,
        rateFrequency: Double,
        rateType: InterestRateType,
        paymentTiming: PaymentTiming
    ): ResolvedCashFlows? {
        // 1. All 4 cash-flow/time fields present
        if (pv != null && pmt != null && fv != null && n != null) {
            return ResolvedCashFlows(pv, pmt, fv, n)
        }

        // 2. Lump-sum cash flows with time horizon (PMT and RATE both omitted)
        if (pv != null && fv != null && n != null && pmt == null && rate == null) {
            return ResolvedCashFlows(pv, 0.0, fv, n)
        }

        // 3. Exactly 4 of 5 TVM variables provided (with RATE known) -> derive the 1 missing field via TvmSolver
        val missingTarget = when {
            pv == null && pmt != null && fv != null && rate != null && n != null -> TvmVariable.PV
            pmt == null && pv != null && fv != null && rate != null && n != null -> TvmVariable.PMT
            fv == null && pv != null && pmt != null && rate != null && n != null -> TvmVariable.FV
            n == null && pv != null && pmt != null && fv != null && rate != null -> TvmVariable.N
            else -> null
        } ?: return null

        val tvmInput = TvmInput(
            n = n ?: 0.0,
            iy = rate ?: 0.0,
            pv = pv ?: 0.0,
            pmt = pmt ?: 0.0,
            fv = fv ?: 0.0,
            py = py,
            cy = cy,
            rateFrequency = rateFrequency,
            rateType = rateType,
            paymentTiming = paymentTiming
        )

        return when (val result = TvmSolver.solve(missingTarget, tvmInput)) {
            is TvmSolveResult.Success -> ResolvedCashFlows(
                pv = result.completedInput.pv,
                pmt = result.completedInput.pmt,
                fv = result.completedInput.fv,
                n = result.completedInput.n
            )
            is TvmSolveResult.Failure -> null
        }
    }

    private fun resolvePeriodicIrr(
        pv: Double,
        pmt: Double,
        fv: Double,
        n: Double,
        hintRate: Double?,
        py: Double,
        cy: Double,
        rateFrequency: Double,
        rateType: InterestRateType,
        paymentTiming: PaymentTiming
    ): Double? {
        // Fast path: if the currently entered RATE already satisfies the TVM identity, reuse it without root search
        if (hintRate != null) {
            val candidateR = TvmSolver.effectiveRatePerPayment(
                enteredRatePercent = hintRate,
                py = py,
                cy = cy,
                rateFrequency = rateFrequency,
                rateType = rateType
            ).getOrNull()
            if (candidateR != null && abs(tvmNormalizedResidual(pv, pmt, fv, n, candidateR, paymentTiming)) < 1e-6) {
                return candidateR
            }
        }

        val solveResult = TvmSolver.solve(
            TvmVariable.IY,
            TvmInput(
                n = n,
                iy = 0.0,
                pv = pv,
                pmt = pmt,
                fv = fv,
                py = py,
                cy = cy,
                rateFrequency = rateFrequency,
                rateType = rateType,
                paymentTiming = paymentTiming
            )
        )
        return (solveResult as? TvmSolveResult.Success)?.effectiveRatePerPeriod
    }

    private fun tvmNormalizedResidual(
        pv: Double,
        pmt: Double,
        fv: Double,
        n: Double,
        r: Double,
        paymentTiming: PaymentTiming
    ): Double {
        if (!r.isFinite() || 1.0 + r <= 0.0) return Double.NaN
        val scale = maxOf(abs(pv), abs(pmt) * abs(n).coerceAtLeast(1.0), abs(fv), 1.0)
        if (abs(r) < ZERO_RATE_TOL) {
            return (pv + pmt * n + fv) / scale
        }
        val logGrowth = n * ln1p(r)
        if (!logGrowth.isFinite()) return Double.NaN
        val k = 1.0 + r * paymentTiming.typeFactor
        return if (logGrowth >= 0.0) {
            val discount = if (logGrowth > 700.0) 0.0 else exp(-logGrowth)
            val annuityFactor = if (logGrowth > 700.0) 1.0 / r else -expm1(-logGrowth) / r
            (pv + pmt * k * annuityFactor + fv * discount) / scale
        } else {
            val growth = if (logGrowth < -700.0) 0.0 else exp(logGrowth)
            val annuityFactor = if (logGrowth < -700.0) -1.0 / r else expm1(logGrowth) / r
            (pv * growth + pmt * k * annuityFactor + fv) / scale
        }
    }
}
