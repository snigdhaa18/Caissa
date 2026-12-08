package com.chessvision.ai.domain.chess

object SanCodec {

    fun toSan(board: ChessBoard, move: Move): String {
        val legalMoves = MoveGenerator.generateLegalMoves(board)
        val matchedMove = legalMoves.find {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: move

        val piece = board[matchedMove.from] ?: return matchedMove.uci
        val nextBoard = MoveGenerator.applyMoveUnchecked(board, matchedMove)
        val status = MoveGenerator.getGameStatus(nextBoard)
        val checkSuffix = when (status) {
            GameStatus.CHECKMATE -> "#"
            GameStatus.CHECK -> "+"
            else -> ""
        }

        if (matchedMove.isCastling || (piece.type == PieceType.KING && kotlin.math.abs(matchedMove.to.file - matchedMove.from.file) == 2)) {
            val base = if (matchedMove.to.file == 6) "O-O" else "O-O-O"
            return "$base$checkSuffix"
        }

        val isCapture = board[matchedMove.to] != null || matchedMove.isEnPassant
        val sb = StringBuilder()

        if (piece.type == PieceType.PAWN) {
            if (isCapture) {
                sb.append(matchedMove.from.fileChar)
                sb.append('x')
            }
            sb.append(matchedMove.to.name)
            if (matchedMove.promotion != null) {
                sb.append('=')
                sb.append(matchedMove.promotion.sanLetter)
            }
        } else {
            sb.append(piece.type.sanLetter)
            val others = legalMoves.filter { candidate ->
                candidate.to == matchedMove.to &&
                    candidate.from != matchedMove.from &&
                    board[candidate.from] == piece
            }
            if (others.isNotEmpty()) {
                val sameFile = others.any { it.from.file == matchedMove.from.file }
                val sameRank = others.any { it.from.rank == matchedMove.from.rank }
                when {
                    !sameFile -> sb.append(matchedMove.from.fileChar)
                    !sameRank -> sb.append(matchedMove.from.rankChar)
                    else -> sb.append(matchedMove.from.name)
                }
            }
            if (isCapture) sb.append('x')
            sb.append(matchedMove.to.name)
        }

        sb.append(checkSuffix)
        return sb.toString()
    }

    fun uciLineToSan(board: ChessBoard, uciMoves: List<String>, maxPlies: Int = 8): List<String> {
        val result = mutableListOf<String>()
        var current = board
        for (uci in uciMoves.take(maxPlies)) {
            val move = MoveGenerator.findMatchingLegalMove(current, uci) ?: break
            result.add(toSan(current, move))
            current = MoveGenerator.applyMoveUnchecked(current, move)
        }
        return result
    }

    fun fromSan(board: ChessBoard, san: String): Move? {
        var normalized = san.trim()
            .replace("+", "")
            .replace("#", "")
            .replace(Regex("[!?]+$"), "")
        if (normalized == "0-0-0") normalized = "O-O-O"
        else if (normalized == "0-0") normalized = "O-O"
        val legal = MoveGenerator.generateLegalMoves(board)
        return legal.find { move ->
            val moveSan = toSan(board, move).replace("+", "").replace("#", "")
            moveSan == normalized
        }
    }
}
