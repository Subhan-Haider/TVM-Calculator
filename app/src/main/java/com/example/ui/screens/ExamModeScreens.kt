package apps.subhanh.com.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import apps.subhanh.com.security.AllowedExamMode
import apps.subhanh.com.security.ExamConfiguration
import apps.subhanh.com.security.ExamProtectionMode
import apps.subhanh.com.security.MdmExamPolicy
import apps.subhanh.com.security.PinAttemptOutcome
import apps.subhanh.com.security.PinVerificationResult
import apps.subhanh.com.security.TeacherPinManager
import apps.subhanh.com.security.VerifiedProtectionState
import apps.subhanh.com.ui.theme.LocalTvmColors
import apps.subhanh.com.ui.theme.MonoFontFamily

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StartExamScreen(
    mdmPolicy: MdmExamPolicy,
    onGenerateRecoveryCode: () -> String,
    onStartExam: (
        activity: Activity,
        config: ExamConfiguration,
        temporaryPin: String,
        recoveryCode: String,
        onError: (String) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val isSchoolManaged = mdmPolicy.isDeviceOwner || mdmPolicy.isLockTaskWhitelisted

    var allowedMode by remember { mutableStateOf(AllowedExamMode.BASIC_ONLY) }
    var allowAmortization by remember { mutableStateOf(false) }
    var allowCalculationSettings by remember { mutableStateOf(false) }
    var allowRateOfReturn by remember { mutableStateOf(false) }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var durationText by remember { mutableStateOf("60") }

    // Every new exam session requires a freshly entered 6-digit temporary PIN
    var pinInput by remember { mutableStateOf("") }
    var pinConfirmInput by remember { mutableStateOf("") }
    val sessionRecoveryCode = remember { onGenerateRecoveryCode() }
    var ownerConsentChecked by remember { mutableStateOf(false) }
    var isStarting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedDuration = durationText.toIntOrNull()
    val durationValid = parsedDuration != null && parsedDuration in 1..480
    val pinValid = pinInput.length == TeacherPinManager.EXACT_PIN_LENGTH && pinInput.all { it.isDigit() }
    val pinsMatch = pinValid && pinConfirmInput == pinInput
    val showMismatch = pinConfirmInput.isNotEmpty() && pinConfirmInput != pinInput
    val canStart = !isStarting && activity != null && durationValid && pinsMatch && ownerConsentChecked
    val disabledReason = when {
        !durationValid -> "Enter a duration between 1 and 480 minutes."
        !pinValid -> "Enter a 6-digit temporary teacher PIN."
        !pinsMatch -> "Confirm your 6-digit temporary teacher PIN."
        !ownerConsentChecked -> "Check the device-owner consent box above to start."
        else -> null
    }

    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val pinFocusRequester = remember { FocusRequester() }
    val confirmPinFocusRequester = remember { FocusRequester() }
    val durationBringIntoView = remember { BringIntoViewRequester() }
    val pinBringIntoView = remember { BringIntoViewRequester() }
    val confirmPinBringIntoView = remember { BringIntoViewRequester() }
    var focusedField by remember { mutableStateOf<StartExamInputField?>(null) }

    LaunchedEffect(focusedField, isImeVisible) {
        val requester = when (focusedField) {
            StartExamInputField.DURATION -> durationBringIntoView
            StartExamInputField.PIN -> pinBringIntoView
            StartExamInputField.CONFIRM_PIN -> confirmPinBringIntoView
            null -> null
        }
        if (requester != null) {
            requester.bringIntoView()
            if (isImeVisible) {
                delay(180)
                requester.bringIntoView()
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Allowed Calculator Mode
            ExamSectionCard(title = "Allowed Calculator Mode") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AllowedExamMode.entries.forEach { mode ->
                        val tag = when (mode) {
                            AllowedExamMode.BASIC_ONLY -> "exam_mode_basic_only"
                            AllowedExamMode.ADVANCED_ONLY -> "exam_mode_advanced_only"
                            AllowedExamMode.BOTH -> "exam_mode_both"
                        }
                        FilterChip(
                            selected = allowedMode == mode,
                            onClick = { allowedMode = mode },
                            label = {
                                Text(
                                    text = mode.label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        )
                    }
                }
            }

            // 2. Permitted Exam Features
            ExamSectionCard(title = "Exam Permissions") {
                ExamToggleRow(
                    title = "Allow Amortization Schedule",
                    subtitle = "Hide amortization tables during exam when off",
                    checked = allowAmortization,
                    testTag = "exam_allow_amortization",
                    onCheckedChange = { allowAmortization = it }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ExamToggleRow(
                    title = "Allow Calculation Settings",
                    subtitle = "Allow changing rate type, payment mode & decimals",
                    checked = allowCalculationSettings,
                    testTag = "exam_allow_calc_settings",
                    onCheckedChange = { allowCalculationSettings = it }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ExamToggleRow(
                    title = "Allow Rate of Return",
                    subtitle = "Show automatic rate of return summary during exam when on",
                    checked = allowRateOfReturn,
                    testTag = "exam_allow_rate_of_return",
                    onCheckedChange = { allowRateOfReturn = it }
                )
            }

            // 3. Exam Duration
            ExamSectionCard(title = "Exam Duration") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 30, 60, 90, 120).forEach { mins ->
                        FilterChip(
                            selected = durationMinutes == mins && durationText == mins.toString(),
                            onClick = {
                                durationMinutes = mins
                                durationText = mins.toString()
                            },
                            label = {
                                Text(
                                    text = "${mins}m",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exam_duration_$mins")
                        )
                    }
                }
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        durationText = digits
                        digits.toIntOrNull()?.let { durationMinutes = it }
                    },
                    label = { Text("Custom duration (minutes, 1–480)") },
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    isError = durationText.isNotEmpty() && !durationValid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { pinFocusRequester.requestFocus() }
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(durationBringIntoView)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                focusedField = StartExamInputField.DURATION
                            } else if (focusedField == StartExamInputField.DURATION) {
                                focusedField = null
                            }
                        }
                        .testTag("exam_duration_input")
                )
            }

            // 4. Temporary 6-Digit Teacher PIN
            ExamSectionCard(title = "Temporary 6-Digit Teacher PIN") {
                Text(
                    text = "Create a new 6-digit PIN for this exam session only. It is encrypted locally while the exam is active and discarded when the exam ends.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        pinInput = raw.filter { it.isDigit() }.take(TeacherPinManager.EXACT_PIN_LENGTH)
                        errorMessage = null
                    },
                    label = { Text("Create temporary 6-digit PIN") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { confirmPinFocusRequester.requestFocus() }
                    ),
                    singleLine = true,
                    supportingText = {
                        Text(
                            text = "${pinInput.length}/${TeacherPinManager.EXACT_PIN_LENGTH} digits",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(pinFocusRequester)
                        .bringIntoViewRequester(pinBringIntoView)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                focusedField = StartExamInputField.PIN
                            } else if (focusedField == StartExamInputField.PIN) {
                                focusedField = null
                            }
                        }
                        .testTag("exam_pin_input")
                )

                OutlinedTextField(
                    value = pinConfirmInput,
                    onValueChange = { raw ->
                        pinConfirmInput = raw.filter { it.isDigit() }.take(TeacherPinManager.EXACT_PIN_LENGTH)
                        errorMessage = null
                    },
                    label = { Text("Confirm temporary PIN") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    ),
                    singleLine = true,
                    isError = showMismatch,
                    supportingText = if (showMismatch) {
                        { Text("PINs do not match", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(confirmPinFocusRequester)
                        .bringIntoViewRequester(confirmPinBringIntoView)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                focusedField = StartExamInputField.CONFIRM_PIN
                            } else if (focusedField == StartExamInputField.CONFIRM_PIN) {
                                focusedField = null
                            }
                        }
                        .testTag("exam_pin_confirm_input")
                )

                // Compact one-time Emergency Recovery Code for this session only
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "One-time recovery code",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "One-Time Recovery Code (note down if needed)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = sessionRecoveryCode,
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("exam_recovery_code_text")
                            )
                        }
                    }
                }
            }

            // 5. Device-Owner Consent & Authentic Protection Disclosure
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isSchoolManaged) "School-Managed Lock Task Mode" else "Personal Device Screen Pinning",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = if (isSchoolManaged) {
                            "This managed device supports Android Enterprise Lock Task Mode. Starting the exam clears active inputs, hides history and saving, and activates system Lock Task until ended or expired."
                        } else {
                            "Starting Exam Mode clears active calculator values, hides history, save, and unauthorized features, and requests Android Screen Pinning. On a personal device, the device owner must confirm Android's pinning prompt and can unpin via system gestures."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { ownerConsentChecked = !ownerConsentChecked }
                            .testTag("exam_consent_checkbox"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = ownerConsentChecked,
                            onCheckedChange = { ownerConsentChecked = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "I am the device owner and consent to activating temporary Exam Mode restrictions.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            } else if (!canStart && !isStarting && disabledReason != null) {
                Text(
                    text = disabledReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // Primary Start Exam Action
            Button(
                onClick = {
                    val act = activity ?: return@Button
                    val mins = parsedDuration?.coerceIn(1, 480) ?: 60
                    val protectionMode = if (isSchoolManaged) {
                        ExamProtectionMode.SCHOOL_LOCK_TASK
                    } else {
                        ExamProtectionMode.PERSONAL_SCREEN_PINNING
                    }
                    val config = ExamConfiguration(
                        allowedMode = allowedMode,
                        allowAmortization = allowAmortization,
                        allowCalculationSettings = allowCalculationSettings,
                        allowRateOfReturn = allowRateOfReturn,
                        durationMinutes = mins,
                        protectionMode = protectionMode
                    )
                    isStarting = true
                    errorMessage = null
                    onStartExam(act, config, pinInput, sessionRecoveryCode) { err ->
                        isStarting = false
                        errorMessage = err
                    }
                },
                enabled = canStart,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("start_exam_button")
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isStarting) "Starting Exam..." else "Start Exam",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

private enum class StartExamInputField {
    DURATION,
    PIN,
    CONFIRM_PIN
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EndExamPinDialog(
    protectionState: VerifiedProtectionState,
    remainingSeconds: Long,
    onSubmitPin: (activity: Activity, pin: String, onOutcome: (PinAttemptOutcome) -> Unit) -> Unit,
    onSubmitRecovery: (activity: Activity, code: String, onResult: (Boolean) -> Unit) -> Unit,
    onEndExpired: (activity: Activity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val tvmColors = LocalTvmColors.current
    val tealAccent = tvmColors.cashInflow
    val navyContainer = tvmColors.examActionNavyContainer
    val navyContent = tvmColors.examActionNavyContent

    var pinInput by remember { mutableStateOf("") }
    var recoveryMode by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val scrollState = rememberScrollState()
    val pinFocusRequester = remember { FocusRequester() }
    val pinBringIntoView = remember { BringIntoViewRequester() }
    val recoveryBringIntoView = remember { BringIntoViewRequester() }
    var isInputFocused by remember { mutableStateOf(false) }

    val isPinComplete = pinInput.length == TeacherPinManager.EXACT_PIN_LENGTH

    val submitPinAction: () -> Unit = {
        val act = activity
        if (act != null && !isVerifying) {
            if (pinInput.length != TeacherPinManager.EXACT_PIN_LENGTH) {
                errorText = "Enter the 6-digit temporary PIN."
            } else {
                isVerifying = true
                errorText = null
                focusManager.clearFocus()
                keyboardController?.hide()
                onSubmitPin(act, pinInput) { outcome ->
                    isVerifying = false
                    when (outcome.result) {
                        PinVerificationResult.SUCCESS -> onDismiss()
                        PinVerificationResult.INVALID_PIN -> {
                            pinInput = ""
                            errorText = "Incorrect PIN. ${outcome.remainingAttemptsBeforeLockout} attempt(s) remaining before cooldown."
                        }
                        PinVerificationResult.LOCKED_OUT -> {
                            pinInput = ""
                            errorText = "Too many attempts. Try again in ${outcome.lockoutRemainingSeconds}s or use Recovery Code."
                        }
                        PinVerificationResult.NOT_CONFIGURED -> {
                            errorText = "Session credentials missing."
                        }
                    }
                }
            }
        }
    }

    val submitRecoveryAction: () -> Unit = {
        val act = activity
        if (act != null && !isVerifying) {
            if (recoveryInput.isBlank()) {
                errorText = "Enter the one-time recovery code."
            } else {
                isVerifying = true
                errorText = null
                focusManager.clearFocus()
                keyboardController?.hide()
                onSubmitRecovery(act, recoveryInput) { ok ->
                    isVerifying = false
                    if (ok) {
                        onDismiss()
                    } else {
                        errorText = "Invalid recovery code."
                    }
                }
            }
        }
    }

    LaunchedEffect(isInputFocused, recoveryMode, isImeVisible) {
        if (isInputFocused) {
            val target = if (recoveryMode) recoveryBringIntoView else pinBringIntoView
            target.bringIntoView()
            if (isImeVisible) {
                delay(180)
                target.bringIntoView()
            }
        }
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Scrim backdrop behind dialog card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = if (maxHeight > 220.dp) maxHeight * 0.94f else maxHeight
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 360.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxDialogHeight)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .testTag("end_exam_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact header with small teal shield icon beside title
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = tealAccent.copy(alpha = 0.14f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = tealAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "End Exam",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (recoveryMode) "One-time emergency recovery" else "Teacher verification required",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close dialog",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Scrollable compact content body (auto-sizes to content, scrolls on tiny viewports)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!recoveryMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "6-digit temporary PIN",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${pinInput.length}/${TeacherPinManager.EXACT_PIN_LENGTH}",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPinComplete) tealAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            CompactSixDigitPinField(
                                value = pinInput,
                                isError = errorText != null,
                                isFocused = isInputFocused,
                                accentColor = tealAccent,
                                onValueChange = { raw ->
                                    pinInput = raw.filter { it.isDigit() }.take(TeacherPinManager.EXACT_PIN_LENGTH)
                                    errorText = null
                                },
                                onFocusChange = { isInputFocused = it },
                                onDoneAction = {
                                    if (pinInput.length == TeacherPinManager.EXACT_PIN_LENGTH && !isVerifying) {
                                        submitPinAction()
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(pinFocusRequester)
                                    .bringIntoViewRequester(pinBringIntoView)
                                    .testTag("end_exam_pin_input")
                            )
                        } else {
                            OutlinedTextField(
                                value = recoveryInput,
                                onValueChange = {
                                    recoveryInput = it.uppercase().take(16)
                                    errorText = null
                                },
                                label = { Text("Recovery code (XXXX-XXXX-XXXX)") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (recoveryInput.isNotBlank() && !isVerifying) {
                                            submitRecoveryAction()
                                        } else {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        }
                                    }
                                ),
                                singleLine = true,
                                isError = errorText != null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(recoveryBringIntoView)
                                    .onFocusChanged { isInputFocused = it.isFocused }
                                    .testTag("end_exam_recovery_input")
                            )
                        }

                        // Inline error directly below the PIN / recovery field
                        if (errorText != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(15.dp)
                                )
                                Text(
                                    text = errorText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.testTag("end_exam_error_text")
                                )
                            }
                        }

                        if (remainingSeconds == 0L && activity != null) {
                            OutlinedButton(
                                onClick = {
                                    onEndExpired(activity)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("end_expired_exam_button")
                            ) {
                                Text("End Expired Exam")
                            }
                        }

                        // Subtle recovery toggle link
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            TextButton(
                                onClick = {
                                    recoveryMode = !recoveryMode
                                    errorText = null
                                },
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("toggle_recovery_mode")
                            ) {
                                Text(
                                    text = if (recoveryMode) "Back to 6-digit PIN" else "Forgot PIN? Use Recovery Code",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tealAccent
                                )
                            }
                        }
                    }

                    // Equal-width Cancel and navy blue End Exam actions side by side
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_end_exam_button")
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!recoveryMode) {
                            Button(
                                onClick = submitPinAction,
                                enabled = !isVerifying && isPinComplete,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = navyContainer,
                                    contentColor = navyContent,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("confirm_end_exam_button")
                            ) {
                                Text(
                                    text = if (isVerifying) "Checking..." else "End Exam",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Button(
                                onClick = submitRecoveryAction,
                                enabled = !isVerifying && recoveryInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = navyContainer,
                                    contentColor = navyContent,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("confirm_recovery_end_button")
                            ) {
                                Text(
                                    text = if (isVerifying) "Checking..." else "Verify & End",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSixDigitPinField(
    value: String,
    isError: Boolean,
    isFocused: Boolean,
    accentColor: Color,
    onValueChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onDoneAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { onDoneAction() }
        ),
        modifier = modifier
            .onFocusChanged { onFocusChange(it.isFocused) }
            .semantics {
                contentDescription = "Temporary 6-digit PIN"
            },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(TeacherPinManager.EXACT_PIN_LENGTH) { index ->
                        val filled = index < value.length
                        val activeSlot = isFocused && (
                            index == value.length ||
                                (value.length == TeacherPinManager.EXACT_PIN_LENGTH && index == TeacherPinManager.EXACT_PIN_LENGTH - 1)
                            )
                        val borderColor = when {
                            isError -> MaterialTheme.colorScheme.error
                            activeSlot -> accentColor
                            filled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        val borderWidth = if (activeSlot || isError) 1.5.dp else 1.dp
                        val slotContainer = when {
                            isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = slotContainer,
                            border = BorderStroke(borderWidth, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (filled) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .background(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape
                                            )
                                    )
                                } else if (activeSlot) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.8.dp)
                                            .height(18.dp)
                                            .background(
                                                color = accentColor,
                                                shape = RoundedCornerShape(1.dp)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
                // Keep real BasicTextField inner slot attached cleanly for IME and semantics
                Box(modifier = Modifier.size(1.dp).alpha(0f)) {
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun ExamSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun ExamToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val sec = s % 60L
    return if (h > 0L) "%02d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
