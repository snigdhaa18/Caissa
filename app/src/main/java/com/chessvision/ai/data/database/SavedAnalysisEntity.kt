package com.chessvision.ai.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_analyses")
data class SavedAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val title: String,
    val fen: String,
    val pgn: String,
    val movesHistoryJson: String,
    val bestMoveSan: String,
    val bestMoveUci: String,
    val bestEvalDisplay: String,
    val bestPvSan: String,
    val secondBestMoveSan: String?,
    val secondBestMoveUci: String?,
    val secondBestEvalDisplay: String?,
    val secondBestPvSan: String?,
    val opponentBestResponseSan: String?,
    val explanationJson: String,
    val analysisDepth: Int,
    val sourceType: String // "CAMERA", "GALLERY", "MANUAL", "TRACKED"
)
