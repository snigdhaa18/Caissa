package com.chessvision.ai.ai.api

import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.analysis.MaterialEvaluator
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec

object PromptBuilder {

    fun buildExplanationMessages(
        analysis: PositionAnalysisResult,
        level: ExplanationLevel,
        language: String = "English"
    ): List<ChatMessageDto> {
        val best = analysis.bestMove
        val second = analysis.secondBestMove
        val board = FenCodec.decode(analysis.fen)
        val materialText = board?.let {
            MaterialEvaluator.evaluate(it).formattedFor(it.activeColor)
        } ?: "Unknown"

        val levelGuideline = when (level) {
            ExplanationLevel.BEGINNER ->
                "Use plain, encouraging, jargon-free chess explanations suitable for a beginner."
            ExplanationLevel.INTERMEDIATE ->
                "Explain clear tactical motifs, piece activity, king safety, and positional concepts for an intermediate player."
            ExplanationLevel.ADVANCED ->
                "Provide deep, concrete variation-based, structural, and strategic explanations for an advanced player."
        }

        val systemPrompt = """
            You are Caissa, the goddess of chess and a calm, incisive grandmaster guide.
            RULES:
            1. You MUST ONLY reference the exact verified evaluations, moves, variations, and board facts provided in the prompt.
            2. NEVER invent alternative evaluations, fabricated mate threats, or unverified tactics.
            3. $levelGuideline
            4. Respond in $language.
            5. Output ONLY valid raw JSON matching this exact schema (no markdown fences):
            {
              "best_move": "<SAN>",
              "evaluation": "<EVAL>",
              "reasoning": {
                "why_best": "<concise direct answer to why this is the strongest move>",
                "tactical": "<tactical explanation grounded in provided findings>",
                "positional": "<positional explanation grounded in provided findings>",
                "defensive": "<defensive/king-safety explanation>",
                "strategic": "<long-term strategic plan>",
                "opponent_response": "<opponent's strongest predicted response and continuation>",
                "second_best_comparison": "<why second best move is slightly weaker>"
              }
            }
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("CURRENT FEN: ${analysis.fen}")
            if (board != null) {
                appendLine("ACTIVE SIDE: ${board.activeColor.displayName}")
                appendLine("BOARD ASCII:\n${board.toAscii()}")
                appendLine("PIECE MAP: ${board.toSquareNotationMap()}")
            }
            appendLine("MATERIAL BALANCE (mover perspective): $materialText")
            appendLine("GAME STATUS: ${analysis.gameStatus}")
            if (best != null) {
                appendLine("BEST MOVE: ${best.san} (${best.uci}) | EVAL: ${best.score.formatDisplay()} | PV: ${best.principalVariationSan.joinToString(" ")}")
                appendLine("TACTICAL FINDINGS: ${best.reasoning.tactical.joinToString("; ") { it.detail }.ifBlank { "None specific" }}")
                appendLine("POSITIONAL FINDINGS: ${best.reasoning.positional.joinToString("; ") { it.detail }.ifBlank { "None specific" }}")
                appendLine("DEFENSIVE FINDINGS: ${best.reasoning.defensive.joinToString("; ") { it.detail }.ifBlank { "None specific" }}")
                appendLine("STRATEGIC FINDINGS: ${best.reasoning.strategic.joinToString("; ") { it.detail }.ifBlank { "None specific" }}")
                best.opponentPrediction?.let { opp ->
                    appendLine("OPPONENT STRONGEST RESPONSE: ${opp.opponentMoveSan} (${opp.opponentMoveUci}) -> why: ${opp.whyOpponentPlaysIt} | Continuation: ${opp.continuationLineSan.joinToString(" ")} | Eval after: ${opp.resultingEval.formatDisplay()}")
                }
            }
            if (second != null) {
                appendLine("SECOND BEST MOVE: ${second.san} (${second.uci}) | EVAL: ${second.score.formatDisplay()} | PV: ${second.principalVariationSan.joinToString(" ")}")
                appendLine("COMPARISON TO BEST: ${second.inferioritySummary ?: ""}")
            }
            if (analysis.candidateMoves.size > 2) {
                val extra = analysis.candidateMoves.drop(2).joinToString("; ") { c ->
                    "#${c.rank} ${c.san} (${c.score.formatDisplay()})"
                }
                appendLine("ADDITIONAL ENGINE LINES: $extra")
            }
            if (analysis.opponentThreatMoves.isNotEmpty()) {
                val threats = analysis.opponentThreatMoves.joinToString("; ") { t ->
                    "${t.san} (${t.score.formatDisplay()}): ${t.reasoning.whyBestSummary}"
                }
                appendLine("OPPONENT IMMEDIATE THREATS (IF THEIR TURN): $threats")
            }
        }

        return listOf(
            ChatMessageDto("system", systemPrompt),
            ChatMessageDto("user", userPrompt)
        )
    }

    fun buildTutorContextPrompt(
        board: ChessBoard,
        analysis: PositionAnalysisResult?,
        level: ExplanationLevel,
        language: String
    ): String = buildString {
        appendLine("You are Caissa, the goddess of chess. Speak with poised wisdom, warmth, and precision.")
        appendLine("Respond directly to the user's message in $language at a ${level.label} level.")
        appendLine("GROUNDING RULE: Never fabricate evaluations or claim tactics that do not exist in the position below.")
        appendLine("CURRENT FEN: ${FenCodec.encode(board)}")
        appendLine("SIDE TO MOVE: ${board.activeColor.displayName}")
        appendLine("MATERIAL: ${MaterialEvaluator.evaluate(board).formattedFor(board.activeColor)}")
        appendLine("BOARD:\n${board.toAscii()}")
        if (analysis != null) {
            analysis.bestMove?.let { best ->
                appendLine("STOCKFISH BEST MOVE: ${best.san} (${best.score.formatDisplay()}) | PV: ${best.principalVariationSan.joinToString(" ")}")
                appendLine("REASONING: ${best.reasoning.whyBestSummary}")
                best.opponentPrediction?.let { opp ->
                    appendLine("PREDICTED OPPONENT REPLY: ${opp.opponentMoveSan} (${opp.whyOpponentPlaysIt})")
                }
            }
            analysis.secondBestMove?.let { sec ->
                appendLine("STOCKFISH SECOND BEST: ${sec.san} (${sec.score.formatDisplay()}) | PV: ${sec.principalVariationSan.joinToString(" ")}")
            }
        } else {
            appendLine("NOTE: Engine analysis has not been run for this exact board yet.")
        }
    }
}
