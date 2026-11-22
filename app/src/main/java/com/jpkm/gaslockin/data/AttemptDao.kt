package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AttemptDao {
    @Query("SELECT * FROM attempts WHERE courseId = 1 AND runId = :runId ORDER BY orderIndex ASC, id ASC")
    fun observeAttemptsByRun(runId: String): Flow<List<AttemptEntity>>

    @Query("SELECT * FROM attempts WHERE courseId = 1 AND runId = :runId ORDER BY orderIndex ASC, id ASC")
    suspend fun getAttemptsByRunSnapshot(runId: String): List<AttemptEntity>

    @Query("SELECT runId FROM attempts WHERE courseId = 1 AND kind = :kind ORDER BY createdAtMillis DESC, id DESC LIMIT 1")
    suspend fun getLatestRunId(kind: String): String?

    @Query("SELECT * FROM attempts WHERE courseId = 1 AND unitId = :unitId AND status = 'GRADED' ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getGradedAttemptsForUnit(unitId: Long): List<AttemptEntity>

    @Insert
    suspend fun insertAttempt(attempt: AttemptEntity): Long

    @Insert
    suspend fun insertAll(attempts: List<AttemptEntity>): List<Long>

    @Update
    suspend fun updateAttempt(attempt: AttemptEntity)

    @Update
    suspend fun updateAttempts(attempts: List<AttemptEntity>)

    @Query("DELETE FROM attempts WHERE courseId = 1 AND runId = :runId")
    suspend fun deleteAttemptsByRun(runId: String)
}
