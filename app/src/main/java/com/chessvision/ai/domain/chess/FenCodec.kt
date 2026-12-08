package com.chessvision.ai.domain.chess

data class PositionValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

object FenCodec {

    fun encode(board: ChessBoard): String = buildString {
        // 1. Piece placement (rank 8 down to rank 1)
        for (r in 7 downTo 0) {
            var emptyCount = 0
            for (f in 0..7) {
                val piece = board[Square(f, r)]
                if (piece == null) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        append(emptyCount)
                        emptyCount = 0
                    }
                    append(piece.fenChar)
                }
            }
            if (emptyCount > 0) append(emptyCount)
            if (r > 0) append('/')
        }

        // 2. Active color
        append(' ')
        append(board.activeColor.fenChar)

        // 3. Castling availability (sanitized against actual king/rook squares)
        append(' ')
        append(sanitizeCastlingRights(board).toFen())

        // 4. En passant target square
        append(' ')
        append(board.enPassantTarget?.name ?: "-")

        // 5. Halfmove clock
        append(' ')
        append(board.halfmoveClock.coerceAtLeast(0))

        // 6. Fullmove number
        append(' ')
        append(board.fullmoveNumber.coerceAtLeast(1))
    }

    fun decode(fen: String): ChessBoard? {
        val parts = fen.trim().split(Regex("\\s+"))
        if (parts.size < 4 || parts.size > 6) return null

        val ranks = parts[0].split('/')
        if (ranks.size != 8) return null

        val grid = MutableList<Piece?>(64) { null }
        for ((rankIdxFromTop, rankStr) in ranks.withIndex()) {
            val rank = 7 - rankIdxFromTop
            var file = 0
            for (ch in rankStr) {
                if (ch.isDigit()) {
                    val skip = ch - '0'
                    if (skip !in 1..8) return null
                    file += skip
                } else {
                    val piece = Piece.fromFenChar(ch) ?: return null
                    if (file >= 8) return null
                    grid[rank * 8 + file] = piece
                    file++
                }
            }
            if (file != 8) return null
        }

        val activeColor = when (parts[1]) {
            "w" -> PieceColor.WHITE
            "b" -> PieceColor.BLACK
            else -> return null
        }

        val castling = CastlingRights.fromFen(parts[2]) ?: return null

        val enPassant = if (parts[3] == "-") {
            null
        } else {
            val sq = Square.fromName(parts[3]) ?: return null
            if (sq.rank != 2 && sq.rank != 5) return null
            sq
        }

        val halfmove = if (parts.size >= 5) parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null else 0
        val fullmove = if (parts.size >= 6) parts[5].toIntOrNull()?.takeIf { it >= 1 } ?: return null else 1

        return ChessBoard(
            grid = grid,
            activeColor = activeColor,
            castlingRights = castling,
            enPassantTarget = enPassant,
            halfmoveClock = halfmove,
            fullmoveNumber = fullmove
        )
    }

    fun sanitizeCastlingRights(board: ChessBoard): CastlingRights {
        val wKingOk = board[Square(4, 0)] == Piece(PieceColor.WHITE, PieceType.KING)
        val bKingOk = board[Square(4, 7)] == Piece(PieceColor.BLACK, PieceType.KING)
        return CastlingRights(
            whiteKingSide = board.castlingRights.whiteKingSide && wKingOk &&
                board[Square(7, 0)] == Piece(PieceColor.WHITE, PieceType.ROOK),
            whiteQueenSide = board.castlingRights.whiteQueenSide && wKingOk &&
                board[Square(0, 0)] == Piece(PieceColor.WHITE, PieceType.ROOK),
            blackKingSide = board.castlingRights.blackKingSide && bKingOk &&
                board[Square(7, 7)] == Piece(PieceColor.BLACK, PieceType.ROOK),
            blackQueenSide = board.castlingRights.blackQueenSide && bKingOk &&
                board[Square(0, 7)] == Piece(PieceColor.BLACK, PieceType.ROOK)
        )
    }

    fun validate(board: ChessBoard): PositionValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        var whiteKings = 0
        var blackKings = 0
        var whiteKingSq: Square? = null
        var blackKingSq: Square? = null

        for (sq in Square.ALL) {
            val piece = board[sq] ?: continue
            if (piece.type == PieceType.KING) {
                if (piece.color == PieceColor.WHITE) {
                    whiteKings++
                    whiteKingSq = sq
                } else {
                    blackKings++
                    blackKingSq = sq
                }
            }
            if (piece.type == PieceType.PAWN && (sq.rank == 0 || sq.rank == 7)) {
                errors.add("Pawn cannot be placed on rank ${sq.rank + 1} (${sq.name}).")
            }
        }

        if (whiteKings != 1) errors.add("Board must contain exactly 1 White King (found $whiteKings).")
        if (blackKings != 1) errors.add("Board must contain exactly 1 Black King (found $blackKings).")

        if (whiteKingSq != null && blackKingSq != null) {
            val df = kotlin.math.abs(whiteKingSq.file - blackKingSq.file)
            val dr = kotlin.math.abs(whiteKingSq.rank - blackKingSq.rank)
            if (df <= 1 && dr <= 1) {
                errors.add("White and Black Kings cannot occupy adjacent squares (${whiteKingSq.name} and ${blackKingSq.name}).")
            }
        }

        if (errors.isEmpty()) {
            val inactiveColor = board.activeColor.opposite()
            if (MoveGenerator.isInCheck(board, inactiveColor)) {
                errors.add("${inactiveColor.displayName} King cannot be in check while it is ${board.activeColor.displayName}'s turn.")
            }
        }

        val ep = board.enPassantTarget
        if (ep != null) {
            val expectedRank = if (board.activeColor == PieceColor.WHITE) 5 else 2
            if (ep.rank != expectedRank) {
                errors.add("En passant target ${ep.name} is invalid for ${board.activeColor.displayName} to move.")
            } else {
                val pawnSq = Square(ep.file, if (board.activeColor == PieceColor.WHITE) 4 else 3)
                val expectedPawn = Piece(board.activeColor.opposite(), PieceType.PAWN)
                if (board[pawnSq] != expectedPawn) {
                    warnings.add("En passant square ${ep.name} has no opposing pawn on ${pawnSq.name}.")
                }
            }
        }

        val sanitized = sanitizeCastlingRights(board)
        if (sanitized != board.castlingRights) {
            warnings.add("Some castling flags were cleared because the King or Rook is not on its home square.")
        }

        return PositionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }

    fun isValidFen(fen: String): Boolean {
        val board = decode(fen) ?: return false
        return validate(board).isValid
    }
}
