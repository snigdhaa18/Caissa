package com.chessvision.ai.domain.chess

object MoveGenerator {

    private val KNIGHT_OFFSETS = listOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )

    private val KING_OFFSETS = listOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1, 0 to 1,
        1 to -1, 1 to 0, 1 to 1
    )

    private val BISHOP_DIRS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS
    private val PROMOTION_TYPES = listOf(
        PieceType.QUEEN,
        PieceType.ROOK,
        PieceType.BISHOP,
        PieceType.KNIGHT
    )

    fun generateLegalMoves(board: ChessBoard): List<Move> {
        val color = board.activeColor
        val pseudoLegal = generatePseudoLegalMoves(board, color)
        return pseudoLegal.filter { move ->
            val nextBoard = applyMoveUnchecked(board, move)
            !isInCheck(nextBoard, color)
        }
    }

    fun generateLegalMovesFrom(board: ChessBoard, from: Square): List<Move> {
        return generateLegalMoves(board).filter { it.from == from }
    }

    fun isLegalMove(board: ChessBoard, move: Move): Boolean {
        return generateLegalMoves(board).any {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        }
    }

    fun findMatchingLegalMove(board: ChessBoard, uci: String): Move? {
        val parsed = Move.fromUci(uci) ?: return null
        return generateLegalMoves(board).find {
            it.from == parsed.from && it.to == parsed.to && it.promotion == parsed.promotion
        }
    }

    fun applyMove(board: ChessBoard, move: Move): ChessBoard? {
        val legal = generateLegalMoves(board).find {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: return null
        return applyMoveUnchecked(board, legal)
    }

    fun applyMoveUnchecked(board: ChessBoard, move: Move): ChessBoard {
        val movingPiece = board[move.from] ?: return board
        val targetPiece = board[move.to]
        val isCapture = targetPiece != null || move.isEnPassant

        var next = board
            .withPiece(move.from, null)
            .withPiece(move.to, if (move.promotion != null) Piece(movingPiece.color, move.promotion) else movingPiece)

        // En passant capture removes the pawn behind the target square
        if (move.isEnPassant) {
            val capturedRank = if (movingPiece.color == PieceColor.WHITE) move.to.rank - 1 else move.to.rank + 1
            next = next.withPiece(Square(move.to.file, capturedRank), null)
        }

        // Castling also moves the rook
        if (move.isCastling) {
            val rank = move.from.rank
            if (move.to.file == 6) {
                val rook = next[Square(7, rank)]
                next = next.withPiece(Square(7, rank), null).withPiece(Square(5, rank), rook)
            } else if (move.to.file == 2) {
                val rook = next[Square(0, rank)]
                next = next.withPiece(Square(0, rank), null).withPiece(Square(3, rank), rook)
            }
        }

        // Update castling rights
        var cr = board.castlingRights
        if (movingPiece.type == PieceType.KING) {
            cr = if (movingPiece.color == PieceColor.WHITE) {
                cr.copy(whiteKingSide = false, whiteQueenSide = false)
            } else {
                cr.copy(blackKingSide = false, blackQueenSide = false)
            }
        }
        if (move.from == Square(0, 0) || move.to == Square(0, 0)) cr = cr.copy(whiteQueenSide = false)
        if (move.from == Square(7, 0) || move.to == Square(7, 0)) cr = cr.copy(whiteKingSide = false)
        if (move.from == Square(0, 7) || move.to == Square(0, 7)) cr = cr.copy(blackQueenSide = false)
        if (move.from == Square(7, 7) || move.to == Square(7, 7)) cr = cr.copy(blackKingSide = false)

        // Update en passant target
        val newEp = if (movingPiece.type == PieceType.PAWN && kotlin.math.abs(move.to.rank - move.from.rank) == 2) {
            Square(move.from.file, (move.from.rank + move.to.rank) / 2)
        } else {
            null
        }

        val newHalfmove = if (movingPiece.type == PieceType.PAWN || isCapture) 0 else board.halfmoveClock + 1
        val newFullmove = if (board.activeColor == PieceColor.BLACK) board.fullmoveNumber + 1 else board.fullmoveNumber

        return next.copy(
            activeColor = board.activeColor.opposite(),
            castlingRights = cr,
            enPassantTarget = newEp,
            halfmoveClock = newHalfmove,
            fullmoveNumber = newFullmove
        )
    }

    fun isInCheck(board: ChessBoard, color: PieceColor): Boolean {
        val kingSquare = board.findKing(color) ?: return false
        return isSquareAttacked(board, kingSquare, color.opposite())
    }

    fun isSquareAttacked(board: ChessBoard, target: Square, byColor: PieceColor): Boolean {
        return getAttackers(board, target, byColor).isNotEmpty()
    }

    fun getAttackers(board: ChessBoard, target: Square, byColor: PieceColor): List<Pair<Square, Piece>> {
        val attackers = mutableListOf<Pair<Square, Piece>>()

        // Pawns
        val pawnDir = if (byColor == PieceColor.WHITE) -1 else 1
        for (df in listOf(-1, 1)) {
            val sq = target.offset(df, pawnDir)
            if (sq != null) {
                val p = board[sq]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) {
                    attackers.add(sq to p)
                }
            }
        }

        // Knights
        for ((df, dr) in KNIGHT_OFFSETS) {
            val sq = target.offset(df, dr) ?: continue
            val p = board[sq]
            if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) {
                attackers.add(sq to p)
            }
        }

        // Kings
        for ((df, dr) in KING_OFFSETS) {
            val sq = target.offset(df, dr) ?: continue
            val p = board[sq]
            if (p != null && p.color == byColor && p.type == PieceType.KING) {
                attackers.add(sq to p)
            }
        }

        // Diagonal rays (Bishop / Queen)
        for ((df, dr) in BISHOP_DIRS) {
            var curr = target.offset(df, dr)
            while (curr != null) {
                val p = board[curr]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        attackers.add(curr to p)
                    }
                    break
                }
                curr = curr.offset(df, dr)
            }
        }

        // Orthogonal rays (Rook / Queen)
        for ((df, dr) in ROOK_DIRS) {
            var curr = target.offset(df, dr)
            while (curr != null) {
                val p = board[curr]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        attackers.add(curr to p)
                    }
                    break
                }
                curr = curr.offset(df, dr)
            }
        }

        return attackers
    }

    fun getGameStatus(board: ChessBoard): GameStatus {
        val legal = generateLegalMoves(board)
        val inCheck = isInCheck(board, board.activeColor)
        if (legal.isEmpty()) {
            return if (inCheck) GameStatus.CHECKMATE else GameStatus.STALEMATE
        }
        if (board.halfmoveClock >= 100) {
            return GameStatus.DRAW_FIFTY_MOVE
        }
        if (isInsufficientMaterial(board)) {
            return GameStatus.DRAW_INSUFFICIENT_MATERIAL
        }
        return if (inCheck) GameStatus.CHECK else GameStatus.ONGOING
    }

    fun isInsufficientMaterial(board: ChessBoard): Boolean {
        val pieces = board.allPieces().filter { it.second.type != PieceType.KING }
        if (pieces.isEmpty()) return true // K vs K
        if (pieces.size == 1) {
            val type = pieces[0].second.type
            return type == PieceType.KNIGHT || type == PieceType.BISHOP
        }
        if (pieces.size == 2) {
            val (sq1, p1) = pieces[0]
            val (sq2, p2) = pieces[1]
            if (p1.type == PieceType.BISHOP && p2.type == PieceType.BISHOP &&
                sq1.isLightSquare == sq2.isLightSquare
            ) {
                return true
            }
        }
        return false
    }

    private fun generatePseudoLegalMoves(board: ChessBoard, color: PieceColor): List<Move> {
        val moves = mutableListOf<Move>()
        for ((sq, piece) in board.piecesOf(color)) {
            when (piece.type) {
                PieceType.PAWN -> addPawnMoves(board, sq, color, moves)
                PieceType.KNIGHT -> addJumpMoves(board, sq, color, KNIGHT_OFFSETS, moves)
                PieceType.BISHOP -> addRayMoves(board, sq, color, BISHOP_DIRS, moves)
                PieceType.ROOK -> addRayMoves(board, sq, color, ROOK_DIRS, moves)
                PieceType.QUEEN -> addRayMoves(board, sq, color, QUEEN_DIRS, moves)
                PieceType.KING -> {
                    addJumpMoves(board, sq, color, KING_OFFSETS, moves)
                    addCastlingMoves(board, sq, color, moves)
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(board: ChessBoard, sq: Square, color: PieceColor, out: MutableList<Move>) {
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val startRank = if (color == PieceColor.WHITE) 1 else 6
        val promoRank = if (color == PieceColor.WHITE) 7 else 0

        val oneStep = sq.offset(0, dir)
        if (oneStep != null && board[oneStep] == null) {
            if (oneStep.rank == promoRank) {
                PROMOTION_TYPES.forEach { promo -> out.add(Move(sq, oneStep, promotion = promo)) }
            } else {
                out.add(Move(sq, oneStep))
                if (sq.rank == startRank) {
                    val twoStep = sq.offset(0, dir * 2)
                    if (twoStep != null && board[twoStep] == null) {
                        out.add(Move(sq, twoStep))
                    }
                }
            }
        }

        // Captures and En Passant
        for (df in listOf(-1, 1)) {
            val diag = sq.offset(df, dir) ?: continue
            val target = board[diag]
            if (target != null && target.color != color) {
                if (diag.rank == promoRank) {
                    PROMOTION_TYPES.forEach { promo -> out.add(Move(sq, diag, promotion = promo)) }
                } else {
                    out.add(Move(sq, diag))
                }
            } else if (board.enPassantTarget == diag) {
                val adjacentSq = sq.offset(df, 0)
                val adjacentPiece = adjacentSq?.let { board[it] }
                if (adjacentPiece != null && adjacentPiece.color != color && adjacentPiece.type == PieceType.PAWN) {
                    out.add(Move(sq, diag, isEnPassant = true))
                }
            }
        }
    }

    private fun addJumpMoves(
        board: ChessBoard,
        sq: Square,
        color: PieceColor,
        offsets: List<Pair<Int, Int>>,
        out: MutableList<Move>
    ) {
        for ((df, dr) in offsets) {
            val dest = sq.offset(df, dr) ?: continue
            val target = board[dest]
            if (target == null || target.color != color) {
                out.add(Move(sq, dest))
            }
        }
    }

    private fun addRayMoves(
        board: ChessBoard,
        sq: Square,
        color: PieceColor,
        dirs: List<Pair<Int, Int>>,
        out: MutableList<Move>
    ) {
        for ((df, dr) in dirs) {
            var curr = sq.offset(df, dr)
            while (curr != null) {
                val target = board[curr]
                if (target == null) {
                    out.add(Move(sq, curr))
                } else {
                    if (target.color != color) {
                        out.add(Move(sq, curr))
                    }
                    break
                }
                curr = curr.offset(df, dr)
            }
        }
    }

    private fun addCastlingMoves(board: ChessBoard, kingSq: Square, color: PieceColor, out: MutableList<Move>) {
        val homeRank = if (color == PieceColor.WHITE) 0 else 7
        if (kingSq != Square(4, homeRank)) return
        val enemy = color.opposite()
        if (isSquareAttacked(board, kingSq, enemy)) return

        val canKingSide = if (color == PieceColor.WHITE) board.castlingRights.whiteKingSide else board.castlingRights.blackKingSide
        if (canKingSide) {
            val fSq = Square(5, homeRank)
            val gSq = Square(6, homeRank)
            val hSq = Square(7, homeRank)
            val rook = board[hSq]
            if (rook == Piece(color, PieceType.ROOK) &&
                board[fSq] == null && board[gSq] == null &&
                !isSquareAttacked(board, fSq, enemy) &&
                !isSquareAttacked(board, gSq, enemy)
            ) {
                out.add(Move(kingSq, gSq, isCastling = true))
            }
        }

        val canQueenSide = if (color == PieceColor.WHITE) board.castlingRights.whiteQueenSide else board.castlingRights.blackQueenSide
        if (canQueenSide) {
            val dSq = Square(3, homeRank)
            val cSq = Square(2, homeRank)
            val bSq = Square(1, homeRank)
            val aSq = Square(0, homeRank)
            val rook = board[aSq]
            if (rook == Piece(color, PieceType.ROOK) &&
                board[dSq] == null && board[cSq] == null && board[bSq] == null &&
                !isSquareAttacked(board, dSq, enemy) &&
                !isSquareAttacked(board, cSq, enemy)
            ) {
                out.add(Move(kingSq, cSq, isCastling = true))
            }
        }
    }
}
