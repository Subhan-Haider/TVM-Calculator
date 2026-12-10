package apps.subhanh.com.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import apps.subhanh.com.data.AppDatabase
import apps.subhanh.com.data.CalculationRecordEntity
import apps.subhanh.com.data.LastInputsSnapshot
import apps.subhanh.com.data.SettingsDataStore
import apps.subhanh.com.data.TvmRepository
import apps.subhanh.com.data.UserSettings
import apps.subhanh.com.engine.CompoundingFrequency
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.TvmInput
import apps.subhanh.com.engine.TvmInputValidator
import apps.subhanh.com.engine.TvmSolveResult
import apps.subhanh.com.engine.TvmSolver
import apps.subhanh.com.engine.TvmValidationResult
import apps.subhanh.com.engine.TvmVariable
import apps.subhanh.com.engine.ValidationSeverity
import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.security.ExamConfiguration
import apps.subhanh.com.security.ExamSecurityManager
import apps.subhanh.com.security.MdmExamPolicy
import apps.subhanh.com.security.PinAttemptOutcome
import apps.subhanh.com.security.PinVerificationResult
import apps.subhanh.com.security.TeacherPinManager
import apps.subhanh.com.security.VerifiedProtectionState
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CalculatorMode(val label: String) {
    BASIC("Basic"),
    ADVANCED("Advanced")
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    SAVED("Saved"),
    AUTO_HISTORY("History")
}

data class TvmCalculatorUiState(
    val mode: CalculatorMode = CalculatorMode.BASIC,
    val pvText: String = "",
    val pmtText: String = "",
    val fvText: String = "",
    val rateText: String = "",
    val periodsText: String = "",
    // Exact full-precision backing values so intermediate rounding never degrades calculations
    val exactValues: Map<TvmVariable, Double> = emptyMap(),
    // Basic mode synced frequency; Advanced mode independent frequencies
    val basicFrequency: CompoundingFrequency = CompoundingFrequency.MONTHLY,
    val advRateFrequency: CompoundingFrequency = CompoundingFrequency.ANNUALLY,
    val advPaymentFrequency: CompoundingFrequency = CompoundingFrequency.MONTHLY,
    val advCompoundingFrequency: CompoundingFrequency = CompoundingFrequency.MONTHLY,
    val rateType: InterestRateType = InterestRateType.NOMINAL,
    val paymentTiming: PaymentTiming = PaymentTiming.END,
    val calculatedVariable: TvmVariable? = null,
    val lastResult: TvmSolveResult.Success? = null,
    val errorTitle: String? = null,
    val errorMessage: String? = null,
    val errorSeverity: ValidationSeverity? = null,
    val highlightedFields: Set<TvmVariable> = emptySet()
) {
    fun effectivePy(): Double =
        if (mode == CalculatorMode.BASIC) basicFrequency.periodsPerYear else advPaymentFrequency.periodsPerYear

    fun effectiveCy(): Double =
        if (mode == CalculatorMode.BASIC) basicFrequency.periodsPerYear else advCompoundingFrequency.periodsPerYear

    fun effectiveRateFreq(): Double =
        if (mode == CalculatorMode.BASIC) 1.0 else advRateFrequency.periodsPerYear
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    val repository = TvmRepository(
        historyDao = database.calculationHistoryDao(),
        settingsStore = settingsStore
    )
    private val pinManager = TeacherPinManager()
    private val securityManager = ExamSecurityManager(application)

    val userSettings: StateFlow<UserSettings> = repository.userSettings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings()
    )

    val activeExamSession: StateFlow<ActiveExamSession?> = repository.activeExamSession.stateIn(
        viewModelScope, SharingStarted.Eagerly, null
    )

    private val _protectionState = MutableStateFlow(VerifiedProtectionState.INACTIVE)
    val protectionState: StateFlow<VerifiedProtectionState> = _protectionState.asStateFlow()

    private val _mdmPolicy = MutableStateFlow(securityManager.inspectMdmPolicy())
    val mdmPolicy: StateFlow<MdmExamPolicy> = _mdmPolicy.asStateFlow()

    private val _examRemainingSeconds = MutableStateFlow(0L)
    val examRemainingSeconds: StateFlow<Long> = _examRemainingSeconds.asStateFlow()

    private val _calcState = MutableStateFlow(TvmCalculatorUiState())
    val calcState: StateFlow<TvmCalculatorUiState> = _calcState.asStateFlow()

    private val _historySearch = MutableStateFlow("")
    val historySearch: StateFlow<String> = _historySearch.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    val savedRecords: StateFlow<List<CalculationRecordEntity>> = combine(
        repository.savedCalculations,
        activeExamSession
    ) { records, exam ->
        if (exam?.isActive == true) emptyList() else records
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val autoHistoryRecords: StateFlow<List<CalculationRecordEntity>> = combine(
        repository.autoHistoryCalculations,
        activeExamSession
    ) { records, exam ->
        if (exam?.isActive == true) emptyList() else records
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val historyRecords: StateFlow<List<CalculationRecordEntity>> = combine(
        _historySearch.flatMapLatest { query -> repository.searchHistory(query) },
        _historyFilter,
        activeExamSession
    ) { records, filter, exam ->
        if (exam?.isActive == true) {
            emptyList()
        } else {
            when (filter) {
                HistoryFilter.ALL -> records
                HistoryFilter.SAVED -> records.filter { it.isSaved }
                HistoryFilter.AUTO_HISTORY -> records.filter { !it.isSaved }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val s = repository.userSettings.first()
            val exam = repository.activeExamSession.first()
            val last = if (s.rememberLastInputs && (exam == null || !exam.isActive)) {
                repository.lastInputs.first()
            } else null

            if (last != null) {
                _calcState.value = TvmCalculatorUiState(
                    mode = if (last.mode == "ADVANCED") CalculatorMode.ADVANCED else CalculatorMode.BASIC,
                    pvText = last.pvText,
                    pmtText = last.pmtText,
                    fvText = last.fvText,
                    rateText = last.rateText,
                    periodsText = last.periodsText,
                    basicFrequency = CompoundingFrequency.fromPeriodsPerYear(last.basicFreq),
                    advRateFrequency = CompoundingFrequency.fromPeriodsPerYear(last.advRateFreq),
                    advPaymentFrequency = CompoundingFrequency.fromPeriodsPerYear(last.advPmtFreq),
                    advCompoundingFrequency = CompoundingFrequency.fromPeriodsPerYear(last.advCompFreq),
                    rateType = last.rateType,
                    paymentTiming = last.paymentTiming
                )
            } else {
                _calcState.value = buildDefaultCalcState(s, exam)
            }
        }
        viewModelScope.launch {
            while (true) {
                val exam = activeExamSession.value
                if (exam != null && exam.isActive) {
                    val remainingMs = (exam.endTimeEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    _examRemainingSeconds.value = (remainingMs + 999L) / 1000L
                    _protectionState.value = securityManager.getCurrentLockTaskState(true)
                } else {
                    _examRemainingSeconds.value = 0L
                    _protectionState.value = VerifiedProtectionState.INACTIVE
                }
                delay(1000L)
            }
        }
    }

    private fun buildDefaultCalcState(
        s: UserSettings,
        exam: ActiveExamSession?,
        preserveMode: CalculatorMode? = null
    ): TvmCalculatorUiState {
        val requestedMode = preserveMode ?: if (s.defaultMode == "ADVANCED") CalculatorMode.ADVANCED else CalculatorMode.BASIC
        val resolvedMode = if (exam?.isActive == true) {
            when {
                requestedMode == CalculatorMode.ADVANCED && exam.config.allowAdvancedMode -> CalculatorMode.ADVANCED
                requestedMode == CalculatorMode.BASIC && exam.config.allowBasicMode -> CalculatorMode.BASIC
                exam.config.allowBasicMode -> CalculatorMode.BASIC
                else -> CalculatorMode.ADVANCED
            }
        } else requestedMode

        return TvmCalculatorUiState(
            mode = resolvedMode,
            basicFrequency = CompoundingFrequency.fromPeriodsPerYear(s.defaultCy),
            advRateFrequency = CompoundingFrequency.fromPeriodsPerYear(s.defaultRateFreq),
            advPaymentFrequency = CompoundingFrequency.fromPeriodsPerYear(s.defaultPy),
            advCompoundingFrequency = CompoundingFrequency.fromPeriodsPerYear(s.defaultCy),
            rateType = s.defaultRateType,
            paymentTiming = s.defaultTiming
        )
    }

    private fun persistLastInputsIfEnabled(state: TvmCalculatorUiState) {
        if (!userSettings.value.rememberLastInputs || activeExamSession.value?.isActive == true) return
        val snapshot = LastInputsSnapshot(
            mode = state.mode.name,
            pvText = state.pvText,
            pmtText = state.pmtText,
            fvText = state.fvText,
            rateText = state.rateText,
            periodsText = state.periodsText,
            basicFreq = state.basicFrequency.periodsPerYear,
            advRateFreq = state.advRateFrequency.periodsPerYear,
            advPmtFreq = state.advPaymentFrequency.periodsPerYear,
            advCompFreq = state.advCompoundingFrequency.periodsPerYear,
            rateType = state.rateType,
            paymentTiming = state.paymentTiming
        )
        viewModelScope.launch { repository.saveLastInputs(snapshot) }
    }

    fun effectivePrecision(): Int = userSettings.value.decimalPrecision

    fun consumeSnackbar() { _snackbarMessage.value = null }
    fun postSnackbar(message: String) { _snackbarMessage.value = message }

    // --- Calculator Field & Setting Updates ---

    fun setCalculatorMode(mode: CalculatorMode) {
        val exam = activeExamSession.value
        if (exam != null && exam.isActive) {
            if (mode == CalculatorMode.ADVANCED && !exam.config.allowAdvancedMode) {
                postSnackbar("Advanced TVM Mode is disabled for this exam.")
                return
            }
            if (mode == CalculatorMode.BASIC && !exam.config.allowBasicMode) {
                postSnackbar("Basic TVM Mode is disabled for this exam.")
                return
            }
        }
        _calcState.update {
            it.copy(
                mode = mode,
                lastResult = null,
                errorTitle = null,
                errorMessage = null,
                errorSeverity = null,
                highlightedFields = emptySet()
            )
        }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun onFieldTextChange(variable: TvmVariable, rawInput: String) {
        // Allow only valid signed decimal numeric input
        val filtered = rawInput.filter { it.isDigit() || it == '.' || it == '-' || it == ',' }
        val normalized = filtered.replace(",", "")
        // Prevent multiple minus signs or decimals
        if (normalized.count { it == '.' } > 1) return
        if (normalized.count { it == '-' } > 1 || (normalized.contains('-') && !normalized.startsWith('-'))) return

        _calcState.update { state ->
            val updatedExact = state.exactValues.toMutableMap().apply { remove(variable) }
            val clearedCalc = if (state.calculatedVariable == variable) null else state.calculatedVariable
            val baseCleared = state.copy(
                exactValues = updatedExact,
                calculatedVariable = clearedCalc,
                lastResult = null,
                errorTitle = null,
                errorMessage = null,
                errorSeverity = null,
                highlightedFields = emptySet()
            )
            when (variable) {
                TvmVariable.PV -> baseCleared.copy(pvText = normalized)
                TvmVariable.PMT -> baseCleared.copy(pmtText = normalized)
                TvmVariable.FV -> baseCleared.copy(fvText = normalized)
                TvmVariable.IY -> baseCleared.copy(rateText = normalized)
                TvmVariable.N -> baseCleared.copy(periodsText = normalized)
            }
        }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun toggleFieldSign(variable: TvmVariable) {
        val state = _calcState.value
        val currentText = when (variable) {
            TvmVariable.PV -> state.pvText
            TvmVariable.PMT -> state.pmtText
            TvmVariable.FV -> state.fvText
            TvmVariable.IY -> state.rateText
            TvmVariable.N -> state.periodsText
        }
        val next = when {
            currentText.isEmpty() -> "-"
            currentText == "-" -> ""
            currentText.startsWith("-") -> currentText.removePrefix("-")
            else -> "-$currentText"
        }
        onFieldTextChange(variable, next)
    }

    fun setBasicFrequency(freq: CompoundingFrequency) {
        _calcState.update { it.copy(basicFrequency = freq, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun setAdvRateFrequency(freq: CompoundingFrequency) {
        _calcState.update { it.copy(advRateFrequency = freq, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun setAdvPaymentFrequency(freq: CompoundingFrequency) {
        _calcState.update { it.copy(advPaymentFrequency = freq, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun setAdvCompoundingFrequency(freq: CompoundingFrequency) {
        _calcState.update { it.copy(advCompoundingFrequency = freq, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun setRateType(type: InterestRateType) {
        val exam = activeExamSession.value
        if (exam != null && exam.isActive && !exam.config.allowCalculationSettings) return
        _calcState.update { it.copy(rateType = type, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun setPaymentTiming(timing: PaymentTiming) {
        val exam = activeExamSession.value
        if (exam != null && exam.isActive && !exam.config.allowCalculationSettings) return
        _calcState.update { it.copy(paymentTiming = timing, lastResult = null, errorTitle = null, errorMessage = null, errorSeverity = null, highlightedFields = emptySet()) }
        persistLastInputsIfEnabled(_calcState.value)
    }

    fun toggleCalcSettingsExpanded() {
        val exam = activeExamSession.value
        if (exam != null && exam.isActive && !exam.config.allowCalculationSettings) return
        viewModelScope.launch {
            repository.updateSettings { it.copy(isCalcSettingsExpanded = !it.isCalcSettingsExpanded) }
        }
    }

    fun setQuickDecimalPrecision(decimals: Int) {
        val exam = activeExamSession.value
        if (exam != null && exam.isActive && !exam.config.allowCalculationSettings) return
        viewModelScope.launch {
            repository.updateSettings { it.copy(decimalPrecision = decimals.coerceIn(0, 12)) }
            // Reformat currently calculated field cleanly without rounding its exact backing value
            val s = _calcState.value
            val solved = s.calculatedVariable
            val exactVal = solved?.let { s.exactValues[it] }
            if (solved != null && exactVal != null) {
                val formatted = formatInputDisplay(exactVal, decimals)
                _calcState.update { cur -> updateTextForVar(cur, solved, formatted) }
            }
        }
    }

    fun resetCalculator() {
        val s = userSettings.value
        val exam = activeExamSession.value
        _calcState.value = buildDefaultCalcState(s, exam, preserveMode = _calcState.value.mode)
        viewModelScope.launch { repository.clearLastInputs() }
    }

    private fun parseFieldOrZero(state: TvmCalculatorUiState, variable: TvmVariable): Double? {
        state.exactValues[variable]?.let { return it }
        val text = when (variable) {
            TvmVariable.PV -> state.pvText
            TvmVariable.PMT -> state.pmtText
            TvmVariable.FV -> state.fvText
            TvmVariable.IY -> state.rateText
            TvmVariable.N -> state.periodsText
        }.trim()
        if (text.isEmpty() || text == "-" || text == ".") return 0.0
        return text.toDoubleOrNull()
    }

    fun solveFor(target: TvmVariable) {
        val exam = activeExamSession.value
        val state = _calcState.value

        val validation = TvmInputValidator.validate(
            target = target,
            pvText = state.pvText,
            pmtText = state.pmtText,
            fvText = state.fvText,
            rateText = state.rateText,
            periodsText = state.periodsText,
            exactValues = state.exactValues,
            py = state.effectivePy(),
            cy = state.effectiveCy(),
            rateFrequency = state.effectiveRateFreq(),
            rateType = state.rateType,
            paymentTiming = state.paymentTiming,
            isAdvancedMode = state.mode == CalculatorMode.ADVANCED
        )

        val input = when (validation) {
            is TvmValidationResult.Invalid -> {
                _calcState.update {
                    it.copy(
                        calculatedVariable = null,
                        lastResult = null,
                        errorTitle = validation.title,
                        errorMessage = validation.message,
                        errorSeverity = validation.severity,
                        highlightedFields = validation.invalidFields
                    )
                }
                return
            }
            is TvmValidationResult.Valid -> validation.input
        }

        when (val result = TvmSolver.solve(target, input)) {
            is TvmSolveResult.Success -> {
                val c = result.completedInput
                val decimals = effectivePrecision()
                val formattedSolved = formatInputDisplay(result.solvedValue, decimals)
                val nextExact = mapOf(
                    TvmVariable.PV to c.pv,
                    TvmVariable.PMT to c.pmt,
                    TvmVariable.FV to c.fv,
                    TvmVariable.IY to c.iy,
                    TvmVariable.N to c.n
                )
                _calcState.update { cur ->
                    updateTextForVar(cur, target, formattedSolved).copy(
                        exactValues = nextExact,
                        calculatedVariable = target,
                        lastResult = result,
                        errorTitle = null,
                        errorMessage = null,
                        errorSeverity = null,
                        highlightedFields = emptySet()
                    )
                }
                persistLastInputsIfEnabled(_calcState.value)
                if ((exam == null || !exam.isActive) && userSettings.value.autoSaveHistory) {
                    autoSaveCalculation(result, state.mode)
                }
            }

            is TvmSolveResult.Failure -> {
                _calcState.update {
                    it.copy(
                        calculatedVariable = null,
                        lastResult = null,
                        errorTitle = result.error.title,
                        errorMessage = result.error.message,
                        errorSeverity = ValidationSeverity.INVALID_MATH,
                        highlightedFields = TvmInputValidator.mapSolverErrorFields(target, result.error)
                    )
                }
            }
        }
    }

    private fun updateTextForVar(state: TvmCalculatorUiState, variable: TvmVariable, text: String): TvmCalculatorUiState =
        when (variable) {
            TvmVariable.PV -> state.copy(pvText = text)
            TvmVariable.PMT -> state.copy(pmtText = text)
            TvmVariable.FV -> state.copy(fvText = text)
            TvmVariable.IY -> state.copy(rateText = text)
            TvmVariable.N -> state.copy(periodsText = text)
        }

    private fun formatInputDisplay(value: Double, decimals: Int): String =
        NumberFormatter.format(value, decimals, apps.subhanh.com.engine.NumberFormatStyle.PLAIN)

    private fun autoSaveCalculation(result: TvmSolveResult.Success, mode: CalculatorMode) {
        val c = result.completedInput
        val precision = userSettings.value.decimalPrecision
        val style = userSettings.value.numberFormatStyle
        val formattedVal = if (result.solvedVariable == TvmVariable.IY) {
            NumberFormatter.formatPercent(result.solvedValue, precision, style)
        } else {
            NumberFormatter.format(result.solvedValue, precision, style)
        }
        val title = "${mode.label} · ${result.solvedVariable.buttonLabel} = $formattedVal"
        viewModelScope.launch {
            repository.saveCalculation(
                CalculationRecordEntity(
                    title = title,
                    mode = mode.name,
                    solvedVariable = result.solvedVariable.name,
                    n = c.n, iy = c.iy, pv = c.pv, pmt = c.pmt, fv = c.fv,
                    py = c.py, cy = c.cy,
                    paymentTiming = c.paymentTiming.name,
                    summaryResult = "${result.solvedVariable.buttonLabel} = $formattedVal",
                    detailsText = "${c.rateType.displayName} | RateFreq=${c.rateFrequency.toInt()} | P/Y=${c.py.toInt()} | C/Y=${c.cy.toInt()} | ${c.paymentTiming.shortLabel}",
                    isSaved = false
                )
            )
        }
    }

    fun saveNamedCalculation(customTitle: String) {
        if (activeExamSession.value?.isActive == true) {
            postSnackbar("Saving calculations is disabled during Exam Mode.")
            return
        }
        val state = _calcState.value
        val pv = parseFieldOrZero(state, TvmVariable.PV) ?: 0.0
        val pmt = parseFieldOrZero(state, TvmVariable.PMT) ?: 0.0
        val fv = parseFieldOrZero(state, TvmVariable.FV) ?: 0.0
        val rate = parseFieldOrZero(state, TvmVariable.IY) ?: 0.0
        val periods = parseFieldOrZero(state, TvmVariable.N) ?: 0.0
        val solved = state.calculatedVariable ?: TvmVariable.FV
        val precision = effectivePrecision()
        val style = userSettings.value.numberFormatStyle
        val solvedVal = when (solved) {
            TvmVariable.PV -> pv
            TvmVariable.PMT -> pmt
            TvmVariable.FV -> fv
            TvmVariable.IY -> rate
            TvmVariable.N -> periods
        }
        val formatted = if (solved == TvmVariable.IY) NumberFormatter.formatPercent(solvedVal, precision, style)
        else NumberFormatter.format(solvedVal, precision, style)

        viewModelScope.launch {
            repository.saveCalculation(
                CalculationRecordEntity(
                    title = customTitle.trim().ifBlank { "Saved TVM Calculation" }.take(80),
                    mode = state.mode.name,
                    solvedVariable = solved.name,
                    n = periods, iy = rate, pv = pv, pmt = pmt, fv = fv,
                    py = state.effectivePy(), cy = state.effectiveCy(),
                    paymentTiming = state.paymentTiming.name,
                    summaryResult = "${solved.buttonLabel} = $formatted",
                    detailsText = "${state.rateType.displayName} | RateFreq=${state.effectiveRateFreq().toInt()} | P/Y=${state.effectivePy().toInt()} | C/Y=${state.effectiveCy().toInt()} | ${state.paymentTiming.shortLabel}",
                    isSaved = true
                )
            )
            postSnackbar("Saved \"$customTitle\" to saved calculations.")
        }
    }

    fun buildRecordShareText(record: CalculationRecordEntity): String {
        val precision = effectivePrecision()
        val style = userSettings.value.numberFormatStyle
        val f = { v: Double -> NumberFormatter.format(v, precision, style) }
        val modeLabel = if (record.mode == CalculatorMode.ADVANCED.name) "Advanced" else "Basic"
        val timingLabel = PaymentTiming.entries.find { it.name == record.paymentTiming }?.displayName ?: record.paymentTiming
        return buildString {
            appendLine("TVM Calculator - ${record.title}")
            appendLine("Mode: $modeLabel | Result: ${record.summaryResult}")
            appendLine("Present Value (PV): ${f(record.pv)}")
            appendLine("Payments (PMT): ${f(record.pmt)}")
            appendLine("Future Value (FV): ${f(record.fv)}")
            appendLine("Interest Rate (%): ${NumberFormatter.formatPercent(record.iy, precision, style)}")
            appendLine("Periods (N): ${f(record.n)}")
            appendLine("Payment Mode: $timingLabel")
            appendLine("Settings: ${record.detailsText}")
        }
    }

    fun generateCurrentAmortization(): TvmSolveResult {
        val state = _calcState.value
        val existing = state.lastResult
        if (existing != null && existing.schedule.isNotEmpty()) return existing

        val rawByVar = mapOf(
            TvmVariable.PV to state.pvText.trim(),
            TvmVariable.PMT to state.pmtText.trim(),
            TvmVariable.FV to state.fvText.trim(),
            TvmVariable.IY to state.rateText.trim(),
            TvmVariable.N to state.periodsText.trim()
        )
        val blankVars = rawByVar.filterValues { it.isEmpty() }.keys
        if (blankVars.size == TvmVariable.entries.size) {
            return TvmSolveResult.Failure(
                apps.subhanh.com.engine.TvmError.InvalidDomain(
                    "Enter loan or TVM values (for example: PV, Interest Rate, and Periods) to generate an amortization schedule."
                )
            )
        }

        val parsed = mutableMapOf<TvmVariable, Double>()
        for ((variable, text) in rawByVar) {
            if (text.isEmpty()) {
                parsed[variable] = 0.0
            } else {
                val v = state.exactValues[variable] ?: text.toDoubleOrNull()
                if (v == null || !v.isFinite()) {
                    return TvmSolveResult.Failure(
                        apps.subhanh.com.engine.TvmError.InvalidDomain(
                            "Enter valid numbers in all filled fields before generating an amortization schedule."
                        )
                    )
                }
                parsed[variable] = v
            }
        }

        val pv = parsed[TvmVariable.PV] ?: 0.0
        val pmt = parsed[TvmVariable.PMT] ?: 0.0
        val fv = parsed[TvmVariable.FV] ?: 0.0
        val rate = parsed[TvmVariable.IY] ?: 0.0
        val n = parsed[TvmVariable.N] ?: 0.0

        val input = TvmInput(
            n = n,
            iy = rate,
            pv = pv,
            pmt = pmt,
            fv = fv,
            py = state.effectivePy(),
            cy = state.effectiveCy(),
            rateFrequency = state.effectiveRateFreq(),
            rateType = state.rateType,
            paymentTiming = state.paymentTiming
        )

        val target = when {
            blankVars.size == 1 -> blankVars.first()
            blankVars == setOf(TvmVariable.PMT, TvmVariable.FV) && pv != 0.0 && n > 0.0 -> TvmVariable.PMT
            blankVars == setOf(TvmVariable.N, TvmVariable.FV) && pv != 0.0 && pmt != 0.0 -> TvmVariable.N
            blankVars == setOf(TvmVariable.PV, TvmVariable.FV) && pmt != 0.0 && n > 0.0 -> TvmVariable.PV
            blankVars == setOf(TvmVariable.IY, TvmVariable.FV) && pv != 0.0 && pmt != 0.0 && n > 0.0 -> TvmVariable.IY
            pmt == 0.0 && pv != 0.0 && n > 0.0 && fv == 0.0 -> TvmVariable.PMT
            else -> TvmVariable.FV
        }
        return TvmSolver.solve(target, input)
    }

    // --- History Actions ---

    fun updateHistorySearch(query: String) { _historySearch.value = query }

    fun setHistoryFilter(filter: HistoryFilter) { _historyFilter.value = filter }

    fun reopenHistoryRecord(record: CalculationRecordEntity, onDone: () -> Unit) {
        if (activeExamSession.value?.isActive == true) {
            postSnackbar("History is locked during Exam Mode.")
            return
        }
        val mode = if (record.mode == CalculatorMode.ADVANCED.name || record.py != record.cy) {
            CalculatorMode.ADVANCED
        } else CalculatorMode.BASIC
        val timing = PaymentTiming.entries.find { it.name == record.paymentTiming } ?: PaymentTiming.END
        val rateType = if (record.detailsText.contains("Effective", ignoreCase = true)) InterestRateType.EFFECTIVE else InterestRateType.NOMINAL
        val solved = TvmVariable.entries.find { it.name == record.solvedVariable || it.symbol == record.solvedVariable }
        val dec = effectivePrecision()

        val rateFreqMatch = Regex("RateFreq=(\\d+)").find(record.detailsText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val input = TvmInput(
            n = record.n, iy = record.iy, pv = record.pv, pmt = record.pmt, fv = record.fv,
            py = record.py.takeIf { it > 0 } ?: 12.0,
            cy = record.cy.takeIf { it > 0 } ?: 12.0,
            rateFrequency = rateFreqMatch,
            rateType = rateType,
            paymentTiming = timing
        )
        val resolved = solved?.let { TvmSolver.solve(it, input) as? TvmSolveResult.Success }

        _calcState.value = TvmCalculatorUiState(
            mode = mode,
            pvText = formatInputDisplay(record.pv, dec),
            pmtText = formatInputDisplay(record.pmt, dec),
            fvText = formatInputDisplay(record.fv, dec),
            rateText = formatInputDisplay(record.iy, dec),
            periodsText = formatInputDisplay(record.n, dec),
            exactValues = mapOf(
                TvmVariable.PV to record.pv,
                TvmVariable.PMT to record.pmt,
                TvmVariable.FV to record.fv,
                TvmVariable.IY to record.iy,
                TvmVariable.N to record.n
            ),
            basicFrequency = CompoundingFrequency.fromPeriodsPerYear(input.cy),
            advRateFrequency = CompoundingFrequency.fromPeriodsPerYear(rateFreqMatch),
            advPaymentFrequency = CompoundingFrequency.fromPeriodsPerYear(input.py),
            advCompoundingFrequency = CompoundingFrequency.fromPeriodsPerYear(input.cy),
            rateType = rateType,
            paymentTiming = timing,
            calculatedVariable = solved,
            lastResult = resolved
        )
        onDone()
    }

    fun renameHistoryRecord(id: Long, newTitle: String) {
        if (activeExamSession.value?.isActive == true || newTitle.isBlank()) return
        viewModelScope.launch { repository.renameCalculation(id, newTitle) }
    }

    fun duplicateHistoryRecord(record: CalculationRecordEntity) {
        if (activeExamSession.value?.isActive == true) return
        viewModelScope.launch { repository.duplicateCalculation(record) }
    }

    fun deleteHistoryRecord(id: Long) {
        if (activeExamSession.value?.isActive == true) return
        viewModelScope.launch { repository.deleteCalculation(id) }
    }

    fun clearAllHistory() {
        if (activeExamSession.value?.isActive == true) return
        viewModelScope.launch {
            repository.clearAllHistory()
            postSnackbar("All calculations cleared.")
        }
    }

    fun clearAutoHistory() {
        if (activeExamSession.value?.isActive == true) return
        viewModelScope.launch {
            repository.clearAutoHistory()
            postSnackbar("Calculation history cleared.")
        }
    }

    fun clearSavedCalculations() {
        if (activeExamSession.value?.isActive == true) return
        viewModelScope.launch {
            repository.clearSavedCalculations()
            postSnackbar("Saved calculations cleared.")
        }
    }

    // --- Settings Actions ---

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        if (activeExamSession.value?.isActive == true) {
            postSnackbar("Settings cannot be changed during an active exam session.")
            return
        }
        val before = userSettings.value
        val rawAfter = transform(before)
        val after = if (rawAfter.collapseSettingsByDefault != before.collapseSettingsByDefault) {
            rawAfter.copy(isCalcSettingsExpanded = !rawAfter.collapseSettingsByDefault)
        } else {
            rawAfter
        }

        viewModelScope.launch {
            repository.updateSettings { after }

            // Handle remember-last-inputs toggle immediately
            if (after.rememberLastInputs != before.rememberLastInputs) {
                if (after.rememberLastInputs) {
                    persistLastInputsIfEnabled(_calcState.value)
                } else {
                    repository.clearLastInputs()
                }
            }

            // Reformat currently solved value cleanly if decimal precision changed
            if (after.decimalPrecision != before.decimalPrecision) {
                val cur = _calcState.value
                val solved = cur.calculatedVariable
                val exactVal = solved?.let { cur.exactValues[it] }
                if (solved != null && exactVal != null) {
                    val formatted = formatInputDisplay(exactVal, after.decimalPrecision)
                    _calcState.update { updateTextForVar(it, solved, formatted) }
                }
            }

            // Apply updated default calculator parameters cleanly when no calculation is in progress
            val defaultsChanged = after.defaultMode != before.defaultMode ||
                after.defaultRateFreq != before.defaultRateFreq ||
                after.defaultPy != before.defaultPy ||
                after.defaultCy != before.defaultCy ||
                after.defaultRateType != before.defaultRateType ||
                after.defaultTiming != before.defaultTiming
            if (defaultsChanged) {
                val cur = _calcState.value
                val isEmpty = cur.pvText.isBlank() && cur.pmtText.isBlank() &&
                    cur.fvText.isBlank() && cur.rateText.isBlank() && cur.periodsText.isBlank()
                if (isEmpty) {
                    _calcState.value = buildDefaultCalcState(after, null)
                }
            }
        }
    }

    fun restoreDefaultSettings() {
        if (activeExamSession.value?.isActive == true) {
            postSnackbar("Settings cannot be restored during an active exam session.")
            return
        }
        viewModelScope.launch {
            repository.restoreDefaultSettings()
            val defaults = UserSettings()
            _calcState.value = buildDefaultCalcState(defaults, null)
            postSnackbar("Default settings restored.")
        }
    }

    // --- Temporary Session-Based Exam Mode Lifecycle ---

    fun generateTemporaryRecoveryCode(): String = pinManager.generateEmergencyRecoveryCode()

    fun startExamSession(
        activity: Activity,
        config: ExamConfiguration,
        temporaryPin: String,
        recoveryCode: String,
        onStarted: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!pinManager.isValidPinFormat(temporaryPin)) {
            onError("Temporary teacher PIN must be exactly ${TeacherPinManager.EXACT_PIN_LENGTH} digits.")
            return
        }
        viewModelScope.launch {
            try {
                val (pinSecret, recoverySecret) = withContext(Dispatchers.Default) {
                    pinManager.hashSecret(temporaryPin) to pinManager.hashRecoveryCode(recoveryCode)
                }

                val sessionId = UUID.randomUUID().toString().take(8).uppercase()
                val now = System.currentTimeMillis()
                val durationMins = config.durationMinutes.coerceIn(1, 480)
                val endMs = now + durationMins * 60_000L
                val normalizedConfig = config.copy(durationMinutes = durationMins)
                val session = ActiveExamSession(
                    sessionId = sessionId,
                    config = normalizedConfig,
                    startTimeEpochMs = now,
                    endTimeEpochMs = endMs,
                    isActive = true
                )

                // Clear active calculator values & stored last inputs immediately
                val startMode = if (normalizedConfig.allowBasicMode) CalculatorMode.BASIC else CalculatorMode.ADVANCED
                _calcState.value = buildDefaultCalcState(userSettings.value, session, preserveMode = startMode)
                repository.clearLastInputs()

                repository.persistActiveExamSession(
                    session = session,
                    pinSecret = pinSecret,
                    recoverySecret = recoverySecret
                )

                _examRemainingSeconds.value = durationMins * 60L
                onStarted()
                securityManager.activateExamProtection(activity, normalizedConfig.protectionMode)
                _protectionState.value = securityManager.getCurrentLockTaskState(true)
                postSnackbar("Exam Mode started ($durationMins min). Calculator values cleared.")
            } catch (t: Throwable) {
                onError(t.message?.takeIf { it.isNotBlank() } ?: "Unable to start Exam Mode. Please try again.")
            }
        }
    }

    fun endExamWithTeacherPin(activity: Activity, pin: String, onOutcome: (PinAttemptOutcome) -> Unit) {
        viewModelScope.launch {
            val auth = repository.getSessionAuthSnapshot()
            val (outcome, nextFails, nextLockout) = withContext(Dispatchers.Default) {
                pinManager.evaluatePinAttempt(
                    candidatePin = pin,
                    storedPin = auth.pinSecret,
                    currentFailedAttempts = auth.failedAttempts,
                    lockoutUntilEpochMs = auth.lockoutUntilEpochMs
                )
            }
            if (outcome.result == PinVerificationResult.SUCCESS) {
                finishExamCleanup(activity, "Exam ended. Temporary PIN cleared and normal calculator restored.")
            } else {
                repository.updateSessionRateLimitState(nextFails, nextLockout)
            }
            onOutcome(outcome)
        }
    }

    fun endExamWithRecoveryCode(activity: Activity, recoveryCode: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val auth = repository.getSessionAuthSnapshot()
            val secret = auth.recoverySecret
            val valid = withContext(Dispatchers.Default) {
                secret != null && pinManager.verifyRecoveryCode(recoveryCode, secret)
            }
            if (valid) {
                finishExamCleanup(activity, "Emergency recovery accepted. Normal calculator restored.")
            }
            onResult(valid)
        }
    }

    fun endExpiredExam(activity: Activity) {
        val exam = activeExamSession.value ?: return
        if (!exam.isActive || System.currentTimeMillis() < exam.endTimeEpochMs) return
        viewModelScope.launch {
            finishExamCleanup(activity, "Exam time expired. Normal calculator restored.")
        }
    }

    private suspend fun finishExamCleanup(activity: Activity, message: String) {
        securityManager.releaseExamProtection(activity)
        repository.clearActiveExamSession()
        _protectionState.value = VerifiedProtectionState.INACTIVE
        _examRemainingSeconds.value = 0L
        val defaults = userSettings.value
        _calcState.value = buildDefaultCalcState(defaults, null)
        repository.clearLastInputs()
        postSnackbar(message)
    }

    fun rePinExam(activity: Activity) {
        val exam = activeExamSession.value ?: return
        if (!exam.isActive) return
        securityManager.activateExamProtection(activity, exam.config.protectionMode)
        _protectionState.value = securityManager.getCurrentLockTaskState(true)
    }

    fun onActivityResumed(activity: Activity? = null) {
        _mdmPolicy.value = securityManager.inspectMdmPolicy()
        viewModelScope.launch {
            val exam = repository.activeExamSession.first()
            if (exam != null && exam.isActive) {
                val remainingMs = (exam.endTimeEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _examRemainingSeconds.value = (remainingMs + 999L) / 1000L
                val state = securityManager.getCurrentLockTaskState(true)
                _protectionState.value = state
                if (state == VerifiedProtectionState.APP_ONLY_RESTRICTED && activity != null) {
                    securityManager.activateExamProtection(activity, exam.config.protectionMode)
                    _protectionState.value = securityManager.getCurrentLockTaskState(true)
                }
            } else {
                _examRemainingSeconds.value = 0L
                _protectionState.value = VerifiedProtectionState.INACTIVE
            }
        }
    }

    fun onWindowFocusGained(activity: Activity) {
        onActivityResumed(activity)
    }

    fun onActivityPaused() {
        // Active exam state remains persisted in DataStore across ordinary app restarts.
    }
}
