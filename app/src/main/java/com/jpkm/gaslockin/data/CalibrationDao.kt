package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CalibrationDao {
    @Query(
        "SELECT * FROM calibration_records WHERE courseId = 1 AND runId = :runId ORDER BY createdAtMillis DESC LIMIT 1"
    )
    suspend fun getByRunId(runId: String): CalibrationRecordEntity?

    @Query(
        "SELECT * FROM calibration_records WHERE courseId = 1 ORDER BY createdAtMillis DESC, id DESC LIMIT 1"
    )
    suspend fun getLatest(): CalibrationRecordEntity?

    @Query(
        "SELECT * FROM calibration_records WHERE courseId = 1 ORDER BY createdAtMillis DESC, id DESC LIMIT 1"
    )
    fun observeLatest(): Flow<CalibrationRecordEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CalibrationRecordEntity): Long
}
