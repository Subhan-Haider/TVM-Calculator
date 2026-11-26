package apps.subhanh.com.ui.screens

import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.data.UserSettings
import apps.subhanh.com.engine.CompoundingFrequency
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.NumberFormatter
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.engine.RateOfReturnCalculator
import apps.subhanh.com.engine.RateOfReturnEvaluation
import apps.subhanh.com.engine.RateOfReturnInput
import apps.subhanh.com.engine.TvmVariable
import apps.subhanh.com.engine.ValidationSeverity
import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.ui.CalculatorMode
import apps.subhanh.com.ui.TvmCalculatorUiState
import apps.subhanh.com.ui.components.RateOfReturnPanel
import apps.subhanh.com.ui.theme.LocalTvmColors
import apps.subhanh.com.ui.theme.MonoFontFamily

@Composable
fun TvmCalculatorScreen(
    state: TvmCalculatorUiState,
    settings: UserSettings,
    activeExam: ActiveExamSession?,
    effectivePrecision: Int,
    onModeChange: (CalculatorMode) -> Unit,
    onFieldChange: (TvmVariable, String) -> Unit,
    onToggleSign: (TvmVariable) -> Unit,
    onSolve: (TvmVariable) -> Unit,
    onBasicFreqChange: (CompoundingFrequency) -> Unit,
    onAdvRateFreqChange: (CompoundingFrequency) -> Unit,
    onAdvPmtFreqChange: (CompoundingFrequency) -> Unit,
    onAdvCompFreqChange: (CompoundingFrequency) -> Unit,
    onRateTypeChange: (InterestRateType) -> Unit,
    onTimingChange: (PaymentTiming) -> Unit,
    onQuickPrecisionChange: (Int) -> Unit,
    isCalcSettingsExpanded: Boolean,
    onToggleCalcSettingsExpanded: () -> Unit,
    onReset: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSave: () -> Unit,
    onOpenAmortization: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isExam = activeExam?.isActive == true
    val examCfg = activeExam?.config
    val allowBasic = !isExam || (examCfg?.allowBasicMode != false)
    val allowAdvanced = !isExam || (examCfg?.allowAdvancedMode == true)
    val showModeSelector = !isExam || (allowBasic && allowAdvanced)
    val allowAmort = !isExam || (examCfg?.allowAmortization == true)
    val allowCalcSettings = !isExam || (examCfg?.allowCalculationSettings == true)
    val allowRateOfReturn = !isExam || (examCfg?.allowRateOfReturn == true)
    var isRateOfReturnExpanded by remember { mutableStateOf(false) }

    val rateOfReturnEvaluation = remember(
        allowRateOfReturn,
        state.mode,
        state.pvText,
        state.pmtText,
        state.fvText,
        state.rateText,
        state.periodsText,
        state.exactValues,
        state.basicFrequency,
        state.advRateFrequency,
        state.advPaymentFrequency,
        state.advCompoundingFrequency,
        state.rateType,
        state.paymentTiming,
        state.errorMessage
    ) {
        if (!allowRateOfReturn) {
            null
        } else if (state.errorMessage != null) {
            RateOfReturnEvaluation.Unavailable("Resolve the calculation error to view investment returns.")
        } else {
            val parseField: (TvmVariable, String) -> Double? = { variable, text ->
                state.exactValues[variable] ?: text.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
            }
            RateOfReturnCalculator.evaluate(
                RateOfReturnInput(
                    pv = parseField(TvmVariable.PV, state.pvText),
                    pmt = parseField(TvmVariable.PMT, state.pmtText),
                    fv = parseField(TvmVariable.FV, state.fvText),
                    rate = parseField(TvmVariable.IY, state.rateText),
                    n = parseField(TvmVariable.N, state.periodsText),
                    py = state.effectivePy(),
                    cy = state.effectiveCy(),
                    rateFrequency = state.effectiveRateFreq(),
                    rateType = state.rateType,
                    paymentTiming = state.paymentTiming
                )
            )
        }
    }

    val view = LocalView.current
    val triggerFeedback: () -> Unit = {
        if (settings.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (settings.soundFeedback) {
            view.playSoundEffect(SoundEffectConstants.CLICK)
        }
    }
    val onModeWithFeedback: (CalculatorMode) -> Unit = { mode ->
        triggerFeedback()
        onModeChange(mode)
    }
    val onToggleSignWithFeedback: (TvmVariable) -> Unit = { variable ->
        triggerFeedback()
        onToggleSign(variable)
    }
    val onSolveWithFeedback: (TvmVariable) -> Unit = { variable ->
        triggerFeedback()
        onSolve(variable)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 720.dp

        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Basic / Advanced Segmented Selector (hidden when Exam Mode restricts to a single mode)
            if (showModeSelector) {
                ModeSegmentedBar(
                    currentMode = state.mode,
                    allowBasic = allowBasic,
                    allowAdvanced = allowAdvanced,
                    onSelectMode = onModeWithFeedback
                )
            }

            // Main Layout: responsive side-by-side on tablets, compact vertical stack on phones
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.25f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FiveTvmFieldsSection(
                            state = state,
                            onFieldChange = onFieldChange,
                            onToggleSign = onToggleSignWithFeedback,
                            onSolve = onSolveWithFeedback,
                            onAdvRateFreqChange = onAdvRateFreqChange,
                            onAdvPmtFreqChange = onAdvPmtFreqChange
                        )
                        StatusErrorAndResultSummary(
                            state = state,
                            settings = settings,
                            decimals = effectivePrecision
                        )
                        if (rateOfReturnEvaluation != null) {
                            RateOfReturnPanel(
                                evaluation = rateOfReturnEvaluation,
                                decimals = effectivePrecision,
                                formatStyle = settings.numberFormatStyle,
                                expanded = isRateOfReturnExpanded,
                                onToggleExpanded = {
                                    triggerFeedback()
                                    isRateOfReturnExpanded = !isRateOfReturnExpanded
                                }
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InlineSettingsPanel(
                            state = state,
                            effectivePrecision = effectivePrecision,
                            showCalculationSettings = allowCalcSettings,
                            isCalcSettingsExpanded = isCalcSettingsExpanded,
                            showSettingsSummary = settings.showSettingsSummary,
                            onToggleCalcSettingsExpanded = onToggleCalcSettingsExpanded,
                            onBasicFreqChange = onBasicFreqChange,
                            onAdvCompFreqChange = onAdvCompFreqChange,
                            onRateTypeChange = onRateTypeChange,
                            onTimingChange = onTimingChange,
                            onQuickPrecisionChange = onQuickPrecisionChange
                        )
                        CalculatorActionsGrid(
                            isExam = isExam,
                            allowAmort = allowAmort,
                            onReset = { triggerFeedback(); onReset() },
                            onOpenHistory = { triggerFeedback(); onOpenHistory() },
                            onOpenSave = { triggerFeedback(); onOpenSave() },
                            onOpenAmortization = { triggerFeedback(); onOpenAmortization() }
                        )
                    }
                }
            } else {
                FiveTvmFieldsSection(
                    state = state,
                    onFieldChange = onFieldChange,
                    onToggleSign = onToggleSignWithFeedback,
                    onSolve = onSolveWithFeedback,
                    onAdvRateFreqChange = onAdvRateFreqChange,
                    onAdvPmtFreqChange = onAdvPmtFreqChange
                )

                StatusErrorAndResultSummary(
                    state = state,
                    settings = settings,
                    decimals = effectivePrecision
                )

                if (rateOfReturnEvaluation != null) {
                    RateOfReturnPanel(
                        evaluation = rateOfReturnEvaluation,
                        decimals = effectivePrecision,
                        formatStyle = settings.numberFormatStyle,
                        expanded = isRateOfReturnExpanded,
                        onToggleExpanded = {
                            triggerFeedback()
                            isRateOfReturnExpanded = !isRateOfReturnExpanded
                        }
                    )
                }

                InlineSettingsPanel(
                    state = state,
                    effectivePrecision = effectivePrecision,
                    showCalculationSettings = allowCalcSettings,
                    isCalcSettingsExpanded = isCalcSettingsExpanded,
                    showSettingsSummary = settings.showSettingsSummary,
                    onToggleCalcSettingsExpanded = onToggleCalcSettingsExpanded,
                    onBasicFreqChange = onBasicFreqChange,
                    onAdvCompFreqChange = onAdvCompFreqChange,
                    onRateTypeChange = onRateTypeChange,
                    onTimingChange = onTimingChange,
                    onQuickPrecisionChange = onQuickPrecisionChange
                )

                CalculatorActionsGrid(
                    isExam = isExam,
                    allowAmort = allowAmort,
                    onReset = { triggerFeedback(); onReset() },
                    onOpenHistory = { triggerFeedback(); onOpenHistory() },
                    onOpenSave = { triggerFeedback(); onOpenSave() },
                    onOpenAmortization = { triggerFeedback(); onOpenAmortization() }
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ModeSegmentedBar(
    currentMode: CalculatorMode,
    allowBasic: Boolean,
    allowAdvanced: Boolean,
    onSelectMode: (CalculatorMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(CalculatorMode.BASIC, allowBasic, "mode_basic"),
                Triple(CalculatorMode.ADVANCED, allowAdvanced, "mode_advanced")
            ).forEach { (mode, permitted, tag) ->
                val selected = currentMode == mode
                Surface(
                    onClick = { if (permitted) onSelectMode(mode) },
                    enabled = permitted,
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag(tag)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (!permitted) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "${mode.label} locked",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = "${mode.label} TVM",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                selected -> MaterialTheme.colorScheme.onPrimary
                                !permitted -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FiveTvmFieldsSection(
    state: TvmCalculatorUiState,
    onFieldChange: (TvmVariable, String) -> Unit,
    onToggleSign: (TvmVariable) -> Unit,
    onSolve: (TvmVariable) -> Unit,
    onAdvRateFreqChange: (CompoundingFrequency) -> Unit,
    onAdvPmtFreqChange: (CompoundingFrequency) -> Unit
) {
    val isAdvanced = state.mode == CalculatorMode.ADVANCED
    val periodsNumeric = state.exactValues[TvmVariable.N] ?: state.periodsText.toDoubleOrNull()
    val yearsNote = if (isAdvanced && periodsNumeric != null && periodsNumeric != 0.0) {
        val yrs = periodsNumeric / state.effectivePy()
        "${NumberFormatter.format(periodsNumeric, 2)} ${state.advPaymentFrequency.displayName.lowercase()} periods = ${NumberFormatter.format(yrs, 2)} years"
    } else if (isAdvanced) {
        "Payment periods (Years × ${state.advPaymentFrequency.periodsPerYear.toInt()}/yr)"
    } else null

    val fieldValidation: (TvmVariable) -> ValidationSeverity? = { variable ->
        if (variable in state.highlightedFields) state.errorSeverity else null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvmFieldRow(
            variable = TvmVariable.PV,
            label = "Present Value (PV)",
            text = state.pvText,
            isCalculated = state.calculatedVariable == TvmVariable.PV,
            validationSeverity = fieldValidation(TvmVariable.PV),
            showSignToggle = true,
            onTextChange = { onFieldChange(TvmVariable.PV, it) },
            onToggleSign = { onToggleSign(TvmVariable.PV) },
            onCalculate = { onSolve(TvmVariable.PV) }
        )
        TvmFieldRow(
            variable = TvmVariable.PMT,
            label = "Payments (PMT)",
            text = state.pmtText,
            isCalculated = state.calculatedVariable == TvmVariable.PMT,
            validationSeverity = fieldValidation(TvmVariable.PMT),
            showSignToggle = true,
            onTextChange = { onFieldChange(TvmVariable.PMT, it) },
            onToggleSign = { onToggleSign(TvmVariable.PMT) },
            onCalculate = { onSolve(TvmVariable.PMT) }
        )
        TvmFieldRow(
            variable = TvmVariable.FV,
            label = "Future Value (FV)",
            text = state.fvText,
            isCalculated = state.calculatedVariable == TvmVariable.FV,
            validationSeverity = fieldValidation(TvmVariable.FV),
            showSignToggle = true,
            onTextChange = { onFieldChange(TvmVariable.FV, it) },
            onToggleSign = { onToggleSign(TvmVariable.FV) },
            onCalculate = { onSolve(TvmVariable.FV) }
        )
        TvmFieldRow(
            variable = TvmVariable.IY,
            label = if (isAdvanced) "Rate (%)" else "Annual Interest Rate (%)",
            text = state.rateText,
            isCalculated = state.calculatedVariable == TvmVariable.IY,
            validationSeverity = fieldValidation(TvmVariable.IY),
            showSignToggle = true,
            inlineFrequency = if (isAdvanced) state.advRateFrequency else null,
            inlineFrequencyLabel = "Interest Rate Frequency",
            inlineFrequencyTag = "adv_rate_freq_dropdown",
            onInlineFrequencySelected = if (isAdvanced) onAdvRateFreqChange else null,
            onTextChange = { onFieldChange(TvmVariable.IY, it) },
            onToggleSign = { onToggleSign(TvmVariable.IY) },
            onCalculate = { onSolve(TvmVariable.IY) }
        )
        TvmFieldRow(
            variable = TvmVariable.N,
            label = if (isAdvanced) "Periods (N)" else "Number of Periods (N)",
            text = state.periodsText,
            isCalculated = state.calculatedVariable == TvmVariable.N,
            validationSeverity = fieldValidation(TvmVariable.N),
            showSignToggle = false,
            inlineFrequency = if (isAdvanced) state.advPaymentFrequency else null,
            inlineFrequencyLabel = "Payment Period Frequency",
            inlineFrequencyTag = "adv_pmt_freq_dropdown",
            onInlineFrequencySelected = if (isAdvanced) onAdvPmtFreqChange else null,
            helperText = yearsNote,
            onTextChange = { onFieldChange(TvmVariable.N, it) },
            onToggleSign = { onToggleSign(TvmVariable.N) },
            onCalculate = { onSolve(TvmVariable.N) }
        )
    }
}

@Composable
private fun TvmFieldRow(
    variable: TvmVariable,
    label: String,
    text: String,
    isCalculated: Boolean,
    validationSeverity: ValidationSeverity? = null,
    showSignToggle: Boolean,
    inlineFrequency: CompoundingFrequency? = null,
    inlineFrequencyLabel: String = "Frequency",
    inlineFrequencyTag: String? = null,
    onInlineFrequencySelected: ((CompoundingFrequency) -> Unit)? = null,
    helperText: String? = null,
    onTextChange: (String) -> Unit,
    onToggleSign: () -> Unit,
    onCalculate: () -> Unit
) {
    val tvmColors = LocalTvmColors.current
    val hasInlineFreq = inlineFrequency != null && onInlineFrequencySelected != null
    val isMissingHighlight = validationSeverity == ValidationSeverity.MISSING_INPUT
    val isMathErrorHighlight = validationSeverity == ValidationSeverity.INVALID_MATH
    val fieldBg by animateColorAsState(
        targetValue = when {
            isMathErrorHighlight -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            isMissingHighlight -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.30f)
            isCalculated -> tvmColors.calculatedSurface
            else -> MaterialTheme.colorScheme.surface
        },
        label = "fieldHighlight"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isMathErrorHighlight -> MaterialTheme.colorScheme.error
            isMissingHighlight -> MaterialTheme.colorScheme.tertiary
            isCalculated -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.outline
        },
        label = "borderHighlight"
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (isCalculated) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondary
                            ) {
                                Text(
                                    text = if (hasInlineFreq) "✓" else "SOLVED",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                },
                placeholder = { Text("0", fontFamily = MonoFontFamily) },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = if (hasInlineFreq) 15.sp else 17.sp,
                    fontWeight = if (isCalculated) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                trailingIcon = if (showSignToggle) {
                    {
                        Surface(
                            onClick = onToggleSign,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .padding(end = if (hasInlineFreq) 4.dp else 6.dp)
                                .size(width = if (hasInlineFreq) 28.dp else 34.dp, height = 30.dp)
                                .testTag("sign_${variable.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "±",
                                    fontFamily = MonoFontFamily,
                                    fontSize = if (hasInlineFreq) 14.sp else 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                } else null,
                isError = isMathErrorHighlight,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = fieldBg,
                    unfocusedContainerColor = fieldBg,
                    errorContainerColor = fieldBg,
                    focusedBorderColor = when {
                        isMathErrorHighlight -> MaterialTheme.colorScheme.error
                        isMissingHighlight -> MaterialTheme.colorScheme.tertiary
                        isCalculated -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    unfocusedBorderColor = borderColor,
                    focusedLabelColor = when {
                        isMathErrorHighlight -> MaterialTheme.colorScheme.error
                        isMissingHighlight -> MaterialTheme.colorScheme.tertiary
                        isCalculated -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    unfocusedLabelColor = when {
                        isMathErrorHighlight -> MaterialTheme.colorScheme.error
                        isMissingHighlight -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_${variable.name.lowercase()}")
            )

            if (hasInlineFreq && inlineFrequency != null && onInlineFrequencySelected != null) {
                InlineFrequencySelector(
                    selected = inlineFrequency,
                    contentDesc = inlineFrequencyLabel,
                    testTag = inlineFrequencyTag ?: "inline_freq_${variable.name.lowercase()}",
                    onSelected = onInlineFrequencySelected,
                    modifier = Modifier
                        .width(116.dp)
                        .padding(top = 6.dp)
                )
            }

            Button(
                onClick = onCalculate,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCalculated) MaterialTheme.colorScheme.secondary else tvmColors.calcButtonContainer,
                    contentColor = if (isCalculated) MaterialTheme.colorScheme.onSecondary else tvmColors.calcButtonContent
                ),
                modifier = Modifier
                    .width(78.dp)
                    .height(54.dp)
                    .padding(top = 6.dp)
                    .testTag("calc_${variable.buttonLabel.lowercase()}")
                    .semantics { contentDescription = "Calculate ${variable.label}" }
            ) {
                Text(
                    text = variable.buttonLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        if (helperText != null) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun InlineFrequencySelector(
    selected: CompoundingFrequency,
    contentDesc: String,
    testTag: String,
    onSelected: (CompoundingFrequency) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag(testTag)
                .semantics { contentDescription = "$contentDesc: ${selected.displayName}" }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selected.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select $contentDesc",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (expanded) {
            SingleChoiceSettingsDialog(
                title = contentDesc,
                icon = Icons.Default.Schedule,
                options = frequencyChoiceOptions(),
                selectedValue = selected,
                onSelect = onSelected,
                onDismiss = { expanded = false }
            )
        }
    }
}

private fun frequencyChoiceOptions(): List<ChoiceOption<CompoundingFrequency>> =
    CompoundingFrequency.entries.map { freq ->
        ChoiceOption(
            value = freq,
            label = freq.displayName,
            subtitle = "${freq.periodsPerYear.toInt()} per year",
            testTag = "freq_option_${freq.name.lowercase()}"
        )
    }

@Composable
private fun StatusErrorAndResultSummary(
    state: TvmCalculatorUiState,
    settings: UserSettings,
    decimals: Int
) {
    AnimatedVisibility(visible = state.errorMessage != null) {
        val isMissing = state.errorSeverity == ValidationSeverity.MISSING_INPUT
        val containerColor = if (isMissing) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        }
        val contentColor = if (isMissing) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.onErrorContainer
        }
        val borderStrokeColor = if (isMissing) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        }
        val icon = when {
            isMissing && state.errorTitle == "No input" -> Icons.Default.Info
            isMissing -> Icons.Default.WarningAmber
            else -> Icons.Default.ErrorOutline
        }
        val iconTint = if (isMissing) MaterialTheme.colorScheme.tertiary else contentColor

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderStrokeColor),
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag("tvm_error_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (isMissing) "Input notice" else "Calculation error",
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                if (isMissing) {
                    val title = state.errorTitle ?: "Missing input"
                    val detail = state.errorMessage.orEmpty()
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                append(title)
                            }
                            if (detail.isNotBlank()) {
                                append(" - ")
                                append(detail)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = state.errorTitle ?: "Error",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor
                        )
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor
                        )
                    }
                }
            }
        }
    }

    val res = state.lastResult
    AnimatedVisibility(visible = res != null && state.errorMessage == null) {
        if (res != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniMetric("Periodic r", NumberFormatter.formatPercent(res.effectiveRatePerPeriod * 100.0, 4, settings.numberFormatStyle))
                        MiniMetric("EAR", NumberFormatter.formatPercent(res.effectiveAnnualRate * 100.0, 3, settings.numberFormatStyle))
                        MiniMetric("Total Interest", NumberFormatter.format(res.totalInterest, decimals.coerceAtMost(2), settings.numberFormatStyle))
                    }
                    if (res.warningMessage != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                            Text(res.warningMessage, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InlineSettingsPanel(
    state: TvmCalculatorUiState,
    effectivePrecision: Int,
    showCalculationSettings: Boolean,
    isCalcSettingsExpanded: Boolean,
    showSettingsSummary: Boolean,
    onToggleCalcSettingsExpanded: () -> Unit,
    onBasicFreqChange: (CompoundingFrequency) -> Unit,
    onAdvCompFreqChange: (CompoundingFrequency) -> Unit,
    onRateTypeChange: (InterestRateType) -> Unit,
    onTimingChange: (PaymentTiming) -> Unit,
    onQuickPrecisionChange: (Int) -> Unit
) {
    val decimalUnit = if (effectivePrecision == 1) "decimal" else "decimals"
    val summaryText = "${state.rateType.displayName} · ${state.paymentTiming.displayName} · $effectivePrecision $decimalUnit"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Compounding Frequency stays always visible outside the collapsible section
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.mode == CalculatorMode.BASIC) {
                    FrequencyDropdownRow(
                        label = "Compounding",
                        subtitle = "Matches payment frequency",
                        selected = state.basicFrequency,
                        testTag = "basic_compounding_dropdown",
                        onSelected = onBasicFreqChange
                    )
                } else {
                    FrequencyDropdownRow(
                        label = "Compounding",
                        subtitle = "Independent of rate & period frequencies",
                        selected = state.advCompoundingFrequency,
                        testTag = "adv_comp_freq_dropdown",
                        onSelected = onAdvCompFreqChange
                    )
                }
            }
        }

        // Collapsible "Calculation Settings" card (completely hidden when restricted during Exam Mode)
        if (showCalculationSettings) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onToggleCalcSettingsExpanded)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("calc_settings_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Calculation Settings",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!isCalcSettingsExpanded && showSettingsSummary) {
                                Text(
                                    text = summaryText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("calc_settings_summary")
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isCalcSettingsExpanded) "Hide" else "Show",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (isCalcSettingsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isCalcSettingsExpanded) "Hide calculation settings" else "Show calculation settings",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isCalcSettingsExpanded,
                        enter = expandVertically(animationSpec = tween(durationMillis = 180)) +
                            fadeIn(animationSpec = tween(durationMillis = 150)),
                        exit = shrinkVertically(animationSpec = tween(durationMillis = 160)) +
                            fadeOut(animationSpec = tween(durationMillis = 120))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Rate Type (Nominal / Effective)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Rate Type", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    InterestRateType.entries.forEach { rt ->
                                        FilterChip(
                                            selected = state.rateType == rt,
                                            onClick = { onRateTypeChange(rt) },
                                            label = { Text(rt.displayName, fontSize = 11.sp, maxLines = 1) },
                                            modifier = Modifier.weight(1f).testTag("rate_type_${rt.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            // Payment Mode (End of period / Beginning of period)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Payment Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    PaymentTiming.entries.forEach { pt ->
                                        FilterChip(
                                            selected = state.paymentTiming == pt,
                                            onClick = { onTimingChange(pt) },
                                            label = { Text(pt.displayName, fontSize = 11.sp, maxLines = 1) },
                                            modifier = Modifier.weight(1f).testTag("timing_${pt.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            // Decimal Places (2, 3, 4, 5)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Decimal Places",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(2, 3, 4, 5).forEach { dec ->
                                        FilterChip(
                                            selected = effectivePrecision == dec,
                                            onClick = { onQuickPrecisionChange(dec) },
                                            label = { Text("$dec", fontFamily = MonoFontFamily, fontSize = 12.sp) },
                                            modifier = Modifier.testTag("precision_$dec")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencyDropdownRow(
    label: String,
    subtitle: String? = null,
    selected: CompoundingFrequency,
    testTag: String,
    onSelected: (CompoundingFrequency) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.height(40.dp).testTag(testTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = selected.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select $label", tint = MaterialTheme.colorScheme.primary)
                }
            }
            if (expanded) {
                SingleChoiceSettingsDialog(
                    title = if (label == "Compounding") "Compounding Frequency" else label,
                    icon = Icons.Default.Autorenew,
                    options = frequencyChoiceOptions(),
                    selectedValue = selected,
                    onSelect = onSelected,
                    onDismiss = { expanded = false }
                )
            }
        }
    }
}

@Composable
private fun CalculatorActionsGrid(
    isExam: Boolean,
    allowAmort: Boolean,
    onReset: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSave: () -> Unit,
    onOpenAmortization: () -> Unit
) {
    val showAmortization = !isExam || allowAmort

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Row 1: Full-width primary Teal Amortization Schedule button (hidden in Exam Mode if not permitted)
        if (showAmortization) {
            Button(
                onClick = onOpenAmortization,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("action_amortization")
            ) {
                Icon(
                    imageVector = Icons.Default.TableChart,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Amortization Schedule",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // Row 2: Compact equal-width outlined actions (Save & History completely hidden during Exam Mode)
        if (isExam) {
            SecondaryActionButton(
                label = "Reset",
                icon = Icons.Default.Refresh,
                tag = "action_reset",
                modifier = Modifier.fillMaxWidth(),
                onClick = onReset
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryActionButton(
                    label = "Reset",
                    icon = Icons.Default.Refresh,
                    tag = "action_reset",
                    modifier = Modifier.weight(1f),
                    onClick = onReset
                )
                SecondaryActionButton(
                    label = "Save",
                    icon = Icons.Default.BookmarkBorder,
                    tag = "action_save",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSave
                )
                SecondaryActionButton(
                    label = "History",
                    icon = Icons.Default.History,
                    tag = "action_history",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenHistory
                )
            }
        }
    }
}

@Composable
private fun SecondaryActionButton(
    label: String,
    icon: ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.primary
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
