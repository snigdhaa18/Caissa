package com.chessvision.ai.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TutorMessageDao {

    @Query("SELECT * FROM tutor_messages WHERE sessionFen = :fen ORDER BY timestamp ASC")
    fun observeForFen(fen: String): Flow<List<TutorMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: TutorMessageEntity)

    @Query("DELETE FROM tutor_messages WHERE sessionFen = :fen")
    suspend fun clearForFen(fen: String)

    @Query("DELETE FROM tutor_messages")
    suspend fun deleteAll()
}
