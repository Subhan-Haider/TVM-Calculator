package apps.subhanh.com.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Independent, UI-free financial mathematics engine for Time Value of Money (TVM).
 * Standard cash flow identity:
 *   PV * (1 + r)^N + PMT * [((1 + r)^N - 1) / r] * (1 + r)^T + FV = 0
 * where:
 *   T = 0 for End of period, T = 1 for Beginning of period
 *   Nominal rate j (at rateFrequency F_r): annual j_ann = (rate% / 100) * F_r,
 *       r = (1 + j_ann / (C/Y))^((C/Y) / (P/Y)) - 1
 *   Effective rate (at rateFrequency F_r): EAR = (1 + rate% / 100)^F_r - 1,
 *       r = (1 + EAR)^(1 / (P/Y)) - 1
 */
object TvmSolver {

    private const val ZERO_RATE_TOL = 1e-12
    private const val ROOT_TOL = 1e-13
    private const val MAX_BRENT_ITER = 250
    private const val MAX_SCHEDULE_ROWS = 12_000

    fun effectiveRatePerPayment(
        enteredRatePercent: Double,
        py: Double,
        cy: Double,
        rateFrequency: Double = 1.0,
        rateType: InterestRateType = InterestRateType.NOMINAL
    ): Result<Double> {
        if (!py.isFinite() || py <= 0.0) {
            return Result.failure(IllegalArgumentException("Payment frequency (P/Y) must be positive."))
        }
        if (!cy.isFinite() || cy <= 0.0) {
            return Result.failure(IllegalArgumentException("Compounding frequency (C/Y) must be positive."))
        }
        if (!rateFrequency.isFinite() || rateFrequency <= 0.0) {
            return Result.failure(IllegalArgumentException("Interest rate frequency must be positive."))
        }
        if (!enteredRatePercent.isFinite()) {
            return Result.failure(IllegalArgumentException("Interest rate must be a finite number."))
        }
        if (abs(enteredRatePercent) < 1e-15) return Result.success(0.0)

        return when (rateType) {
            InterestRateType.NOMINAL -> {
                val annualNominalDecimal = (enteredRatePercent / 100.0) * rateFrequency
                val compoundingRate = annualNominalDecimal / cy
                if (1.0 + compoundingRate <= 0.0) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Nominal interest rate produces a compounding-period rate <= -100%."
                        )
                    )
                }
                val r = expm1((cy / py) * ln1p(compoundingRate))
                if (!r.isFinite() || 1.0 + r <= 0.0) {
                    Result.failure(IllegalArgumentException("Effective periodic rate overflowed or is invalid."))
                } else Result.success(r)
            }

            InterestRateType.EFFECTIVE -> {
                val enteredDecimal = enteredRatePercent / 100.0
                if (1.0 + enteredDecimal <= 0.0) {
                    return Result.failure(
                        IllegalArgumentException("Effective interest rate must be strictly greater than -100%.")
                    )
                }
                // (1 + EAR) = (1 + enteredDecimal)^rateFrequency => r = (1 + enteredDecimal)^(rateFrequency / py) - 1
                val r = expm1((rateFrequency / py) * ln1p(enteredDecimal))
                if (!r.isFinite() || 1.0 + r <= 0.0) {
                    Result.failure(IllegalArgumentException("Effective periodic rate overflowed or is invalid."))
                } else Result.success(r)
            }
        }
    }

    fun enteredRatePercentFromPeriodic(
        periodicRate: Double,
        py: Double,
        cy: Double,
        rateFrequency: Double = 1.0,
        rateType: InterestRateType = InterestRateType.NOMINAL
    ): Result<Double> {
        if (!py.isFinite() || py <= 0.0 || !cy.isFinite() || cy <= 0.0 || !rateFrequency.isFinite() || rateFrequency <= 0.0) {
            return Result.failure(IllegalArgumentException("All frequency settings must be positive."))
        }
        if (!periodicRate.isFinite() || 1.0 + periodicRate <= 0.0) {
            return Result.failure(IllegalArgumentException("Periodic rate must exceed -100%."))
        }
        if (abs(periodicRate) < 1e-15) return Result.success(0.0)

        val resultPercent = when (rateType) {
            InterestRateType.NOMINAL -> {
                val annualNominal = cy * expm1((py / cy) * ln1p(periodicRate))
                100.0 * (annualNominal / rateFrequency)
            }
            InterestRateType.EFFECTIVE -> {
                100.0 * expm1((py / rateFrequency) * ln1p(periodicRate))
            }
        }
        return if (resultPercent.isFinite()) Result.success(resultPercent)
        else Result.failure(IllegalArgumentException("Converted interest rate overflowed."))
    }

    fun effectiveAnnualRate(
        enteredRatePercent: Double,
        cy: Double,
        rateFrequency: Double = 1.0,
        rateType: InterestRateType = InterestRateType.NOMINAL
    ): Double {
        if (abs(enteredRatePercent) < 1e-15 || cy <= 0.0 || rateFrequency <= 0.0) return 0.0
        return when (rateType) {
            InterestRateType.NOMINAL -> {
                val rComp = ((enteredRatePercent / 100.0) * rateFrequency) / cy
                if (1.0 + rComp <= 0.0) Double.NaN else expm1(cy * ln1p(rComp))
            }
            InterestRateType.EFFECTIVE -> {
                val dec = enteredRatePercent / 100.0
                if (1.0 + dec <= 0.0) Double.NaN else expm1(rateFrequency * ln1p(dec))
            }
        }
    }

    fun solve(target: TvmVariable, input: TvmInput): TvmSolveResult {
        if (!input.py.isFinite() || input.py <= 0.0 || !input.cy.isFinite() || input.cy <= 0.0 ||
            !input.rateFrequency.isFinite() || input.rateFrequency <= 0.0
        ) {
            return TvmSolveResult.Failure(
                TvmError.InvalidFrequency("Payment, compounding, and interest rate frequencies must all be positive.")
            )
        }
        if (!input.n.isFinite() || !input.iy.isFinite() || !input.pv.isFinite() ||
            !input.pmt.isFinite() || !input.fv.isFinite()
        ) {
            return TvmSolveResult.Failure(
                TvmError.InvalidDomain("All known TVM inputs must be valid finite numbers.")
            )
        }

        if (target != TvmVariable.N && input.n < 0.0) {
            return TvmSolveResult.Failure(
                TvmError.InvalidDomain("Number of periods (N) must be positive.")
            )
        }

        return when (target) {
            TvmVariable.PV -> solvePv(input)
            TvmVariable.FV -> solveFv(input)
            TvmVariable.PMT -> solvePmt(input)
            TvmVariable.N -> solveN(input)
            TvmVariable.IY -> solveIy(input)
        }
    }

    private fun solvePv(input: TvmInput): TvmSolveResult {
        val r = effectiveRatePerPayment(input.iy, input.py, input.cy, input.rateFrequency, input.rateType).getOrElse {
            return TvmSolveResult.Failure(TvmError.InvalidDomain(it.message ?: "Invalid interest rate."))
        }
        val pv = if (abs(r) < ZERO_RATE_TOL) {
            -(input.pmt * input.n + input.fv)
        } else {
            val logGrowth = input.n * ln1p(r)
            if (abs(logGrowth) > 700.0) {
                return TvmSolveResult.Failure(
                    TvmError.NumericOverflow("Compounding factor (1 + r)^N exceeds double-precision limits.")
                )
            }
            val discount = exp(-logGrowth)
            val k = 1.0 + r * input.paymentTiming.typeFactor
            val annuityFactor = -expm1(-logGrowth) / r
            -(input.fv * discount + input.pmt * k * annuityFactor)
        }
        if (!pv.isFinite()) {
            return TvmSolveResult.Failure(TvmError.NumericOverflow("Calculated PV overflowed finite numeric bounds."))
        }
        val completed = input.copy(pv = NumberFormatter.sanitizeZero(pv))
        return buildSuccess(TvmVariable.PV, completed.pv, completed, r)
    }

    private fun solveFv(input: TvmInput): TvmSolveResult {
        val r = effectiveRatePerPayment(input.iy, input.py, input.cy, input.rateFrequency, input.rateType).getOrElse {
            return TvmSolveResult.Failure(TvmError.InvalidDomain(it.message ?: "Invalid interest rate."))
        }
        val fv = if (abs(r) < ZERO_RATE_TOL) {
            -(input.pv + input.pmt * input.n)
        } else {
            val logGrowth = input.n * ln1p(r)
            if (abs(logGrowth) > 700.0) {
                return TvmSolveResult.Failure(
                    TvmError.NumericOverflow("Compounding factor (1 + r)^N exceeds double-precision limits.")
                )
            }
            val growth = exp(logGrowth)
            val k = 1.0 + r * input.paymentTiming.typeFactor
            val annuityFactor = expm1(logGrowth) / r
            -(input.pv * growth + input.pmt * k * annuityFactor)
        }
        if (!fv.isFinite()) {
            return TvmSolveResult.Failure(TvmError.NumericOverflow("Calculated FV overflowed finite numeric bounds."))
        }
        val completed = input.copy(fv = NumberFormatter.sanitizeZero(fv))
        return buildSuccess(TvmVariable.FV, completed.fv, completed, r)
    }

    private fun solvePmt(input: TvmInput): TvmSolveResult {
        if (abs(input.n) < 1e-15) {
            return TvmSolveResult.Failure(
                TvmError.InvalidDomain("Number of periods (N) cannot be zero when solving for PMT.")
            )
        }
        val r = effectiveRatePerPayment(input.iy, input.py, input.cy, input.rateFrequency, input.rateType).getOrElse {
            return TvmSolveResult.Failure(TvmError.InvalidDomain(it.message ?: "Invalid interest rate."))
        }
        val pmt = if (abs(r) < ZERO_RATE_TOL) {
            -(input.pv + input.fv) / input.n
        } else {
            val logGrowth = input.n * ln1p(r)
            if (abs(logGrowth) > 700.0) {
                return TvmSolveResult.Failure(
                    TvmError.NumericOverflow("Compounding factor (1 + r)^N exceeds numeric bounds.")
                )
            }
            val k = 1.0 + r * input.paymentTiming.typeFactor
            if (abs(k) < 1e-15) {
                return TvmSolveResult.Failure(
                    TvmError.InvalidDomain("Annuity-due factor (1 + r) is zero; PMT is undefined.")
                )
            }
            if (logGrowth > 0.0) {
                val discount = exp(-logGrowth)
                val denom = k * (-expm1(-logGrowth) / r)
                -(input.pv + input.fv * discount) / denom
            } else {
                val growth = exp(logGrowth)
                val denom = k * (expm1(logGrowth) / r)
                -(input.pv * growth + input.fv) / denom
            }
        }
        if (!pmt.isFinite()) {
            return TvmSolveResult.Failure(TvmError.NumericOverflow("Calculated PMT overflowed finite bounds."))
        }
        val completed = input.copy(pmt = NumberFormatter.sanitizeZero(pmt))
        return buildSuccess(TvmVariable.PMT, completed.pmt, completed, r)
    }

    private fun solveN(input: TvmInput): TvmSolveResult {
        val r = effectiveRatePerPayment(input.iy, input.py, input.cy, input.rateFrequency, input.rateType).getOrElse {
            return TvmSolveResult.Failure(TvmError.InvalidDomain(it.message ?: "Invalid interest rate."))
        }
        val nVal = if (abs(r) < ZERO_RATE_TOL) {
            if (abs(input.pmt) < 1e-15) {
                return if (abs(input.pv + input.fv) < 1e-12) {
                    TvmSolveResult.Failure(
                        TvmError.InvalidDomain("With Rate = 0, PMT = 0, and PV + FV = 0, N is indeterminate.")
                    )
                } else {
                    TvmSolveResult.Failure(
                        TvmError.NoRealSolution("With Rate = 0 and PMT = 0, PV + FV must equal 0 to balance cash flows.")
                    )
                }
            }
            -(input.pv + input.fv) / input.pmt
        } else {
            val k = 1.0 + r * input.paymentTiming.typeFactor
            val c = input.pmt * k / r
            val numerator = c - input.fv
            val denominator = input.pv + c
            if (abs(denominator) < 1e-15) {
                return TvmSolveResult.Failure(
                    TvmError.NoRealSolution(
                        "Periodic payment exactly equals periodic interest; balance never changes, so no finite N exists."
                    )
                )
            }
            val ratio = numerator / denominator
            if (!ratio.isFinite() || ratio <= 0.0) {
                return TvmSolveResult.Failure(
                    TvmError.NoRealSolution(
                        "Invalid cash flow combination - No valid positive period found."
                    )
                )
            }
            ln(ratio) / ln1p(r)
        }
        if (!nVal.isFinite()) {
            return TvmSolveResult.Failure(TvmError.NumericOverflow("Calculated N overflowed finite numeric bounds."))
        }
        val cleanN = NumberFormatter.sanitizeZero(nVal)
        if (cleanN <= 0.0) {
            return TvmSolveResult.Failure(
                TvmError.NoRealSolution(
                    "Invalid cash flow combination - No valid positive period found."
                )
            )
        }
        val completed = input.copy(n = cleanN)
        return buildSuccess(TvmVariable.N, completed.n, completed, r)
    }

    private fun solveIy(input: TvmInput): TvmSolveResult {
        if (abs(input.n) < 1e-15) {
            return TvmSolveResult.Failure(
                TvmError.InvalidDomain("Number of periods (N) cannot be zero when solving for Interest Rate.")
            )
        }
        val hasPv = abs(input.pv) > 1e-15
        val hasPmt = abs(input.pmt) > 1e-15
        val hasFv = abs(input.fv) > 1e-15

        if (!hasPv && !hasPmt && !hasFv) {
            return TvmSolveResult.Failure(
                TvmError.InvalidDomain("Enter at least two non-zero cash flows (PV, PMT, or FV) with opposite signs.")
            )
        }

        // Exact analytical solution when PMT == 0
        if (!hasPmt) {
            if (!hasPv || !hasFv) {
                return TvmSolveResult.Failure(
                    TvmError.NoRealSolution("When PMT = 0, both PV and FV must be non-zero with opposite signs.")
                )
            }
            val ratio = -input.fv / input.pv
            if (ratio <= 0.0) {
                return TvmSolveResult.Failure(
                    TvmError.SameSignCashFlows("PV and FV have the same sign. Enter outflows as negative (-) and inflows as positive (+).")
                )
            }
            val r = expm1(ln(ratio) / input.n)
            val ratePct = enteredRatePercentFromPeriodic(r, input.py, input.cy, input.rateFrequency, input.rateType).getOrElse {
                return TvmSolveResult.Failure(TvmError.NumericOverflow(it.message ?: "Rate overflow."))
            }
            val completed = input.copy(iy = NumberFormatter.sanitizeZero(ratePct))
            return buildSuccess(TvmVariable.IY, completed.iy, completed, r)
        }

        if (input.n > 0.0) {
            val signs = listOf(input.pv, input.pmt, input.fv)
                .filter { abs(it) > 1e-15 }
                .map { sign(it) }
                .distinct()
            if (signs.size <= 1) {
                return TvmSolveResult.Failure(
                    TvmError.SameSignCashFlows(
                        "All non-zero cash flows (PV, PMT, FV) have the same sign. Enter outflows as negative (-) and inflows as positive (+)."
                    )
                )
            }
        }

        val scale = maxOf(abs(input.pv), abs(input.pmt) * abs(input.n).coerceAtLeast(1.0), abs(input.fv), 1.0)
        fun objective(r: Double): Double {
            if (1.0 + r <= 0.0) return Double.NaN
            if (abs(r) < ZERO_RATE_TOL) {
                return (input.pv + input.pmt * input.n + input.fv) / scale
            }
            val logGrowth = input.n * ln1p(r)
            val k = 1.0 + r * input.paymentTiming.typeFactor
            return if (logGrowth >= 0.0) {
                val discount = if (logGrowth > 700.0) 0.0 else exp(-logGrowth)
                val annuityFactor = if (logGrowth > 700.0) 1.0 / r else -expm1(-logGrowth) / r
                (input.pv + input.pmt * k * annuityFactor + input.fv * discount) / scale
            } else {
                val growth = if (logGrowth < -700.0) 0.0 else exp(logGrowth)
                val annuityFactor = if (logGrowth < -700.0) -1.0 / r else expm1(logGrowth) / r
                (input.pv * growth + input.pmt * k * annuityFactor + input.fv) / scale
            }
        }

        val roots = mutableListOf<Double>()
        if (abs(objective(0.0)) < 1e-12) roots.add(0.0)

        val grid = buildList {
            val negOffsets = listOf(
                1e-6, 1e-5, 1e-4, 5e-4, 1e-3, 5e-3, 0.01, 0.02, 0.05, 0.1,
                0.15, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.85, 0.9, 0.95,
                0.98, 0.99, 0.995, 0.998, 0.999, 0.9995, 0.9999, 0.99999, 0.999999
            )
            for (u in negOffsets) add(-1.0 + u)
            add(0.0)
            var p = 1e-8
            while (p < 0.001) { add(p); p *= 2.0 }
            var step = 0.001
            while (step <= 0.1) { add(step); step += 0.002 }
            var m = 0.11
            while (m <= 2.0) { add(m); m += 0.025 }
            var hi = 2.1
            while (hi <= 100.0) { add(hi); hi *= 1.15 }
        }.distinct().sorted()

        for (idx in 0 until grid.size - 1) {
            val a = grid[idx]
            val b = grid[idx + 1]
            val fa = objective(a)
            val fb = objective(b)
            if (!fa.isFinite() || !fb.isFinite()) continue
            if (abs(fa) < 1e-13) {
                addUniqueRoot(roots, a)
                continue
            }
            if (fa * fb < 0.0) {
                val root = brentSolve(::objective, a, b, fa, fb)
                if (root != null && root.isFinite() && abs(objective(root)) < 1e-7) {
                    addUniqueRoot(roots, root)
                }
            }
        }

        if (roots.isEmpty()) {
            return TvmSolveResult.Failure(
                TvmError.NoRealSolution(
                    "No valid periodic interest rate (r > -100%) satisfies this TVM equation. Check cash flow signs and values."
                )
            )
        }

        val convertedPairs = roots.mapNotNull { r ->
            enteredRatePercentFromPeriodic(r, input.py, input.cy, input.rateFrequency, input.rateType).getOrNull()?.let { pct ->
                r to NumberFormatter.sanitizeZero(pct)
            }
        }
        if (convertedPairs.isEmpty()) {
            return TvmSolveResult.Failure(
                TvmError.NonConvergence("Found a periodic root, but converting to the target rate frequency overflowed.")
            )
        }

        val sortedPairs = convertedPairs.sortedWith(
            compareBy<Pair<Double, Double>> { if (it.first >= -1e-12) 0 else 1 }
                .thenBy { abs(it.first) }
        )
        val (primaryPeriodic, primaryRatePct) = sortedPairs.first()
        val alternatives = sortedPairs.drop(1).map { it.second }
        val warning = if (alternatives.isNotEmpty()) {
            "Ambiguous solution: multiple interest rates satisfy these cash flows because signs change more than once."
        } else null

        val completed = input.copy(iy = primaryRatePct)
        return buildSuccess(
            solvedVariable = TvmVariable.IY,
            solvedValue = primaryRatePct,
            completed = completed,
            periodicRate = primaryPeriodic,
            alternativeSolutions = alternatives,
            warningMessage = warning
        )
    }

    private fun addUniqueRoot(roots: MutableList<Double>, candidate: Double) {
        if (roots.none { abs(it - candidate) < 1e-6 * (1.0 + abs(candidate)) }) {
            roots.add(candidate)
        }
    }

    private fun brentSolve(
        f: (Double) -> Double,
        x0: Double,
        x1: Double,
        f0: Double,
        f1: Double
    ): Double? {
        var a = x0; var b = x1; var fa = f0; var fb = f1
        var c = a; var fc = fa; var d = b - a; var e = d

        for (iter in 0 until MAX_BRENT_ITER) {
            if (fb * fc > 0.0) { c = a; fc = fa; d = b - a; e = d }
            if (abs(fc) < abs(fb)) { a = b; b = c; c = a; fa = fb; fb = fc; fc = fa }
            val tol1 = 2.0 * 2.220446049250313e-16 * abs(b) + 0.5 * ROOT_TOL
            val xm = 0.5 * (c - b)
            if (abs(xm) <= tol1 || fb == 0.0) return b
            if (abs(e) >= tol1 && abs(fa) > abs(fb)) {
                val s = fb / fa
                val p: Double
                val q: Double
                if (a == c) {
                    p = 2.0 * xm * s
                    q = 1.0 - s
                } else {
                    val q1 = fa / fc
                    val r = fb / fc
                    p = s * (2.0 * xm * q1 * (q1 - r) - (b - a) * (r - 1.0))
                    q = (q1 - 1.0) * (r - 1.0) * (s - 1.0)
                }
                val adjQ = if (p > 0.0) -q else q
                val absP = abs(p)
                if (2.0 * absP < minOf(3.0 * xm * adjQ - abs(tol1 * adjQ), abs(e * adjQ))) {
                    e = d; d = p / adjQ
                } else {
                    d = xm; e = d
                }
            } else {
                d = xm; e = d
            }
            a = b; fa = fb
            b += if (abs(d) > tol1) d else if (xm > 0.0) tol1 else -tol1
            fb = f(b)
            if (!fb.isFinite()) return null
        }
        return b
    }

    private fun buildSuccess(
        solvedVariable: TvmVariable,
        solvedValue: Double,
        completed: TvmInput,
        periodicRate: Double,
        alternativeSolutions: List<Double> = emptyList(),
        warningMessage: String? = null
    ): TvmSolveResult.Success {
        val ear = effectiveAnnualRate(completed.iy, completed.cy, completed.rateFrequency, completed.rateType)
        val totalPayments = completed.pmt * completed.n
        val totalInterest = NumberFormatter.sanitizeZero(-(completed.pv + totalPayments + completed.fv))
        val schedule = generateSchedule(completed, periodicRate)
        val timeline = buildTimeline(completed)
        val chartPoints = buildChartPoints(completed, schedule)
        val steps = buildSteps(solvedVariable, completed, periodicRate, ear)
        val formula = getFormulaExplanation(solvedVariable, completed.paymentTiming, completed.rateType)

        return TvmSolveResult.Success(
            solvedVariable = solvedVariable,
            solvedValue = solvedValue,
            completedInput = completed,
            effectiveRatePerPeriod = periodicRate,
            effectiveAnnualRate = ear,
            totalPayments = NumberFormatter.sanitizeZero(totalPayments),
            totalInterest = totalInterest,
            alternativeSolutions = alternativeSolutions,
            warningMessage = warningMessage,
            steps = steps,
            formula = formula,
            schedule = schedule,
            timeline = timeline,
            chartPoints = chartPoints
        )
    }

    /**
     * Generates a period-by-period amortization schedule displaying:
     * Period, Opening Balance, Payment, Principal, Interest, and Closing Balance.
     */
    fun generateSchedule(input: TvmInput, periodicRate: Double): List<ScheduleRow> {
        if (!input.n.isFinite() || input.n <= 0.0) return emptyList()
        val totalPeriods = if (input.n < 1.0) 1 else input.n.roundToInt()
        if (totalPeriods <= 0 || totalPeriods > MAX_SCHEDULE_ROWS) return emptyList()

        val rows = ArrayList<ScheduleRow>(totalPeriods)
        var balance = input.pv
        var cumInterest = 0.0
        var cumPrincipal = 0.0
        val isBegin = input.paymentTiming == PaymentTiming.BEGIN

        for (period in 1..totalPeriods) {
            val opening = balance
            val interest: Double
            val closing: Double
            if (isBegin) {
                val afterPmt = opening + input.pmt
                interest = afterPmt * periodicRate
                closing = afterPmt + interest
            } else {
                interest = opening * periodicRate
                closing = opening + interest + input.pmt
            }
            val principalComponent = closing - opening // Net balance reduction/change
            cumInterest += interest
            cumPrincipal += principalComponent
            rows.add(
                ScheduleRow(
                    period = period,
                    beginningBalance = NumberFormatter.sanitizeZero(opening),
                    payment = NumberFormatter.sanitizeZero(input.pmt),
                    interest = NumberFormatter.sanitizeZero(interest),
                    principalChange = NumberFormatter.sanitizeZero(principalComponent),
                    endingBalance = NumberFormatter.sanitizeZero(closing),
                    cumulativeInterest = NumberFormatter.sanitizeZero(cumInterest),
                    cumulativePrincipal = NumberFormatter.sanitizeZero(cumPrincipal)
                )
            )
            balance = closing
        }
        return rows
    }

    private fun buildTimeline(input: TvmInput): List<TimelineEntry> {
        val nRounded = input.n.roundToInt().coerceAtLeast(0)
        val entries = mutableListOf<TimelineEntry>()
        val isBegin = input.paymentTiming == PaymentTiming.BEGIN
        val cf0 = input.pv + if (isBegin && nRounded > 0) input.pmt else 0.0
        entries.add(TimelineEntry("t = 0", 0.0, cf0, if (isBegin && input.pmt != 0.0) "PV + PMT" else "PV"))

        if (nRounded <= 6) {
            for (t in 1 until nRounded) {
                entries.add(TimelineEntry("t = $t", t.toDouble(), input.pmt, "PMT"))
            }
            if (nRounded > 0) {
                val cfN = input.fv + if (!isBegin) input.pmt else 0.0
                entries.add(TimelineEntry("t = $nRounded", nRounded.toDouble(), cfN, if (!isBegin && input.pmt != 0.0) "PMT + FV" else "FV"))
            }
        } else {
            entries.add(TimelineEntry("t = 1", 1.0, input.pmt, "PMT"))
            entries.add(TimelineEntry("t = 2", 2.0, input.pmt, "PMT"))
            entries.add(TimelineEntry("···", nRounded / 2.0, input.pmt, "${nRounded - 3} periods"))
            val cfN = input.fv + if (!isBegin) input.pmt else 0.0
            entries.add(TimelineEntry("t = $nRounded", nRounded.toDouble(), cfN, if (!isBegin && input.pmt != 0.0) "PMT + FV" else "FV"))
        }
        return entries
    }

    private fun buildChartPoints(input: TvmInput, schedule: List<ScheduleRow>): List<ChartPoint> {
        if (schedule.isEmpty()) return emptyList()
        val step = (schedule.size / 24).coerceAtLeast(1)
        val points = mutableListOf(
            ChartPoint(0, "0", abs(input.pv), 0.0, abs(input.pv))
        )
        schedule.forEachIndexed { idx, row ->
            if ((idx + 1) % step == 0 || idx == schedule.lastIndex) {
                val totalAbs = abs(row.endingBalance)
                val interestAbs = abs(row.cumulativeInterest)
                val principalAbs = (totalAbs - interestAbs).coerceAtLeast(0.0)
                points.add(ChartPoint(row.period, "${row.period}", principalAbs, interestAbs, totalAbs))
            }
        }
        return points
    }

    private fun buildSteps(
        solved: TvmVariable,
        c: TvmInput,
        r: Double,
        ear: Double
    ): List<MathStep> {
        val f = { v: Double -> NumberFormatter.format(v, 6) }
        val fp = { v: Double -> NumberFormatter.formatPercent(v * 100.0, 6) }
        val rateExpr = if (c.rateType == InterestRateType.EFFECTIVE) {
            "r = (1 + EAR)^(1 / P/Y) - 1 = ${fp(r)}"
        } else {
            "r = (1 + j / C/Y)^(C/Y / P/Y) - 1 = ${fp(r)}"
        }
        val tVal = c.paymentTiming.typeFactor.toInt()
        return listOf(
            MathStep(
                1,
                "Effective Payment-Period Rate (r)",
                rateExpr,
                "Rate Type: ${c.rateType.displayName} | EAR = ${fp(ear)} | P/Y = ${f(c.py)}, C/Y = ${f(c.cy)}."
            ),
            MathStep(
                2,
                "Standard TVM Equation (T = $tVal)",
                "PV·(1+r)^N + PMT·[((1+r)^N - 1)/r]·(1+r)^$tVal + FV = 0",
                "Payment timing: ${c.paymentTiming.displayName}."
            ),
            MathStep(
                3,
                "Solved ${solved.label} (${solved.buttonLabel})",
                "${solved.symbol} = ${if (solved == TvmVariable.IY) "${f(c.iy)}%" else f(when (solved) {
                    TvmVariable.PV -> c.pv
                    TvmVariable.PMT -> c.pmt
                    TvmVariable.FV -> c.fv
                    TvmVariable.N -> c.n
                    TvmVariable.IY -> c.iy
                })}",
                "Duration: ${f(c.n)} payment periods (${f(c.n / c.py)} years)."
            )
        )
    }

    fun getFormulaExplanation(
        target: TvmVariable,
        timing: PaymentTiming,
        rateType: InterestRateType = InterestRateType.NOMINAL
    ): FormulaExplanation {
        val t = timing.typeFactor.toInt()
        val rateFormula = if (rateType == InterestRateType.EFFECTIVE) {
            "Effective Annual Rate: r = (1 + EAR)^(1 / P/Y) - 1"
        } else {
            "Nominal Rate j: r = (1 + j / C/Y)^(C/Y / P/Y) - 1"
        }
        return FormulaExplanation(
            title = "TVM Formula - Solving for ${target.buttonLabel}",
            primaryFormula = "PV·(1 + r)^N + PMT·[((1 + r)^N - 1) / r]·(1 + r)^$t + FV = 0",
            periodicRateFormula = rateFormula,
            variableDefinitions = listOf(
                "PV" to "Present Value at t = 0",
                "PMT" to "Periodic Payment per payment period",
                "FV" to "Future Value at t = N",
                "r" to "Effective interest rate per payment period",
                "N" to "Number of payment periods (Years × P/Y)",
                "T" to "0 for End of period, 1 for Beginning of period"
            ),
            signConventionNote = "Outflows (deposits, investments, loan payments) are negative (-); inflows (loan proceeds, maturity payouts) are positive (+)."
        )
    }
}
