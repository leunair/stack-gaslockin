package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface UnitDao {
    @Query("SELECT * FROM units WHERE courseId = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE courseId = 1 ORDER BY sortOrder ASC, id ASC")
    suspend fun getUnitsSnapshot(): List<UnitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnit(unit: UnitEntity): Long

    @Insert
    suspend fun insertAll(units: List<UnitEntity>)

    @Query("DELETE FROM units WHERE id = :unitId")
    suspend fun deleteUnitById(unitId: Long)

    @Query("DELETE FROM units WHERE courseId = 1")
    suspend fun deleteAllForCourse()

    @Query("UPDATE units SET isConfirmed = :confirmed WHERE courseId = 1")
    suspend fun setAllConfirmed(confirmed: Boolean)

    @Transaction
    suspend fun replaceAllUnits(units: List<UnitEntity>) {
        deleteAllForCourse()
        if (units.isNotEmpty()) {
            insertAll(units)
        }
    }
}
