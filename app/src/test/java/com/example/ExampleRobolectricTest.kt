package apps.subhanh.com

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import apps.subhanh.com.data.AppDatabase
import apps.subhanh.com.data.CalculationExporter
import apps.subhanh.com.data.CalculationRecordEntity
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches TVM Calculator`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TVM Calculator", context.getString(R.string.app_name))
    }

    @Test
    fun `room database persists and searches calculation history cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val histDao = db.calculationHistoryDao()
            val id = histDao.insert(
                CalculationRecordEntity(
                    title = "Mortgage Benchmark",
                    mode = "BASIC",
                    solvedVariable = "PMT",
                    n = 360.0, iy = 6.0, pv = 300_000.0, pmt = -1798.65, fv = 0.0,
                    py = 12.0, cy = 12.0, paymentTiming = "END",
                    summaryResult = "PMT = -1,798.65",
                    detailsText = "P/Y=12, C/Y=12"
                )
            )
            histDao.rename(id, "Renamed Mortgage")
            val searched = histDao.search("Renamed").first()
            assertEquals(1, searched.size)
            assertEquals("Renamed Mortgage", searched.first().title)
        } finally {
            db.close()
        }
    }

    @Test
    fun `CSV and PDF exporters generate valid sanitized offline output`() {
        val sample = listOf(
            CalculationRecordEntity(
                id = 1,
                title = "=SUM(A1:A2)",
                mode = "BASIC",
                solvedVariable = "FV",
                n = 10.0, iy = 5.0, pv = -10_000.0, pmt = 0.0, fv = 16_288.95,
                py = 1.0, cy = 1.0, paymentTiming = "END",
                summaryResult = "FV = 16,288.95",
                detailsText = "P/Y=1, C/Y=1"
            )
        )
        val csv = CalculationExporter.buildCsvContent(sample)
        assertTrue(csv.contains("\"'=SUM(A1:A2)\""))
        assertTrue(csv.contains("16288.95"))

        val pdfBytes = ByteArrayOutputStream().also { out ->
            CalculationExporter.writePdfStream(out, sample)
        }.toByteArray()
        assertTrue(pdfBytes.size > 150)
        val header = String(pdfBytes, 0, 5, Charsets.US_ASCII)
        assertEquals("%PDF-", header)
    }

    @Test
    fun `basic TVM UI computes verification example FV equals 16288_95 directly`() {
        composeRule.waitForIdle()

        // Switch compounding frequency to Annually (1/yr)
        composeRule.onNodeWithTag("basic_compounding_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Compounding Frequency").assertIsDisplayed()
        composeRule.onNodeWithTag("freq_option_annually").performClick()
        composeRule.waitForIdle()

        // Enter PV = -10000, PMT = 0, Annual Rate = 5, Periods = 10
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("10")

        // Press dedicated FV calculation button beside the FV field
        composeRule.onNodeWithTag("calc_fv").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify FV field displays 16288.95
        composeRule.onNodeWithTag("input_fv").performScrollTo()
        composeRule.onNodeWithText("16288.95").assertIsDisplayed()
    }

    @Test
    fun `advanced Canadian mortgage calculation and amortization schedule work end to end`() {
        composeRule.waitForIdle()

        // Switch to Advanced Mode and confirm removed quick preset & removed buttons do not exist
        composeRule.onNodeWithTag("mode_advanced").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("canadian_preset_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_examples").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_instructions").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_share").fetchSemanticsNodes().size)

        // Configure Canadian Mortgage manually via dropdowns (Annually Rate, Monthly Period default, Semiannual Comp)
        composeRule.onNodeWithTag("adv_comp_freq_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Compounding Frequency").assertIsDisplayed()
        composeRule.onNodeWithTag("freq_option_semiannually").performClick()
        composeRule.waitForIdle()

        // Enter PV = 300000, Rate = 6, N = 300, FV = 0 -> Solve PMT
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("300000")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("6")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("300")
        composeRule.onNodeWithTag("calc_pmt").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_pmt").performScrollTo()
        composeRule.onNodeWithText("-1919.42").assertIsDisplayed()

        // Open Amortization Schedule (full-width teal button)
        composeRule.onNodeWithTag("action_reset").performScrollTo()
        composeRule.onNodeWithTag("action_amortization").performScrollTo().assertTextContains("Amortization Schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Amortization Schedule").assertIsDisplayed()
        composeRule.onNodeWithTag("amortization_table").assertIsDisplayed()
    }

    @Test
    fun `advanced mode displays inline Rate and Periods frequency dropdowns with exact defaults and independent conversion`() {
        composeRule.waitForIdle()

        // Switch to Advanced Mode
        composeRule.onNodeWithTag("mode_advanced").performClick()
        composeRule.waitForIdle()

        // Verify exact defaults: Rate=Annually, Period=Monthly, Compounding=Monthly (outside collapsible section)
        composeRule.onNodeWithTag("adv_rate_freq_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Annually")
        composeRule.onNodeWithTag("adv_pmt_freq_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Monthly")
        composeRule.onNodeWithTag("adv_comp_freq_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Monthly")

        // Calculation Settings starts collapsed by default with compact summary
        composeRule.onNodeWithTag("calc_settings_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Nominal · End of period · 2 decimals")

        // Expand Calculation Settings to inspect Nominal, End, and 2 decimals
        composeRule.onNodeWithTag("calc_settings_toggle").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("rate_type_nominal").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("rate_type_nominal").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("timing_end").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("precision_2").performScrollTo().assertIsSelected()

        // Collapse again before running calculation to verify action buttons remain compact & accessible
        composeRule.onNodeWithTag("calc_settings_toggle").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("calc_settings_summary", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Select Quarterly Rate (4/yr) inline beside Rate input, keep Monthly Period (12/yr), select Semiannual Compounding (2/yr)
        composeRule.onNodeWithTag("adv_rate_freq_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Interest Rate Frequency").assertIsDisplayed()
        composeRule.onNodeWithTag("freq_option_quarterly").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("adv_comp_freq_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Compounding Frequency").assertIsDisplayed()
        composeRule.onNodeWithTag("freq_option_semiannually").performClick()
        composeRule.waitForIdle()

        // Enter PV=300000, Quarterly Nominal Rate=1.5% (= 6% annual), Monthly Periods=300, FV=0 -> Solve PMT = -1919.42
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("300000")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("1.5")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("300")
        composeRule.onNodeWithTag("calc_pmt").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_pmt").performScrollTo()
        composeRule.onNodeWithText("-1919.42").assertIsDisplayed()
    }

    @Test
    fun `collapsible Calculation Settings preserves values, updates summary, and persists preference`() {
        composeRule.waitForIdle()

        // Basic Mode: Compounding visible outside, Calculation Settings collapsed by default with summary
        composeRule.onNodeWithTag("basic_compounding_dropdown").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("calc_settings_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Nominal · End of period · 2 decimals")

        // Enter a value before expanding/collapsing to ensure toggling never resets inputs
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("5000")

        // Expand Calculation Settings and change Rate Type + Payment Mode + Decimal Places
        composeRule.onNodeWithTag("calc_settings_toggle").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("rate_type_effective").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("rate_type_effective").performScrollTo().performClick()
        composeRule.onNodeWithTag("timing_begin").performScrollTo().performClick()
        composeRule.onNodeWithTag("precision_4").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Collapse again and verify updated summary & preserved PV input
        composeRule.onNodeWithTag("calc_settings_toggle").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("calc_settings_summary", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("calc_settings_toggle")
            .performScrollTo()
            .assertTextContains("Effective · Beginning of period · 4 decimals")
        composeRule.onNodeWithTag("input_pv").performScrollTo()
        composeRule.onNodeWithText("5000").assertIsDisplayed()
    }

    @Test
    fun `temporary session-based Exam Mode starts cleanly, hides restricted controls, and restores calculator on 6-digit PIN exit`() {
        composeRule.waitForIdle()

        // Enter a value before starting exam to prove active inputs are cleared on exam start
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("12345")
        composeRule.waitForIdle()

        // Tap shield icon to open Start Exam screen
        composeRule.onNodeWithTag("toolbar_exam_button").performClick()
        composeRule.waitForIdle()

        // Verify Start Exam controls exist and Start Exam is disabled before PIN + consent
        composeRule.onNodeWithTag("exam_mode_basic_only").assertIsDisplayed()
        composeRule.onNodeWithTag("exam_mode_advanced_only").assertIsDisplayed()
        composeRule.onNodeWithTag("exam_mode_both").assertIsDisplayed()
        composeRule.onNodeWithTag("exam_allow_amortization").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("exam_allow_calc_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_exam_button").performScrollTo().assertIsNotEnabled()

        // Enter temporary 6-digit PIN, confirm, check device-owner consent, and tap Start Exam
        composeRule.onNodeWithTag("exam_pin_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_pin_confirm_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_consent_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("start_exam_button").performScrollTo().performClick()

        // Wait for async PBKDF2 hashing & transition back to Active Exam Calculator
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("exam_persistent_banner").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Active Exam indicator, countdown, End Exam button, cleared PV, and hidden restricted controls
        composeRule.onNodeWithTag("exam_persistent_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("exam_countdown_timer").assertIsDisplayed()
        composeRule.onNodeWithTag("end_exam_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("12345").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("toolbar_settings_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("mode_basic").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("mode_advanced").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("calc_settings_toggle").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_save").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_history").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("action_amortization").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("action_reset").performScrollTo().assertIsDisplayed()

        // Tap End Exam to open End Exam PIN Dialog
        composeRule.onNodeWithTag("end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("end_exam_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("end_exam_pin_input").assertIsDisplayed()

        // Enter wrong 6-digit PIN -> rejected with error message
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("111111")
        composeRule.onNodeWithTag("confirm_end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("end_exam_error_text").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("end_exam_error_text").assertIsDisplayed()

        // Enter matching temporary 6-digit PIN -> ends exam and restores normal calculator
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("482915")
        composeRule.onNodeWithTag("confirm_end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("exam_persistent_banner").fetchSemanticsNodes().isEmpty()
        }

        // Normal calculator controls are fully restored
        composeRule.onNodeWithTag("toolbar_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_basic").assertIsDisplayed()
        composeRule.onNodeWithTag("calc_settings_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_amortization").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_save").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_history").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `saved calculation details dialog exposes Share action in HistoryScreen`() {
        composeRule.waitForIdle()

        // Verify all four redesigned bottom actions exist in Normal Mode
        composeRule.onNodeWithTag("action_amortization").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_reset").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_save").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("action_history").performScrollTo().assertIsDisplayed()

        // Solve a simple TVM Calculatorblem so a record is persisted in Room
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("10")
        composeRule.onNodeWithTag("calc_fv").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Open History via the redesigned History button
        composeRule.onNodeWithTag("action_history").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("history_filter_all").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("history_item_1").fetchSemanticsNodes().isNotEmpty()
        }

        // Tap the record to open Calculation Details dialog and verify Share & Open actions
        composeRule.onNodeWithTag("history_item_1").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("calculation_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("details_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("details_open_button").assertIsDisplayed()
    }

    @Test
    fun `settings screen configures calculator defaults, appearance, summary toggle, help dialogs, and restore defaults`() {
        composeRule.waitForIdle()

        // Open Settings from toolbar
        composeRule.onNodeWithTag("toolbar_settings_button").performClick()
        composeRule.waitForIdle()

        // Verify all 5 sections exist
        composeRule.onNodeWithText("Calculator Settings").assertIsDisplayed()
        composeRule.onNodeWithTag("setting_default_mode").assertTextContains("Basic")

        // Change Default Calculator Mode -> Advanced
        composeRule.onNodeWithTag("setting_default_mode").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("choice_mode_advanced").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setting_default_mode").assertTextContains("Advanced")

        // Change Default Decimal Places -> 4 decimals
        composeRule.onNodeWithTag("setting_default_decimals").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("choice_decimals_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setting_default_decimals").assertTextContains("4 decimals")

        // Change Theme -> AMOLED Black
        composeRule.onNodeWithTag("setting_theme_mode").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_amoled").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setting_theme_mode").assertTextContains("AMOLED Black")

        // Hide Compact Settings Summary
        composeRule.onNodeWithTag("setting_show_summary").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Open TVM Formulas help dialog and dismiss
        composeRule.onNodeWithTag("help_tvm_formulas").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("help_dialog_content").assertIsDisplayed()
        composeRule.onNodeWithTag("help_dialog_close_btn").performClick()
        composeRule.waitForIdle()

        // Return to Calculator: Advanced mode active & compact summary hidden while section collapsed
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adv_rate_freq_dropdown").performScrollTo().assertIsDisplayed()
        assertEquals(
            0,
            composeRule.onAllNodesWithTag("calc_settings_summary", useUnmergedTree = true).fetchSemanticsNodes().size
        )

        // Return to Settings and Restore Default Settings
        composeRule.onNodeWithTag("toolbar_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setting_restore_defaults").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_restore_defaults_btn").performClick()
        composeRule.waitForIdle()

        // Verify restored defaults (Basic mode, 2 decimals, Follow System theme)
        composeRule.onNodeWithTag("setting_default_mode").performScrollTo().assertTextContains("Basic")
        composeRule.onNodeWithTag("setting_default_decimals").performScrollTo().assertTextContains("2 decimals")
        composeRule.onNodeWithTag("setting_theme_mode").performScrollTo().assertTextContains("Follow System")
    }

    @Test
    fun `saved calculations and automatic calculation history clear independently in Room`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.calculationHistoryDao()
            dao.insert(
                CalculationRecordEntity(
                    title = "Auto History Item",
                    mode = "BASIC",
                    solvedVariable = "FV",
                    n = 10.0, iy = 5.0, pv = -1000.0, pmt = 0.0, fv = 1628.89,
                    py = 1.0, cy = 1.0, paymentTiming = "END",
                    summaryResult = "FV = 1,628.89",
                    detailsText = "Nominal",
                    isSaved = false
                )
            )
            dao.insert(
                CalculationRecordEntity(
                    title = "Named Saved Loan",
                    mode = "BASIC",
                    solvedVariable = "PMT",
                    n = 360.0, iy = 6.0, pv = 300000.0, pmt = -1798.65, fv = 0.0,
                    py = 12.0, cy = 12.0, paymentTiming = "END",
                    summaryResult = "PMT = -1,798.65",
                    detailsText = "Nominal",
                    isSaved = true
                )
            )
            assertEquals(1, dao.observeAutoHistoryOnly().first().size)
            assertEquals(1, dao.observeSavedOnly().first().size)

            // Clear auto-history only -> saved record remains intact
            dao.deleteAutoHistory()
            assertEquals(0, dao.observeAutoHistoryOnly().first().size)
            assertEquals(1, dao.observeSavedOnly().first().size)

            // Clear saved calculations -> empty
            dao.deleteSavedCalculations()
            assertEquals(0, dao.observeSavedOnly().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `inputValidation handles empty, missing, explicit zero, math errors, and dismissal in Basic and Advanced modes`() {
        composeRule.waitForIdle()

        // 1. No error shown on initial open
        assertEquals(0, composeRule.onAllNodesWithTag("tvm_error_banner").fetchSemanticsNodes().size)

        // 2. Pressing PMT when all fields are empty shows "No input" instead of Mathematical Domain Error
        composeRule.onNodeWithTag("calc_pmt").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tvm_error_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("No input - Enter the required values before calculating.")

        // 3. Editing any input immediately dismisses the error banner
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("tvm_error_banner").fetchSemanticsNodes().size)

        // 4. Missing some required fields shows "Missing input" identifying missing fields (not treating empty as 0)
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("10")
        composeRule.onNodeWithTag("calc_fv").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tvm_error_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Missing input - Enter Payments (PMT).")

        // 5. Entering explicit 0 for PMT allows solving FV with FV left empty
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("calc_fv").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("tvm_error_banner").fetchSemanticsNodes().size)

        // 6. Reset clears all fields and shows no error
        composeRule.onNodeWithTag("action_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("tvm_error_banner").fetchSemanticsNodes().size)

        // 7. Genuine mathematical error (N = 0 when solving PMT) displays red domain error
        composeRule.onNodeWithTag("mode_advanced").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("calc_pmt").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tvm_error_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Mathematical Domain Error")

        // Reset dismisses mathematical error
        composeRule.onNodeWithTag("action_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("tvm_error_banner").fetchSemanticsNodes().size)
    }

    @Test
    fun `amortizationSchedule generates cleanly for edited inputs, over 600 periods, missing N, and empty state`() {
        composeRule.waitForIdle()

        // 1. Empty state opens gracefully with Back to Calculator button
        composeRule.onNodeWithTag("action_amortization").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Amortization Schedule Unavailable").assertIsDisplayed()
        composeRule.onNodeWithTag("amortization_back_button").performClick()
        composeRule.waitForIdle()

        // 2. Enter PV=200000, Rate=6, N=780 (>600 periods) without pressing PMT -> auto-solves PMT and renders table
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("200000")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("6")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("780")
        composeRule.onNodeWithTag("action_amortization").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("amortization_table").assertIsDisplayed()
        composeRule.onNodeWithText("780").assertIsDisplayed()

        // 3. Return, edit inputs (Reset + new 12-period loan without clicking PMT), confirm fresh 12-period schedule
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("action_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("12000")
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("1032.80")
        composeRule.onNodeWithTag("sign_pmt").performClick()
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("6")
        // Leave N and FV blank -> auto-solves N ≈ 12 and renders amortization table
        composeRule.onNodeWithTag("action_amortization").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("amortization_table").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("12").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `automaticRateOfReturn updates live, shows not available for loans, rejects negative periods, and respects exam allow toggle`() {
        composeRule.waitForIdle()

        // 1. Shows "Rate of Return - Not available" when enabled and calculator is empty
        composeRule.onNodeWithTag("rate_of_return_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rate_of_return_unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("Rate of Return - Not available").assertIsDisplayed()

        // 2. Enter investment PV = -10000, FV = 16288.95, N = 10, Annual compounding (NO Calculate button pressed!)
        composeRule.onNodeWithTag("basic_compounding_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("freq_option_annually").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("16288.95")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("10")
        composeRule.waitForIdle()

        // Transitions automatically to Profit card with collapsed summary
        composeRule.onNodeWithTag("rate_of_return_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rate_of_return_toggle").assertTextContains("Profit")
        composeRule.onNodeWithTag("ror_collapsed_summary", useUnmergedTree = true).assertIsDisplayed()

        // Tap Show to expand full metrics breakdown
        composeRule.onNodeWithTag("rate_of_return_toggle").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("ror_total_return").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ror_total_return").performScrollTo().assertTextContains("+62.89%")
        composeRule.onNodeWithTag("ror_annualized_return").performScrollTo().assertTextContains("+5.00%")
        composeRule.onNodeWithTag("ror_ear").performScrollTo().assertTextContains("+5.00%")
        composeRule.onNodeWithTag("ror_net_gain").performScrollTo().assertTextContains("+6,288.95")

        // 3. Ordinary loan (PV = +300000, PMT = -1919.42, FV = 0, N = 300) displays Not available instead of misleading return
        composeRule.onNodeWithTag("action_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("300000")
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("1919.42")
        composeRule.onNodeWithTag("sign_pmt").performClick()
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("300")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rate_of_return_unavailable").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("ror_total_return").fetchSemanticsNodes().size)

        // 4. Negative period calculation is rejected, not marked SOLVED, and shows no return metrics
        composeRule.onNodeWithTag("action_reset").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("5000")
        composeRule.onNodeWithTag("input_iy").performScrollTo().performTextInput("10")
        composeRule.onNodeWithTag("calc_period").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tvm_error_banner").performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Invalid cash flow combination - No valid positive period found.", substring = true)
        assertEquals(0, composeRule.onAllNodesWithText("SOLVED").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("rate_of_return_unavailable").performScrollTo().assertIsDisplayed()

        // 5. Start Exam Mode with Allow Rate of Return ON -> verify exact example PV=-10000, PMT=0, FV=15000, N=5, Annual, calc RATE
        composeRule.onNodeWithTag("toolbar_exam_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_allow_rate_of_return").performScrollTo().performClick()
        composeRule.onNodeWithTag("exam_pin_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_pin_confirm_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_consent_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("start_exam_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("end_exam_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Before inputs are entered in Exam Mode (enabled), "Rate of Return - Not available" is displayed
        composeRule.onNodeWithTag("rate_of_return_unavailable").performScrollTo().assertIsDisplayed()

        // Switch compounding to Annual and enter PV=-10000, PMT=0, FV=15000, N=5, then Calculate RATE
        composeRule.onNodeWithTag("basic_compounding_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("freq_option_annually").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("15000")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("calc_rate").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rate_of_return_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rate_of_return_toggle").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("ror_total_return").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ror_total_return").performScrollTo().assertTextContains("+50.00%")
        composeRule.onNodeWithTag("ror_annualized_return").performScrollTo().assertTextContains("+8.45%")
        composeRule.onNodeWithTag("ror_net_gain").performScrollTo().assertTextContains("+5,000.00")

        // End first exam session cleanly
        composeRule.onNodeWithTag("end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("end_exam_pin_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("end_exam_pin_input").performClick()
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("482915")
        composeRule.onNodeWithTag("end_exam_pin_input").performImeAction()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("exam_persistent_banner").fetchSemanticsNodes().isEmpty()
        }

        // 6. Start Exam Mode with default settings (Allow Rate of Return OFF) -> completely hidden even for valid investment
        composeRule.onNodeWithTag("toolbar_exam_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_pin_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_pin_confirm_input").performScrollTo().performTextInput("482915")
        composeRule.onNodeWithTag("exam_consent_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("start_exam_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("end_exam_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("input_pv").performScrollTo().performTextInput("10000")
        composeRule.onNodeWithTag("sign_pv").performClick()
        composeRule.onNodeWithTag("input_pmt").performScrollTo().performTextInput("0")
        composeRule.onNodeWithTag("input_fv").performScrollTo().performTextInput("15000")
        composeRule.onNodeWithTag("input_n").performScrollTo().performTextInput("5")
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("rate_of_return_card").fetchSemanticsNodes().size)

        // End second exam session cleanly so no exam state leaks
        composeRule.onNodeWithTag("end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("end_exam_pin_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("end_exam_pin_input").performClick()
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("482915")
        composeRule.onNodeWithTag("end_exam_pin_input").performImeAction()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("exam_persistent_banner").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun startExamKeyboardNavigationAndScrollingPreservesInputs() {
        composeRule.waitForIdle()

        // Open Start Exam Mode screen
        composeRule.onNodeWithTag("toolbar_exam_button").performClick()
        composeRule.waitForIdle()

        // 1. Duration -> IME Next moves focus to Create PIN
        composeRule.onNodeWithTag("exam_duration_input").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_duration_input").assertIsFocused()
        composeRule.onNodeWithTag("exam_duration_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_pin_input").assertIsFocused()

        // 2. Create PIN -> enter 6 digits -> IME Next moves focus to Confirm PIN
        composeRule.onNodeWithTag("exam_pin_input").performTextInput("654321")
        composeRule.onNodeWithTag("exam_pin_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_pin_confirm_input").assertIsFocused()

        // 3. Confirm PIN -> enter matching 6 digits -> IME Done clears focus while preserving values
        composeRule.onNodeWithTag("exam_pin_confirm_input").performTextInput("654321")
        composeRule.onNodeWithTag("exam_pin_confirm_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exam_pin_confirm_input").assertIsNotFocused()

        // 4. Entire form remains scrollable & Start Exam button becomes enabled after consent
        composeRule.onNodeWithTag("exam_mode_basic_only").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("exam_consent_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("start_exam_button").performScrollTo().assertIsDisplayed().assertIsEnabled()

        // 5. Start exam and verify redesigned End Exam dialog UI, recovery link, and Done-key submission
        composeRule.onNodeWithTag("start_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("end_exam_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("end_exam_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("end_exam_pin_input").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify compact title/subtitle and disabled state before 6 digits
        composeRule.onNodeWithText("Teacher verification required").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("End Exam Mode").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("confirm_end_exam_button").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("cancel_end_exam_button").assertIsDisplayed().assertIsEnabled()

        // Toggle recovery code link and back to 6-digit PIN
        composeRule.onNodeWithTag("toggle_recovery_mode").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("end_exam_recovery_input").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_recovery_mode").performClick()
        composeRule.waitForIdle()

        // Partial PIN (< 6 digits) keeps End Exam button disabled; Done clears focus without ending exam
        composeRule.onNodeWithTag("end_exam_pin_input").performClick()
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("654")
        composeRule.onNodeWithTag("confirm_end_exam_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("end_exam_pin_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("end_exam_pin_input").assertIsNotFocused()
        composeRule.onNodeWithTag("end_exam_dialog").assertIsDisplayed()

        // Completing 6 digits enables End Exam and keyboard Done submits PIN to end exam
        composeRule.onNodeWithTag("end_exam_pin_input").performClick()
        composeRule.onNodeWithTag("end_exam_pin_input").performTextInput("321")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_end_exam_button").assertIsEnabled()
        composeRule.onNodeWithTag("end_exam_pin_input").performImeAction()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("exam_persistent_banner").fetchSemanticsNodes().isEmpty()
        }
    }
}
