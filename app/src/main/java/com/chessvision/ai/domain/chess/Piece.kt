package com.chessvision.ai.domain.chess

import kotlinx.serialization.Serializable

@Serializable
enum class PieceColor {
    WHITE,
    BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE

    val fenChar: Char get() = if (this == WHITE) 'w' else 'b'
    val displayName: String get() = if (this == WHITE) "White" else "Black"
}

@Serializable
enum class PieceType(
    val lowerFenChar: Char,
    val sanLetter: String,
    val valueCp: Int,
    val displayName: String
) {
    PAWN('p', "", 100, "Pawn"),
    KNIGHT('n', "N", 320, "Knight"),
    BISHOP('b', "B", 330, "Bishop"),
    ROOK('r', "R", 500, "Rook"),
    QUEEN('q', "Q", 900, "Queen"),
    KING('k', "K", 20000, "King");

    companion object {
        fun fromFenChar(c: Char): PieceType? = entries.find { it.lowerFenChar == c.lowercaseChar() }
    }
}

@Serializable
data class Piece(
    val color: PieceColor,
    val type: PieceType
) {
    val fenChar: Char
        get() = if (color == PieceColor.WHITE) type.lowerFenChar.uppercaseChar() else type.lowerFenChar

    /** Standard key format e.g. "white_rook", "black_king" */
    val notationName: String
        get() = "${color.name.lowercase()}_${type.name.lowercase()}"

    val symbol: String
        get() = when (color) {
            PieceColor.WHITE -> when (type) {
                PieceType.KING -> "♔"
                PieceType.QUEEN -> "♕"
                PieceType.ROOK -> "♖"
                PieceType.BISHOP -> "♗"
                PieceType.KNIGHT -> "♘"
                PieceType.PAWN -> "♙"
            }
            PieceColor.BLACK -> when (type) {
                PieceType.KING -> "♚"
                PieceType.QUEEN -> "♛"
                PieceType.ROOK -> "♜"
                PieceType.BISHOP -> "♝"
                PieceType.KNIGHT -> "♞"
                PieceType.PAWN -> "♟"
            }
        }

    companion object {
        fun fromFenChar(c: Char): Piece? {
            val type = PieceType.fromFenChar(c) ?: return null
            val color = if (c.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            return Piece(color, type)
        }

        fun fromNotationName(name: String): Piece? {
            val parts = name.lowercase().split("_")
            if (parts.size != 2) return null
            val color = PieceColor.entries.find { it.name.lowercase() == parts[0] } ?: return null
            val type = PieceType.entries.find { it.name.lowercase() == parts[1] } ?: return null
            return Piece(color, type)
        }
    }
}
