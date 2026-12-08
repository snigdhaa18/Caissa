package com.chessvision.ai.domain.chess

sealed class PgnParseResult {
    data class Success(
        val startFen: String,
        val headers: Map<String, String>,
        val moves: List<Move>,
        val finalBoard: ChessBoard
    ) : PgnParseResult()

    data class Error(val message: String) : PgnParseResult()
}

object PgnCodec {

    private val HEADER_REGEX = Regex("""^\[\s*([A-Za-z0-9_]+)\s+"((?:\\.|[^"\\])*)"\s*]$""")
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun toPgn(
        startFen: String = ChessBoard.STARTING_FEN,
        uciMoves: List<String>,
        event: String = "ChessVision AI Analysis",
        result: String = "*"
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""[Event "$event"]""")
        if (startFen != ChessBoard.STARTING_FEN) {
            sb.appendLine("""[SetUp "1"]""")
            sb.appendLine("""[FEN "$startFen"]""")
        }
        sb.appendLine("""[Result "$result"]""")
        sb.appendLine()

        var board = FenCodec.decode(startFen) ?: ChessBoard.starting()
        val tokens = mutableListOf<String>()
        for ((idx, uci) in uciMoves.withIndex()) {
            val move = MoveGenerator.findMatchingLegalMove(board, uci) ?: break
            val san = SanCodec.toSan(board, move)
            if (board.activeColor == PieceColor.WHITE) {
                tokens.add("${board.fullmoveNumber}. $san")
            } else if (idx == 0) {
                tokens.add("${board.fullmoveNumber}... $san")
            } else {
                tokens.add(san)
            }
            board = MoveGenerator.applyMoveUnchecked(board, move)
        }
        tokens.add(result)
        sb.append(tokens.joinToString(" "))
        return sb.toString()
    }

    fun parsePgn(pgnText: String, defaultStartFen: String = ChessBoard.STARTING_FEN): PgnParseResult {
        if (pgnText.isBlank()) {
            return PgnParseResult.Error("Paste a PGN game first.")
        }

        val headers = linkedMapOf<String, String>()
        val bodyLines = mutableListOf<String>()
        for (rawLine in pgnText.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val headerMatch = HEADER_REGEX.matchEntire(trimmed)
            if (headerMatch != null) {
                val key = headerMatch.groupValues[1]
                val value = headerMatch.groupValues[2].replace("\\\"", "\"")
                headers[key] = value
            } else if (!trimmed.startsWith(";")) {
                bodyLines.add(rawLine)
            }
        }

        val startFen = headers["FEN"]?.trim()?.takeIf { it.isNotEmpty() } ?: defaultStartFen
        var board = FenCodec.decode(startFen)
            ?: return PgnParseResult.Error("Invalid FEN header in PGN.")

        val bodyText = stripCommentsAndVariations(bodyLines.joinToString("\n"))
        val rawTokens = bodyText.split(Regex("\\s+")).filter { it.isNotBlank() }

        val moves = mutableListOf<Move>()
        for (token in rawTokens) {
            if (token in RESULT_TOKENS) break
            if (token.matches(Regex("""^\$\d+$"""))) continue
            if (token == "e.p.") continue
            if (token.matches(Regex("""^\d+\.+$"""))) continue

            val cleaned = token
                .replace(Regex("""^\d+\.+"""), "")
                .trim()
            if (cleaned.isEmpty() || cleaned in RESULT_TOKENS) continue

            val move = SanCodec.fromSan(board, cleaned)
                ?: return PgnParseResult.Error("Could not understand move \"$cleaned\" in PGN.")
            moves.add(move)
            board = MoveGenerator.applyMoveUnchecked(board, move)
        }

        if (moves.isEmpty() && headers["FEN"] == null) {
            return PgnParseResult.Error("No valid chess moves found in that PGN.")
        }

        return PgnParseResult.Success(
            startFen = startFen,
            headers = headers,
            moves = moves,
            finalBoard = board
        )
    }

    fun parseSanMoves(pgnText: String, initialFen: String = ChessBoard.STARTING_FEN): List<Move> {
        return when (val result = parsePgn(pgnText, defaultStartFen = initialFen)) {
            is PgnParseResult.Success -> result.moves
            is PgnParseResult.Error -> emptyList()
        }
    }

    private fun stripCommentsAndVariations(input: String): String {
        val sb = StringBuilder(input.length)
        var braceDepth = 0
        var parenDepth = 0
        var inLineComment = false
        for (ch in input) {
            if (inLineComment) {
                if (ch == '\n') {
                    inLineComment = false
                    sb.append(' ')
                }
                continue
            }
            if (braceDepth > 0) {
                if (ch == '}') {
                    braceDepth--
                    if (braceDepth == 0) sb.append(' ')
                } else if (ch == '{') {
                    braceDepth++
                }
                continue
            }
            if (parenDepth > 0) {
                when (ch) {
                    '{' -> braceDepth++
                    '(' -> parenDepth++
                    ')' -> {
                        parenDepth--
                        if (parenDepth == 0) sb.append(' ')
                    }
                }
                continue
            }
            when (ch) {
                ';' -> inLineComment = true
                '{' -> braceDepth++
                '(' -> parenDepth++
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
