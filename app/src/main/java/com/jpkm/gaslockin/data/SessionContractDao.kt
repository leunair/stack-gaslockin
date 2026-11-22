package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface SessionContractDao {
    @Insert
    suspend fun insertSession(session: SessionContractEntity): Long

    @Update
    suspend fun updateSession(session: SessionContractEntity)

    @Query("SELECT * FROM sessions WHERE courseId = 1 ORDER BY createdAtMillis DESC, id DESC LIMIT 1")
    suspend fun getLatestSession(): SessionContractEntity?

    @Query("SELECT * FROM sessions WHERE courseId = 1 AND status = 'ACTIVE' ORDER BY createdAtMillis DESC, id DESC LIMIT 1")
    suspend fun getActiveSession(): SessionContractEntity?

    @Query("SELECT * FROM sessions WHERE courseId = 1 ORDER BY createdAtMillis DESC, id DESC LIMIT 20")
    suspend fun getRecentSessions(): List<SessionContractEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): SessionContractEntity?
}
