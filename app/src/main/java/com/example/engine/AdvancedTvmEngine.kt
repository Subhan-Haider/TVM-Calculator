package apps.subhanh.com.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.pow
import kotlin.math.roundToInt

enum class SimpleInterestTarget(val label: String) { FV("Future Value"), PV("Present Value"), RATE("Annual Rate (%)"), TIME("Time (Years)") }
enum class ContinuousTarget(val label: String) { FV("Future Value"), PV("Present Value"), RATE("Nominal Rate (%)"), TIME("Time (Years)") }
enum class AnnuityVariant(val label: String) {
    ORDINARY("Ordinary Annuity (END)"),
    DUE("Annuity Due (BEGIN)"),
    DEFERRED("Deferred Annuity"),
    GROWING("Growing Annuity")
}

/**
 * Advanced Time Value of Money mathematics engine.
 * Strictly dedicated to TVM topics: simple/compound/continuous interest,
 * ordinary/due/deferred/growing annuities, perpetuities, rate conversions,
 * variable interest rates, inflation-adjusted TVM, uneven cash flows, and scenario comparisons.
 */
object AdvancedTvmEngine {

    private const val EPS = 1e-12

    fun solveSimpleInterest(
        target: SimpleInterestTarget,
        pv: Double,
        fv: Double,
        annualRatePercent: Double,
        years: Double
    ): AdvancedTvmResult {
        val r = annualRatePercent / 100.0
        val computedPv: Double
        val computedFv: Double
        val computedRatePct: Double
        val computedYears: Double

        when (target) {
            SimpleInterestTarget.FV -> {
                if (years < 0.0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Time in years must be non-negative."))
                computedPv = pv
                computedRatePct = annualRatePercent
                computedYears = years
                computedFv = pv * (1.0 + r * years)
            }
            SimpleInterestTarget.PV -> {
                val denom = 1.0 + r * years
                if (abs(denom) < EPS) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("1 + r·t cannot be zero."))
                computedFv = fv
                computedRatePct = annualRatePercent
                computedYears = years
                computedPv = fv / denom
            }
            SimpleInterestTarget.RATE -> {
                if (abs(pv) < EPS || abs(years) < EPS) {
                    return AdvancedTvmResult.Failure(TvmError.InvalidDomain("PV and time must both be non-zero to solve for simple interest rate."))
                }
                computedPv = pv
                computedFv = fv
                computedYears = years
                computedRatePct = ((fv / pv) - 1.0) / years * 100.0
            }
            SimpleInterestTarget.TIME -> {
                if (abs(pv) < EPS || abs(r) < EPS) {
                    return AdvancedTvmResult.Failure(TvmError.InvalidDomain("PV and interest rate must both be non-zero to solve for time."))
                }
                computedPv = pv
                computedFv = fv
                computedRatePct = annualRatePercent
                computedYears = ((fv / pv) - 1.0) / r
            }
        }

        val interest = computedFv - computedPv
        val nTicks = computedYears.roundToInt().coerceIn(1, 30)
        val chartPoints = (0..nTicks).map { yr ->
            val tVal = computedYears * yr / nTicks.toDouble()
            val intAtT = computedPv * (computedRatePct / 100.0) * tVal
            ChartPoint(yr, "${NumberFormatter.format(tVal, 1)}y", abs(computedPv), abs(intAtT), abs(computedPv + intAtT))
        }
        val headline = when (target) {
            SimpleInterestTarget.FV -> Triple("Future Value (FV)", computedFv, false)
            SimpleInterestTarget.PV -> Triple("Present Value (PV)", computedPv, false)
            SimpleInterestTarget.RATE -> Triple("Annual Simple Rate (r)", computedRatePct, true)
            SimpleInterestTarget.TIME -> Triple("Time Horizon (t years)", computedYears, false)
        }
        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.SIMPLE_INTEREST,
            headlineLabel = headline.first,
            headlineValue = NumberFormatter.sanitizeZero(headline.second),
            headlineIsPercent = headline.third,
            headlineIsCount = target == SimpleInterestTarget.TIME,
            metrics = listOf(
                AdvancedMetric("Present Value (PV)", computedPv),
                AdvancedMetric("Future Value (FV)", computedFv),
                AdvancedMetric("Total Simple Interest (I)", interest),
                AdvancedMetric("Annual Rate", computedRatePct, isPercent = true),
                AdvancedMetric("Duration (Years)", computedYears, isCount = true)
            ),
            steps = listOf(
                MathStep(1, "Simple Interest Identity", "FV = PV × (1 + r × t)", "Interest accrues linearly on original principal only."),
                MathStep(2, "Substitute Known Values", "PV=${f(computedPv)}, r=${f(computedRatePct)}%, t=${f(computedYears)} yrs", "Interest I = PV × r × t = ${f(interest)}"),
                MathStep(3, "Final Result", "${headline.first} = ${f(headline.second)}", "Exact linear growth without intermediate rounding.")
            ),
            formula = FormulaExplanation(
                title = "Simple Interest Formula",
                primaryFormula = "FV = PV · (1 + r · t),   I = PV · r · t",
                periodicRateFormula = "r = (FV / PV - 1) / t",
                variableDefinitions = listOf("PV" to "Initial principal", "r" to "Annual simple interest rate (decimal)", "t" to "Time in years", "I" to "Total simple interest earned"),
                signConventionNote = "Simple interest uses positive principal magnitudes; FV = PV + I."
            ),
            timeline = listOf(
                TimelineEntry("t = 0", 0.0, -computedPv, "Principal"),
                TimelineEntry("t = ${f(computedYears)}y", computedYears, computedFv, "Maturity")
            ),
            chartPoints = chartPoints
        )
    }

    fun solveCompoundInterest(
        pv: Double,
        annualNominalPercent: Double,
        years: Double,
        compoundingPerYear: Double
    ): AdvancedTvmResult {
        if (compoundingPerYear <= 0.0 || years < 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Compounding frequency must be > 0 and years must be >= 0."))
        }
        val periodicRate = (annualNominalPercent / 100.0) / compoundingPerYear
        if (1.0 + periodicRate <= 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Periodic rate must exceed -100%."))
        }
        val totalPeriods = years * compoundingPerYear
        val logGrowth = totalPeriods * ln1p(periodicRate)
        if (abs(logGrowth) > 700.0) {
            return AdvancedTvmResult.Failure(TvmError.NumericOverflow("Compounding factor overflows numeric limits."))
        }
        val fv = pv * exp(logGrowth)
        val totalInterest = fv - pv
        val earPercent = expm1(compoundingPerYear * ln1p(periodicRate)) * 100.0
        val simpleEquivalent = pv * (1.0 + (annualNominalPercent / 100.0) * years)
        val compoundingBonus = fv - simpleEquivalent

        val samples = 20
        val chartPoints = (0..samples).map { k ->
            val t = years * k / samples.toDouble()
            val valT = pv * exp(t * compoundingPerYear * ln1p(periodicRate))
            ChartPoint(k, "${NumberFormatter.format(t, 1)}y", abs(pv), abs(valT - pv), abs(valT))
        }
        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.COMPOUND_INTEREST,
            headlineLabel = "Compounded Future Value",
            headlineValue = NumberFormatter.sanitizeZero(fv),
            metrics = listOf(
                AdvancedMetric("Total Interest Earned", totalInterest),
                AdvancedMetric("Effective Annual Rate (EAR)", earPercent, isPercent = true),
                AdvancedMetric("Total Compounding Periods", totalPeriods, isCount = true),
                AdvancedMetric("Interest-on-Interest Bonus", compoundingBonus)
            ),
            steps = listOf(
                MathStep(1, "Compute Periodic Rate & Total Periods", "i = ${f(annualNominalPercent)}% / ${f(compoundingPerYear)} = ${f(periodicRate * 100)}%;  m·t = ${f(totalPeriods)}", "Compounded ${f(compoundingPerYear)} times per year."),
                MathStep(2, "Apply Compound Growth Factor", "FV = ${f(pv)} × (1 + ${f(periodicRate)})^${f(totalPeriods)}", "Growth multiplier = ${f(exp(logGrowth))}"),
                MathStep(3, "Compute Total Interest & EAR", "FV = ${f(fv)};  EAR = ${f(earPercent)}%", "Compounding earns ${f(compoundingBonus)} more than simple interest.")
            ),
            formula = FormulaExplanation(
                title = "Discrete Compound Interest",
                primaryFormula = "FV = PV · (1 + r / m)^(m · t)",
                periodicRateFormula = "EAR = (1 + r / m)^m - 1",
                variableDefinitions = listOf("PV" to "Present principal", "r" to "Nominal annual rate", "m" to "Compounding periods per year", "t" to "Time in years"),
                signConventionNote = "Evaluated via exp(m·t·ln(1 + r/m)) for numerical stability."
            ),
            timeline = listOf(
                TimelineEntry("t = 0", 0.0, -pv, "Deposit"),
                TimelineEntry("t = ${f(years)}y", years, fv, "Compounded FV")
            ),
            chartPoints = chartPoints
        )
    }

    fun solveContinuousCompounding(
        target: ContinuousTarget,
        pv: Double,
        fv: Double,
        annualRatePercent: Double,
        years: Double
    ): AdvancedTvmResult {
        val r = annualRatePercent / 100.0
        val outPv: Double
        val outFv: Double
        val outRatePct: Double
        val outYears: Double

        when (target) {
            ContinuousTarget.FV -> {
                val exponent = r * years
                if (abs(exponent) > 700.0) return AdvancedTvmResult.Failure(TvmError.NumericOverflow("e^(r·t) overflowed."))
                outPv = pv; outRatePct = annualRatePercent; outYears = years
                outFv = pv * exp(exponent)
            }
            ContinuousTarget.PV -> {
                val exponent = -r * years
                if (abs(exponent) > 700.0) return AdvancedTvmResult.Failure(TvmError.NumericOverflow("e^(-r·t) overflowed."))
                outFv = fv; outRatePct = annualRatePercent; outYears = years
                outPv = fv * exp(exponent)
            }
            ContinuousTarget.RATE -> {
                if (abs(years) < EPS || pv == 0.0 || fv / pv <= 0.0) {
                    return AdvancedTvmResult.Failure(TvmError.InvalidDomain("PV and FV must be non-zero with the same sign, and t != 0."))
                }
                outPv = pv; outFv = fv; outYears = years
                outRatePct = (ln(fv / pv) / years) * 100.0
            }
            ContinuousTarget.TIME -> {
                if (abs(r) < EPS || pv == 0.0 || fv / pv <= 0.0) {
                    return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Rate must be non-zero, and PV & FV must share the same sign."))
                }
                outPv = pv; outFv = fv; outRatePct = annualRatePercent
                outYears = ln(fv / pv) / r
            }
        }
        val earContinuous = expm1(outRatePct / 100.0) * 100.0
        val interest = outFv - outPv
        val samples = 20
        val chartPoints = (0..samples).map { k ->
            val t = outYears.coerceAtLeast(0.0) * k / samples.toDouble()
            val v = outPv * exp((outRatePct / 100.0) * t)
            ChartPoint(k, "${NumberFormatter.format(t, 1)}y", abs(outPv), abs(v - outPv), abs(v))
        }
        val headline = when (target) {
            ContinuousTarget.FV -> Triple("Continuous FV", outFv, false)
            ContinuousTarget.PV -> Triple("Continuous PV", outPv, false)
            ContinuousTarget.RATE -> Triple("Continuous Nominal Rate (r)", outRatePct, true)
            ContinuousTarget.TIME -> Triple("Time Horizon (Years)", outYears, false)
        }
        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.CONTINUOUS_COMPOUNDING,
            headlineLabel = headline.first,
            headlineValue = NumberFormatter.sanitizeZero(headline.second),
            headlineIsPercent = headline.third,
            headlineIsCount = target == ContinuousTarget.TIME,
            metrics = listOf(
                AdvancedMetric("Present Value", outPv),
                AdvancedMetric("Future Value", outFv),
                AdvancedMetric("Continuous Interest", interest),
                AdvancedMetric("Effective Annual Rate (e^r - 1)", earContinuous, isPercent = true)
            ),
            steps = listOf(
                MathStep(1, "Continuous Compounding Limit", "FV = PV · e^(r · t)", "Limiting case as compounding frequency m → ∞."),
                MathStep(2, "Evaluate Exponential", "r·t = ${f((outRatePct / 100.0) * outYears)},  e^(r·t) = ${f(exp((outRatePct / 100.0) * outYears))}", "EAR = e^r - 1 = ${f(earContinuous)}%"),
                MathStep(3, "Solved Value", "${headline.first} = ${f(headline.second)}", "Total continuous interest = ${f(interest)}.")
            ),
            formula = FormulaExplanation(
                title = "Continuous Compounding",
                primaryFormula = "FV = PV · e^(r · t),   PV = FV · e^(-r · t)",
                periodicRateFormula = "EAR = e^r - 1;   r = ln(FV / PV) / t",
                variableDefinitions = listOf("e" to "Euler's constant (≈ 2.718281828)", "r" to "Continuous annual force of interest", "t" to "Time in years"),
                signConventionNote = "PV and FV share the same sign in standalone growth equations."
            ),
            timeline = listOf(
                TimelineEntry("t = 0", 0.0, -outPv, "Start"),
                TimelineEntry("t = ${f(outYears)}y", outYears, outFv, "Continuous FV")
            ),
            chartPoints = chartPoints
        )
    }

    fun solveAnnuity(
        variant: AnnuityVariant,
        pmt: Double,
        periodicRatePercent: Double,
        periods: Int,
        deferralPeriods: Int = 0,
        growthRatePercent: Double = 0.0,
        timingForDeferredOrGrowing: PaymentTiming = PaymentTiming.END
    ): AdvancedTvmResult {
        if (periods <= 0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Number of payment periods must be a positive integer."))
        if (deferralPeriods < 0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Deferral periods cannot be negative."))
        val i = periodicRatePercent / 100.0
        val g = growthRatePercent / 100.0
        if (1.0 + i <= 0.0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Periodic interest rate must exceed -100%."))
        if (variant == AnnuityVariant.GROWING && 1.0 + g <= 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Growth rate per period must exceed -100%."))
        }

        val pv: Double
        val fv: Double
        val totalPayments: Double
        val formulaStr: String
        val stepDesc: String
        val schedule = mutableListOf<ScheduleRow>()
        val timeline = mutableListOf<TimelineEntry>()

        when (variant) {
            AnnuityVariant.ORDINARY, AnnuityVariant.DUE -> {
                val isDue = variant == AnnuityVariant.DUE
                val k = if (isDue) 1.0 + i else 1.0
                if (abs(i) < EPS) {
                    pv = pmt * periods
                    fv = pmt * periods
                } else {
                    pv = pmt * k * (-expm1(-periods * ln1p(i)) / i)
                    fv = pmt * k * (expm1(periods * ln1p(i)) / i)
                }
                totalPayments = pmt * periods
                formulaStr = if (isDue) "PV = PMT·(1+i)·[1 - (1+i)^(-N)]/i" else "PV = PMT·[1 - (1+i)^(-N)]/i"
                stepDesc = "Evaluated ${if (isDue) "Annuity Due (BEGIN)" else "Ordinary Annuity (END)"} for $periods periods at i = ${f(periodicRatePercent)}%."
                var bal = 0.0
                var cumInt = 0.0
                for (t in 1..periods.coerceAtMost(360)) {
                    val beg = bal
                    val interest = if (isDue) (beg + pmt) * i else beg * i
                    val end = beg + pmt + interest
                    cumInt += interest
                    schedule.add(ScheduleRow(t, beg, pmt, interest, end - beg, end, cumInt))
                    bal = end
                }
                timeline.add(TimelineEntry("t = 0", 0.0, -pv, "PV"))
                for (t in 1..periods.coerceAtMost(5)) {
                    timeline.add(TimelineEntry("t = $t", t.toDouble(), pmt, "PMT"))
                }
                if (periods > 5) timeline.add(TimelineEntry("t = $periods", periods.toDouble(), pmt, "Final PMT"))
            }
            AnnuityVariant.DEFERRED -> {
                val isDue = timingForDeferredOrGrowing == PaymentTiming.BEGIN
                val k = if (isDue) 1.0 + i else 1.0
                val pvAtDeferralEnd = if (abs(i) < EPS) pmt * periods else pmt * k * (-expm1(-periods * ln1p(i)) / i)
                pv = if (abs(i) < EPS) pvAtDeferralEnd else pvAtDeferralEnd * exp(-deferralPeriods * ln1p(i))
                fv = if (abs(i) < EPS) pmt * periods else pmt * k * (expm1(periods * ln1p(i)) / i)
                totalPayments = pmt * periods
                formulaStr = "PV = PMT·[1 - (1+i)^(-N)]/i × (1+i)^(-d)"
                stepDesc = "PV at end of deferral (t=$deferralPeriods) = ${f(pvAtDeferralEnd)}, then discounted $deferralPeriods periods to t=0."
                timeline.add(TimelineEntry("t = 0", 0.0, -pv, "Deferred PV"))
                if (deferralPeriods > 0) timeline.add(TimelineEntry("t = $deferralPeriods", deferralPeriods.toDouble(), 0.0, "Deferral End"))
                timeline.add(TimelineEntry("t = ${deferralPeriods + 1}", (deferralPeriods + 1).toDouble(), pmt, "1st PMT"))
                timeline.add(TimelineEntry("t = ${deferralPeriods + periods}", (deferralPeriods + periods).toDouble(), pmt, "Last PMT"))
            }
            AnnuityVariant.GROWING -> {
                val isDue = timingForDeferredOrGrowing == PaymentTiming.BEGIN
                val k = if (isDue) 1.0 + i else 1.0
                if (abs(i - g) < 1e-10) {
                    // Exact L'Hopital limit when i == g: PV = PMT * N / (1 + i) * k
                    pv = pmt * periods / (1.0 + i) * k
                    fv = pmt * periods * (1.0 + i).pow(periods - 1) * k
                } else {
                    val ratio = (1.0 + g) / (1.0 + i)
                    pv = pmt * k * (1.0 - ratio.pow(periods)) / (i - g)
                    fv = pv * (1.0 + i).pow(periods)
                }
                totalPayments = if (abs(g) < EPS) pmt * periods else pmt * ((1.0 + g).pow(periods) - 1.0) / g
                formulaStr = if (abs(i - g) < 1e-10) {
                    "When i = g:  PV = PMT · N / (1 + i)"
                } else {
                    "PV = PMT · [1 - ((1+g)/(1+i))^N] / (i - g)"
                }
                stepDesc = "First payment PMT₁ = ${f(pmt)}, growing at g = ${f(growthRatePercent)}% per period for $periods periods."
                var bal = 0.0
                var cumInt = 0.0
                for (t in 1..periods.coerceAtMost(240)) {
                    val cf = pmt * (1.0 + g).pow(t - 1)
                    val beg = bal
                    val interest = if (isDue) (beg + cf) * i else beg * i
                    val end = beg + cf + interest
                    cumInt += interest
                    schedule.add(ScheduleRow(t, beg, cf, interest, end - beg, end, cumInt))
                    bal = end
                }
                timeline.add(TimelineEntry("t = 0", 0.0, -pv, "Growing PV"))
                for (t in 1..periods.coerceAtMost(4)) {
                    val cf = pmt * (1.0 + g).pow(t - 1)
                    timeline.add(TimelineEntry("t = $t", t.toDouble(), cf, "PMT_$t"))
                }
            }
        }

        val chartPoints = if (schedule.isNotEmpty()) {
            val step = (schedule.size / 20).coerceAtLeast(1)
            schedule.filterIndexed { idx, _ -> (idx + 1) % step == 0 || idx == schedule.lastIndex }.map { row ->
                ChartPoint(row.period, "P${row.period}", abs(row.endingBalance - row.cumulativeInterest).coerceAtLeast(0.0), abs(row.cumulativeInterest), abs(row.endingBalance))
            }
        } else emptyList()

        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.ANNUITIES,
            headlineLabel = "Present Value (${variant.label})",
            headlineValue = NumberFormatter.sanitizeZero(pv),
            metrics = listOf(
                AdvancedMetric("Present Value (PV)", pv),
                AdvancedMetric("Future Value (FV)", fv),
                AdvancedMetric("Total Cash Flows Paid", totalPayments),
                AdvancedMetric("Total Interest Component", fv - totalPayments)
            ),
            steps = listOf(
                MathStep(1, "Select Annuity Formula", formulaStr, stepDesc),
                MathStep(2, "Compute Present Value", "PV = ${f(pv)}", "Exact value discounted to t = 0."),
                MathStep(3, "Compute Future Value", "FV = ${f(fv)}", "Total nominal payments = ${f(totalPayments)}.")
            ),
            formula = FormulaExplanation(
                title = variant.label,
                primaryFormula = formulaStr,
                periodicRateFormula = "FV = PV · (1 + i)^N",
                variableDefinitions = listOf("PMT" to "First periodic cash flow", "i" to "Effective periodic rate", "N" to "Number of payments", "d" to "Deferral periods", "g" to "Growth rate per period"),
                signConventionNote = "PV and FV represent the equivalent lump sums of the payment stream."
            ),
            timeline = timeline,
            chartPoints = chartPoints,
            schedule = schedule
        )
    }

    fun solvePerpetuity(
        pmt: Double,
        periodicRatePercent: Double,
        growthRatePercent: Double = 0.0,
        isDue: Boolean = false
    ): AdvancedTvmResult {
        val i = periodicRatePercent / 100.0
        val g = growthRatePercent / 100.0
        if (i <= g) {
            return AdvancedTvmResult.Failure(
                TvmError.InvalidDomain("For a finite perpetuity, periodic discount rate i (${f(periodicRatePercent)}%) must strictly exceed growth rate g (${f(growthRatePercent)}%).")
            )
        }
        val basePv = pmt / (i - g)
        val pv = if (isDue) basePv * (1.0 + i) else basePv
        val isGrowing = abs(g) > EPS
        val formulaStr = when {
            isGrowing && isDue -> "PV = [PMT₁ / (i - g)] · (1 + i)"
            isGrowing -> "PV = PMT₁ / (i - g)"
            isDue -> "PV = PMT / i + PMT = (PMT / i) · (1 + i)"
            else -> "PV = PMT / i"
        }
        val timeline = listOf(
            TimelineEntry("t = 0", 0.0, -pv, "PV"),
            TimelineEntry("t = 1", 1.0, pmt, "PMT₁"),
            TimelineEntry("t = 2", 2.0, pmt * (1.0 + g), "PMT₂"),
            TimelineEntry("t = 3", 3.0, pmt * (1.0 + g).pow(2), "PMT₃"),
            TimelineEntry("t → ∞", 4.0, pmt * (1.0 + g).pow(3), "Perpetual")
        )
        // Convergence curve showing cumulative PV as horizon N grows from 1 to 60 periods
        val chartPoints = (1..20).map { idx ->
            val n = idx * 3
            val partialPv = if (isGrowing) {
                pmt * (1.0 - ((1.0 + g) / (1.0 + i)).pow(n)) / (i - g) * (if (isDue) 1.0 + i else 1.0)
            } else {
                pmt * (-expm1(-n * ln1p(i)) / i) * (if (isDue) 1.0 + i else 1.0)
            }
            ChartPoint(n, "N=$n", abs(partialPv), abs(pv - partialPv).coerceAtLeast(0.0), abs(pv))
        }
        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.PERPETUITIES,
            headlineLabel = if (isGrowing) "Growing Perpetuity PV" else "Perpetuity PV",
            headlineValue = NumberFormatter.sanitizeZero(pv),
            metrics = listOf(
                AdvancedMetric("Spread (i - g)", (i - g) * 100.0, isPercent = true),
                AdvancedMetric("Capitalization Multiple", pv / (if (abs(pmt) > EPS) pmt else 1.0), isCount = true),
                AdvancedMetric("First Payment (PMT₁)", pmt),
                AdvancedMetric("Period 2 Payment", pmt * (1.0 + g))
            ),
            steps = listOf(
                MathStep(1, "Verify Convergence Condition", "i (${f(periodicRatePercent)}%) > g (${f(growthRatePercent)}%)", "Series converges strictly when i > g."),
                MathStep(2, "Compute Perpetuity Value", formulaStr, "Denominator (i - g) = ${f((i - g) * 100)}%"),
                MathStep(3, "Result", "PV = ${f(pv)}", if (isDue) "Adjusted by (1 + i) for beginning-of-period timing." else "Ordinary end-of-period perpetuity.")
            ),
            formula = FormulaExplanation(
                title = if (isGrowing) "Growing Perpetuity (Gordon Growth)" else "Level Perpetuity",
                primaryFormula = formulaStr,
                periodicRateFormula = "Implied discount rate: i = (PMT₁ / PV) + g",
                variableDefinitions = listOf("PMT₁" to "First cash flow at t = 1", "i" to "Periodic discount rate", "g" to "Constant periodic growth rate (g < i)"),
                signConventionNote = "PV approaches PMT / (i - g) asymptotically as N → ∞."
            ),
            timeline = timeline,
            chartPoints = chartPoints
        )
    }

    fun convertRates(
        inputRatePercent: Double,
        compoundingPerYear: Double,
        fromNominalToEffective: Boolean
    ): AdvancedTvmResult {
        if (compoundingPerYear <= 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidFrequency("Compounding periods per year (C/Y) must be positive."))
        }
        val rIn = inputRatePercent / 100.0
        val nominalPct: Double
        val effectivePct: Double
        val continuousPct: Double
        val periodicPct: Double

        if (fromNominalToEffective) {
            val rComp = rIn / compoundingPerYear
            if (1.0 + rComp <= 0.0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Periodic rate cannot be <= -100%."))
            nominalPct = inputRatePercent
            effectivePct = expm1(compoundingPerYear * ln1p(rComp)) * 100.0
            continuousPct = ln1p(effectivePct / 100.0) * 100.0
            periodicPct = rComp * 100.0
        } else {
            if (1.0 + rIn <= 0.0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Effective annual rate must exceed -100%."))
            effectivePct = inputRatePercent
            val rComp = expm1(ln1p(rIn) / compoundingPerYear)
            nominalPct = rComp * compoundingPerYear * 100.0
            continuousPct = ln1p(rIn) * 100.0
            periodicPct = rComp * 100.0
        }

        // Compare EAR across common compounding frequencies for the nominal rate
        val freqs = listOf(1.0 to "Ann", 2.0 to "Semi", 4.0 to "Qtr", 12.0 to "Mo", 365.0 to "Daily")
        val chartPoints = freqs.mapIndexed { idx, (m, lbl) ->
            val earM = expm1(m * ln1p((nominalPct / 100.0) / m)) * 100.0
            ChartPoint(idx, lbl, abs(nominalPct), abs(earM - nominalPct).coerceAtLeast(0.0), abs(earM))
        }

        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.RATE_CONVERSION,
            headlineLabel = if (fromNominalToEffective) "Effective Annual Rate (EAR)" else "Nominal Annual Rate (NOM)",
            headlineValue = NumberFormatter.sanitizeZero(if (fromNominalToEffective) effectivePct else nominalPct),
            headlineIsPercent = true,
            metrics = listOf(
                AdvancedMetric("Nominal Rate (NOM)", nominalPct, isPercent = true),
                AdvancedMetric("Effective Annual Rate (EAR)", effectivePct, isPercent = true),
                AdvancedMetric("Continuous Equivalent (ln(1+EAR))", continuousPct, isPercent = true),
                AdvancedMetric("Periodic Rate (NOM / C/Y)", periodicPct, isPercent = true)
            ),
            steps = listOf(
                MathStep(1, "Conversion Formula", if (fromNominalToEffective) "EAR = (1 + NOM/m)^m - 1" else "NOM = m · [(1 + EAR)^(1/m) - 1]", "Compounding frequency m = ${f(compoundingPerYear)} per year."),
                MathStep(2, "Compute Equivalent Rate", "Periodic rate = ${f(periodicPct)}%", "NOM = ${f(nominalPct)}% ↔ EAR = ${f(effectivePct)}%"),
                MathStep(3, "Continuous Force of Interest", "δ = ln(1 + EAR) = ${f(continuousPct)}%", "Equivalent continuously compounded annual rate.")
            ),
            formula = FormulaExplanation(
                title = "Effective vs. Nominal Interest Rate",
                primaryFormula = "EAR = (1 + NOM / m)^m - 1",
                periodicRateFormula = "NOM = m · ((1 + EAR)^(1 / m) - 1);   δ = ln(1 + EAR)",
                variableDefinitions = listOf("NOM" to "Quoted nominal annual interest rate", "EAR" to "Effective annual interest rate", "m" to "Compounding periods per year", "δ" to "Continuous equivalent rate"),
                signConventionNote = "Higher compounding frequencies increase EAR for any positive nominal rate."
            ),
            chartPoints = chartPoints
        )
    }

    fun solveVariableRates(
        initialPv: Double,
        phases: List<VariableRatePhase>
    ): AdvancedTvmResult {
        if (phases.isEmpty()) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Add at least one interest rate phase."))
        }
        var currentVal = initialPv
        var totalYears = 0.0
        val timeline = mutableListOf(TimelineEntry("t = 0", 0.0, -initialPv, "Initial PV"))
        val chartPoints = mutableListOf(ChartPoint(0, "Start", abs(initialPv), 0.0, abs(initialPv)))
        val steps = mutableListOf<MathStep>()

        phases.forEachIndexed { idx, phase ->
            if (phase.years < 0.0 || phase.compoundingPerYear <= 0.0) {
                return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Phase ${idx + 1} must have non-negative duration and positive compounding frequency."))
            }
            val rComp = (phase.annualNominalRatePercent / 100.0) / phase.compoundingPerYear
            if (1.0 + rComp <= 0.0) {
                return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Phase ${idx + 1} periodic rate cannot be <= -100%."))
            }
            val factor = exp(phase.years * phase.compoundingPerYear * ln1p(rComp))
            val nextVal = currentVal * factor
            totalYears += phase.years
            steps.add(
                MathStep(
                    idx + 1,
                    "${phase.label} (${f(phase.annualNominalRatePercent)}%, ${f(phase.years)} yrs)",
                    "${f(currentVal)} × (1 + ${f(rComp)})^${f(phase.years * phase.compoundingPerYear)} = ${f(nextVal)}",
                    "Phase growth factor = ${f(factor)}"
                )
            )
            currentVal = nextVal
            timeline.add(TimelineEntry("t=${f(totalYears)}y", totalYears, currentVal, phase.label))
            chartPoints.add(ChartPoint(idx + 1, "P${idx + 1}", abs(initialPv), abs(currentVal - initialPv), abs(currentVal)))
        }

        val overallGrowth = if (abs(initialPv) > EPS) currentVal / initialPv else 1.0
        val cagrPercent = if (totalYears > EPS && overallGrowth > 0.0) {
            expm1(ln(overallGrowth) / totalYears) * 100.0
        } else 0.0

        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.VARIABLE_RATES,
            headlineLabel = "Final Future Value (Multi-Rate)",
            headlineValue = NumberFormatter.sanitizeZero(currentVal),
            metrics = listOf(
                AdvancedMetric("Initial Principal", initialPv),
                AdvancedMetric("Total Compounded Interest", currentVal - initialPv),
                AdvancedMetric("Equivalent Constant CAGR", cagrPercent, isPercent = true),
                AdvancedMetric("Total Horizon (Years)", totalYears, isCount = true)
            ),
            steps = steps,
            formula = FormulaExplanation(
                title = "Multi-Phase Variable Interest Compounding",
                primaryFormula = "FV = PV · ∏ (1 + r_k / m_k)^(m_k · t_k)",
                periodicRateFormula = "Equivalent Constant Rate (CAGR) = (FV / PV)^(1 / Σt_k) - 1",
                variableDefinitions = listOf("r_k" to "Nominal rate in phase k", "m_k" to "Compounding frequency in phase k", "t_k" to "Duration (years) of phase k"),
                signConventionNote = "Each phase compounds sequentially on the ending balance of the previous phase."
            ),
            timeline = timeline,
            chartPoints = chartPoints
        )
    }

    fun solveInflationAdjusted(
        pv: Double,
        nominalAnnualRatePercent: Double,
        annualInflationPercent: Double,
        years: Double
    ): AdvancedTvmResult {
        if (years < 0.0) return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Years must be non-negative."))
        val rNom = nominalAnnualRatePercent / 100.0
        val pi = annualInflationPercent / 100.0
        if (1.0 + pi <= 0.0 || 1.0 + rNom <= 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Nominal return and inflation rates must exceed -100%."))
        }
        // Exact Fisher Equation: (1 + r_real) = (1 + r_nom) / (1 + pi)
        val rReal = (1.0 + rNom) / (1.0 + pi) - 1.0
        val nominalFv = pv * exp(years * ln1p(rNom))
        val realFv = pv * exp(years * ln1p(rReal))
        val purchasingPowerOfNominalPv = pv * exp(-years * ln1p(pi))
        val inflationErosion = nominalFv - realFv

        val samples = 16
        val chartPoints = (0..samples).map { k ->
            val t = years * k / samples.toDouble()
            val nomT = pv * exp(t * ln1p(rNom))
            val realT = pv * exp(t * ln1p(rReal))
            ChartPoint(k, "${NumberFormatter.format(t, 1)}y", abs(realT), abs(nomT - realT).coerceAtLeast(0.0), abs(nomT))
        }

        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.INFLATION_ADJUSTED,
            headlineLabel = "Inflation-Adjusted (Real) FV",
            headlineValue = NumberFormatter.sanitizeZero(realFv),
            metrics = listOf(
                AdvancedMetric("Nominal Future Value", nominalFv),
                AdvancedMetric("Real Annual Rate (Fisher)", rReal * 100.0, isPercent = true),
                AdvancedMetric("Purchasing Power Erosion", inflationErosion),
                AdvancedMetric("Real Value of Uninvested PV", purchasingPowerOfNominalPv)
            ),
            steps = listOf(
                MathStep(1, "Exact Fisher Equation", "r_real = (1 + ${f(nominalAnnualRatePercent)}%) / (1 + ${f(annualInflationPercent)}%) - 1 = ${f(rReal * 100)}%", "Avoids the linear approximation r_nom - π."),
                MathStep(2, "Compute Nominal FV", "FV_nom = ${f(pv)} × (1 + ${f(rNom)})^${f(years)} = ${f(nominalFv)}", "Future dollars unadjusted for inflation."),
                MathStep(3, "Deflate to Today's Purchasing Power", "FV_real = FV_nom / (1 + π)^t = ${f(realFv)}", "Real purchasing power in today's currency.")
            ),
            formula = FormulaExplanation(
                title = "Inflation-Adjusted TVM (Fisher Equation)",
                primaryFormula = "r_real = [(1 + r_nom) / (1 + π)] - 1;   FV_real = PV · (1 + r_real)^t",
                periodicRateFormula = "FV_real = FV_nom / (1 + π)^t",
                variableDefinitions = listOf("r_nom" to "Nominal annual return", "π" to "Expected annual inflation rate", "r_real" to "Exact real annual return", "FV_real" to "Purchasing power in today's dollars"),
                signConventionNote = "Uses exact Fisher compounding rather than approximate subtraction."
            ),
            timeline = listOf(
                TimelineEntry("t = 0", 0.0, -pv, "Today's PV"),
                TimelineEntry("Real FV", years, realFv, "Today's Dollars"),
                TimelineEntry("Nom FV", years, nominalFv, "Nominal Dollars")
            ),
            chartPoints = chartPoints
        )
    }

    fun solveUnevenCashFlows(
        discountRatePercent: Double,
        cashFlows: List<Double>
    ): AdvancedTvmResult {
        if (cashFlows.isEmpty()) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Enter at least one cash flow (CF₀)."))
        }
        val i = discountRatePercent / 100.0
        if (1.0 + i <= 0.0) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Discount rate per period must exceed -100%."))
        }
        val lastPeriod = cashFlows.lastIndex
        var totalPv = 0.0
        var totalFv = 0.0
        var undiscountedSum = 0.0
        val timeline = mutableListOf<TimelineEntry>()
        val chartPoints = mutableListOf<ChartPoint>()
        var runningPv = 0.0

        cashFlows.forEachIndexed { t, cf ->
            val pvT = if (abs(i) < EPS) cf else cf * exp(-t * ln1p(i))
            val fvT = if (abs(i) < EPS) cf else cf * exp((lastPeriod - t) * ln1p(i))
            totalPv += pvT
            totalFv += fvT
            undiscountedSum += cf
            runningPv += pvT
            timeline.add(TimelineEntry("t = $t", t.toDouble(), cf, "PV: ${NumberFormatter.format(pvT, 2)}"))
            chartPoints.add(ChartPoint(t, "CF$t", abs(runningPv), abs(fvT), abs(totalPv)))
        }

        val pvInflows = cashFlows.mapIndexed { t, cf -> if (cf > 0) cf * exp(-t * ln1p(i)) else 0.0 }.sum()
        val pvOutflows = cashFlows.mapIndexed { t, cf -> if (cf < 0) cf * exp(-t * ln1p(i)) else 0.0 }.sum()

        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.UNEVEN_CASH_FLOWS,
            headlineLabel = "Present Value of Cash Flows (PV / NPV)",
            headlineValue = NumberFormatter.sanitizeZero(totalPv),
            metrics = listOf(
                AdvancedMetric("Net Present Value (t = 0)", totalPv),
                AdvancedMetric("Terminal Future Value (t = $lastPeriod)", totalFv),
                AdvancedMetric("Sum of Undiscounted CFs", undiscountedSum),
                AdvancedMetric("PV of Positive Inflows", pvInflows),
                AdvancedMetric("PV of Negative Outflows", pvOutflows)
            ),
            steps = listOf(
                MathStep(1, "Discount Each Cash Flow to t = 0", "PV = Σ CF_t / (1 + ${f(discountRatePercent)}%)^t for t = 0..$lastPeriod", "Evaluated ${cashFlows.size} uneven cash flow periods."),
                MathStep(2, "Sum Discounted Present Values", "PV = ${f(totalPv)}", "PV(inflows) = ${f(pvInflows)}, PV(outflows) = ${f(pvOutflows)}"),
                MathStep(3, "Compound to Terminal Horizon t = $lastPeriod", "FV = PV × (1 + i)^$lastPeriod = ${f(totalFv)}", "Equivalent lump sum at final period.")
            ),
            formula = FormulaExplanation(
                title = "Uneven Cash Flow Valuation",
                primaryFormula = "PV = Σ [CF_t / (1 + i)^t],   FV = Σ [CF_t · (1 + i)^(N - t)]",
                periodicRateFormula = "FV = PV · (1 + i)^N",
                variableDefinitions = listOf("CF_t" to "Cash flow at period t (t = 0..N)", "i" to "Periodic discount rate", "N" to "Final cash flow period"),
                signConventionNote = "Include initial investment at t = 0 as negative (-) to evaluate Net Present Value."
            ),
            timeline = timeline,
            chartPoints = chartPoints
        )
    }

    fun compareScenarios(scenarios: List<ScenarioInput>): AdvancedTvmResult {
        if (scenarios.size < 2) {
            return AdvancedTvmResult.Failure(TvmError.InvalidDomain("Provide at least 2 TVM scenarios to compare."))
        }
        val items = scenarios.map { sc ->
            when (val res = TvmSolver.solve(sc.targetVariable, sc.input)) {
                is TvmSolveResult.Success -> ScenarioResultItem(
                    name = sc.name,
                    solvedVariable = sc.targetVariable,
                    solvedValue = res.solvedValue,
                    effectiveAnnualRatePercent = res.effectiveAnnualRate * 100.0,
                    totalPayments = res.totalPayments,
                    totalInterest = res.totalInterest
                )
                is TvmSolveResult.Failure -> ScenarioResultItem(
                    name = sc.name,
                    solvedVariable = sc.targetVariable,
                    solvedValue = Double.NaN,
                    effectiveAnnualRatePercent = Double.NaN,
                    totalPayments = Double.NaN,
                    totalInterest = Double.NaN,
                    errorMessage = res.error.message
                )
            }
        }
        val valid = items.filter { it.errorMessage == null }
        if (valid.isEmpty()) {
            return AdvancedTvmResult.Failure(TvmError.NoRealSolution("None of the scenarios produced a valid TVM solution."))
        }
        val diff = if (valid.size >= 2) valid[1].solvedValue - valid[0].solvedValue else 0.0
        val interestDiff = if (valid.size >= 2) valid[1].totalInterest - valid[0].totalInterest else 0.0
        val chartPoints = valid.mapIndexed { idx, item ->
            ChartPoint(idx, item.name, abs(item.solvedValue), abs(item.totalInterest), abs(item.totalPayments))
        }
        return AdvancedTvmResult.Success(
            module = AdvancedTvmModule.SCENARIO_COMPARISON,
            headlineLabel = "Difference (${valid.last().name} − ${valid.first().name})",
            headlineValue = NumberFormatter.sanitizeZero(diff),
            metrics = listOf(
                AdvancedMetric("${valid.first().name} (${valid.first().solvedVariable.symbol})", valid.first().solvedValue),
                AdvancedMetric("${valid.last().name} (${valid.last().solvedVariable.symbol})", valid.last().solvedValue),
                AdvancedMetric("Total Interest Difference", interestDiff)
            ),
            steps = valid.mapIndexed { idx, item ->
                MathStep(
                    idx + 1,
                    item.name,
                    "${item.solvedVariable.symbol} = ${f(item.solvedValue)}",
                    "EAR = ${f(item.effectiveAnnualRatePercent)}%, Total Interest = ${f(item.totalInterest)}"
                )
            },
            formula = FormulaExplanation(
                title = "Side-by-Side TVM Scenario Analysis",
                primaryFormula = "Δ = Result(Scenario B) - Result(Scenario A)",
                periodicRateFormula = "Each scenario independently solves the full TVM equation with its own P/Y, C/Y, and timing.",
                variableDefinitions = listOf("Δ" to "Direct difference in solved target variable", "Total Interest" to "Cumulative interest cost or earnings across N periods"),
                signConventionNote = "Use consistent cash flow signs across scenarios for direct comparison."
            ),
            chartPoints = chartPoints,
            scenarioItems = items
        )
    }

    private fun f(v: Double): String = NumberFormatter.format(v, 4)
}
