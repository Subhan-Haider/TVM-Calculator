package apps.subhanh.com.data

import apps.subhanh.com.security.ActiveExamSession
import apps.subhanh.com.security.HashedSecret
import apps.subhanh.com.security.SessionAuthState
import kotlinx.coroutines.flow.Flow

class TvmRepository(
    private val historyDao: CalculationHistoryDao,
    private val settingsStore: SettingsDataStore
) {
    val userSettings: Flow<UserSettings> = settingsStore.userSettingsFlow
    val lastInputs: Flow<LastInputsSnapshot?> = settingsStore.lastInputsFlow
    val activeExamSession: Flow<ActiveExamSession?> = settingsStore.activeExamSessionFlow
    val allHistory: Flow<List<CalculationRecordEntity>> = historyDao.observeAll()
    val savedCalculations: Flow<List<CalculationRecordEntity>> = historyDao.observeSavedOnly()
    val autoHistoryCalculations: Flow<List<CalculationRecordEntity>> = historyDao.observeAutoHistoryOnly()

    fun searchHistory(query: String): Flow<List<CalculationRecordEntity>> =
        if (query.isBlank()) historyDao.observeAll() else historyDao.search(query.trim())

    suspend fun getHistorySnapshot(): List<CalculationRecordEntity> = historyDao.getAllSnapshot()

    suspend fun getSavedSnapshot(): List<CalculationRecordEntity> = historyDao.getSavedSnapshot()

    suspend fun saveCalculation(record: CalculationRecordEntity): Long = historyDao.insert(record)

    suspend fun renameCalculation(id: Long, newTitle: String) =
        historyDao.rename(id, newTitle.trim().take(80))

    suspend fun duplicateCalculation(record: CalculationRecordEntity): Long =
        historyDao.insert(
            record.copy(
                id = 0,
                title = "${record.title} (Copy)".take(80),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

    suspend fun deleteCalculation(id: Long) = historyDao.deleteById(id)

    suspend fun clearAutoHistory() = historyDao.deleteAutoHistory()

    suspend fun clearSavedCalculations() = historyDao.deleteSavedCalculations()

    suspend fun clearAllHistory() = historyDao.deleteAll()

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) =
        settingsStore.updateSettings(transform)

    suspend fun restoreDefaultSettings() = settingsStore.restoreDefaultSettings()

    suspend fun saveLastInputs(snapshot: LastInputsSnapshot) = settingsStore.saveLastInputs(snapshot)

    suspend fun clearLastInputs() = settingsStore.clearLastInputs()

    suspend fun getSessionAuthSnapshot(): SessionAuthState = settingsStore.getSessionAuthSnapshot()

    suspend fun persistActiveExamSession(
        session: ActiveExamSession,
        pinSecret: HashedSecret,
        recoverySecret: HashedSecret
    ) = settingsStore.saveActiveExamSession(session, pinSecret, recoverySecret)

    suspend fun updateSessionRateLimitState(failedAttempts: Int, lockoutUntilEpochMs: Long) =
        settingsStore.updateSessionRateLimitState(failedAttempts, lockoutUntilEpochMs)

    suspend fun clearActiveExamSession() = settingsStore.clearActiveExamSession()
}
