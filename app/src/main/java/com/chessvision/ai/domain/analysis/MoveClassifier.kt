package com.chessvision.ai.domain.analysis

import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import kotlin.math.abs

enum class MoveClassification(
    val label: String,
    val badgeText: String,
    val colorHex: Long
) {
    BRILLIANT("Brilliant", "!!", 0xFF1BA6A6),
    GREAT("Great", "!", 0xFF5C8BB0),
    BEST("Best", "★", 0xFF81B64C),
    BOOK("Book", "📖", 0xFFA88865),
    GOOD("Good", "✓", 0xFF96AF8B),
    INACCURACY("Inaccuracy", "?!", 0xFFF7C631),
    MISTAKE("Mistake", "?", 0xFFE58F2A),
    BLUNDER("Blunder", "??", 0xFFFA412D)
}

data class PlayedMoveReview(
    val moveUci: String,
    val moveSan: String,
    val destinationSquare: Square,
    val classification: MoveClassification,
    val centipawnLoss: Int,
    val playedScoreWhite: EngineScore,
    val bestMoveSan: String,
    val bestScoreWhite: EngineScore,
    val headline: String,
    val whyNotBestExplanation: String,
    val whatMoveAccomplished: String,
    val opponentRefutationSan: String? = null
)

object MoveClassifier {

    private val COMMON_OPENING_BOOK_UCIS = setOf(
        "e2e4", "d2d4", "c2c4", "g1f3", "b1c3", "f1c4", "f1b5", "d2d3", "e2e3",
        "e7e5", "c7c5", "e7e6", "c7c6", "d7d5", "g8f6", "b8c6", "f8c5", "f8e7", "d7d6"
    )

    fun evaluatePlayedMove(
        boardBefore: ChessBoard,
        playedMove: Move,
        analysisBefore: PositionAnalysisResult?,
        analysisAfter: PositionAnalysisResult
    ): PlayedMoveReview {
        val mover = boardBefore.activeColor
        val playedSan = SanCodec.toSan(boardBefore, playedMove)
        val boardAfter = MoveGenerator.applyMoveUnchecked(boardBefore, playedMove)

        // Evaluation of position AFTER playedMove from mover's perspective
        val postWhiteScore = analysisAfter.bestMove?.score ?: when (analysisAfter.gameStatus) {
            com.chessvision.ai.domain.chess.GameStatus.CHECKMATE ->
                if (boardAfter.activeColor == PieceColor.BLACK) EngineScore(mateIn = 1) else EngineScore(mateIn = -1)
            else -> EngineScore(centipawns = 0)
        }
        val postMoverCp = toMoverCentipawns(postWhiteScore, mover)

        val bestBefore = analysisBefore?.bestMove
        val secondBefore = analysisBefore?.secondBestMove
        val bestSan = bestBefore?.san ?: playedSan
        val bestWhiteScore = bestBefore?.score ?: postWhiteScore
        val bestMoverCp = toMoverCentipawns(bestWhiteScore, mover)

        val cpLoss = (bestMoverCp - postMoverCp).coerceAtLeast(0)
        val isTopMove = bestBefore?.uci == playedMove.uci

        // Detect sacrifice for Brilliant criteria
        val isSacrifice = isMaterialSacrifice(boardBefore, boardAfter, playedMove, mover)
        val gapOverSecond = if (bestBefore != null && secondBefore != null) {
            toMoverCentipawns(bestBefore.score, mover) - toMoverCentipawns(secondBefore.score, mover)
        } else 0

        val isBook = boardBefore.fullmoveNumber <= 6 &&
            playedMove.uci in COMMON_OPENING_BOOK_UCIS &&
            cpLoss <= 30 &&
            !MoveGenerator.isInCheck(boardBefore, mover)

        val classification = classify(
            isTopMove = isTopMove,
            cpLoss = cpLoss,
            isSacrifice = isSacrifice,
            postMoverCp = postMoverCp,
            gapOverSecond = gapOverSecond,
            isBook = isBook,
            bestHadForcedMate = bestBefore?.score?.mateIn?.let {
                (mover == PieceColor.WHITE && it > 0) || (mover == PieceColor.BLACK && it < 0)
            } == true,
            postHasForcedMateForMover = (mover == PieceColor.WHITE && (postWhiteScore.mateIn ?: 0) > 0) ||
                (mover == PieceColor.BLACK && (postWhiteScore.mateIn ?: 0) < 0),
            postOpponentHasMate = (mover == PieceColor.WHITE && (postWhiteScore.mateIn ?: 0) < 0) ||
                (mover == PieceColor.BLACK && (postWhiteScore.mateIn ?: 0) > 0)
        )

        val playedReport = ChessReasoningEngine.analyzeMove(
            boardBefore = boardBefore,
            move = playedMove,
            scoreFromMoverPerspective = EngineScore(centipawns = postMoverCp),
            principalVariationUci = analysisAfter.bestMove?.principalVariationUci ?: emptyList(),
            rank = if (isTopMove) 1 else 2
        )

        val refutationSan = analysisAfter.bestMove?.san
        val whatAccomplished = playedReport.allFindings().take(2).joinToString(" ") { "${it.title}: ${it.detail}" }
            .ifBlank { playedReport.whyBestSummary }

        val whyNotBest = buildWhyNotBestExplanation(
            playedSan = playedSan,
            classification = classification,
            cpLoss = cpLoss,
            bestCandidate = bestBefore,
            refutationSan = refutationSan,
            playedScore = postWhiteScore,
            bestScore = bestWhiteScore
        )

        val headline = when (classification) {
            MoveClassification.BRILLIANT -> "$playedSan is Brilliant!! A daring sacrifice with winning compensation."
            MoveClassification.GREAT -> "$playedSan is a Great move! The only move that maintains the advantage."
            MoveClassification.BEST -> "$playedSan is the Best move (${postWhiteScore.formatDisplay()})."
            MoveClassification.BOOK -> "$playedSan is a Book opening move."
            MoveClassification.GOOD -> "$playedSan is a Good move, though $bestSan was slightly stronger."
            MoveClassification.INACCURACY -> "$playedSan is an Inaccuracy — $bestSan was stronger."
            MoveClassification.MISTAKE -> "$playedSan is a Mistake — $bestSan kept a much better position."
            MoveClassification.BLUNDER -> "$playedSan is a Blunder! $bestSan was critical here."
        }

        return PlayedMoveReview(
            moveUci = playedMove.uci,
            moveSan = playedSan,
            destinationSquare = playedMove.to,
            classification = classification,
            centipawnLoss = cpLoss,
            playedScoreWhite = postWhiteScore,
            bestMoveSan = bestSan,
            bestScoreWhite = bestWhiteScore,
            headline = headline,
            whyNotBestExplanation = whyNotBest,
            whatMoveAccomplished = whatAccomplished,
            opponentRefutationSan = if (!isTopMove && cpLoss > 40) refutationSan else null
        )
    }

    fun classify(
        isTopMove: Boolean,
        cpLoss: Int,
        isSacrifice: Boolean,
        postMoverCp: Int,
        gapOverSecond: Int,
        isBook: Boolean,
        bestHadForcedMate: Boolean = false,
        postHasForcedMateForMover: Boolean = false,
        postOpponentHasMate: Boolean = false
    ): MoveClassification {
        if (postOpponentHasMate && !bestHadForcedMate) return MoveClassification.BLUNDER
        if (isBook && !isSacrifice) return MoveClassification.BOOK
        if (isTopMove && isSacrifice && (postMoverCp >= 100 || postHasForcedMateForMover)) {
            return MoveClassification.BRILLIANT
        }
        if (isTopMove && gapOverSecond >= 120) {
            return MoveClassification.GREAT
        }
        if (isTopMove || cpLoss <= 15) {
            return MoveClassification.BEST
        }
        return when {
            cpLoss <= 50 -> MoveClassification.GOOD
            cpLoss <= 120 -> MoveClassification.INACCURACY
            cpLoss <= 299 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
    }

    private fun buildWhyNotBestExplanation(
        playedSan: String,
        classification: MoveClassification,
        cpLoss: Int,
        bestCandidate: CandidateMoveAnalysis?,
        refutationSan: String?,
        playedScore: EngineScore,
        bestScore: EngineScore
    ): String {
        if (classification == MoveClassification.BEST ||
            classification == MoveClassification.GREAT ||
            classification == MoveClassification.BRILLIANT ||
            classification == MoveClassification.BOOK
        ) {
            return bestCandidate?.reasoning?.whyBestSummary
                ?: "$playedSan matches the engine's top evaluation (${playedScore.formatDisplay()})."
        }

        val lossPawns = String.format(java.util.Locale.US, "%.2f", cpLoss / 100.0)
        val bestDesc = bestCandidate?.let {
            "Stockfish preferred ${it.san} (${bestScore.formatDisplay()}) because: ${it.reasoning.whyBestSummary}"
        } ?: "A stronger alternative existed."

        val punishDesc = if (refutationSan != null) {
            " Your opponent can respond with $refutationSan (eval ${playedScore.formatDisplay()})."
        } else ""

        return "$playedSan drops ~$lossPawns pawns compared to the best move.${punishDesc} $bestDesc"
    }

    private fun isMaterialSacrifice(
        before: ChessBoard,
        after: ChessBoard,
        move: Move,
        mover: PieceColor
    ): Boolean {
        val movedPiece = before[move.from] ?: return false
        if (movedPiece.type == PieceType.PAWN || movedPiece.type == PieceType.KING) return false
        val capturedValue = before[move.to]?.type?.valueCp ?: 0
        val enemy = mover.opposite()
        val attackers = MoveGenerator.getAttackers(after, move.to, enemy)
        val defenders = MoveGenerator.getAttackers(after, move.to, mover)
        val attackedByCheaper = attackers.any { it.second.type.valueCp < movedPiece.type.valueCp }
        val undefendedCaptureRisk = attackers.size > defenders.size && movedPiece.type.valueCp > capturedValue + 100
        return (attackedByCheaper && movedPiece.type.valueCp > capturedValue + 100) || undefendedCaptureRisk
    }

    private fun toMoverCentipawns(whiteScore: EngineScore, mover: PieceColor): Int {
        val raw = when {
            whiteScore.mateIn != null -> if (whiteScore.mateIn > 0) 2000 - abs(whiteScore.mateIn) * 10 else -2000 + abs(whiteScore.mateIn) * 10
            else -> whiteScore.centipawns ?: 0
        }
        return if (mover == PieceColor.WHITE) raw else -raw
    }
}
