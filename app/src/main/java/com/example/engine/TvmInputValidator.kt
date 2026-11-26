package apps.subhanh.com.engine

enum class ValidationSeverity {
    MISSING_INPUT,
    INVALID_MATH
}

sealed class TvmValidationResult {
    data class Valid(val input: TvmInput) : TvmValidationResult()

    data class Invalid(
        val title: String,
        val message: String,
        val severity: ValidationSeverity,
        val invalidFields: Set<TvmVariable>
    ) : TvmValidationResult()
}

/**
 * Pure input validator for Basic, Advanced, and Exam Mode TVM calculations.
 * - Never treats empty fields as zero.
 * - Accepts explicitly entered 0 wherever mathematically permitted.
 * - Always allows the target variable being solved to remain empty.
 */
object TvmInputValidator {

    fun validate(
        target: TvmVariable,
        pvText: String,
        pmtText: String,
        fvText: String,
        rateText: String,
        periodsText: String,
        exactValues: Map<TvmVariable, Double>,
        py: Double,
        cy: Double,
        rateFrequency: Double,
        rateType: InterestRateType,
        paymentTiming: PaymentTiming,
        isAdvancedMode: Boolean
    ): TvmValidationResult {
        val rawByVar = mapOf(
            TvmVariable.PV to pvText.trim(),
            TvmVariable.PMT to pmtText.trim(),
            TvmVariable.FV to fvText.trim(),
            TvmVariable.IY to rateText.trim(),
            TvmVariable.N to periodsText.trim()
        )
        val requiredVars = TvmVariable.entries.filter { it != target }
        val missingVars = mutableListOf<TvmVariable>()
        val invalidFormatVars = mutableListOf<TvmVariable>()
        val parsed = mutableMapOf<TvmVariable, Double>()

        for (variable in requiredVars) {
            val text = rawByVar[variable].orEmpty()
            if (text.isEmpty()) {
                missingVars.add(variable)
                continue
            }
            val value = exactValues[variable] ?: text.toDoubleOrNull()
            if (value == null || !value.isFinite()) {
                invalidFormatVars.add(variable)
            } else {
                parsed[variable] = value
            }
        }

        if (missingVars.size == requiredVars.size) {
            return TvmValidationResult.Invalid(
                title = "No input",
                message = "Enter the required values before calculating.",
                severity = ValidationSeverity.MISSING_INPUT,
                invalidFields = requiredVars.toSet()
            )
        }

        if (missingVars.isNotEmpty()) {
            return TvmValidationResult.Invalid(
                title = "Missing input",
                message = "Enter ${formatFieldList(missingVars, isAdvancedMode)}.",
                severity = ValidationSeverity.MISSING_INPUT,
                invalidFields = missingVars.toSet()
            )
        }

        if (invalidFormatVars.isNotEmpty()) {
            return TvmValidationResult.Invalid(
                title = "Invalid input",
                message = "Enter a valid number for ${formatFieldList(invalidFormatVars, isAdvancedMode)}.",
                severity = ValidationSeverity.INVALID_MATH,
                invalidFields = invalidFormatVars.toSet()
            )
        }

        return TvmValidationResult.Valid(
            TvmInput(
                n = parsed[TvmVariable.N] ?: 0.0,
                iy = parsed[TvmVariable.IY] ?: 0.0,
                pv = parsed[TvmVariable.PV] ?: 0.0,
                pmt = parsed[TvmVariable.PMT] ?: 0.0,
                fv = parsed[TvmVariable.FV] ?: 0.0,
                py = py,
                cy = cy,
                rateFrequency = rateFrequency,
                rateType = rateType,
                paymentTiming = paymentTiming
            )
        )
    }

    fun mapSolverErrorFields(target: TvmVariable, error: TvmError): Set<TvmVariable> {
        val nonTarget = TvmVariable.entries.filter { it != target }.toSet()
        val cashFlows = setOf(TvmVariable.PV, TvmVariable.PMT, TvmVariable.FV).intersect(nonTarget)
        val msg = error.message.lowercase()

        val mapped = when (error) {
            is TvmError.SameSignCashFlows -> cashFlows
            is TvmError.NoRealSolution -> cashFlows
            is TvmError.NumericOverflow -> setOf(TvmVariable.IY, TvmVariable.N).intersect(nonTarget)
            is TvmError.InvalidDomain -> when {
                msg.contains("number of periods") -> setOf(TvmVariable.N).intersect(nonTarget)
                msg.contains("rate") || msg.contains("-100%") || msg.contains("annuity-due") ->
                    setOf(TvmVariable.IY).intersect(nonTarget)
                msg.contains("cash flow") || msg.contains("pv + fv") || msg.contains("indeterminate") ->
                    cashFlows
                else -> nonTarget
            }
            is TvmError.InvalidFrequency, is TvmError.NonConvergence -> nonTarget
        }
        return mapped.ifEmpty { nonTarget }
    }

    fun fieldDisplayName(variable: TvmVariable, isAdvancedMode: Boolean): String = when (variable) {
        TvmVariable.PV -> "Present Value (PV)"
        TvmVariable.PMT -> "Payments (PMT)"
        TvmVariable.FV -> "Future Value (FV)"
        TvmVariable.IY -> if (isAdvancedMode) "Rate (%)" else "Interest Rate (%)"
        TvmVariable.N -> if (isAdvancedMode) "Periods (N)" else "Number of Periods (N)"
    }

    private fun formatFieldList(variables: List<TvmVariable>, isAdvancedMode: Boolean): String {
        val names = variables.map { fieldDisplayName(it, isAdvancedMode) }
        return when (names.size) {
            0 -> ""
            1 -> names[0]
            2 -> "${names[0]} and ${names[1]}"
            else -> "${names.dropLast(1).joinToString(", ")}, and ${names.last()}"
        }
    }
}
