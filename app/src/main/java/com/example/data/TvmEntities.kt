package apps.subhanh.com.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calculation_records")
data class CalculationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mode: String,
    val solvedVariable: String,
    val n: Double,
    val iy: Double,
    val pv: Double,
    val pmt: Double,
    val fv: Double,
    val py: Double,
    val cy: Double,
    val paymentTiming: String,
    val summaryResult: String,
    val detailsText: String,
    val isSaved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
