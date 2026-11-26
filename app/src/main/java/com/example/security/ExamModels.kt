package apps.subhanh.com.security

enum class AllowedExamMode(val label: String) {
    BASIC_ONLY("Basic only"),
    ADVANCED_ONLY("Advanced only"),
    BOTH("Both");

    val allowBasic: Boolean get() = this == BASIC_ONLY || this == BOTH
    val allowAdvanced: Boolean get() = this == ADVANCED_ONLY || this == BOTH
}

enum class ExamProtectionMode(val displayName: String, val subtitle: String) {
    PERSONAL_SCREEN_PINNING(
        "Personal Device (Screen Pinning)",
        "Uses Android's built-in screen pinning with device-owner consent. Students can unpin using Android system gestures; TVM Calculator never falsely claims a personal device is permanently locked."
    ),
    SCHOOL_LOCK_TASK(
        "School-Managed (Lock Task Mode)",
        "Uses authorized Android Enterprise Lock Task Mode on managed school devices to restrict leaving TVM Calculator during the exam."
    )
}

enum class VerifiedProtectionState(val badgeLabel: String, val description: String) {
    INACTIVE("Normal Mode", "No exam restrictions active."),
    VERIFIED_SCHOOL_LOCK_TASK(
        "School Lock Task",
        "Authorized Android Enterprise Lock Task Mode is actively enforced by the system."
    ),
    PERSONAL_SCREEN_PINNING(
        "Screen Pinning Active",
        "Android Screen Pinning is active on this personal device."
    ),
    APP_ONLY_RESTRICTED(
        "App-Only Restrictions",
        "System screen pinning is not active. Calculator features and history are restricted inside TVM Calculator, but the student can switch apps."
    )
}

data class ExamConfiguration(
    val allowedMode: AllowedExamMode = AllowedExamMode.BASIC_ONLY,
    val allowAmortization: Boolean = false,
    val allowCalculationSettings: Boolean = false,
    val allowRateOfReturn: Boolean = false,
    val durationMinutes: Int = 60,
    val protectionMode: ExamProtectionMode = ExamProtectionMode.PERSONAL_SCREEN_PINNING
) {
    val allowBasicMode: Boolean get() = allowedMode.allowBasic
    val allowAdvancedMode: Boolean get() = allowedMode.allowAdvanced

    /**
     * Pure-Kotlin JSON serializer encoding ONLY non-sensitive exam session rules.
     * Temporary PINs, hashes, salts, and recovery codes are NEVER included.
     */
    fun toNonSecretJson(): String =
        "{" +
            "\"schema\":\"tvmpro.exam.v3\"," +
            "\"allowedMode\":\"${allowedMode.name}\"," +
            "\"allowAmortization\":$allowAmortization," +
            "\"allowCalculationSettings\":$allowCalculationSettings," +
            "\"allowRateOfReturn\":$allowRateOfReturn," +
            "\"durationMinutes\":${durationMinutes.coerceIn(1, 480)}," +
            "\"protectionMode\":\"${protectionMode.name}\"" +
            "}"

    companion object {
        private fun extractString(json: String, key: String): String? {
            val regex = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            return regex.find(json)?.groupValues?.getOrNull(1)
        }

        private fun extractInt(json: String, key: String): Int? {
            val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+)")
            return regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        private fun extractBoolean(json: String, key: String): Boolean? {
            val regex = Regex("\"$key\"\\s*:\\s*(true|false)")
            return regex.find(json)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull()
        }

        fun fromJson(raw: String): ExamConfiguration? = runCatching {
            if (!raw.trim().startsWith("{")) return null
            val allowedMode = AllowedExamMode.entries.find { it.name == extractString(raw, "allowedMode") }
                ?: AllowedExamMode.BASIC_ONLY
            val allowAmort = extractBoolean(raw, "allowAmortization") ?: false
            val allowSettings = extractBoolean(raw, "allowCalculationSettings") ?: false
            val allowRor = extractBoolean(raw, "allowRateOfReturn") ?: false
            val duration = (extractInt(raw, "durationMinutes") ?: 60).coerceIn(1, 480)
            val protection = ExamProtectionMode.entries.find { it.name == extractString(raw, "protectionMode") }
                ?: ExamProtectionMode.PERSONAL_SCREEN_PINNING

            ExamConfiguration(
                allowedMode = allowedMode,
                allowAmortization = allowAmort,
                allowCalculationSettings = allowSettings,
                allowRateOfReturn = allowRor,
                durationMinutes = duration,
                protectionMode = protection
            )
        }.getOrNull()
    }
}

data class ActiveExamSession(
    val sessionId: String,
    val config: ExamConfiguration,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long,
    val isActive: Boolean
)

/**
 * Temporary authentication credentials that exist ONLY for the currently active exam session
 * and are wiped immediately when the exam ends or expires.
 */
data class SessionAuthState(
    val pinSecret: HashedSecret? = null,
    val recoverySecret: HashedSecret? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L
)

data class MdmExamPolicy(
    val isManagedConfigPresent: Boolean = false,
    val isDeviceOwner: Boolean = false,
    val isLockTaskWhitelisted: Boolean = false,
    val enforcedExamEnabled: Boolean = false,
    val defaultDurationMinutes: Int = 60,
    val allowAdvancedMode: Boolean = false,
    val allowFormulas: Boolean = false,
    val allowGraphs: Boolean = false,
    val allowStepByStep: Boolean = false
)

enum class PinVerificationResult {
    SUCCESS,
    INVALID_PIN,
    LOCKED_OUT,
    NOT_CONFIGURED
}

data class PinAttemptOutcome(
    val result: PinVerificationResult,
    val remainingAttemptsBeforeLockout: Int = 0,
    val lockoutRemainingSeconds: Long = 0
)
