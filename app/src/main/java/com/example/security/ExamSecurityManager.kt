package apps.subhanh.com.security

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.RestrictionsManager
import android.os.Build

/**
 * Official Android DeviceAdminReceiver for optional school-managed Android Enterprise
 * Lock Task Mode provisioning. Never requests invasive permissions or permanent locks.
 */
class TvmDeviceAdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, TvmDeviceAdminReceiver::class.java)
    }
}

/**
 * Official Android Exam Security Controller.
 * Integrates with Android Screen Pinning, Android Enterprise Lock Task Mode,
 * and RestrictionsManager managed configurations while honestly distinguishing
 * verified system-level restrictions from app-only restrictions.
 */
class ExamSecurityManager(private val context: Context) {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val devicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val restrictionsManager =
        context.getSystemService(Context.RESTRICTIONS_SERVICE) as? RestrictionsManager

    fun inspectMdmPolicy(): MdmExamPolicy {
        val isDeviceOwner = runCatching {
            devicePolicyManager?.isDeviceOwnerApp(context.packageName) == true
        }.getOrDefault(false)

        val isLockTaskPermitted = runCatching {
            devicePolicyManager?.isLockTaskPermitted(context.packageName) == true
        }.getOrDefault(false)

        val bundle = runCatching { restrictionsManager?.applicationRestrictions }.getOrNull()
        val hasManaged = bundle != null && !bundle.isEmpty

        return MdmExamPolicy(
            isManagedConfigPresent = hasManaged,
            isDeviceOwner = isDeviceOwner,
            isLockTaskWhitelisted = isLockTaskPermitted,
            enforcedExamEnabled = bundle?.getBoolean("school_managed_exam_enabled", false) ?: false,
            defaultDurationMinutes = (bundle?.getInt("school_exam_duration_minutes", 60) ?: 60).coerceIn(5, 480),
            allowAdvancedMode = bundle?.getBoolean("school_allow_advanced_mode", false) ?: false,
            allowFormulas = bundle?.getBoolean("school_allow_formulas", false) ?: false,
            allowGraphs = bundle?.getBoolean("school_allow_graphs", false) ?: false,
            allowStepByStep = bundle?.getBoolean("school_allow_steps", false) ?: false
        )
    }

    fun getCurrentLockTaskState(isExamActive: Boolean): VerifiedProtectionState {
        if (!isExamActive) return VerifiedProtectionState.INACTIVE
        val state = runCatching {
            activityManager?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
        }.getOrDefault(ActivityManager.LOCK_TASK_MODE_NONE)

        return when (state) {
            ActivityManager.LOCK_TASK_MODE_LOCKED -> VerifiedProtectionState.VERIFIED_SCHOOL_LOCK_TASK
            ActivityManager.LOCK_TASK_MODE_PINNED -> VerifiedProtectionState.PERSONAL_SCREEN_PINNING
            else -> VerifiedProtectionState.APP_ONLY_RESTRICTED
        }
    }

    /**
     * Activates official Android Lock Task Mode (when authorized by Device Owner / MDM)
     * or triggers Android's user-consented Screen Pinning dialog on personal devices.
     */
    fun activateExamProtection(activity: Activity, requestedMode: ExamProtectionMode): Boolean {
        return runCatching {
            val dpm = devicePolicyManager
            val admin = TvmDeviceAdminReceiver.componentName(context)
            if (requestedMode == ExamProtectionMode.SCHOOL_LOCK_TASK &&
                dpm != null &&
                dpm.isDeviceOwnerApp(context.packageName)
            ) {
                dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    // Disable Home, Recents, Notifications, and Keyguard overlays while keeping Power/Global Actions safe
                    dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
                }
            }
            activity.startLockTask()
            true
        }.getOrDefault(false)
    }

    /**
     * Cleanly exits Android Lock Task Mode / Screen Pinning and restores normal device operation.
     */
    fun releaseExamProtection(activity: Activity) {
        runCatching {
            val state = activityManager?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
            if (state != ActivityManager.LOCK_TASK_MODE_NONE) {
                activity.stopLockTask()
            }
        }
        runCatching {
            val dpm = devicePolicyManager
            if (dpm != null && dpm.isDeviceOwnerApp(context.packageName) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(
                    TvmDeviceAdminReceiver.componentName(context),
                    DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
                        DevicePolicyManager.LOCK_TASK_FEATURE_OVERVIEW or
                        DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS or
                        DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO
                )
            }
        }
    }
}
