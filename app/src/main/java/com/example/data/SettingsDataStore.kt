package apps.subhanh.com.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import apps.subhanh.com.engine.InterestRateType
import apps.subhanh.com.engine.NumberFormatStyle
import apps.subhanh.com.engine.PaymentTiming
import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.security.ExamConfiguration
import apps.subhanh.com.security.HashedSecret
import apps.subhanh.com.security.SessionAuthState
import apps.subhanh.com.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tvmDataStore: DataStore<Preferences> by preferencesDataStore(name = "tvm_pro_prefs")

data class UserSettings(
    // Calculator Defaults
    val defaultMode: String = "BASIC", // "BASIC" or "ADVANCED"
    val defaultRateFreq: Double = 1.0, // Annually
    val defaultPy: Double = 12.0,      // Monthly
    val defaultCy: Double = 12.0,      // Monthly
    val defaultRateType: InterestRateType = InterestRateType.NOMINAL,
    val defaultTiming: PaymentTiming = PaymentTiming.END,
    val decimalPrecision: Int = 2,
    val numberFormatStyle: NumberFormatStyle = NumberFormatStyle.STANDARD,
    val rememberLastInputs: Boolean = false,
    val autoSaveHistory: Boolean = true,

    // Appearance & Feedback
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val collapseSettingsByDefault: Boolean = true,
    val showSettingsSummary: Boolean = true,
    val hapticFeedback: Boolean = true,
    val soundFeedback: Boolean = false,

    // Persisted expand/collapse preference across restarts
    val isCalcSettingsExpanded: Boolean = false
)

data class LastInputsSnapshot(
    val mode: String = "BASIC",
    val pvText: String = "",
    val pmtText: String = "",
    val fvText: String = "",
    val rateText: String = "",
    val periodsText: String = "",
    val basicFreq: Double = 12.0,
    val advRateFreq: Double = 1.0,
    val advPmtFreq: Double = 12.0,
    val advCompFreq: Double = 12.0,
    val rateType: InterestRateType = InterestRateType.NOMINAL,
    val paymentTiming: PaymentTiming = PaymentTiming.END
)

class SettingsDataStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.tvmDataStore)

    private object Keys {
        val DEFAULT_MODE = stringPreferencesKey("default_calculator_mode")
        val DEFAULT_RATE_FREQ = doublePreferencesKey("default_rate_freq")
        val DEFAULT_PY = doublePreferencesKey("default_py")
        val DEFAULT_CY = doublePreferencesKey("default_cy")
        val DEFAULT_RATE_TYPE = stringPreferencesKey("default_rate_type")
        val DEFAULT_TIMING = stringPreferencesKey("default_timing")
        val DECIMAL_PRECISION = intPreferencesKey("decimal_precision")
        val NUMBER_FORMAT = stringPreferencesKey("number_format_style")
        val REMEMBER_LAST_INPUTS = booleanPreferencesKey("remember_last_inputs")
        val AUTO_SAVE_HISTORY = booleanPreferencesKey("auto_save_history")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLLAPSE_SETTINGS_DEFAULT = booleanPreferencesKey("collapse_settings_default")
        val SHOW_SETTINGS_SUMMARY = booleanPreferencesKey("show_settings_summary")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val CALC_SETTINGS_EXPANDED = booleanPreferencesKey("calc_settings_expanded")

        // Last calculator inputs snapshot (only used when rememberLastInputs == true)
        val LAST_SAVED_FLAG = booleanPreferencesKey("last_inputs_present")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_PV = stringPreferencesKey("last_pv")
        val LAST_PMT = stringPreferencesKey("last_pmt")
        val LAST_FV = stringPreferencesKey("last_fv")
        val LAST_RATE = stringPreferencesKey("last_rate")
        val LAST_PERIODS = stringPreferencesKey("last_periods")
        val LAST_BASIC_FREQ = doublePreferencesKey("last_basic_freq")
        val LAST_ADV_RATE_FREQ = doublePreferencesKey("last_adv_rate_freq")
        val LAST_ADV_PMT_FREQ = doublePreferencesKey("last_adv_pmt_freq")
        val LAST_ADV_COMP_FREQ = doublePreferencesKey("last_adv_comp_freq")
        val LAST_RATE_TYPE = stringPreferencesKey("last_rate_type")
        val LAST_TIMING = stringPreferencesKey("last_timing")

        // Temporary Active Exam Session (survives ordinary app restarts, wiped completely when exam ends)
        val EXAM_ACTIVE = booleanPreferencesKey("exam_active")
        val EXAM_SESSION_ID = stringPreferencesKey("exam_session_id")
        val EXAM_CONFIG_JSON = stringPreferencesKey("exam_config_json")
        val EXAM_START_MS = longPreferencesKey("exam_start_ms")
        val EXAM_END_MS = longPreferencesKey("exam_end_ms")

        // Temporary Session Auth (Salted PBKDF2 hashes wrapped with Android Keystore AES-GCM; wiped on exam end)
        val SESSION_PIN_HASH = stringPreferencesKey("exam_session_pin_hash")
        val SESSION_PIN_SALT = stringPreferencesKey("exam_session_pin_salt")
        val SESSION_RECOVERY_HASH = stringPreferencesKey("exam_session_recovery_hash")
        val SESSION_RECOVERY_SALT = stringPreferencesKey("exam_session_recovery_salt")
        val SESSION_FAILED_ATTEMPTS = intPreferencesKey("exam_session_failed_attempts")
        val SESSION_LOCKOUT_UNTIL_MS = longPreferencesKey("exam_session_lockout_until_ms")
    }

    private fun readUserSettings(prefs: Preferences): UserSettings {
        val collapseDefault = prefs[Keys.COLLAPSE_SETTINGS_DEFAULT] ?: true
        val expanded = prefs[Keys.CALC_SETTINGS_EXPANDED] ?: !collapseDefault
        return UserSettings(
            defaultMode = if (prefs[Keys.DEFAULT_MODE] == "ADVANCED") "ADVANCED" else "BASIC",
            defaultRateFreq = (prefs[Keys.DEFAULT_RATE_FREQ] ?: 1.0).takeIf { it > 0.0 } ?: 1.0,
            defaultPy = (prefs[Keys.DEFAULT_PY] ?: 12.0).takeIf { it > 0.0 } ?: 12.0,
            defaultCy = (prefs[Keys.DEFAULT_CY] ?: 12.0).takeIf { it > 0.0 } ?: 12.0,
            defaultRateType = InterestRateType.entries.find { it.name == prefs[Keys.DEFAULT_RATE_TYPE] }
                ?: InterestRateType.NOMINAL,
            defaultTiming = PaymentTiming.entries.find { it.name == prefs[Keys.DEFAULT_TIMING] }
                ?: PaymentTiming.END,
            decimalPrecision = (prefs[Keys.DECIMAL_PRECISION] ?: 2).coerceIn(0, 12),
            numberFormatStyle = NumberFormatStyle.entries.find { it.name == prefs[Keys.NUMBER_FORMAT] }
                ?: NumberFormatStyle.STANDARD,
            rememberLastInputs = prefs[Keys.REMEMBER_LAST_INPUTS] ?: false,
            autoSaveHistory = prefs[Keys.AUTO_SAVE_HISTORY] ?: true,
            themeMode = AppThemeMode.entries.find { it.name == prefs[Keys.THEME_MODE] } ?: AppThemeMode.SYSTEM,
            collapseSettingsByDefault = collapseDefault,
            showSettingsSummary = prefs[Keys.SHOW_SETTINGS_SUMMARY] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            soundFeedback = prefs[Keys.SOUND_FEEDBACK] ?: false,
            isCalcSettingsExpanded = expanded
        )
    }

    val userSettingsFlow: Flow<UserSettings> = dataStore.data.map { readUserSettings(it) }

    val lastInputsFlow: Flow<LastInputsSnapshot?> = dataStore.data.map { prefs ->
        if (prefs[Keys.LAST_SAVED_FLAG] != true) return@map null
        LastInputsSnapshot(
            mode = if (prefs[Keys.LAST_MODE] == "ADVANCED") "ADVANCED" else "BASIC",
            pvText = prefs[Keys.LAST_PV].orEmpty(),
            pmtText = prefs[Keys.LAST_PMT].orEmpty(),
            fvText = prefs[Keys.LAST_FV].orEmpty(),
            rateText = prefs[Keys.LAST_RATE].orEmpty(),
            periodsText = prefs[Keys.LAST_PERIODS].orEmpty(),
            basicFreq = (prefs[Keys.LAST_BASIC_FREQ] ?: 12.0).takeIf { it > 0.0 } ?: 12.0,
            advRateFreq = (prefs[Keys.LAST_ADV_RATE_FREQ] ?: 1.0).takeIf { it > 0.0 } ?: 1.0,
            advPmtFreq = (prefs[Keys.LAST_ADV_PMT_FREQ] ?: 12.0).takeIf { it > 0.0 } ?: 12.0,
            advCompFreq = (prefs[Keys.LAST_ADV_COMP_FREQ] ?: 12.0).takeIf { it > 0.0 } ?: 12.0,
            rateType = InterestRateType.entries.find { it.name == prefs[Keys.LAST_RATE_TYPE] }
                ?: InterestRateType.NOMINAL,
            paymentTiming = PaymentTiming.entries.find { it.name == prefs[Keys.LAST_TIMING] }
                ?: PaymentTiming.END
        )
    }

    val activeExamSessionFlow: Flow<ActiveExamSession?> = dataStore.data.map { prefs ->
        val active = prefs[Keys.EXAM_ACTIVE] ?: false
        if (!active) return@map null
        val sessionId = prefs[Keys.EXAM_SESSION_ID] ?: return@map null
        val configJson = prefs[Keys.EXAM_CONFIG_JSON] ?: return@map null
        val config = ExamConfiguration.fromJson(configJson) ?: ExamConfiguration()
        ActiveExamSession(
            sessionId = sessionId,
            config = config,
            startTimeEpochMs = prefs[Keys.EXAM_START_MS] ?: 0L,
            endTimeEpochMs = prefs[Keys.EXAM_END_MS] ?: 0L,
            isActive = true
        )
    }

    suspend fun getSessionAuthSnapshot(): SessionAuthState {
        val prefs = dataStore.data.first()
        if (prefs[Keys.EXAM_ACTIVE] != true) return SessionAuthState()
        val pinHash = prefs[Keys.SESSION_PIN_HASH]
        val pinSalt = prefs[Keys.SESSION_PIN_SALT]
        val recHash = prefs[Keys.SESSION_RECOVERY_HASH]
        val recSalt = prefs[Keys.SESSION_RECOVERY_SALT]
        return SessionAuthState(
            pinSecret = if (!pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()) {
                HashedSecret(pinHash, pinSalt)
            } else null,
            recoverySecret = if (!recHash.isNullOrBlank() && !recSalt.isNullOrBlank()) {
                HashedSecret(recHash, recSalt)
            } else null,
            failedAttempts = prefs[Keys.SESSION_FAILED_ATTEMPTS] ?: 0,
            lockoutUntilEpochMs = prefs[Keys.SESSION_LOCKOUT_UNTIL_MS] ?: 0L
        )
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        dataStore.edit { prefs ->
            val current = readUserSettings(prefs)
            val updated = transform(current)
            prefs[Keys.DEFAULT_MODE] = if (updated.defaultMode == "ADVANCED") "ADVANCED" else "BASIC"
            prefs[Keys.DEFAULT_RATE_FREQ] = updated.defaultRateFreq.takeIf { it > 0.0 } ?: 1.0
            prefs[Keys.DEFAULT_PY] = updated.defaultPy.takeIf { it > 0.0 } ?: 12.0
            prefs[Keys.DEFAULT_CY] = updated.defaultCy.takeIf { it > 0.0 } ?: 12.0
            prefs[Keys.DEFAULT_RATE_TYPE] = updated.defaultRateType.name
            prefs[Keys.DEFAULT_TIMING] = updated.defaultTiming.name
            prefs[Keys.DECIMAL_PRECISION] = updated.decimalPrecision.coerceIn(0, 12)
            prefs[Keys.NUMBER_FORMAT] = updated.numberFormatStyle.name
            prefs[Keys.REMEMBER_LAST_INPUTS] = updated.rememberLastInputs
            prefs[Keys.AUTO_SAVE_HISTORY] = updated.autoSaveHistory
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.COLLAPSE_SETTINGS_DEFAULT] = updated.collapseSettingsByDefault
            prefs[Keys.SHOW_SETTINGS_SUMMARY] = updated.showSettingsSummary
            prefs[Keys.HAPTIC_FEEDBACK] = updated.hapticFeedback
            prefs[Keys.SOUND_FEEDBACK] = updated.soundFeedback
            prefs[Keys.CALC_SETTINGS_EXPANDED] = updated.isCalcSettingsExpanded
        }
    }

    suspend fun restoreDefaultSettings() {
        val defaults = UserSettings()
        updateSettings { defaults }
        clearLastInputs()
    }

    suspend fun saveLastInputs(snapshot: LastInputsSnapshot) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SAVED_FLAG] = true
            prefs[Keys.LAST_MODE] = snapshot.mode
            prefs[Keys.LAST_PV] = snapshot.pvText
            prefs[Keys.LAST_PMT] = snapshot.pmtText
            prefs[Keys.LAST_FV] = snapshot.fvText
            prefs[Keys.LAST_RATE] = snapshot.rateText
            prefs[Keys.LAST_PERIODS] = snapshot.periodsText
            prefs[Keys.LAST_BASIC_FREQ] = snapshot.basicFreq
            prefs[Keys.LAST_ADV_RATE_FREQ] = snapshot.advRateFreq
            prefs[Keys.LAST_ADV_PMT_FREQ] = snapshot.advPmtFreq
            prefs[Keys.LAST_ADV_COMP_FREQ] = snapshot.advCompFreq
            prefs[Keys.LAST_RATE_TYPE] = snapshot.rateType.name
            prefs[Keys.LAST_TIMING] = snapshot.paymentTiming.name
        }
    }

    suspend fun clearLastInputs() {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SAVED_FLAG] = false
            prefs.remove(Keys.LAST_MODE)
            prefs.remove(Keys.LAST_PV)
            prefs.remove(Keys.LAST_PMT)
            prefs.remove(Keys.LAST_FV)
            prefs.remove(Keys.LAST_RATE)
            prefs.remove(Keys.LAST_PERIODS)
            prefs.remove(Keys.LAST_BASIC_FREQ)
            prefs.remove(Keys.LAST_ADV_RATE_FREQ)
            prefs.remove(Keys.LAST_ADV_PMT_FREQ)
            prefs.remove(Keys.LAST_ADV_COMP_FREQ)
            prefs.remove(Keys.LAST_RATE_TYPE)
            prefs.remove(Keys.LAST_TIMING)
        }
    }

    suspend fun saveActiveExamSession(
        session: ActiveExamSession,
        pinSecret: HashedSecret,
        recoverySecret: HashedSecret
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.EXAM_ACTIVE] = true
            prefs[Keys.EXAM_SESSION_ID] = session.sessionId
            prefs[Keys.EXAM_CONFIG_JSON] = session.config.toNonSecretJson()
            prefs[Keys.EXAM_START_MS] = session.startTimeEpochMs
            prefs[Keys.EXAM_END_MS] = session.endTimeEpochMs
            prefs[Keys.SESSION_PIN_HASH] = pinSecret.wrappedHash
            prefs[Keys.SESSION_PIN_SALT] = pinSecret.wrappedSalt
            prefs[Keys.SESSION_RECOVERY_HASH] = recoverySecret.wrappedHash
            prefs[Keys.SESSION_RECOVERY_SALT] = recoverySecret.wrappedSalt
            prefs[Keys.SESSION_FAILED_ATTEMPTS] = 0
            prefs[Keys.SESSION_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun updateSessionRateLimitState(failedAttempts: Int, lockoutUntilEpochMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.SESSION_FAILED_ATTEMPTS] = failedAttempts
            prefs[Keys.SESSION_LOCKOUT_UNTIL_MS] = lockoutUntilEpochMs
        }
    }

    /**
     * Completely wipes the active exam session, temporary PIN hash/salt, recovery hash/salt,
     * and rate-limit state so credentials can never be reused across exams.
     */
    suspend fun clearActiveExamSession() {
        dataStore.edit { prefs ->
            prefs[Keys.EXAM_ACTIVE] = false
            prefs.remove(Keys.EXAM_SESSION_ID)
            prefs.remove(Keys.EXAM_CONFIG_JSON)
            prefs.remove(Keys.EXAM_START_MS)
            prefs.remove(Keys.EXAM_END_MS)
            prefs.remove(Keys.SESSION_PIN_HASH)
            prefs.remove(Keys.SESSION_PIN_SALT)
            prefs.remove(Keys.SESSION_RECOVERY_HASH)
            prefs.remove(Keys.SESSION_RECOVERY_SALT)
            prefs.remove(Keys.SESSION_FAILED_ATTEMPTS)
            prefs.remove(Keys.SESSION_LOCKOUT_UNTIL_MS)
        }
    }
}
