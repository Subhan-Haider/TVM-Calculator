package apps.subhanh.com

import apps.subhanh.com.engine.CompoundingFrequency
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.NumberFormatStyle
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.TvmError
import apps.subhanh.com.engine.TvmInput
import apps.subhanh.com.engine.TvmSolveResult
import apps.subhanh.com.engine.TvmSolver
import apps.subhanh.com.engine.TvmVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvmSolverTest {

    @Test
    fun `prompt verification example PV=-10000 PMT=0 5 percent N=10 Annual produces FV=16288_95`() {
        val input = TvmInput(
            n = 10.0,
            iy = 5.0,
            pv = -10_000.0,
            pmt = 0.0,
            py = 1.0,
            cy = 1.0,
            rateFrequency = 1.0,
            rateType = InterestRateType.NOMINAL,
            paymentTiming = PaymentTiming.END
        )
        val res = TvmSolver.solve(TvmVariable.FV, input) as TvmSolveResult.Success
        assertEquals(16_288.94626777442, res.solvedValue, 1e-6)
        assertEquals("16,288.95", NumberFormatter.format(res.solvedValue, 2, NumberFormatStyle.STANDARD))
    }

    @Test
    fun `effective annual interest rate conversion and round-trip RATE solve`() {
        // EAR = 6% effective annual, monthly payments (PY=12), N=120, PV=100,000, FV=0
        // Periodic rate r = (1 + 0.06)^(1/12) - 1 = 0.004867550565343048
        val input = TvmInput(
            n = 120.0,
            iy = 6.0,
            pv = 100_000.0,
            fv = 0.0,
            py = 12.0,
            cy = 12.0,
            rateFrequency = 1.0,
            rateType = InterestRateType.EFFECTIVE,
            paymentTiming = PaymentTiming.END
        )
        val pmtRes = TvmSolver.solve(TvmVariable.PMT, input) as TvmSolveResult.Success
        assertEquals(0.06, pmtRes.effectiveAnnualRate, 1e-9)
        assertEquals(0.0048675506, pmtRes.effectiveRatePerPeriod, 1e-8)

        // Round-trip solve back for RATE in EFFECTIVE mode must recover exact 6.0%
        val rateBack = TvmSolver.solve(
            TvmVariable.IY,
            pmtRes.completedInput.copy(iy = 0.0, rateType = InterestRateType.EFFECTIVE)
        ) as TvmSolveResult.Success
        assertEquals(6.0, rateBack.solvedValue, 1e-6)
    }

    @Test
    fun `all 8 compounding frequencies and independent Advanced rate frequency solve accurately`() {
        // Verify all 8 frequencies round-trip cleanly (FV -> PV)
        CompoundingFrequency.entries.forEach { freq ->
            val input = TvmInput(
                n = freq.periodsPerYear,
                iy = 6.0,
                pv = -10_000.0,
                pmt = 0.0,
                py = freq.periodsPerYear,
                cy = freq.periodsPerYear,
                rateFrequency = 1.0,
                rateType = InterestRateType.NOMINAL
            )
            val fvRes = TvmSolver.solve(TvmVariable.FV, input) as TvmSolveResult.Success
            assertTrue("FV should exceed 10000 for ${freq.displayName}", fvRes.solvedValue > 10_600.0 - 1e-6)
            val pvBack = TvmSolver.solve(TvmVariable.PV, fvRes.completedInput) as TvmSolveResult.Success
            assertEquals(-10_000.0, pvBack.solvedValue, 1e-5)
        }

        // Independent rateFrequency = Monthly (12/yr) at 0.5% per month == 6% annual nominal
        val monthlyQuoted = TvmInput(
            n = 360.0,
            iy = 0.5,
            pv = 300_000.0,
            fv = 0.0,
            py = 12.0,
            cy = 12.0,
            rateFrequency = 12.0,
            rateType = InterestRateType.NOMINAL
        )
        val pmtRes = TvmSolver.solve(TvmVariable.PMT, monthlyQuoted) as TvmSolveResult.Success
        assertEquals(-1798.6515754582, pmtRes.solvedValue, 1e-6)
        val rateBack = TvmSolver.solve(TvmVariable.IY, pmtRes.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(0.5, rateBack.solvedValue, 1e-6)
    }

    @Test
    fun `independent Rate, Period, and Compounding frequencies round-trip all 5 variables in Nominal and Effective modes`() {
        // Quarterly Rate (1.5%/quarter = 6% nominal/yr), Biweekly Payments (PY=26), Semiannual Compounding (CY=2), N=260 (10 yrs)
        val nominalInput = TvmInput(
            n = 260.0,
            iy = 1.5,
            pv = 150_000.0,
            fv = 0.0,
            py = CompoundingFrequency.BIWEEKLY.periodsPerYear,
            cy = CompoundingFrequency.SEMIANNUALLY.periodsPerYear,
            rateFrequency = CompoundingFrequency.QUARTERLY.periodsPerYear,
            rateType = InterestRateType.NOMINAL,
            paymentTiming = PaymentTiming.END
        )
        val pmtRes = TvmSolver.solve(TvmVariable.PMT, nominalInput) as TvmSolveResult.Success
        val pvBack = TvmSolver.solve(TvmVariable.PV, pmtRes.completedInput.copy(pv = 0.0)) as TvmSolveResult.Success
        assertEquals(150_000.0, pvBack.solvedValue, 1e-4)
        val fvBack = TvmSolver.solve(TvmVariable.FV, pmtRes.completedInput.copy(fv = 999.0)) as TvmSolveResult.Success
        assertEquals(0.0, fvBack.solvedValue, 1e-4)
        val nBack = TvmSolver.solve(TvmVariable.N, pmtRes.completedInput.copy(n = 0.0)) as TvmSolveResult.Success
        assertEquals(260.0, nBack.solvedValue, 1e-5)
        val rateBack = TvmSolver.solve(TvmVariable.IY, pmtRes.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(1.5, rateBack.solvedValue, 1e-6)

        // Effective Semiannual Rate (3% effective per half-year), Weekly Payments (PY=52), Daily Compounding (CY=365)
        val effInput = TvmInput(
            n = 104.0,
            iy = 3.0,
            pv = -20_000.0,
            pmt = -100.0,
            py = CompoundingFrequency.WEEKLY.periodsPerYear,
            cy = CompoundingFrequency.DAILY.periodsPerYear,
            rateFrequency = CompoundingFrequency.SEMIANNUALLY.periodsPerYear,
            rateType = InterestRateType.EFFECTIVE,
            paymentTiming = PaymentTiming.BEGIN
        )
        val effFv = TvmSolver.solve(TvmVariable.FV, effInput) as TvmSolveResult.Success
        val effRateBack = TvmSolver.solve(TvmVariable.IY, effFv.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(3.0, effRateBack.solvedValue, 1e-6)
        val effNBack = TvmSolver.solve(TvmVariable.N, effFv.completedInput.copy(n = 0.0)) as TvmSolveResult.Success
        assertEquals(104.0, effNBack.solvedValue, 1e-5)
    }

    @Test
    fun `amortization schedule verifies opening balance, payment, principal, interest, and closing balance`() {
        val input = TvmInput(n = 12.0, iy = 6.0, pv = 12_000.0, fv = 0.0, py = 12.0, cy = 12.0)
        val res = TvmSolver.solve(TvmVariable.PMT, input) as TvmSolveResult.Success
        assertEquals(12, res.schedule.size)
        val first = res.schedule.first()
        assertEquals(1, first.period)
        assertEquals(12_000.0, first.beginningBalance, 1e-6)
        assertEquals(60.0, first.interest, 1e-6) // 12,000 * 0.5% = 60.00
        assertEquals(first.beginningBalance + first.interest + first.payment, first.endingBalance, 1e-6)
        val last = res.schedule.last()
        assertEquals(0.0, last.endingBalance, 1e-4)
        assertEquals(12_000.0, kotlin.math.abs(last.cumulativePrincipal), 1e-3)
    }

    @Test
    fun `solve monthly mortgage PMT matches BA II Plus benchmark`() {
        // $300,000 loan, 30 years (360 months), 6% nominal compounded monthly, END mode
        val input = TvmInput(n = 360.0, iy = 6.0, pv = 300_000.0, fv = 0.0, py = 12.0, cy = 12.0, paymentTiming = PaymentTiming.END)
        val res = TvmSolver.solve(TvmVariable.PMT, input) as TvmSolveResult.Success
        assertEquals(-1798.6515754582, res.solvedValue, 1e-6)
        assertEquals(360, res.schedule.size)
        assertEquals(0.0, res.schedule.last().endingBalance, 1e-4)
    }

    @Test
    fun `solve Canadian semiannual compounding mortgage PMT (PY=12, CY=2)`() {
        // Classic Canadian mortgage: $300,000, 25 yrs (N=300), 6% nominal compounded semiannually (C/Y=2), monthly payments (P/Y=12)
        // Effective monthly rate i = (1 + 0.06/2)^(2/12) - 1 = 0.00493862203125
        // Exact analytical BA II Plus result: PMT = -1919.41987103
        val input = TvmInput(n = 300.0, iy = 6.0, pv = 300_000.0, fv = 0.0, py = 12.0, cy = 2.0, paymentTiming = PaymentTiming.END)
        val res = TvmSolver.solve(TvmVariable.PMT, input) as TvmSolveResult.Success
        assertEquals(-1919.419871, res.solvedValue, 1e-5)
        assertEquals(0.0609, res.effectiveAnnualRate, 1e-8)
    }

    @Test
    fun `solve annual FV and PV in BEGIN vs END modes`() {
        // Ordinary annuity (END): N=10, I/Y=7%, PV=0, PMT=-1000, P/Y=1, C/Y=1 -> FV = 13816.44796
        val endInput = TvmInput(n = 10.0, iy = 7.0, pv = 0.0, pmt = -1000.0, py = 1.0, cy = 1.0, paymentTiming = PaymentTiming.END)
        val endFv = TvmSolver.solve(TvmVariable.FV, endInput) as TvmSolveResult.Success
        assertEquals(13816.44796, endFv.solvedValue, 1e-4)

        // Annuity due (BEGIN): FV_due = FV_ord * (1 + 0.07) = 14783.59932
        val bgnInput = endInput.copy(paymentTiming = PaymentTiming.BEGIN)
        val bgnFv = TvmSolver.solve(TvmVariable.FV, bgnInput) as TvmSolveResult.Success
        assertEquals(14783.59932, bgnFv.solvedValue, 1e-4)

        // Solve PV back from FV in BEGIN mode
        val pvBack = TvmSolver.solve(TvmVariable.PV, bgnFv.completedInput) as TvmSolveResult.Success
        assertEquals(0.0, pvBack.solvedValue, 1e-6)
    }

    @Test
    fun `solve N for loan payoff and compound growth`() {
        // $10,000 doubles to $20,000 at 8% annual compounding -> N = ln(2)/ln(1.08) = 9.00646834
        val input = TvmInput(iy = 8.0, pv = -10_000.0, pmt = 0.0, fv = 20_000.0, py = 1.0, cy = 1.0)
        val res = TvmSolver.solve(TvmVariable.N, input) as TvmSolveResult.Success
        assertEquals(9.00646834, res.solvedValue, 1e-6)
    }

    @Test
    fun `solve IY with Brent root finding matches exact nominal rate`() {
        // N=60, PV=25000, PMT=-495.03, FV=0, P/Y=12, C/Y=12 -> I/Y ≈ 7.00%
        val base = TvmInput(n = 60.0, iy = 7.0, pv = 25_000.0, fv = 0.0, py = 12.0, cy = 12.0)
        val pmtRes = TvmSolver.solve(TvmVariable.PMT, base) as TvmSolveResult.Success
        val iyRes = TvmSolver.solve(TvmVariable.IY, pmtRes.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(7.0, iyRes.solvedValue, 1e-7)
    }

    @Test
    fun `solve zero interest rate scenarios across all 5 variables`() {
        val base = TvmInput(n = 24.0, iy = 0.0, pv = 12_000.0, pmt = -500.0, fv = 0.0, py = 12.0, cy = 12.0)

        val pmt = TvmSolver.solve(TvmVariable.PMT, base) as TvmSolveResult.Success
        assertEquals(-500.0, pmt.solvedValue, 1e-9)

        val pv = TvmSolver.solve(TvmVariable.PV, base) as TvmSolveResult.Success
        assertEquals(12_000.0, pv.solvedValue, 1e-9)

        val fv = TvmSolver.solve(TvmVariable.FV, base) as TvmSolveResult.Success
        assertEquals(0.0, fv.solvedValue, 1e-9)

        val n = TvmSolver.solve(TvmVariable.N, base) as TvmSolveResult.Success
        assertEquals(24.0, n.solvedValue, 1e-9)

        val iy = TvmSolver.solve(TvmVariable.IY, base) as TvmSolveResult.Success
        assertEquals(0.0, iy.solvedValue, 1e-9)
    }

    @Test
    fun `solve negative interest rate scenarios accurately`() {
        // Negative yield bond / European negative rate: PV=-1000, N=5, I/Y=-2%, PMT=0, P/Y=1, C/Y=1 -> FV = 1000 * 0.98^5 = 903.9207968
        val input = TvmInput(n = 5.0, iy = -2.0, pv = -1000.0, pmt = 0.0, py = 1.0, cy = 1.0)
        val fvRes = TvmSolver.solve(TvmVariable.FV, input) as TvmSolveResult.Success
        assertEquals(903.9207968, fvRes.solvedValue, 1e-6)

        val iyBack = TvmSolver.solve(TvmVariable.IY, fvRes.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(-2.0, iyBack.solvedValue, 1e-6)

        // Reject invalid rate <= -100% per compounding period
        val invalid = TvmSolver.solve(TvmVariable.FV, input.copy(iy = -100.0))
        assertTrue(invalid is TvmSolveResult.Failure && invalid.error is TvmError.InvalidDomain)
    }

    @Test
    fun `solve different payment and compounding frequencies quarterly vs monthly`() {
        // P/Y = 4 (quarterly), C/Y = 12 (monthly), N = 20 quarters (5 yrs), I/Y = 8%, PV = -50000, PMT = -1000
        val input = TvmInput(n = 20.0, iy = 8.0, pv = -50_000.0, pmt = -1000.0, py = 4.0, cy = 12.0)
        val fvRes = TvmSolver.solve(TvmVariable.FV, input) as TvmSolveResult.Success
        // Round-trip solve I/Y must return exact 8.0%
        val iyRes = TvmSolver.solve(TvmVariable.IY, fvRes.completedInput.copy(iy = 0.0)) as TvmSolveResult.Success
        assertEquals(8.0, iyRes.solvedValue, 1e-6)
    }

    @Test
    fun `detect multiple mathematical interest rate roots`() {
        val input = TvmInput(n = 2.0, pv = -1000.0, pmt = 2300.0, fv = -3620.0, py = 1.0, cy = 1.0)
        val res = TvmSolver.solve(TvmVariable.IY, input) as TvmSolveResult.Success
        assertEquals(10.0, res.solvedValue, 1e-5)
        assertTrue(res.alternativeSolutions.any { kotlin.math.abs(it - 20.0) < 1e-4 })
        assertTrue(res.warningMessage != null)
    }

    @Test
    fun `reject invalid inputs and same sign cash flows with meaningful errors`() {
        val sameSign = TvmSolver.solve(
            TvmVariable.IY,
            TvmInput(n = 12.0, pv = 1000.0, pmt = 100.0, fv = 500.0, py = 12.0, cy = 12.0)
        )
        assertTrue(sameSign is TvmSolveResult.Failure && sameSign.error is TvmError.SameSignCashFlows)

        val badFreq = TvmSolver.solve(TvmVariable.FV, TvmInput(n = 10.0, iy = 5.0, pv = -1000.0, py = 0.0, cy = 12.0))
        assertTrue(badFreq is TvmSolveResult.Failure && badFreq.error is TvmError.InvalidFrequency)

        val zeroN = TvmSolver.solve(TvmVariable.PMT, TvmInput(n = 0.0, iy = 5.0, pv = 1000.0))
        assertTrue(zeroN is TvmSolveResult.Failure && zeroN.error is TvmError.InvalidDomain)

        // Negative period calculation (e.g., PV = -10000, PMT = 0, FV = 5000, RATE = 10% -> ln(0.5)/ln(1.1) < 0)
        val negativeN = TvmSolver.solve(
            TvmVariable.N,
            TvmInput(iy = 10.0, pv = -10_000.0, pmt = 0.0, fv = 5_000.0, py = 1.0, cy = 1.0)
        )
        assertTrue(negativeN is TvmSolveResult.Failure && negativeN.error is TvmError.NoRealSolution)
        assertEquals(
            "Invalid cash flow combination - No valid positive period found.",
            (negativeN as TvmSolveResult.Failure).error.message
        )

        // Negative period with non-zero PMT (e.g., PV = 10000, PMT = 500, FV = -2000, RATE = 5%)
        val negativeNPmt = TvmSolver.solve(
            TvmVariable.N,
            TvmInput(iy = 5.0, pv = 10_000.0, pmt = 500.0, fv = -2_000.0, py = 12.0, cy = 12.0)
        )
        assertTrue(negativeNPmt is TvmSolveResult.Failure)
        assertEquals(
            "Invalid cash flow combination - No valid positive period found.",
            (negativeNPmt as TvmSolveResult.Failure).error.message
        )
    }

    @Test
    fun `handle large and small financial magnitudes accurately`() {
        val large = TvmInput(n = 360.0, iy = 4.5, pv = 500_000_000.0, py = 12.0, cy = 12.0)
        val largePmt = TvmSolver.solve(TvmVariable.PMT, large) as TvmSolveResult.Success
        val largePvBack = TvmSolver.solve(TvmVariable.PV, largePmt.completedInput) as TvmSolveResult.Success
        assertEquals(500_000_000.0, largePvBack.solvedValue, 1e-2)

        val small = TvmInput(n = 12.0, iy = 0.05, pv = -1.50, py = 12.0, cy = 12.0)
        val smallFv = TvmSolver.solve(TvmVariable.FV, small) as TvmSolveResult.Success
        assertEquals(1.50075017, smallFv.solvedValue, 1e-6)
    }

    @Test
    fun `number formatter supports 0 to 12 decimals and formatting styles`() {
        assertEquals("1,234.57", NumberFormatter.format(1234.567, 2, NumberFormatStyle.STANDARD))
        assertEquals("1.234,57", NumberFormatter.format(1234.567, 2, NumberFormatStyle.EUROPEAN))
        assertEquals("1 234.567000", NumberFormatter.format(1234.567, 6, NumberFormatStyle.SPACE))
        assertEquals("1235", NumberFormatter.format(1234.567, 0, NumberFormatStyle.PLAIN))
        assertEquals("0.00", NumberFormatter.format(-0.0, 2, NumberFormatStyle.STANDARD))
    }
}
