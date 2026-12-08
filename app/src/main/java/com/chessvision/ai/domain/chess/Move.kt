package com.chessvision.ai.domain.chess

import kotlinx.serialization.Serializable

@Serializable
data class Move(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
    val isCastling: Boolean = false,
    val isEnPassant: Boolean = false
) {
    val uci: String
        get() = buildString {
            append(from.name)
            append(to.name)
            if (promotion != null) {
                append(promotion.lowerFenChar)
            }
        }

    companion object {
        fun fromUci(uci: String): Move? {
            val trimmed = uci.trim()
            if (trimmed.length !in 4..5) return null
            val from = Square.fromName(trimmed.substring(0, 2)) ?: return null
            val to = Square.fromName(trimmed.substring(2, 4)) ?: return null
            val promo = if (trimmed.length == 5) {
                PieceType.fromFenChar(trimmed[4])?.takeIf {
                    it == PieceType.QUEEN || it == PieceType.ROOK || it == PieceType.BISHOP || it == PieceType.KNIGHT
                } ?: return null
            } else null
            return Move(from = from, to = to, promotion = promo)
        }
    }
}

@Serializable
data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true
) {
    fun toFen(): String = buildString {
        if (whiteKingSide) append('K')
        if (whiteQueenSide) append('Q')
        if (blackKingSide) append('k')
        if (blackQueenSide) append('q')
    }.ifEmpty { "-" }

    companion object {
        val NONE = CastlingRights(false, false, false, false)
        val ALL = CastlingRights(true, true, true, true)

        fun fromFen(fen: String): CastlingRights? {
            if (fen == "-") return NONE
            if (fen.isEmpty() || fen.length > 4) return null
            var wk = false
            var wq = false
            var bk = false
            var bq = false
            for (ch in fen) {
                when (ch) {
                    'K' -> if (wk) return null else wk = true
                    'Q' -> if (wq) return null else wq = true
                    'k' -> if (bk) return null else bk = true
                    'q' -> if (bq) return null else bq = true
                    else -> return null
                }
            }
            return CastlingRights(wk, wq, bk, bq)
        }
    }
}

enum class GameStatus {
    ONGOING,
    CHECK,
    CHECKMATE,
    STALEMATE,
    DRAW_FIFTY_MOVE,
    DRAW_INSUFFICIENT_MATERIAL
}
