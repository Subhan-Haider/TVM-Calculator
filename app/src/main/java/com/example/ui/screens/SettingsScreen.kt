package apps.subhanh.com.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.BuildConfig
import apps.subhanh.com.data.CalculationExporter
import apps.subhanh.com.data.CalculationRecordEntity
import apps.subhanh.com.data.UserSettings
import apps.subhanh.com.engine.CompoundingFrequency
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.NumberFormatStyle
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.security.MdmExamPolicy
import apps.subhanh.com.ui.CalculatorMode
import apps.subhanh.com.ui.theme.AppThemeMode

private enum class ActiveChoiceDialog {
    DEFAULT_MODE,
    RATE_FREQ,
    PAYMENT_FREQ,
    COMPOUNDING_FREQ,
    RATE_TYPE,
    PAYMENT_MODE,
    DECIMAL_PLACES,
    NUMBER_FORMAT,
    THEME_MODE
}

private enum class ActiveConfirmDialog {
    CLEAR_HISTORY,
    CLEAR_SAVED,
    RESTORE_DEFAULTS
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    activeExam: ActiveExamSession?,
    mdmPolicy: MdmExamPolicy,
    savedRecords: List<CalculationRecordEntity>,
    autoHistoryCount: Int,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onOpenExamMode: () -> Unit,
    onOpenSavedCalculations: () -> Unit,
    onOpenCalculationHistory: () -> Unit,
    onClearAutoHistory: () -> Unit,
    onClearSavedCalculations: () -> Unit,
    onRestoreDefaultSettings: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isExam = activeExam?.isActive == true
    val allowGuides = !isExam

    var choiceDialog by remember { mutableStateOf<ActiveChoiceDialog?>(null) }
    var confirmDialog by remember { mutableStateOf<ActiveConfirmDialog?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var activeHelpTopic by remember { mutableStateOf<HelpTopic?>(null) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            CalculationExporter.writeCsvToUri(context, uri, savedRecords)
                .onSuccess { onNotify("Exported ${savedRecords.size} saved calculation${if (savedRecords.size == 1) "" else "s"} to CSV.") }
                .onFailure { onNotify("CSV export failed: ${it.message}") }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            CalculationExporter.writePdfToUri(context, uri, savedRecords)
                .onSuccess { onNotify("Exported ${savedRecords.size} saved calculation${if (savedRecords.size == 1) "" else "s"} to PDF.") }
                .onFailure { onNotify("PDF export failed: ${it.message}") }
        }
    }

    val defaultModeLabel = if (settings.defaultMode == "ADVANCED") CalculatorMode.ADVANCED.label else CalculatorMode.BASIC.label
    val defaultRateFreq = CompoundingFrequency.fromPeriodsPerYear(settings.defaultRateFreq)
    val defaultPyFreq = CompoundingFrequency.fromPeriodsPerYear(settings.defaultPy)
    val defaultCyFreq = CompoundingFrequency.fromPeriodsPerYear(settings.defaultCy)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isExam) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("settings_exam_lock_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Settings locked",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Exam Mode is active. Calculator and data settings are locked until the teacher ends the exam.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // 1. Calculator Settings
            SettingsSectionHeader("Calculator Settings")
            SettingsGroupSurface {
                SettingsValueRow(
                    icon = Icons.Default.Calculate,
                    title = "Default Calculator Mode",
                    value = defaultModeLabel,
                    enabled = !isExam,
                    testTag = "setting_default_mode",
                    onClick = { choiceDialog = ActiveChoiceDialog.DEFAULT_MODE }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Percent,
                    title = "Default Interest Rate Frequency",
                    value = defaultRateFreq.displayName,
                    enabled = !isExam,
                    testTag = "setting_default_rate_freq",
                    onClick = { choiceDialog = ActiveChoiceDialog.RATE_FREQ }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Schedule,
                    title = "Default Payment Period Frequency",
                    value = defaultPyFreq.displayName,
                    enabled = !isExam,
                    testTag = "setting_default_py_freq",
                    onClick = { choiceDialog = ActiveChoiceDialog.PAYMENT_FREQ }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Tune,
                    title = "Default Compounding Frequency",
                    value = defaultCyFreq.displayName,
                    enabled = !isExam,
                    testTag = "setting_default_cy_freq",
                    onClick = { choiceDialog = ActiveChoiceDialog.COMPOUNDING_FREQ }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Functions,
                    title = "Default Rate Type",
                    value = settings.defaultRateType.displayName,
                    enabled = !isExam,
                    testTag = "setting_default_rate_type",
                    onClick = { choiceDialog = ActiveChoiceDialog.RATE_TYPE }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Schedule,
                    title = "Default Payment Mode",
                    value = settings.defaultTiming.displayName,
                    enabled = !isExam,
                    testTag = "setting_default_payment_mode",
                    onClick = { choiceDialog = ActiveChoiceDialog.PAYMENT_MODE }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.Pin,
                    title = "Default Decimal Places",
                    value = "${settings.decimalPrecision} decimal${if (settings.decimalPrecision == 1) "" else "s"}",
                    enabled = !isExam,
                    testTag = "setting_default_decimals",
                    onClick = { choiceDialog = ActiveChoiceDialog.DECIMAL_PLACES }
                )
                SettingsRowDivider()
                SettingsValueRow(
                    icon = Icons.Default.FormatListNumbered,
                    title = "Number Formatting",
                    value = settings.numberFormatStyle.example,
                    enabled = !isExam,
                    testTag = "setting_number_format",
                    onClick = { choiceDialog = ActiveChoiceDialog.NUMBER_FORMAT }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.History,
                    title = "Remember Last Calculator Inputs",
                    subtitle = "Restore previous values on next launch",
                    checked = settings.rememberLastInputs,
                    enabled = !isExam,
                    testTag = "setting_remember_inputs",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(rememberLastInputs = checked) } }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.BookmarkBorder,
                    title = "Auto-Save Calculation History",
                    subtitle = "Log solved results automatically",
                    checked = settings.autoSaveHistory,
                    enabled = !isExam,
                    testTag = "setting_auto_save_history",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(autoSaveHistory = checked) } }
                )
            }

            // 2. Appearance
            SettingsSectionHeader("Appearance")
            SettingsGroupSurface {
                SettingsValueRow(
                    icon = Icons.Default.Palette,
                    title = "Theme",
                    value = settings.themeMode.displayName,
                    enabled = !isExam,
                    testTag = "setting_theme_mode",
                    onClick = { choiceDialog = ActiveChoiceDialog.THEME_MODE }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.UnfoldLess,
                    title = "Collapse Calculation Settings by Default",
                    subtitle = "Keep rate, payment mode & decimals tucked away",
                    checked = settings.collapseSettingsByDefault,
                    enabled = !isExam,
                    testTag = "setting_collapse_default",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(collapseSettingsByDefault = checked) } }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.ViewAgenda,
                    title = "Show Compact Settings Summary",
                    subtitle = "Display selected options when section is collapsed",
                    checked = settings.showSettingsSummary,
                    enabled = !isExam,
                    testTag = "setting_show_summary",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(showSettingsSummary = checked) } }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.Vibration,
                    title = "Haptic Feedback",
                    subtitle = "Tactile pulse on calculation buttons",
                    checked = settings.hapticFeedback,
                    enabled = !isExam,
                    testTag = "setting_haptic_feedback",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(hapticFeedback = checked) } }
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.VolumeUp,
                    title = "Button Sound",
                    subtitle = "Subtle system click on button taps",
                    checked = settings.soundFeedback,
                    enabled = !isExam,
                    testTag = "setting_button_sound",
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(soundFeedback = checked) } }
                )
            }

            // 3. Temporary Session-Based Exam Mode
            SettingsSectionHeader("Exam Mode")
            SettingsGroupSurface {
                val examSubtitle = when {
                    isExam -> "Exam session active · Enter temporary teacher PIN to end"
                    mdmPolicy.isDeviceOwner || mdmPolicy.isLockTaskWhitelisted ->
                        "Temporary 6-digit PIN · School-managed Lock Task ready"
                    else -> "Temporary 6-digit PIN · Personal device Screen Pinning"
                }
                SettingsNavigationRow(
                    icon = Icons.Default.Shield,
                    title = if (isExam) "End Active Exam Session" else "Start Exam Mode",
                    subtitle = examSubtitle,
                    trailingText = if (isExam) "Active" else "Configure",
                    enabled = true,
                    accentIcon = true,
                    testTag = "open_exam_mode_button",
                    onClick = onOpenExamMode
                )
            }

            // 4. Data & Storage
            SettingsSectionHeader("Data & Storage")
            SettingsGroupSurface {
                SettingsNavigationRow(
                    icon = Icons.Default.BookmarkBorder,
                    title = "Manage Saved Calculations",
                    trailingText = "${savedRecords.size}",
                    enabled = !isExam,
                    testTag = "setting_manage_saved",
                    onClick = onOpenSavedCalculations
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.History,
                    title = "Manage Calculation History",
                    trailingText = "$autoHistoryCount",
                    enabled = !isExam,
                    testTag = "setting_manage_history",
                    onClick = onOpenCalculationHistory
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.FileDownload,
                    title = "Export Saved Calculations",
                    subtitle = if (savedRecords.isEmpty()) "Save a calculation first to export CSV or PDF" else "CSV spreadsheet or PDF report",
                    trailingText = "CSV / PDF",
                    enabled = !isExam && savedRecords.isNotEmpty(),
                    testTag = "setting_export_saved",
                    onClick = { showExportDialog = true }
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.CleaningServices,
                    title = "Clear Calculation History",
                    subtitle = "Removes automatic calculation log only",
                    isDestructive = true,
                    enabled = !isExam && autoHistoryCount > 0,
                    testTag = "setting_clear_history",
                    onClick = { confirmDialog = ActiveConfirmDialog.CLEAR_HISTORY }
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.DeleteOutline,
                    title = "Clear Saved Calculations",
                    subtitle = "Removes named saved calculations only",
                    isDestructive = true,
                    enabled = !isExam && savedRecords.isNotEmpty(),
                    testTag = "setting_clear_saved",
                    onClick = { confirmDialog = ActiveConfirmDialog.CLEAR_SAVED }
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.Restore,
                    title = "Restore Default Settings",
                    subtitle = "Resets calculator & appearance preferences only",
                    isDestructive = false,
                    enabled = !isExam,
                    testTag = "setting_restore_defaults",
                    onClick = { confirmDialog = ActiveConfirmDialog.RESTORE_DEFAULTS }
                )
            }

            // 5. Help & About
            SettingsSectionHeader("Help & About")
            SettingsGroupSurface {
                SettingsNavigationRow(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    title = "How to Use Basic Mode",
                    enabled = allowGuides,
                    testTag = "help_basic_mode",
                    onClick = { activeHelpTopic = HelpTopic.BASIC_MODE }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.School,
                    title = "How to Use Advanced Mode",
                    enabled = allowGuides,
                    testTag = "help_advanced_mode",
                    onClick = { activeHelpTopic = HelpTopic.ADVANCED_MODE }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.Functions,
                    title = "TVM Formulas & Explanations",
                    enabled = allowGuides,
                    testTag = "help_tvm_formulas",
                    onClick = { activeHelpTopic = HelpTopic.TVM_FORMULAS }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = "Understanding Exam Mode",
                    enabled = true,
                    testTag = "help_exam_mode",
                    onClick = { activeHelpTopic = HelpTopic.EXAM_MODE }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.PrivacyTip,
                    title = "Privacy Policy",
                    subtitle = "100% offline · No ads or tracking",
                    enabled = true,
                    testTag = "help_privacy_policy",
                    onClick = { activeHelpTopic = HelpTopic.PRIVACY_POLICY }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.Description,
                    title = "Open-Source Licenses",
                    enabled = true,
                    testTag = "help_licenses",
                    onClick = { activeHelpTopic = HelpTopic.OPEN_SOURCE_LICENSES }
                )
                SettingsRowDivider()
                SettingsNavigationRow(
                    icon = Icons.Default.Info,
                    title = "About TVM Calculator",
                    trailingText = "v${BuildConfig.VERSION_NAME}",
                    enabled = true,
                    testTag = "help_about",
                    onClick = { activeHelpTopic = HelpTopic.ABOUT }
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    // --- Selection Dialogs ---
    when (choiceDialog) {
        ActiveChoiceDialog.DEFAULT_MODE -> SingleChoiceSettingsDialog(
            title = "Default Calculator Mode",
            icon = Icons.Default.Calculate,
            options = CalculatorMode.entries.map {
                ChoiceOption(
                    value = it.name,
                    label = "${it.label} Mode",
                    subtitle = if (it == CalculatorMode.BASIC) "Synced payment & compounding frequency"
                    else "Independent rate, period & compounding frequencies",
                    testTag = "choice_mode_${it.name.lowercase()}"
                )
            },
            selectedValue = settings.defaultMode,
            onSelect = { modeName -> onUpdateSettings { it.copy(defaultMode = modeName) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.RATE_FREQ -> SingleChoiceSettingsDialog(
            title = "Default Interest Rate Frequency",
            icon = Icons.Default.Schedule,
            options = CompoundingFrequency.entries.map {
                ChoiceOption(
                    value = it.periodsPerYear,
                    label = it.displayName,
                    subtitle = "${it.periodsPerYear.toInt()} per year",
                    testTag = "choice_rate_freq_${it.name.lowercase()}"
                )
            },
            selectedValue = defaultRateFreq.periodsPerYear,
            onSelect = { v -> onUpdateSettings { it.copy(defaultRateFreq = v) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.PAYMENT_FREQ -> SingleChoiceSettingsDialog(
            title = "Default Payment Period Frequency",
            icon = Icons.Default.Schedule,
            options = CompoundingFrequency.entries.map {
                ChoiceOption(
                    value = it.periodsPerYear,
                    label = it.displayName,
                    subtitle = "${it.periodsPerYear.toInt()} per year",
                    testTag = "choice_py_freq_${it.name.lowercase()}"
                )
            },
            selectedValue = defaultPyFreq.periodsPerYear,
            onSelect = { v -> onUpdateSettings { it.copy(defaultPy = v) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.COMPOUNDING_FREQ -> SingleChoiceSettingsDialog(
            title = "Default Compounding Frequency",
            icon = Icons.Default.Tune,
            options = CompoundingFrequency.entries.map {
                ChoiceOption(
                    value = it.periodsPerYear,
                    label = it.displayName,
                    subtitle = "${it.periodsPerYear.toInt()} per year",
                    testTag = "choice_cy_freq_${it.name.lowercase()}"
                )
            },
            selectedValue = defaultCyFreq.periodsPerYear,
            onSelect = { v -> onUpdateSettings { it.copy(defaultCy = v) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.RATE_TYPE -> SingleChoiceSettingsDialog(
            title = "Default Rate Type",
            icon = Icons.Default.Percent,
            options = InterestRateType.entries.map {
                ChoiceOption(
                    value = it,
                    label = it.displayName,
                    subtitle = if (it == InterestRateType.NOMINAL) "Quoted annual rate converted using compounding frequency"
                    else "Effective rate already incorporating compounding",
                    testTag = "choice_rate_type_${it.name.lowercase()}"
                )
            },
            selectedValue = settings.defaultRateType,
            onSelect = { rt -> onUpdateSettings { it.copy(defaultRateType = rt) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.PAYMENT_MODE -> SingleChoiceSettingsDialog(
            title = "Default Payment Mode",
            icon = Icons.Default.Schedule,
            options = PaymentTiming.entries.map {
                ChoiceOption(
                    value = it,
                    label = it.displayName,
                    subtitle = if (it == PaymentTiming.END) "Ordinary annuity (loans & mortgages)"
                    else "Annuity due (leases & rent paid upfront)",
                    testTag = "choice_payment_mode_${it.name.lowercase()}"
                )
            },
            selectedValue = settings.defaultTiming,
            onSelect = { pt -> onUpdateSettings { it.copy(defaultTiming = pt) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.DECIMAL_PLACES -> SingleChoiceSettingsDialog(
            title = "Default Decimal Places",
            icon = Icons.Default.Pin,
            options = listOf(2, 3, 4, 5).map { d ->
                ChoiceOption(
                    value = d,
                    label = "$d decimal places",
                    testTag = "choice_decimals_$d"
                )
            },
            selectedValue = settings.decimalPrecision.coerceIn(2, 5),
            onSelect = { d -> onUpdateSettings { it.copy(decimalPrecision = d) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.NUMBER_FORMAT -> SingleChoiceSettingsDialog(
            title = "Number Formatting",
            icon = Icons.Default.FormatListNumbered,
            options = NumberFormatStyle.entries.map { style ->
                ChoiceOption(
                    value = style,
                    label = style.displayName,
                    testTag = "choice_format_${style.name.lowercase()}"
                )
            },
            selectedValue = settings.numberFormatStyle,
            onSelect = { st -> onUpdateSettings { it.copy(numberFormatStyle = st) } },
            onDismiss = { choiceDialog = null }
        )

        ActiveChoiceDialog.THEME_MODE -> SingleChoiceSettingsDialog(
            title = "Theme",
            icon = Icons.Default.Palette,
            options = AppThemeMode.entries.map { mode ->
                ChoiceOption(
                    value = mode,
                    label = mode.displayName,
                    subtitle = when (mode) {
                        AppThemeMode.LIGHT -> "Clean bright surface"
                        AppThemeMode.DARK -> "Deep slate dark palette"
                        AppThemeMode.AMOLED -> "True #000000 black background"
                        AppThemeMode.SYSTEM -> "Match Android system appearance"
                    },
                    testTag = "theme_${mode.name.lowercase()}"
                )
            },
            selectedValue = settings.themeMode,
            onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } },
            onDismiss = { choiceDialog = null }
        )

        null -> Unit
    }

    // --- Confirmation Dialogs ---
    when (confirmDialog) {
        ActiveConfirmDialog.CLEAR_HISTORY -> SettingsConfirmDialog(
            title = "Clear Calculation History?",
            message = "This permanently deletes all automatic history entries. Your named saved calculations will not be affected.",
            confirmLabel = "Clear History",
            isDestructive = true,
            icon = Icons.Default.CleaningServices,
            confirmTag = "confirm_clear_history_btn",
            onConfirm = onClearAutoHistory,
            onDismiss = { confirmDialog = null }
        )

        ActiveConfirmDialog.CLEAR_SAVED -> SettingsConfirmDialog(
            title = "Clear Saved Calculations?",
            message = "This permanently removes all named saved calculations from local storage.",
            confirmLabel = "Clear Saved",
            isDestructive = true,
            icon = Icons.Default.DeleteOutline,
            confirmTag = "confirm_clear_saved_btn",
            onConfirm = onClearSavedCalculations,
            onDismiss = { confirmDialog = null }
        )

        ActiveConfirmDialog.RESTORE_DEFAULTS -> SettingsConfirmDialog(
            title = "Restore Default Settings?",
            message = "Resets Calculator and Appearance preferences back to defaults. Your saved calculations remain untouched.",
            confirmLabel = "Restore Defaults",
            isDestructive = false,
            icon = Icons.Default.Restore,
            confirmTag = "confirm_restore_defaults_btn",
            onConfirm = onRestoreDefaultSettings,
            onDismiss = { confirmDialog = null }
        )

        null -> Unit
    }

    if (showExportDialog) {
        ExportSavedDialog(
            savedCount = savedRecords.size,
            onExportCsv = { csvExportLauncher.launch("tvm_pro_saved_calculations.csv") },
            onExportPdf = { pdfExportLauncher.launch("tvm_pro_saved_calculations.pdf") },
            onDismiss = { showExportDialog = false }
        )
    }

    activeHelpTopic?.let { topic ->
        HelpTopicDialog(topic = topic, onDismiss = { activeHelpTopic = null })
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
private fun SettingsGroupSurface(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        modifier = Modifier.padding(start = 46.dp, end = 12.dp)
    )
}

@Composable
private fun SettingsValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = contentAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    enabled: Boolean,
    accentIcon: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = (if (accentIcon) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary).copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = contentAlpha)
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    isDestructive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = (if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface).copy(alpha = contentAlpha)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
        }
    }
}
