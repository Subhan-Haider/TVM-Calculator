package apps.subhanh.com

import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.TvmError
import apps.subhanh.com.engine.TvmInputValidator
import apps.subhanh.com.engine.TvmSolveResult
import apps.subhanh.com.engine.TvmSolver
import apps.subhanh.com.engine.TvmValidationResult
import apps.subhanh.com.engine.TvmVariable
import apps.subhanh.com.engine.ValidationSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvmInputValidatorTest {

    private fun validate(
        target: TvmVariable,
        pv: String = "",
        pmt: String = "",
        fv: String = "",
        rate: String = "",
        n: String = "",
        isAdvanced: Boolean = false
    ): TvmValidationResult = TvmInputValidator.validate(
        target = target,
        pvText = pv,
        pmtText = pmt,
        fvText = fv,
        rateText = rate,
        periodsText = n,
        exactValues = emptyMap(),
        py = 12.0,
        cy = 12.0,
        rateFrequency = 1.0,
        rateType = InterestRateType.NOMINAL,
        paymentTiming = PaymentTiming.END,
        isAdvancedMode = isAdvanced
    )

    @Test
    fun `all required fields empty returns No input amber notification and highlights required fields only`() {
        for (target in TvmVariable.entries) {
            val result = validate(target = target)
            assertTrue(result is TvmValidationResult.Invalid)
            val invalid = result as TvmValidationResult.Invalid
            assertEquals("No input", invalid.title)
            assertEquals("Enter the required values before calculating.", invalid.message)
            assertEquals(ValidationSeverity.MISSING_INPUT, invalid.severity)
            assertEquals(TvmVariable.entries.filter { it != target }.toSet(), invalid.invalidFields)
        }
    }

    @Test
    fun `single missing required field identifies that exact field and does not treat empty as zero`() {
        // Solving FV with PV, Rate, N entered but PMT empty -> Missing input for Payments (PMT)
        val result = validate(target = TvmVariable.FV, pv = "-10000", rate = "5", n = "10")
        val invalid = result as TvmValidationResult.Invalid
        assertEquals("Missing input", invalid.title)
        assertEquals("Enter Payments (PMT).", invalid.message)
        assertEquals(ValidationSeverity.MISSING_INPUT, invalid.severity)
        assertEquals(setOf(TvmVariable.PMT), invalid.invalidFields)

        // Advanced Mode uses concise labels ("Rate (%)" and "Periods (N)")
        val advResult = validate(target = TvmVariable.PV, pmt = "-500", fv = "0", isAdvanced = true)
        val advInvalid = advResult as TvmValidationResult.Invalid
        assertEquals("Missing input", advInvalid.title)
        assertEquals("Enter Rate (%) and Periods (N).", advInvalid.message)
        assertEquals(setOf(TvmVariable.IY, TvmVariable.N), advInvalid.invalidFields)
    }

    @Test
    fun `explicitly entered zero is accepted and target field may remain empty`() {
        val result = validate(
            target = TvmVariable.FV,
            pv = "-10000",
            pmt = "0",
            fv = "",
            rate = "5",
            n = "10"
        )
        assertTrue(result is TvmValidationResult.Valid)
        val input = (result as TvmValidationResult.Valid).input
        val solved = TvmSolver.solve(TvmVariable.FV, input.copy(py = 1.0, cy = 1.0)) as TvmSolveResult.Success
        assertEquals(16288.94626777442, solved.solvedValue, 1e-6)
    }

    @Test
    fun `explicitly entered zero rate is accepted when mathematically permitted`() {
        val result = validate(
            target = TvmVariable.PMT,
            pv = "12000",
            pmt = "",
            fv = "0",
            rate = "0",
            n = "24"
        )
        assertTrue(result is TvmValidationResult.Valid)
        val solved = TvmSolver.solve(TvmVariable.PMT, (result as TvmValidationResult.Valid).input) as TvmSolveResult.Success
        assertEquals(-500.0, solved.solvedValue, 1e-9)
    }

    @Test
    fun `incomplete non-numeric token like lone minus sign yields red invalid input error`() {
        val result = validate(
            target = TvmVariable.FV,
            pv = "-",
            pmt = "0",
            rate = "5",
            n = "10"
        )
        val invalid = result as TvmValidationResult.Invalid
        assertEquals("Invalid input", invalid.title)
        assertEquals(ValidationSeverity.INVALID_MATH, invalid.severity)
        assertEquals(setOf(TvmVariable.PV), invalid.invalidFields)
    }

    @Test
    fun `mathematical solver errors map to specific offending fields`() {
        val zeroNFields = TvmInputValidator.mapSolverErrorFields(
            TvmVariable.PMT,
            TvmError.InvalidDomain("Number of periods (N) cannot be zero when solving for PMT.")
        )
        assertEquals(setOf(TvmVariable.N), zeroNFields)

        val sameSignFields = TvmInputValidator.mapSolverErrorFields(
            TvmVariable.IY,
            TvmError.SameSignCashFlows("All non-zero cash flows have the same sign.")
        )
        assertEquals(setOf(TvmVariable.PV, TvmVariable.PMT, TvmVariable.FV), sameSignFields)
    }
}
