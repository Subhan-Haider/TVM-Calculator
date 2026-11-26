package apps.subhanh.com.engine

enum class TvmVariable(
    val symbol: String,
    val buttonLabel: String,
    val label: String,
    val unitHint: String
) {
    PV("PV", "PV", "Present Value", "cash flow"),
    PMT("PMT", "PMT", "Payments", "per period"),
    FV("FV", "FV", "Future Value", "cash flow"),
    IY("I/Y", "RATE", "Annual Interest Rate (%)", "%"),
    N("N", "PERIOD", "Number of Periods", "periods")
}

enum class PaymentTiming(val shortLabel: String, val displayName: String, val typeFactor: Double) {
    END("End", "End of period", 0.0),
    BEGIN("Beginning", "Beginning of period", 1.0)
}

enum class InterestRateType(val displayName: String) {
    NOMINAL("Nominal"),
    EFFECTIVE("Effective")
}

enum class CompoundingFrequency(
    val displayName: String,
    val shortLabel: String,
    val periodsPerYear: Double
) {
    ANNUALLY("Annually", "Annual (1/yr)", 1.0),
    SEMIANNUALLY("Semiannually", "Semiannual (2/yr)", 2.0),
    QUARTERLY("Quarterly", "Quarterly (4/yr)", 4.0),
    MONTHLY("Monthly", "Monthly (12/yr)", 12.0),
    SEMIMONTHLY("Semimonthly", "Semimonthly (24/yr)", 24.0),
    BIWEEKLY("Biweekly", "Biweekly (26/yr)", 26.0),
    WEEKLY("Weekly", "Weekly (52/yr)", 52.0),
    DAILY("Daily", "Daily (365/yr)", 365.0);

    companion object {
        fun fromPeriodsPerYear(value: Double): CompoundingFrequency =
            entries.minByOrNull { kotlin.math.abs(it.periodsPerYear - value) } ?: MONTHLY
    }
}

enum class NumberFormatStyle(val displayName: String, val example: String) {
    STANDARD("Standard (1,234.56)", "1,234.56"),
    EUROPEAN("European (1.234,56)", "1.234,56"),
    SPACE("Space Grouped (1 234.56)", "1 234.56"),
    PLAIN("Plain (1234.56)", "1234.56")
}

data class TvmInput(
    val n: Double = 0.0,
    val iy: Double = 0.0,
    val pv: Double = 0.0,
    val pmt: Double = 0.0,
    val fv: Double = 0.0,
    val py: Double = 12.0,
    val cy: Double = 12.0,
    val rateFrequency: Double = 1.0, // 1.0 = Annual rate, 12.0 = Monthly rate, etc.
    val rateType: InterestRateType = InterestRateType.NOMINAL,
    val paymentTiming: PaymentTiming = PaymentTiming.END
)

data class MathStep(
    val stepNumber: Int,
    val title: String,
    val expression: String,
    val detail: String
)

data class FormulaExplanation(
    val title: String,
    val primaryFormula: String,
    val periodicRateFormula: String,
    val variableDefinitions: List<Pair<String, String>>,
    val signConventionNote: String
)

data class ScheduleRow(
    val period: Int,
    val beginningBalance: Double,
    val payment: Double,
    val interest: Double,
    val principalChange: Double,
    val endingBalance: Double,
    val cumulativeInterest: Double,
    val cumulativePrincipal: Double = 0.0
)

data class TimelineEntry(
    val periodLabel: String,
    val periodIndex: Double,
    val cashFlow: Double,
    val annotation: String = ""
)

data class ChartPoint(
    val period: Int,
    val label: String,
    val principalComponent: Double,
    val interestComponent: Double,
    val totalValue: Double
)

sealed class TvmError(val title: String, val message: String) {
    class InvalidFrequency(msg: String) : TvmError("Invalid Frequency", msg)
    class InvalidDomain(msg: String) : TvmError("Mathematical Domain Error", msg)
    class SameSignCashFlows(msg: String) : TvmError("Cash Flow Sign Error", msg)
    class NoRealSolution(msg: String) : TvmError("No Real Solution", msg)
    class NonConvergence(msg: String) : TvmError("Solver Did Not Converge", msg)
    class NumericOverflow(msg: String) : TvmError("Numeric Overflow", msg)
}

sealed class TvmSolveResult {
    data class Success(
        val solvedVariable: TvmVariable,
        val solvedValue: Double,
        val completedInput: TvmInput,
        val effectiveRatePerPeriod: Double,
        val effectiveAnnualRate: Double,
        val totalPayments: Double,
        val totalInterest: Double,
        val alternativeSolutions: List<Double> = emptyList(),
        val warningMessage: String? = null,
        val steps: List<MathStep> = emptyList(),
        val formula: FormulaExplanation,
        val schedule: List<ScheduleRow> = emptyList(),
        val timeline: List<TimelineEntry> = emptyList(),
        val chartPoints: List<ChartPoint> = emptyList()
    ) : TvmSolveResult()

    data class Failure(val error: TvmError) : TvmSolveResult()
}

// Legacy Advanced module enum preserved cleanly for compatibility with AdvancedTvmEngine & tests
enum class AdvancedTvmModule(
    val id: String,
    val title: String,
    val shortTitle: String,
    val subtitle: String
) {
    SIMPLE_INTEREST("simple_interest", "Simple Interest", "Simple", "I = PV × r × t, solve FV, PV, r, or t"),
    COMPOUND_INTEREST("compound_interest", "Compound Interest", "Compound", "Discrete periodic compounding"),
    CONTINUOUS_COMPOUNDING("continuous_compounding", "Continuous Compounding", "Continuous", "FV = PV × e^(r × t)"),
    ANNUITIES("annuities", "Annuities (Ord / Due / Def / Grow)", "Annuities", "Ordinary, due, deferred & growing"),
    PERPETUITIES("perpetuities", "Perpetuities & Growing", "Perpetuity", "Infinite payment streams PV"),
    RATE_CONVERSION("rate_conversion", "Effective & Nominal Rates", "EFF / NOM", "EAR, nominal, & continuous rates"),
    VARIABLE_RATES("variable_rates", "Variable Interest Rates", "Variable", "Multi-phase compounding schedules"),
    INFLATION_ADJUSTED("inflation_adjusted", "Inflation-Adjusted TVM", "Inflation", "Real rate Fisher equation PV & FV"),
    UNEVEN_CASH_FLOWS("uneven_cash_flows", "Uneven Cash Flows (PV/FV)", "Uneven CF", "Arbitrary cash flow series & timeline"),
    SCENARIO_COMPARISON("scenario_comparison", "Scenario Comparison", "Compare", "Side-by-side TVM comparisons")
}

data class VariableRatePhase(
    val label: String,
    val annualNominalRatePercent: Double,
    val years: Double,
    val compoundingPerYear: Double = 12.0
)

data class ScenarioInput(
    val name: String,
    val input: TvmInput,
    val targetVariable: TvmVariable
)

data class ScenarioResultItem(
    val name: String,
    val solvedVariable: TvmVariable,
    val solvedValue: Double,
    val effectiveAnnualRatePercent: Double,
    val totalPayments: Double,
    val totalInterest: Double,
    val errorMessage: String? = null
)

data class AdvancedMetric(
    val label: String,
    val value: Double,
    val isPercent: Boolean = false,
    val isCount: Boolean = false
)

sealed class AdvancedTvmResult {
    data class Success(
        val module: AdvancedTvmModule,
        val headlineLabel: String,
        val headlineValue: Double,
        val headlineIsPercent: Boolean = false,
        val headlineIsCount: Boolean = false,
        val metrics: List<AdvancedMetric>,
        val steps: List<MathStep>,
        val formula: FormulaExplanation,
        val timeline: List<TimelineEntry> = emptyList(),
        val chartPoints: List<ChartPoint> = emptyList(),
        val schedule: List<ScheduleRow> = emptyList(),
        val scenarioItems: List<ScenarioResultItem> = emptyList()
    ) : AdvancedTvmResult()

    data class Failure(val error: TvmError) : AdvancedTvmResult()
}
