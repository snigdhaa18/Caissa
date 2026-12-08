package com.chessvision.ai.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedAnalysisDao {

    @Query("SELECT * FROM saved_analyses ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedAnalysisEntity>>

    @Query("SELECT * FROM saved_analyses ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SavedAnalysisEntity>>

    @Query("SELECT * FROM saved_analyses WHERE id = :id")
    suspend fun getById(id: Long): SavedAnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedAnalysisEntity): Long

    @Query("DELETE FROM saved_analyses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_analyses")
    suspend fun deleteAll()
}
