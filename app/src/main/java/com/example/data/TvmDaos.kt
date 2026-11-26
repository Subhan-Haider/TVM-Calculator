package apps.subhanh.com.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CalculationHistoryDao {
    @Query("SELECT * FROM calculation_records ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CalculationRecordEntity>>

    @Query("SELECT * FROM calculation_records WHERE isSaved = 1 ORDER BY updatedAt DESC")
    fun observeSavedOnly(): Flow<List<CalculationRecordEntity>>

    @Query("SELECT * FROM calculation_records WHERE isSaved = 0 ORDER BY updatedAt DESC")
    fun observeAutoHistoryOnly(): Flow<List<CalculationRecordEntity>>

    @Query("SELECT * FROM calculation_records WHERE title LIKE '%' || :query || '%' OR summaryResult LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun search(query: String): Flow<List<CalculationRecordEntity>>

    @Query("SELECT * FROM calculation_records ORDER BY updatedAt DESC")
    suspend fun getAllSnapshot(): List<CalculationRecordEntity>

    @Query("SELECT * FROM calculation_records WHERE isSaved = 1 ORDER BY updatedAt DESC")
    suspend fun getSavedSnapshot(): List<CalculationRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CalculationRecordEntity): Long

    @Query("UPDATE calculation_records SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM calculation_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM calculation_records WHERE isSaved = 0")
    suspend fun deleteAutoHistory()

    @Query("DELETE FROM calculation_records WHERE isSaved = 1")
    suspend fun deleteSavedCalculations()

    @Query("DELETE FROM calculation_records")
    suspend fun deleteAll()
}
