package apps.subhanh.com

import apps.subhanh.com.engine.AnnualizedReturnMethod
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.RateOfReturnCalculator
import apps.subhanh.com.engine.RateOfReturnInput
import apps.subhanh.com.engine.ReturnStatus
import apps.subhanh.com.security.ExamConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RateOfReturnCalculatorTest {

    @Test
    fun `lump sum investment computes exact total return, CAGR, EAR, and net gain`() {
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = 0.0,
                fv = 16_288.94626777442,
                rate = 5.0,
                n = 10.0,
                py = 1.0,
                cy = 1.0
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.PROFIT, result.status)
        assertEquals(62.8895, result.totalReturnPercent, 1e-3)
        assertEquals(5.0, result.annualizedReturnPercent!!, 1e-4)
        assertEquals(AnnualizedReturnMethod.CAGR, result.annualizedMethod)
        assertEquals(5.0, result.effectiveAnnualRatePercent!!, 1e-4)
        assertEquals(6_288.95, result.netGainOrLoss, 1e-2)
        assertNull(result.nominalAnnualRatePercent) // C/Y=1 nominal equals EAR
    }

    @Test
    fun `lump sum with monthly nominal compounding distinguishes nominal rate from effective annual return`() {
        // PV = -10,000, PMT = 0, Rate = 6% nominal monthly, N = 12 (1 year), FV omitted -> auto-projected
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = 0.0,
                fv = null,
                rate = 6.0,
                n = 12.0,
                py = 12.0,
                cy = 12.0,
                rateType = InterestRateType.NOMINAL
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.PROFIT, result.status)
        assertEquals(6.1678, result.totalReturnPercent, 1e-3)
        assertEquals(6.1678, result.annualizedReturnPercent!!, 1e-3)
        assertEquals(6.1678, result.effectiveAnnualRatePercent!!, 1e-3)
        assertEquals(6.0, result.nominalAnnualRatePercent!!, 1e-6)
        assertEquals(616.78, result.netGainOrLoss, 1e-2)
    }

    @Test
    fun `periodic contributions separate contributions from profits and compute money-weighted IRR`() {
        // PV = -10,000, PMT = -500/month, N = 60 (5 yrs), 6% nominal monthly -> Total Invested = 40,000, FV = 48,373.52
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = -500.0,
                fv = null,
                rate = 6.0,
                n = 60.0,
                py = 12.0,
                cy = 12.0,
                paymentTiming = PaymentTiming.END
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.PROFIT, result.status)
        assertEquals(40_000.0, result.totalInvested, 1e-6)
        assertEquals(48_373.52, result.totalValueReceived, 1e-2)
        assertEquals(8_373.52, result.netGainOrLoss, 1e-2)
        // Total Return = 8,373.52 / 40,000 = 20.9338% (NOT 48,373.52 / 10,000!)
        assertEquals(20.9338, result.totalReturnPercent, 1e-2)
        assertEquals(AnnualizedReturnMethod.MONEY_WEIGHTED, result.annualizedMethod)
        assertEquals(6.1678, result.annualizedReturnPercent!!, 1e-3)
        assertEquals(6.1678, result.effectiveAnnualRatePercent!!, 1e-3)
    }

    @Test
    fun `beginning of period payment timing changes money-weighted return for identical cash flows`() {
        val endResult = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = -500.0,
                fv = 48_373.52,
                rate = null,
                n = 60.0,
                py = 12.0,
                cy = 12.0,
                paymentTiming = PaymentTiming.END
            )
        )!!
        val beginResult = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = -500.0,
                fv = 48_373.52,
                rate = null,
                n = 60.0,
                py = 12.0,
                cy = 12.0,
                paymentTiming = PaymentTiming.BEGIN
            )
        )!!
        // Payments made earlier (BEGIN) require a lower annualized IRR to reach the same FV
        assertTrue(beginResult.annualizedReturnPercent!! < endResult.annualizedReturnPercent!!)
        assertEquals(6.1678, endResult.annualizedReturnPercent, 1e-2)
    }

    @Test
    fun `investment with periodic income distributions calculates money-weighted return accurately`() {
        // Par bond: PV = -10,000, PMT = +500/yr, N = 5, FV = +10,000 -> Net Gain = +2,500, Total = +25%, IRR = 5%
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = 500.0,
                fv = 10_000.0,
                rate = null,
                n = 5.0,
                py = 1.0,
                cy = 1.0
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.PROFIT, result.status)
        assertEquals(10_000.0, result.totalInvested, 1e-6)
        assertEquals(12_500.0, result.totalValueReceived, 1e-6)
        assertEquals(2_500.0, result.netGainOrLoss, 1e-6)
        assertEquals(25.0, result.totalReturnPercent, 1e-4)
        assertEquals(5.0, result.annualizedReturnPercent!!, 1e-4)
        assertEquals(AnnualizedReturnMethod.MONEY_WEIGHTED, result.annualizedMethod)
    }

    @Test
    fun `negative return investment reports LOSS status and negative percentages`() {
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = null,
                fv = 8_000.0,
                rate = null,
                n = 2.0,
                py = 1.0,
                cy = 1.0
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.LOSS, result.status)
        assertEquals(-2_000.0, result.netGainOrLoss, 1e-6)
        assertEquals(-20.0, result.totalReturnPercent, 1e-4)
        assertEquals(-10.5573, result.annualizedReturnPercent!!, 1e-3)
    }

    @Test
    fun `break-even investment reports BREAK_EVEN status and zero metrics`() {
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = -500.0,
                fv = 15_000.0,
                rate = null,
                n = 10.0,
                py = 12.0,
                cy = 12.0
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.BREAK_EVEN, result.status)
        assertEquals(0.0, result.netGainOrLoss, 1e-9)
        assertEquals(0.0, result.totalReturnPercent, 1e-9)
        assertEquals(0.0, result.annualizedReturnPercent!!, 1e-9)
    }

    @Test
    fun `lump sum without horizon N returns total return and hides annualized and EAR`() {
        val result = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = -5_000.0,
                pmt = null,
                fv = 6_250.0,
                rate = null,
                n = null,
                py = 12.0,
                cy = 12.0
            )
        )
        assertNotNull(result)
        result!!
        assertEquals(ReturnStatus.PROFIT, result.status)
        assertEquals(25.0, result.totalReturnPercent, 1e-6)
        assertEquals(1_250.0, result.netGainOrLoss, 1e-6)
        assertNull(result.annualizedReturnPercent)
        assertNull(result.effectiveAnnualRatePercent)
    }

    @Test
    fun `ordinary loan and mortgage calculations return null so misleading return metrics are hidden`() {
        // Canadian Mortgage: PV = +300,000, PMT = -1,919.42, FV = 0, Rate = 6%, N = 300
        val mortgage = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = 300_000.0,
                pmt = -1_919.42,
                fv = 0.0,
                rate = 6.0,
                n = 300.0,
                py = 12.0,
                cy = 2.0
            )
        )
        assertNull(mortgage)

        // Single-payment borrowing: PV = +10,000, PMT = 0, FV = -12,000, N = 3
        val singleLoan = RateOfReturnCalculator.calculate(
            RateOfReturnInput(
                pv = 10_000.0,
                pmt = 0.0,
                fv = -12_000.0,
                rate = null,
                n = 3.0,
                py = 1.0,
                cy = 1.0
            )
        )
        assertNull(singleLoan)
    }

    @Test
    fun `incomplete, same-sign, zero-period, or non-finite inputs safely return null`() {
        assertNull(
            RateOfReturnCalculator.calculate(
                RateOfReturnInput(pv = null, pmt = null, fv = null, rate = null, n = null, py = 12.0, cy = 12.0)
            )
        )
        assertNull(
            RateOfReturnCalculator.calculate(
                RateOfReturnInput(pv = 10_000.0, pmt = 0.0, fv = 15_000.0, rate = null, n = 5.0, py = 1.0, cy = 1.0)
            )
        )
        assertNull(
            RateOfReturnCalculator.calculate(
                RateOfReturnInput(pv = -10_000.0, pmt = 0.0, fv = 15_000.0, rate = null, n = 0.0, py = 1.0, cy = 1.0)
            )
        )
        assertNull(
            RateOfReturnCalculator.calculate(
                RateOfReturnInput(pv = Double.NaN, pmt = 0.0, fv = 15_000.0, rate = null, n = 5.0, py = 1.0, cy = 1.0)
            )
        )
    }

    @Test
    fun `exam configuration defaults allowRateOfReturn to false and round-trips through JSON`() {
        val defaultCfg = ExamConfiguration()
        assertFalse(defaultCfg.allowRateOfReturn)
        val parsedDefault = ExamConfiguration.fromJson(defaultCfg.toNonSecretJson())
        assertNotNull(parsedDefault)
        assertFalse(parsedDefault!!.allowRateOfReturn)

        val enabledCfg = ExamConfiguration(allowRateOfReturn = true)
        val parsedEnabled = ExamConfiguration.fromJson(enabledCfg.toNonSecretJson())
        assertNotNull(parsedEnabled)
        assertTrue(parsedEnabled!!.allowRateOfReturn)
    }

    @Test
    fun `prompt example PV=-10000 PMT=0 FV=15000 N=5 annual produces 50 percent total, 8_45 percent annualized, and 5000 net profit`() {
        val eval = RateOfReturnCalculator.evaluate(
            RateOfReturnInput(
                pv = -10_000.0,
                pmt = 0.0,
                fv = 15_000.0,
                rate = 8.447177119769855,
                n = 5.0,
                py = 1.0,
                cy = 1.0
            )
        )
        assertTrue(eval is apps.subhanh.com.engine.RateOfReturnEvaluation.Available)
        val summary = (eval as apps.subhanh.com.engine.RateOfReturnEvaluation.Available).summary
        assertEquals(ReturnStatus.PROFIT, summary.status)
        assertEquals(50.0, summary.totalReturnPercent, 1e-4)
        assertEquals(8.45, summary.annualizedReturnPercent!!, 0.005)
        assertEquals(5_000.0, summary.netGainOrLoss, 1e-4)
    }
}
