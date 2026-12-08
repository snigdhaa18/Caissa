package com.chessvision.ai.domain.chess

/**
 * Immutable representation of a complete chess position.
 */
data class ChessBoard(
    private val grid: List<Piece?>,
    val activeColor: PieceColor = PieceColor.WHITE,
    val castlingRights: CastlingRights = CastlingRights.ALL,
    val enPassantTarget: Square? = null,
    val halfmoveClock: Int = 0,
    val fullmoveNumber: Int = 1
) {
    init {
        require(grid.size == 64) { "Grid must have exactly 64 squares" }
    }

    operator fun get(square: Square): Piece? = grid[square.index]

    operator fun get(squareName: String): Piece? {
        val sq = Square.fromName(squareName) ?: return null
        return grid[sq.index]
    }

    fun withPiece(square: Square, piece: Piece?): ChessBoard {
        val mutable = grid.toMutableList()
        mutable[square.index] = piece
        return copy(grid = mutable)
    }

    fun findKing(color: PieceColor): Square? {
        for (i in 0..63) {
            val p = grid[i]
            if (p != null && p.color == color && p.type == PieceType.KING) {
                return Square.fromIndex(i)
            }
        }
        return null
    }

    fun piecesOf(color: PieceColor): List<Pair<Square, Piece>> = buildList {
        for (i in 0..63) {
            val p = grid[i]
            if (p != null && p.color == color) {
                add(Square.fromIndex(i) to p)
            }
        }
    }

    fun allPieces(): List<Pair<Square, Piece>> = buildList {
        for (i in 0..63) {
            val p = grid[i]
            if (p != null) add(Square.fromIndex(i) to p)
        }
    }

    /**
     * Standard notation map: {"a1": "white_rook", "e1": "white_king", ...}
     */
    fun toSquareNotationMap(): Map<String, String> = buildMap {
        for (i in 0..63) {
            val p = grid[i]
            if (p != null) {
                put(Square.fromIndex(i).name, p.notationName)
            }
        }
    }

    fun toAscii(): String = buildString {
        for (r in 7 downTo 0) {
            append("${r + 1} ")
            for (f in 0..7) {
                val p = grid[r * 8 + f]
                append(p?.fenChar ?: '.')
                append(' ')
            }
            append('\n')
        }
        append("  a b c d e f g h")
    }

    companion object {
        const val STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun empty(): ChessBoard = ChessBoard(
            grid = List(64) { null },
            activeColor = PieceColor.WHITE,
            castlingRights = CastlingRights.NONE,
            enPassantTarget = null,
            halfmoveClock = 0,
            fullmoveNumber = 1
        )

        fun starting(): ChessBoard = FenCodec.decode(STARTING_FEN)
            ?: error("Built-in starting FEN is invalid")

        fun fromSquareMap(
            pieces: Map<Square, Piece>,
            activeColor: PieceColor = PieceColor.WHITE,
            castlingRights: CastlingRights = CastlingRights.NONE,
            enPassantTarget: Square? = null,
            halfmoveClock: Int = 0,
            fullmoveNumber: Int = 1
        ): ChessBoard {
            val list = MutableList<Piece?>(64) { null }
            pieces.forEach { (sq, piece) -> list[sq.index] = piece }
            return ChessBoard(
                grid = list,
                activeColor = activeColor,
                castlingRights = castlingRights,
                enPassantTarget = enPassantTarget,
                halfmoveClock = halfmoveClock,
                fullmoveNumber = fullmoveNumber
            )
        }
    }
}
