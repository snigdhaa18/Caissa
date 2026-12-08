package com.chessvision.ai.data.models

import com.chessvision.ai.domain.analysis.MoveReasoningReport
import com.chessvision.ai.domain.chess.GameStatus
import kotlinx.serialization.Serializable

enum class AnalysisDepthPreset(val label: String, val depth: Int, val description: String) {
    FAST("Fast", 10, "Quick tactical scan (~0.5s)"),
    BALANCED("Balanced", 15, "Strong club-level depth (~1–2s)"),
    DEEP("Deep", 20, "Master-level Stockfish search (~3–8s)")
}

enum class ExplanationLevel(val label: String, val description: String) {
    BEGINNER("Beginner", "Simple, intuitive chess concepts without heavy jargon"),
    INTERMEDIATE("Intermediate", "Tactical motifs, piece activity, and positional plans"),
    ADVANCED("Advanced", "Deep variations, pawn structure nuances, and strategic trade-offs")
}

enum class BoardTheme(
    val label: String,
    val lightSquareHex: Long,
    val darkSquareHex: Long
) {
    TOURNAMENT_GREEN("Chess.com Green", 0xFFEEEED2, 0xFF769656),
    OBSIDIAN("Silver & Slate", 0xFFF2F2F7, 0xFF636366),
    WALNUT("Classic Maple", 0xFFFFF8EC, 0xFFC89B6E),
    MIDNIGHT_BLUE("Ice & Sky", 0xFFFFFFFF, 0xFF8AB4D8)
}

enum class CameraOrientation(val label: String) {
    AUTO("Auto Detect"),
    WHITE_BOTTOM("White at Bottom"),
    BLACK_BOTTOM("Black at Bottom")
}

@Serializable
data class EngineScore(
    val centipawns: Int? = null,
    val mateIn: Int? = null
) {
    fun toPawnsScore(): Float {
        if (mateIn != null) {
            return if (mateIn > 0) 20f else -20f
        }
        return (centipawns ?: 0) / 100f
    }

    fun formatDisplay(): String {
        if (mateIn != null) {
            return if (mateIn > 0) "M$mateIn" else "-M${kotlin.math.abs(mateIn)}"
        }
        val cp = centipawns ?: 0
        val pawns = cp / 100.0
        val sign = if (cp > 0) "+" else ""
        return "$sign${String.format(java.util.Locale.US, "%.2f", pawns)}"
    }

    fun formatCompact(): String {
        if (mateIn != null) {
            return if (mateIn > 0) "M$mateIn" else "M${kotlin.math.abs(mateIn)}"
        }
        val cp = centipawns ?: 0
        val pawns = cp / 100.0
        val sign = if (cp > 0) "+" else ""
        return "$sign${String.format(java.util.Locale.US, "%.1f", pawns)}"
    }

    /** Normalized [0f, 1f] advantage bar fraction from White's perspective */
    fun toWinBarFraction(): Float {
        if (mateIn != null) return if (mateIn > 0) 0.98f else 0.02f
        val cp = (centipawns ?: 0).coerceIn(-1000, 1000)
        val eval = cp / 100.0
        val prob = 1.0 / (1.0 + Math.exp(-0.4 * eval))
        return prob.toFloat().coerceIn(0.03f, 0.97f)
    }
}

@Serializable
data class OpponentResponsePrediction(
    val opponentMoveUci: String,
    val opponentMoveSan: String,
    val opponentFromSquare: String,
    val opponentToSquare: String,
    val whyOpponentPlaysIt: String,
    val userContinuationUci: String?,
    val userContinuationSan: String?,
    val resultingEval: EngineScore,
    val continuationLineSan: List<String>,
    val alternativeOpponentReplySan: String? = null,
    val alternativeOpponentEval: EngineScore? = null
)

@Serializable
data class CandidateMoveAnalysis(
    val rank: Int, // 1 = Best, 2 = Second Best, 3..N = Additional Lines
    val uci: String,
    val san: String,
    val fromSquare: String,
    val toSquare: String,
    val score: EngineScore,
    val principalVariationUci: List<String>,
    val principalVariationSan: List<String>,
    val depth: Int,
    val reasoning: MoveReasoningReport,
    val opponentPrediction: OpponentResponsePrediction? = null,
    val inferioritySummary: String? = null
)

@Serializable
data class PositionAnalysisResult(
    val fen: String,
    val gameStatus: GameStatus,
    val materialBalanceCp: Int,
    val candidateMoves: List<CandidateMoveAnalysis> = emptyList(),
    val opponentThreatMoves: List<CandidateMoveAnalysis> = emptyList(),
    val engineDurationMs: Long,
    val analysisDepth: Int,
    val requestedMultiPv: Int = 3,
    val timestamp: Long = System.currentTimeMillis()
) {
    val bestMove: CandidateMoveAnalysis?
        get() = candidateMoves.firstOrNull()

    val secondBestMove: CandidateMoveAnalysis?
        get() = candidateMoves.getOrNull(1)
}
