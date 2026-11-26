package apps.subhanh.com

import apps.subhanh.com.engine.AdvancedTvmEngine
import apps.subhanh.com.engine.AdvancedTvmResult
import apps.subhanh.com.engine.AnnuityVariant
import apps.subhanh.com.engine.ContinuousTarget
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.ScenarioInput
import apps.subhanh.com.engine.SimpleInterestTarget
import apps.subhanh.com.engine.TvmInput
import apps.subhanh.com.engine.TvmVariable
import apps.subhanh.com.engine.VariableRatePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class AdvancedTvmEngineTest {

    @Test
    fun `simple interest solves FV PV rate and time`() {
        val fv = AdvancedTvmEngine.solveSimpleInterest(SimpleInterestTarget.FV, 10_000.0, 0.0, 5.0, 4.0) as AdvancedTvmResult.Success
        assertEquals(12_000.0, fv.headlineValue, 1e-8)

        val pv = AdvancedTvmEngine.solveSimpleInterest(SimpleInterestTarget.PV, 0.0, 12_000.0, 5.0, 4.0) as AdvancedTvmResult.Success
        assertEquals(10_000.0, pv.headlineValue, 1e-8)

        val rate = AdvancedTvmEngine.solveSimpleInterest(SimpleInterestTarget.RATE, 10_000.0, 12_000.0, 0.0, 4.0) as AdvancedTvmResult.Success
        assertEquals(5.0, rate.headlineValue, 1e-8)

        val time = AdvancedTvmEngine.solveSimpleInterest(SimpleInterestTarget.TIME, 10_000.0, 12_000.0, 5.0, 0.0) as AdvancedTvmResult.Success
        assertEquals(4.0, time.headlineValue, 1e-8)
    }

    @Test
    fun `compound and continuous compounding match exact formulas`() {
        val comp = AdvancedTvmEngine.solveCompoundInterest(10_000.0, 6.0, 10.0, 12.0) as AdvancedTvmResult.Success
        assertEquals(18193.96734, comp.headlineValue, 1e-4)

        val contFv = AdvancedTvmEngine.solveContinuousCompounding(ContinuousTarget.FV, 10_000.0, 0.0, 6.0, 10.0) as AdvancedTvmResult.Success
        assertEquals(10_000.0 * exp(0.6), contFv.headlineValue, 1e-6)

        val contRate = AdvancedTvmEngine.solveContinuousCompounding(ContinuousTarget.RATE, 10_000.0, contFv.headlineValue, 0.0, 10.0) as AdvancedTvmResult.Success
        assertEquals(6.0, contRate.headlineValue, 1e-6)
    }

    @Test
    fun `annuities ordinary due deferred and growing including i equals g limit`() {
        val ord = AdvancedTvmEngine.solveAnnuity(AnnuityVariant.ORDINARY, 1000.0, 5.0, 10) as AdvancedTvmResult.Success
        assertEquals(7721.73493, ord.headlineValue, 1e-4)

        val due = AdvancedTvmEngine.solveAnnuity(AnnuityVariant.DUE, 1000.0, 5.0, 10) as AdvancedTvmResult.Success
        assertEquals(7721.73493 * 1.05, due.headlineValue, 1e-3)

        val def = AdvancedTvmEngine.solveAnnuity(AnnuityVariant.DEFERRED, 1000.0, 5.0, 10, deferralPeriods = 3) as AdvancedTvmResult.Success
        assertEquals(7721.73493 / (1.05 * 1.05 * 1.05), def.headlineValue, 1e-3)

        // Growing annuity limit case where i == g (5% == 5%): PV = PMT * N / (1 + i)
        val growEqual = AdvancedTvmEngine.solveAnnuity(AnnuityVariant.GROWING, 1000.0, 5.0, 10, growthRatePercent = 5.0) as AdvancedTvmResult.Success
        assertEquals(1000.0 * 10.0 / 1.05, growEqual.headlineValue, 1e-5)
    }

    @Test
    fun `perpetuities and growing perpetuities validate convergence`() {
        val level = AdvancedTvmEngine.solvePerpetuity(1200.0, 8.0, 0.0, isDue = false) as AdvancedTvmResult.Success
        assertEquals(15_000.0, level.headlineValue, 1e-6)

        val growing = AdvancedTvmEngine.solvePerpetuity(1200.0, 8.0, 3.0, isDue = false) as AdvancedTvmResult.Success
        assertEquals(24_000.0, growing.headlineValue, 1e-6)

        val invalid = AdvancedTvmEngine.solvePerpetuity(1200.0, 5.0, 5.0)
        assertTrue(invalid is AdvancedTvmResult.Failure)
    }

    @Test
    fun `rate conversion NOM to EAR and back round trips cleanly`() {
        val ear = AdvancedTvmEngine.convertRates(12.0, 12.0, fromNominalToEffective = true) as AdvancedTvmResult.Success
        assertEquals(12.682503, ear.headlineValue, 1e-5)

        val nom = AdvancedTvmEngine.convertRates(ear.headlineValue, 12.0, fromNominalToEffective = false) as AdvancedTvmResult.Success
        assertEquals(12.0, nom.headlineValue, 1e-5)
    }

    @Test
    fun `variable rates inflation adjusted and uneven cash flows`() {
        val varRes = AdvancedTvmEngine.solveVariableRates(
            10_000.0,
            listOf(
                VariableRatePhase("Phase 1", 5.0, 2.0, 1.0),
                VariableRatePhase("Phase 2", 10.0, 1.0, 1.0)
            )
        ) as AdvancedTvmResult.Success
        assertEquals(10_000.0 * 1.05 * 1.05 * 1.10, varRes.headlineValue, 1e-5)

        // Exact Fisher equation: r_nom = 8%, inflation = 3% => r_real = 1.08/1.03 - 1
        val infl = AdvancedTvmEngine.solveInflationAdjusted(10_000.0, 8.0, 3.0, 10.0) as AdvancedTvmResult.Success
        val expectedRealFv = 10_000.0 * Math.pow(1.08 / 1.03, 10.0)
        assertEquals(expectedRealFv, infl.headlineValue, 1e-4)

        val uneven = AdvancedTvmEngine.solveUnevenCashFlows(10.0, listOf(-1000.0, 550.0, 605.0)) as AdvancedTvmResult.Success
        // -1000 + 550/1.1 + 605/1.21 = -1000 + 500 + 500 = 0
        assertEquals(0.0, uneven.headlineValue, 1e-6)
    }

    @Test
    fun `scenario comparison compares two TVM scenarios`() {
        val scA = ScenarioInput("15yr", TvmInput(n = 180.0, iy = 6.0, pv = 300_000.0, py = 12.0, cy = 12.0, paymentTiming = PaymentTiming.END), TvmVariable.PMT)
        val scB = ScenarioInput("30yr", TvmInput(n = 360.0, iy = 6.0, pv = 300_000.0, py = 12.0, cy = 12.0, paymentTiming = PaymentTiming.END), TvmVariable.PMT)
        val res = AdvancedTvmEngine.compareScenarios(listOf(scA, scB)) as AdvancedTvmResult.Success
        assertEquals(2, res.scenarioItems.size)
        assertTrue(res.headlineValue > 0.0) // 30yr payment is less negative than 15yr payment
    }
}
