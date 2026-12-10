package apps.subhanh.com

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import apps.subhanh.com.engine.TvmSolveResult
import apps.subhanh.com.security.VerifiedProtectionState
import apps.subhanh.com.ui.HistoryFilter
import apps.subhanh.com.ui.MainViewModel
import apps.subhanh.com.ui.screens.AmortizationScheduleScreen
import apps.subhanh.com.ui.screens.EndExamPinDialog
import apps.subhanh.com.ui.screens.HistoryScreen
import apps.subhanh.com.ui.screens.SaveCalculationDialog
import apps.subhanh.com.ui.screens.SettingsScreen
import apps.subhanh.com.ui.screens.StartExamScreen
import apps.subhanh.com.ui.screens.TvmCalculatorScreen
import apps.subhanh.com.ui.screens.formatDuration
import apps.subhanh.com.ui.theme.ExamBannerAppOnly
import apps.subhanh.com.ui.theme.ExamBannerPinned
import apps.subhanh.com.ui.theme.ExamBannerVerified
import apps.subhanh.com.ui.theme.MonoFontFamily
import apps.subhanh.com.ui.theme.TvmProTheme

enum class AppScreen {
    CALCULATOR,
    AMORTIZATION,
    HISTORY,
    START_EXAM,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TvmProRoot(viewModel = viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            viewModel.onWindowFocusGained(this)
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.onActivityPaused()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvmProRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val settings by viewModel.userSettings.collectAsStateWithLifecycle()
    val calcState by viewModel.calcState.collectAsStateWithLifecycle()
    val activeExam by viewModel.activeExamSession.collectAsStateWithLifecycle()
    val protectionState by viewModel.protectionState.collectAsStateWithLifecycle()
    val mdmPolicy by viewModel.mdmPolicy.collectAsStateWithLifecycle()
    val examRemainingSec by viewModel.examRemainingSeconds.collectAsStateWithLifecycle()
    val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
    val savedRecords by viewModel.savedRecords.collectAsStateWithLifecycle()
    val autoHistoryRecords by viewModel.autoHistoryRecords.collectAsStateWithLifecycle()
    val historySearch by viewModel.historySearch.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.CALCULATOR) }
    var returnScreen by rememberSaveable { mutableStateOf(AppScreen.CALCULATOR) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showEndExamDialog by remember { mutableStateOf(false) }
    var amortizationResult by remember { mutableStateOf<TvmSolveResult?>(null) }

    val navigateBack: () -> Unit = {
        if (currentScreen == AppScreen.SETTINGS) {
            currentScreen = AppScreen.CALCULATOR
            returnScreen = AppScreen.CALCULATOR
        } else {
            val dest = if (returnScreen != currentScreen) returnScreen else AppScreen.CALCULATOR
            currentScreen = dest
            returnScreen = AppScreen.CALCULATOR
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val isExam = activeExam?.isActive == true
    val effectivePrecision = settings.decimalPrecision

    // Automatically expire the exam and restore normal functionality when the countdown reaches 00:00
    LaunchedEffect(isExam, examRemainingSec, activeExam?.endTimeEpochMs) {
        val exam = activeExam
        if (isExam && exam != null && examRemainingSec == 0L && System.currentTimeMillis() >= exam.endTimeEpochMs) {
            showEndExamDialog = false
            activity?.let { viewModel.endExpiredExam(it) }
        }
    }

    // Keep user on Calculator or allowed Amortization screen while an exam is active
    LaunchedEffect(isExam, currentScreen) {
        if (isExam && (currentScreen == AppScreen.START_EXAM || currentScreen == AppScreen.SETTINGS || currentScreen == AppScreen.HISTORY)) {
            currentScreen = AppScreen.CALCULATOR
        }
        if (!isExam) {
            showEndExamDialog = false
        }
    }

    BackHandler(enabled = currentScreen != AppScreen.CALCULATOR) {
        navigateBack()
    }

    TvmProTheme(themeMode = settings.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        title = {
                            Text(
                                text = when (currentScreen) {
                                    AppScreen.CALCULATOR -> "TVM Calculator"
                                    AppScreen.HISTORY -> "Calculation History"
                                    AppScreen.START_EXAM -> "Start Exam Mode"
                                    AppScreen.SETTINGS -> "Settings"
                                    AppScreen.AMORTIZATION -> "Amortization Schedule"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            if (currentScreen != AppScreen.CALCULATOR) {
                                IconButton(
                                    onClick = navigateBack,
                                    modifier = Modifier.testTag("top_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        actions = {
                            if (currentScreen == AppScreen.CALCULATOR) {
                                IconButton(
                                    onClick = {
                                        if (isExam) {
                                            showEndExamDialog = true
                                        } else {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            returnScreen = AppScreen.CALCULATOR
                                            currentScreen = AppScreen.START_EXAM
                                        }
                                    },
                                    modifier = Modifier.testTag("toolbar_exam_button")
                                ) {
                                    Icon(
                                        imageVector = if (isExam) Icons.Filled.Shield else Icons.Outlined.Shield,
                                        contentDescription = if (isExam) "End Exam Mode" else "Start Exam Mode",
                                        tint = if (isExam) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (!isExam) {
                                    IconButton(
                                        onClick = {
                                            returnScreen = AppScreen.CALCULATOR
                                            currentScreen = AppScreen.SETTINGS
                                        },
                                        modifier = Modifier.testTag("toolbar_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Settings",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )

                    // Compact Exam Mode Indicator, Live Countdown Timer, and End Exam button
                    if (isExam && activeExam != null) {
                        val bannerColor = when (protectionState) {
                            VerifiedProtectionState.VERIFIED_SCHOOL_LOCK_TASK -> ExamBannerVerified
                            VerifiedProtectionState.PERSONAL_SCREEN_PINNING -> ExamBannerPinned
                            else -> ExamBannerAppOnly
                        }
                        Surface(
                            color = bannerColor,
                            contentColor = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exam_persistent_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "Exam Mode active",
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "EXAM · ${protectionState.badgeLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (examRemainingSec == 0L) "00:00" else formatDuration(examRemainingSec),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("exam_countdown_timer")
                                    )
                                    if (protectionState == VerifiedProtectionState.APP_ONLY_RESTRICTED && activity != null) {
                                        TextButton(
                                            onClick = { viewModel.rePinExam(activity) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.textButtonColors(
                                                containerColor = Color.White,
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier
                                                .height(32.dp)
                                                .testTag("repin_exam_button")
                                        ) {
                                            Text(
                                                text = "Re-Pin App",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { showEndExamDialog = true },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.textButtonColors(
                                            containerColor = Color.White.copy(alpha = 0.2f),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(32.dp)
                                            .testTag("end_exam_button")
                                    ) {
                                        Text(
                                            text = "End Exam",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            when (currentScreen) {
                AppScreen.CALCULATOR -> TvmCalculatorScreen(
                    state = calcState,
                    settings = settings,
                    activeExam = activeExam,
                    effectivePrecision = effectivePrecision,
                    onModeChange = viewModel::setCalculatorMode,
                    onFieldChange = viewModel::onFieldTextChange,
                    onToggleSign = viewModel::toggleFieldSign,
                    onSolve = viewModel::solveFor,
                    onBasicFreqChange = viewModel::setBasicFrequency,
                    onAdvRateFreqChange = viewModel::setAdvRateFrequency,
                    onAdvPmtFreqChange = viewModel::setAdvPaymentFrequency,
                    onAdvCompFreqChange = viewModel::setAdvCompoundingFrequency,
                    onRateTypeChange = viewModel::setRateType,
                    onTimingChange = viewModel::setPaymentTiming,
                    onQuickPrecisionChange = viewModel::setQuickDecimalPrecision,
                    isCalcSettingsExpanded = settings.isCalcSettingsExpanded,
                    onToggleCalcSettingsExpanded = viewModel::toggleCalcSettingsExpanded,
                    onReset = viewModel::resetCalculator,
                    onOpenHistory = {
                        viewModel.setHistoryFilter(HistoryFilter.ALL)
                        returnScreen = AppScreen.CALCULATOR
                        currentScreen = AppScreen.HISTORY
                    },
                    onOpenSave = { showSaveDialog = true },
                    onOpenAmortization = {
                        amortizationResult = viewModel.generateCurrentAmortization()
                        returnScreen = AppScreen.CALCULATOR
                        currentScreen = AppScreen.AMORTIZATION
                    },
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                )

                AppScreen.AMORTIZATION -> {
                    val res = amortizationResult ?: viewModel.generateCurrentAmortization()
                    AmortizationScheduleScreen(
                        result = res,
                        settings = settings,
                        decimals = effectivePrecision,
                        allowCharts = !isExam || (activeExam?.config?.allowAmortization == true),
                        onBack = { currentScreen = AppScreen.CALCULATOR },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                AppScreen.HISTORY -> HistoryScreen(
                    records = historyRecords,
                    searchQuery = historySearch,
                    filter = historyFilter,
                    activeExam = activeExam,
                    onSearchChange = viewModel::updateHistorySearch,
                    onFilterChange = viewModel::setHistoryFilter,
                    onReopen = { rec ->
                        viewModel.reopenHistoryRecord(rec) {
                            returnScreen = AppScreen.CALCULATOR
                            currentScreen = AppScreen.CALCULATOR
                        }
                    },
                    onShareRecord = { rec ->
                        if (isExam) {
                            viewModel.postSnackbar("Sharing is disabled during Exam Mode.")
                        } else {
                            val shareText = viewModel.buildRecordShareText(rec)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, rec.title)
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share TVM Calculation"))
                            }.onFailure {
                                viewModel.postSnackbar("No sharing app available on this device.")
                            }
                        }
                    },
                    onRename = viewModel::renameHistoryRecord,
                    onDuplicate = viewModel::duplicateHistoryRecord,
                    onDelete = viewModel::deleteHistoryRecord,
                    onClearAll = viewModel::clearAllHistory,
                    onNotify = viewModel::postSnackbar,
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                )

                AppScreen.START_EXAM -> StartExamScreen(
                    mdmPolicy = mdmPolicy,
                    onGenerateRecoveryCode = viewModel::generateTemporaryRecoveryCode,
                    onStartExam = { act, cfg, pin, recoveryCode, onErr ->
                        viewModel.startExamSession(
                            activity = act,
                            config = cfg,
                            temporaryPin = pin,
                            recoveryCode = recoveryCode,
                            onStarted = {
                                returnScreen = AppScreen.CALCULATOR
                                currentScreen = AppScreen.CALCULATOR
                            },
                            onError = onErr
                        )
                    },
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    settings = settings,
                    activeExam = activeExam,
                    mdmPolicy = mdmPolicy,
                    savedRecords = savedRecords,
                    autoHistoryCount = autoHistoryRecords.size,
                    onUpdateSettings = viewModel::updateSettings,
                    onOpenExamMode = {
                        if (isExam) {
                            currentScreen = AppScreen.CALCULATOR
                            showEndExamDialog = true
                        } else {
                            returnScreen = AppScreen.SETTINGS
                            currentScreen = AppScreen.START_EXAM
                        }
                    },
                    onOpenSavedCalculations = {
                        viewModel.setHistoryFilter(HistoryFilter.SAVED)
                        returnScreen = AppScreen.SETTINGS
                        currentScreen = AppScreen.HISTORY
                    },
                    onOpenCalculationHistory = {
                        viewModel.setHistoryFilter(HistoryFilter.AUTO_HISTORY)
                        returnScreen = AppScreen.SETTINGS
                        currentScreen = AppScreen.HISTORY
                    },
                    onClearAutoHistory = viewModel::clearAutoHistory,
                    onClearSavedCalculations = viewModel::clearSavedCalculations,
                    onRestoreDefaultSettings = viewModel::restoreDefaultSettings,
                    onNotify = viewModel::postSnackbar,
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                )
            }
        }

        if (showSaveDialog && !isExam) {
            val defaultTitle = calcState.calculatedVariable?.let { "${calcState.mode.label} ${it.buttonLabel} Calculation" }
                ?: "${calcState.mode.label} TVM Calculation"
            SaveCalculationDialog(
                defaultName = defaultTitle,
                onDismiss = { showSaveDialog = false },
                onConfirmSave = viewModel::saveNamedCalculation
            )
        }

            if (showEndExamDialog && isExam) {
                EndExamPinDialog(
                    protectionState = protectionState,
                    remainingSeconds = examRemainingSec,
                    onSubmitPin = viewModel::endExamWithTeacherPin,
                    onSubmitRecovery = viewModel::endExamWithRecoveryCode,
                    onEndExpired = viewModel::endExpiredExam,
                    onDismiss = { showEndExamDialog = false }
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
