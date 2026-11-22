package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgeMapDao {
    @Query("SELECT * FROM knowledge_map_entries WHERE courseId = 1 ORDER BY unitId ASC")
    fun observeAll(): Flow<List<KnowledgeMapEntryEntity>>

    @Query("SELECT * FROM knowledge_map_entries WHERE courseId = 1 ORDER BY unitId ASC")
    suspend fun getAllSnapshot(): List<KnowledgeMapEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: KnowledgeMapEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<KnowledgeMapEntryEntity>)

    @Query("DELETE FROM knowledge_map_entries WHERE courseId = 1")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entries: List<KnowledgeMapEntryEntity>) {
        deleteAll()
        if (entries.isNotEmpty()) {
            upsertAll(entries)
        }
    }
}
