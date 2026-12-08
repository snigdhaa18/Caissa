package com.chessvision.ai.engine.uci

import com.chessvision.ai.data.models.EngineScore

data class UciInfoLine(
    val depth: Int,
    val multiPvIndex: Int,
    val score: EngineScore,
    val pvMovesUci: List<String>,
    val nodes: Long = 0L,
    val nps: Long = 0L
)

data class UciAnalysisResult(
    val fen: String,
    val targetDepth: Int,
    val lines: Map<Int, UciInfoLine>, // 1 -> best, 2 -> second best
    val bestMoveUci: String?,
    val ponderMoveUci: String?,
    val durationMs: Long
)
