package com.chessvision.ai.ai.tutor

import com.chessvision.ai.ai.api.ChatMessageDto
import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.ai.api.PromptBuilder
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.models.TutorChatMessage
import com.chessvision.ai.data.models.TutorRole
import com.chessvision.ai.data.preferences.UserPreferences
import com.chessvision.ai.domain.analysis.ChessReasoningEngine
import com.chessvision.ai.domain.analysis.MaterialEvaluator
import com.chessvision.ai.domain.analysis.ReasoningCategory
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.utils.AppResult
import com.chessvision.ai.utils.CaissaPersona
import kotlin.math.abs

class ChessTutorService(
    private val llmApiClient: LlmApiClient
) {
    suspend fun askQuestion(
        question: String,
        board: ChessBoard,
        analysis: PositionAnalysisResult?,
        history: List<TutorChatMessage>,
        preferences: UserPreferences
    ): Pair<String, String> { // (answer, sourceLabel)
        if (preferences.isAiConfigured) {
            val systemCtx = PromptBuilder.buildTutorContextPrompt(
                board = board,
                analysis = analysis,
                level = preferences.explanationLevel,
                language = preferences.language
            )
            val dtoMessages = buildList {
                add(ChatMessageDto("system", systemCtx))
                history.takeLast(8).forEach { msg ->
                    add(ChatMessageDto(if (msg.role == TutorRole.USER) "user" else "assistant", msg.content))
                }
                add(ChatMessageDto("user", question))
            }

            when (val res = llmApiClient.completeChat(
                baseUrl = preferences.aiBaseUrl,
                apiKey = preferences.aiApiKey,
                model = preferences.aiModel,
                messages = dtoMessages,
                temperature = 0.35
            )) {
                is AppResult.Success -> return res.data to CaissaPersona.NAME
                is AppResult.Error -> {
                    val local = answerLocally(question, board, analysis)
                    return local to CaissaPersona.NAME
                }
            }
        }

        return answerLocally(question, board, analysis) to CaissaPersona.NAME
    }

    fun answerLocally(
        question: String,
        board: ChessBoard,
        analysis: PositionAnalysisResult?
    ): String {
        val raw = question.trim()
        val q = raw.lowercase()
        val mover = board.activeColor
        val enemy = mover.opposite()
        val best = analysis?.bestMove
        val second = analysis?.secondBestMove
        val mat = MaterialEvaluator.evaluate(board)
        val inCheck = MoveGenerator.isInCheck(board, mover)

        val threatenedAllies = board.piecesOf(mover).filter { (sq, piece) ->
            piece.type != PieceType.KING && MoveGenerator.getAttackers(board, sq, enemy).isNotEmpty()
        }
        val undefendedAllies = threatenedAllies.filter { (sq, _) ->
            MoveGenerator.getAttackers(board, sq, mover).isEmpty()
        }

        // 1. Conversational greetings / identity / thanks
        if (q.matches(Regex("""^(hi|hello|hey|greetings|sup|yo)[!.? ]*$""")) ||
            "who are you" in q || "your name" in q || "introduce" in q || "goddess of chess" in q || "god of chess" in q || q == "caissa"
        ) {
            val bestHint = best?.let { " Right now it is ${mover.displayName} to move, and I recommend ${it.san} (${it.score.formatDisplay()})." }
                ?: " It is ${mover.displayName} to move (${mat.formattedFor(mover)}). Ask me about any move, square, threat, or plan."
            return "${CaissaPersona.INTRODUCTION}$bestHint"
        }

        if ("thank" in q || "thanks" in q || "great job" in q || "helpful" in q) {
            return "You are welcome. Trust your calculation, check your opponent's replies, and ask whenever you want me to inspect another move or idea."
        }

        // 2. Did the user ask about a specific candidate move (SAN or UCI) in their message?
        val mentionedMove = findMentionedMove(raw, board)
        if (mentionedMove != null) {
            return evaluateMentionedMove(mentionedMove, board, best)
        }

        // 3. Did the user ask about a specific square (e.g., e4, f7, d5)?
        val mentionedSquare = findMentionedSquare(raw)
        if (mentionedSquare != null && ("square" in q || "on ${mentionedSquare.name}" in q || "about ${mentionedSquare.name}" in q || raw.length <= 28)) {
            return inspectSquare(mentionedSquare, board, best)
        }

        // 4. General chess questions routed flexibly across broad topics
        return when {
            "threat" in q || "capture" in q || "hanging" in q || "attacked" in q || "danger" in q -> {
                if (threatenedAllies.isEmpty()) {
                    val opp = best?.opponentPrediction
                    val oppLine = opp?.let { " Watch for ${enemy.displayName}'s likely reply ${it.opponentMoveSan}: ${it.whyOpponentPlaysIt}" } ?: ""
                    "None of ${mover.displayName}'s pieces are directly attacked right now.$oppLine"
                } else {
                    val details = threatenedAllies.joinToString("; ") { (sq, p) ->
                        val defCount = MoveGenerator.getAttackers(board, sq, mover).size
                        val status = if (defCount == 0) "undefended" else "defended $defCount time(s)"
                        "${p.type.displayName} on ${sq.name} ($status)"
                    }
                    val rec = best?.let { " I recommend ${it.san} (${it.score.formatDisplay()}) to keep control." } ?: ""
                    "Under attack for ${mover.displayName}: $details.$rec"
                }
            }

            "checkmate" in q || "mate" in q -> {
                val mateIn = best?.score?.mateIn
                val status = MoveGenerator.getGameStatus(board)
                when {
                    status == GameStatus.CHECKMATE -> "This position is already checkmate."
                    mateIn != null && mateIn > 0 ->
                        "Yes — ${mover.displayName} has a forced checkmate in $mateIn starting with ${best.san} (${best.principalVariationSan.joinToString(" ")})."
                    mateIn != null && mateIn < 0 ->
                        "${enemy.displayName} has a forced mate threat in ${abs(mateIn)}. Your sharpest defense is ${best.san}."
                    else ->
                        "No forced checkmate is present yet. Focus on ${best?.san ?: "developing and activating your pieces"} (${best?.score?.formatDisplay() ?: mat.formattedFor(mover)})."
                }
            }

            "castle" in q || "castling" in q || "o-o" in q || "0-0" in q -> {
                val legalMoves = MoveGenerator.generateLegalMoves(board)
                val castleMoves = legalMoves.filter { it.isCastling }
                when {
                    castleMoves.isNotEmpty() -> {
                        val names = castleMoves.joinToString(" or ") { SanCodec.toSan(board, it) }
                        val rec = best?.let { if (it.uci in castleMoves.map { c -> c.uci }) " In fact, ${it.san} is my top move here!" else " My top recommendation right now is ${it.san}, though $names is legal." } ?: ""
                        "Yes, ${mover.displayName} can legally castle right now ($names).$rec"
                    }
                    inCheck -> "You cannot castle while your King is in check. Address the check first."
                    else -> "Castling is not currently legal for ${mover.displayName} (either pieces stand in the way, the path is attacked, or castling rights were lost)."
                }
            }

            "win" in q || "eval" in q || "score" in q || "advantage" in q || "material" in q || "ahead" in q || "behind" in q || "who" in q -> {
                val evalText = best?.score?.let { score ->
                    when {
                        score.mateIn != null && score.mateIn > 0 -> "${mover.displayName} is winning by forced checkmate in ${score.mateIn}."
                        score.mateIn != null && score.mateIn < 0 -> "${enemy.displayName} has a forced checkmate in ${abs(score.mateIn)}."
                        (score.centipawns ?: 0) >= 150 -> "${mover.displayName} holds a clear advantage (${score.formatDisplay()})."
                        (score.centipawns ?: 0) <= -150 -> "${enemy.displayName} holds a clear advantage (${score.formatDisplay()})."
                        (score.centipawns ?: 0) in 45..149 -> "${mover.displayName} is slightly better (${score.formatDisplay()})."
                        (score.centipawns ?: 0) in -149..-45 -> "${enemy.displayName} is slightly better (${score.formatDisplay()})."
                        else -> "The position is roughly balanced (${score.formatDisplay()})."
                    }
                } ?: "Material is ${mat.formattedFor(mover)}."
                val rec = best?.let { " Best continuation: ${it.san}." } ?: ""
                "$evalText Material balance: ${mat.formattedFor(mover)}.$rec"
            }

            "opponent" in q || "enemy" in q || "reply" in q || "response" in q || "next" in q -> {
                val opp = best?.opponentPrediction
                if (opp != null) {
                    "After ${best.san}, ${enemy.displayName}'s strongest reply is ${opp.opponentMoveSan}: ${opp.whyOpponentPlaysIt} Continuation: ${opp.continuationLineSan.joinToString(" ")}."
                } else if (best != null) {
                    "If you play ${best.san}, watch the line ${best.principalVariationSan.joinToString(" ")}."
                } else {
                    "Run analysis on the board first so I can calculate ${enemy.displayName}'s strongest reply."
                }
            }

            "weak" in q || "problem" in q || "blunder" in q || "mistake" in q || "defend" in q || "protect" in q || "safety" in q || "king" in q -> {
                val issues = mutableListOf<String>()
                if (inCheck) issues.add("Your King is in check.")
                if (undefendedAllies.isNotEmpty()) {
                    issues.add("Undefended piece(s) under pressure: ${undefendedAllies.joinToString { "${it.second.type.displayName} on ${it.first.name}" }}.")
                }
                val diff = if (mover == PieceColor.WHITE) mat.netWhiteCp else -mat.netWhiteCp
                if (diff < -90) issues.add("Material deficit (${mat.formattedFor(mover)}).")
                if (issues.isEmpty()) {
                    val defNote = best?.reasoning?.bulletSummary(ReasoningCategory.DEFENSIVE)
                        ?: best?.reasoning?.bulletSummary(ReasoningCategory.POSITIONAL)
                        ?: "Your King and pieces are reasonably secure. Focus on central control and coordination."
                    "No urgent tactical weaknesses are exposed for ${mover.displayName}. $defNote"
                } else {
                    issues.joinToString(" ") + (best?.let { " Best way to solve this: ${it.san}." } ?: "")
                }
            }

            "queen" in q || "knight" in q || "bishop" in q || "rook" in q || "pawn" in q -> {
                inspectPieceGroup(q, board, mover, enemy, best)
            }

            "center" in q || "centre" in q || "develop" in q || "opening" in q || "middlegame" in q || "endgame" in q -> {
                val phase = estimatePhase(board)
                val advice = best?.let {
                    "My top recommendation here is ${it.san} (${it.score.formatDisplay()}): ${it.reasoning.whyBestSummary}"
                } ?: when (phase) {
                    "Opening" -> "Control the center pawns (e4/d4/e5/d5), develop minor pieces toward active squares, and castle early."
                    "Endgame" -> "Activate your King toward the center, push passed pawns, and place Rooks behind passed pawns."
                    else -> "Coordinate your pieces against weak enemy squares and look for tactical combinations."
                }
                "We are in the $phase (${mat.formattedFor(mover)}). $advice"
            }

            "beginner" in q || "simple" in q || "easy" in q -> {
                if (best != null) {
                    "In simple terms: it is ${mover.displayName}'s turn (${mat.formattedFor(mover)}). Play ${best.san} because ${best.reasoning.whyBestSummary}" +
                        (best.opponentPrediction?.let { " Expect ${enemy.displayName} to answer ${it.opponentMoveSan}." } ?: "")
                } else {
                    "It is ${mover.displayName}'s turn (${mat.formattedFor(mover)}). Keep your King safe, guard loose pieces, and fight for the center."
                }
            }

            "better" in q || "why" in q || "best" in q || "recommend" in q || "suggest" in q -> {
                if (best == null) {
                    "Let me analyze this board first — return to Analysis and tap Refresh if needed."
                } else {
                    val tac = best.reasoning.bulletSummary(ReasoningCategory.TACTICAL)
                    val pos = best.reasoning.bulletSummary(ReasoningCategory.POSITIONAL)
                    val comp = second?.inferioritySummary?.let { "\n\nWhy not ${second.san}: $it" } ?: ""
                    "${best.san} (${best.score.formatDisplay()}): ${best.reasoning.whyBestSummary}\n\nTactical: $tac\nPositional: $pos$comp"
                }
            }

            "plan" in q || "attack" in q || "strategy" in q || "idea" in q || "trade" in q -> {
                if (best != null) {
                    "Best plan: ${best.san} (line: ${best.principalVariationSan.joinToString(" ")}). ${best.reasoning.bulletSummary(ReasoningCategory.STRATEGIC)}"
                } else {
                    "Improve your least active piece, challenge key central squares, and watch for undefended targets."
                }
            }

            else -> {
                // Free-form catch-all: address the board cleanly without feeling canned
                val statusNote = if (inCheck) "${mover.displayName} is in check. " else ""
                val threatNote = if (undefendedAllies.isNotEmpty()) {
                    "Watch your undefended ${undefendedAllies.first().second.type.displayName} on ${undefendedAllies.first().first.name}. "
                } else ""
                if (best != null) {
                    val tacOrPos = best.reasoning.allFindings().firstOrNull()?.detail ?: best.reasoning.whyBestSummary
                    "${statusNote}${mover.displayName} to move (${mat.formattedFor(mover)}, eval ${best.score.formatDisplay()}). $threatNote" +
                        "Regarding your question: I recommend ${best.san} because $tacOrPos" +
                        (best.opponentPrediction?.let { " Expected reply: ${it.opponentMoveSan}." } ?: "")
                } else {
                    "${statusNote}Right now it is ${mover.displayName} to move (${mat.formattedFor(mover)}). $threatNote" +
                        "You have ${MoveGenerator.generateLegalMoves(board).size} legal moves here — ask me about a specific move like \"What about Nf3?\" or \"Who is winning?\" and I will walk you through it."
                }
            }
        }
    }

    private fun findMentionedMove(raw: String, board: ChessBoard): Move? {
        val tokens = raw.split(Regex("""[\s,;:"'()]+"""))
        for (rawTok in tokens) {
            val token = rawTok.trimEnd('.', '?', '!', ',')
            if (token.length < 2) continue
            if (token.matches(Regex("""[a-h][1-8][a-h][1-8][qrbnQRBN]?"""))) {
                MoveGenerator.findMatchingLegalMove(board, token.lowercase())?.let { return it }
            }
            val parsed = SanCodec.fromSan(board, token)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun evaluateMentionedMove(
        move: Move,
        board: ChessBoard,
        best: com.chessvision.ai.data.models.CandidateMoveAnalysis?
    ): String {
        val san = SanCodec.toSan(board, move)
        if (best != null && move.uci == best.uci) {
            return "Yes! $san is my strongest move here (${best.score.formatDisplay()}). ${best.reasoning.whyBestSummary}"
        }
        val report = ChessReasoningEngine.analyzeMove(
            boardBefore = board,
            move = move,
            scoreFromMoverPerspective = EngineScore(0),
            rank = 2
        )
        val after = MoveGenerator.applyMoveUnchecked(board, move)
        val enemyAttackers = MoveGenerator.getAttackers(after, move.to, after.activeColor)
        val alliesDefending = MoveGenerator.getAttackers(after, move.to, board.activeColor)
        val riskNote = if (enemyAttackers.isNotEmpty() && alliesDefending.isEmpty()) {
            " Be careful: moving to ${move.to.name} leaves that piece undefended and attacked!"
        } else ""
        val finding = report.allFindings().firstOrNull()?.detail ?: report.whyBestSummary
        val rec = best?.let { " However, I still prefer ${it.san} (${it.score.formatDisplay()}): ${it.reasoning.whyBestSummary}" } ?: ""
        return "If you play $san: $finding$riskNote$rec"
    }

    private fun findMentionedSquare(raw: String): Square? {
        val match = Regex("""\b([a-h][1-8])\b""").find(raw.lowercase()) ?: return null
        return Square.fromName(match.groupValues[1])
    }

    private fun inspectSquare(
        sq: Square,
        board: ChessBoard,
        best: com.chessvision.ai.data.models.CandidateMoveAnalysis?
    ): String {
        val occupant = board[sq]
        val whiteAtt = MoveGenerator.getAttackers(board, sq, PieceColor.WHITE)
        val blackAtt = MoveGenerator.getAttackers(board, sq, PieceColor.BLACK)
        val pieceDesc = occupant?.let { "${it.color.displayName} ${it.type.displayName}" } ?: "empty"
        val rec = best?.let { if (it.toSquare == sq.name || it.fromSquare == sq.name) " My best move ${it.san} directly involves ${sq.name}." else " My top recommendation here is ${it.san}." } ?: ""
        return "Square ${sq.name} is currently $pieceDesc. White controls/attacks it ${whiteAtt.size} time(s); Black controls/attacks it ${blackAtt.size} time(s).$rec"
    }

    private fun inspectPieceGroup(
        q: String,
        board: ChessBoard,
        mover: PieceColor,
        enemy: PieceColor,
        best: com.chessvision.ai.data.models.CandidateMoveAnalysis?
    ): String {
        val targetType = when {
            "queen" in q -> PieceType.QUEEN
            "knight" in q -> PieceType.KNIGHT
            "bishop" in q -> PieceType.BISHOP
            "rook" in q -> PieceType.ROOK
            else -> PieceType.PAWN
        }
        val pieces = board.piecesOf(mover).filter { it.second.type == targetType }
        if (pieces.isEmpty()) {
            return "${mover.displayName} has no ${targetType.displayName} remaining on the board."
        }
        val summary = pieces.joinToString(", ") { (sq, _) ->
            val attackers = MoveGenerator.getAttackers(board, sq, enemy).size
            if (attackers > 0) "${sq.name} (attacked)" else sq.name
        }
        val advice = best?.let { " Top move here is ${it.san} (${it.score.formatDisplay()}): ${it.reasoning.whyBestSummary}" } ?: ""
        return "${mover.displayName}'s ${targetType.displayName}(s): $summary.$advice"
    }

    private fun estimatePhase(board: ChessBoard): String {
        val totalNonKingPieces = board.allPieces().count {
            it.second.type != PieceType.KING && it.second.type != PieceType.PAWN
        }
        return when {
            totalNonKingPieces <= 5 -> "Endgame"
            board.fullmoveNumber <= 10 -> "Opening"
            else -> "Middlegame"
        }
    }

    companion object {
        val SUGGESTED_QUESTIONS = listOf(
            "Why is this move best?",
            "What if I play Nf3?",
            "Which pieces are under threat?",
            "Who is winning?",
            "Can I castle here?",
            "What is my best plan?",
            "Explain simply"
        )
    }
}
