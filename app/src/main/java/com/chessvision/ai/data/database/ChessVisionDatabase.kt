package com.chessvision.ai.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedAnalysisEntity::class, TutorMessageEntity::class],
    version = 1,
    exportSchema = true
)
abstract class ChessVisionDatabase : RoomDatabase() {
    abstract fun savedAnalysisDao(): SavedAnalysisDao
    abstract fun tutorMessageDao(): TutorMessageDao

    companion object {
        @Volatile
        private var INSTANCE: ChessVisionDatabase? = null

        fun getInstance(context: Context): ChessVisionDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChessVisionDatabase::class.java,
                    "chessvision_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
