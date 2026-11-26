package apps.subhanh.com.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import apps.subhanh.com.BuildConfig
import apps.subhanh.com.ui.components.TvmChoiceItem
import apps.subhanh.com.ui.components.TvmConfirmDialog
import apps.subhanh.com.ui.components.TvmDialogPrimaryButton
import apps.subhanh.com.ui.components.TvmDialogSecondaryButton
import apps.subhanh.com.ui.components.TvmDialogShell
import apps.subhanh.com.ui.components.TvmDialogTone
import apps.subhanh.com.ui.components.TvmSingleChoiceDialog
import apps.subhanh.com.ui.theme.MonoFontFamily

data class ChoiceOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val testTag: String? = null
)

@Composable
fun <T> SingleChoiceSettingsDialog(
    title: String,
    options: List<ChoiceOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null
) {
    TvmSingleChoiceDialog(
        title = title,
        subtitle = subtitle,
        icon = icon,
        options = options.map {
            TvmChoiceItem(
                value = it.value,
                label = it.label,
                subtitle = it.subtitle,
                testTag = it.testTag
            )
        },
        selectedValue = selectedValue,
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}

@Composable
fun SettingsConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    confirmTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    icon: ImageVector? = null
) {
    TvmConfirmDialog(
        title = title,
        message = message,
        confirmLabel = confirmLabel,
        isDestructive = isDestructive,
        icon = icon,
        confirmTag = confirmTag,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
fun ExportSavedDialog(
    savedCount: Int,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    TvmDialogShell(
        title = "Export Saved Calculations",
        subtitle = "$savedCount saved calculation${if (savedCount == 1) "" else "s"} ready for offline export",
        icon = Icons.Default.FileDownload,
        tone = TvmDialogTone.SECONDARY,
        onDismiss = onDismiss,
        maxWidthCap = 420.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        actions = {
            TvmDialogSecondaryButton(label = "Close", onClick = onDismiss)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ExportOptionCard(
                title = "Export as CSV Spreadsheet",
                subtitle = "Structured tabular format for Excel, Sheets, or archival",
                icon = Icons.Default.FileDownload,
                testTag = "settings_export_csv_btn",
                onClick = {
                    onDismiss()
                    onExportCsv()
                }
            )
            ExportOptionCard(
                title = "Export as PDF Summary",
                subtitle = "Clean printable report of saved TVM calculations",
                icon = Icons.Default.PictureAsPdf,
                testTag = "settings_export_pdf_btn",
                onClick = {
                    onDismiss()
                    onExportPdf()
                }
            )
        }
    }
}

@Composable
private fun ExportOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

enum class HelpTopic(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    BASIC_MODE(
        title = "How to Use Basic Mode",
        subtitle = "Quick step-by-step calculator guide",
        icon = Icons.Default.Calculate
    ),
    ADVANCED_MODE(
        title = "How to Use Advanced Mode",
        subtitle = "Independent rate, period & compounding controls",
        icon = Icons.Default.Tune
    ),
    TVM_FORMULAS(
        title = "TVM Formulas & Explanations",
        subtitle = "Core mathematical identities & conversions",
        icon = Icons.Default.Functions
    ),
    EXAM_MODE(
        title = "Understanding Exam Mode",
        subtitle = "Session-based temporary PIN & device protection",
        icon = Icons.Default.Shield
    ),
    PRIVACY_POLICY(
        title = "Privacy Policy",
        subtitle = "100% offline local storage - zero tracking",
        icon = Icons.Default.PrivacyTip
    ),
    OPEN_SOURCE_LICENSES(
        title = "Open-Source Licenses",
        subtitle = "Third-party libraries and font attributions",
        icon = Icons.Default.Description
    ),
    ABOUT(
        title = "About TVM Calculator",
        subtitle = "Financial calculator specifications",
        icon = Icons.Default.Info
    )
}

@Composable
fun HelpTopicDialog(
    topic: HelpTopic,
    onDismiss: () -> Unit
) {
    val isLongReference = topic in setOf(
        HelpTopic.BASIC_MODE,
        HelpTopic.ADVANCED_MODE,
        HelpTopic.TVM_FORMULAS,
        HelpTopic.EXAM_MODE,
        HelpTopic.PRIVACY_POLICY
    )
    TvmDialogShell(
        title = topic.title,
        subtitle = topic.subtitle,
        icon = topic.icon,
        tone = if (topic == HelpTopic.TVM_FORMULAS || topic == HelpTopic.EXAM_MODE) {
            TvmDialogTone.SECONDARY
        } else {
            TvmDialogTone.PRIMARY
        },
        showCloseButton = true,
        onDismiss = onDismiss,
        maxWidthCap = if (isLongReference) 560.dp else 440.dp,
        horizontalScreenMargin = if (isLongReference) 16.dp else 20.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        contentTestTag = "help_dialog_content",
        actions = {
            TvmDialogPrimaryButton(
                label = "Done",
                testTag = "help_dialog_close_btn",
                onClick = onDismiss
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (topic) {
                HelpTopic.BASIC_MODE -> {
                    HelpBlock(
                        "1. Enter Four Known Variables",
                        "Enter values into any four of the five fields: Present Value (PV), Payments (PMT), Future Value (FV), Annual Interest Rate (%), and Number of Periods (N). Leave the field you want to calculate blank."
                    )
                    HelpBlock(
                        "2. Follow Cash Flow Sign Conventions",
                        "Use the ± toggle button for cash flow direction: money you pay or invest is negative (-), and money you receive is positive (+). At least one cash flow must be opposite in sign to solve for RATE or PERIOD."
                    )
                    HelpBlock(
                        "3. Tap the Unknown Variable Button",
                        "Press PV, PMT, FV, RATE, or PERIOD beside the field you want to compute. No separate COMPUTE button is needed."
                    )
                    HelpBlock(
                        "4. Compounding & Calculation Settings",
                        "In Basic Mode, payment frequency automatically matches compounding frequency. Expand Calculation Settings to adjust Rate Type (Nominal/Effective), Payment Mode (End/Beginning), or Decimal Places (2–5)."
                    )
                }

                HelpTopic.ADVANCED_MODE -> {
                    HelpBlock(
                        "Independent Frequency Controls",
                        "Advanced Mode places independent frequency selectors directly beside the Rate (%) and Periods (N) inputs, plus a separate Compounding frequency selector below them."
                    )
                    HelpBlock(
                        "Rate Frequency",
                        "Defines the time basis of the interest rate you enter (Annually, Semiannually, Quarterly, Monthly, Semimonthly, Biweekly, Weekly, or Daily). Defaults to Annually."
                    )
                    HelpBlock(
                        "Payment Period Frequency",
                        "Defines how often payments occur and the unit for Periods (N). For example, 25 years of monthly payments equals 300 monthly periods. Defaults to Monthly."
                    )
                    HelpBlock(
                        "Compounding Frequency",
                        "Defines how often interest compounds per year independently of payment timing - essential for Canadian mortgages (Annual Nominal Rate, Monthly Payments, Semiannual Compounding)."
                    )
                }

                HelpTopic.TVM_FORMULAS -> {
                    HelpBlock(
                        "Core Time Value of Money Identity",
                        "All five TVM variables satisfy the zero-net-present-value identity with periodic interest rate r and timing factor k (k = 0 for End of period, k = 1 for Beginning of period):"
                    )
                    FormulaCard("PV(1 + r)^N + PMT · (1 + r·k) · [((1 + r)^N − 1) / r] + FV = 0")
                    HelpBlock(
                        "Zero-Interest Special Case (r = 0)",
                        "When the periodic interest rate is zero, the equation simplifies directly to linear cash flows:"
                    )
                    FormulaCard("PV + PMT · N + FV = 0")
                    HelpBlock(
                        "Nominal vs. Effective Rate Conversion",
                        "For a nominal annual rate j compounded C/Y times per year with P/Y payments per year:"
                    )
                    FormulaCard(
                        "EAR = (1 + j / C/Y)^(C/Y) − 1\n" +
                            "r = (1 + j / C/Y)^(C/Y ÷ P/Y) − 1"
                    )
                    HelpBlock(
                        "Effective Rate Mode",
                        "When Rate Type is Effective, the entered rate is converted directly to the effective annual rate EAR, and the periodic payment rate is:"
                    )
                    FormulaCard("r = (1 + EAR)^(1 / P/Y) − 1")
                }

                HelpTopic.EXAM_MODE -> {
                    HelpBlock(
                        "Temporary Session-Based Exam Mode",
                        "Exam Mode is designed for students' personal devices with no permanent teacher accounts or stored passwords. Each exam requires a freshly created 6-digit temporary teacher PIN that is discarded immediately when the exam ends."
                    )
                    HelpBlock(
                        "What Changes During an Exam",
                        "Starting an exam clears active calculator values, hides Save, History, Share, Settings, unauthorized calculator modes, and (if disabled) Amortization Schedule and Calculation Settings. Reset remains available."
                    )
                    HelpBlock(
                        "Personal Device Screen Pinning vs. School Lock Task",
                        "On personal devices, Android requests built-in Screen Pinning with device-owner consent (which can be unpinned using Android system gestures). On institutionally managed Android Enterprise devices where TVM Calculator is allowlisted, Android activates verified Lock Task Mode."
                    )
                    HelpBlock(
                        "Ending an Exam & Auto-Expiration",
                        "Tap End Exam and enter the session's temporary 6-digit PIN (or the session's one-time recovery code if the PIN is forgotten). Exams also end automatically when the countdown reaches 00:00, restoring normal calculator functionality."
                    )
                }

                HelpTopic.PRIVACY_POLICY -> {
                    HelpBlock(
                        "100% Offline by Design",
                        "TVM Calculator performs every calculation, amortization schedule, export, and exam control completely on your device. The app declares no internet permission and never transmits data over any network."
                    )
                    HelpBlock(
                        "Zero Tracking & Zero Ads",
                        "TVM Calculator contains no advertisements, no third-party analytics SDKs, no telemetry, and no user or teacher accounts."
                    )
                    HelpBlock(
                        "Local Data & Ephemeral Exam Credentials",
                        "Saved calculations, automatic history, and preferences stay strictly in private on-device storage. Temporary exam PINs and one-time recovery codes are salted, PBKDF2-hashed, encrypted with Android Keystore while an exam is active, and wiped immediately when the exam ends."
                    )
                }

                HelpTopic.OPEN_SOURCE_LICENSES -> {
                    LicenseRow("Kotlin Standard Library & Coroutines", "Apache License 2.0 - JetBrains s.r.o.")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    LicenseRow("Jetpack Compose & Material Design 3", "Apache License 2.0 - The Android Open Source Project")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    LicenseRow("AndroidX Room, DataStore & Lifecycle", "Apache License 2.0 - The Android Open Source Project")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    LicenseRow("Plus Jakarta Sans, Inter & JetBrains Mono", "SIL Open Font License 1.1")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "All mathematical TVM solvers, amortization engines, CSV/PDF writers, and exam controls are implemented natively in Kotlin with zero proprietary network SDKs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                HelpTopic.ABOUT -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "TVM Calculator",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Package: ${BuildConfig.APPLICATION_ID}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Dedicated Time Value of Money calculator engineered for finance students, educators, and professionals. Built with double-precision numerical methods (Newton-Raphson & Brent's method), full independent frequency conversion, amortization tables, and authentic Android exam protection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun HelpBlock(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun FormulaCard(formula: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.secondary)
            )
            Text(
                text = formula,
                fontFamily = MonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun LicenseRow(name: String, details: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = details,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
