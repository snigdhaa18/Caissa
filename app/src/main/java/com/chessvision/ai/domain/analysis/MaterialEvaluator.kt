package com.chessvision.ai.domain.analysis

import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType

data class MaterialSummary(
    val whiteCp: Int,
    val blackCp: Int,
    val netWhiteCp: Int
) {
    fun formattedFor(perspective: PieceColor): String {
        val diff = if (perspective == PieceColor.WHITE) netWhiteCp else -netWhiteCp
        return when {
            diff == 0 -> "Equal material"
            diff > 0 -> "+${String.format(java.util.Locale.US, "%.1f", diff / 100.0)} ahead"
            else -> "${String.format(java.util.Locale.US, "%.1f", diff / 100.0)} behind"
        }
    }
}

object MaterialEvaluator {

    fun evaluate(board: ChessBoard): MaterialSummary {
        var white = 0
        var black = 0
        for ((_, piece) in board.allPieces()) {
            if (piece.type == PieceType.KING) continue
            if (piece.color == PieceColor.WHITE) white += piece.type.valueCp
            else black += piece.type.valueCp
        }
        return MaterialSummary(whiteCp = white, blackCp = black, netWhiteCp = white - black)
    }

    fun isEndgame(board: ChessBoard): Boolean {
        val nonKingNonPawn = board.allPieces().count {
            it.second.type != PieceType.KING && it.second.type != PieceType.PAWN
        }
        return nonKingNonPawn <= 6
    }
}
