package com.chessvision.ai.ai.explanation

import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.models.ExplanationReasoningSections
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.analysis.ReasoningCategory

object LocalExplanationComposer {

    fun compose(
        analysis: PositionAnalysisResult,
        level: ExplanationLevel
    ): AiExplanationResponse {
        val best = analysis.bestMove
            ?: return AiExplanationResponse(
                bestMove = "-",
                evaluation = "0.00",
                reasoning = ExplanationReasoningSections(
                    whyBest = "Game is already over (${analysis.gameStatus.name.lowercase().replace('_', ' ')}).",
                    tactical = "No legal moves remain in this position.",
                    positional = "Position evaluation is final.",
                    defensive = "No active threats remain.",
                    strategic = "Review the final move sequence in Game History.",
                    opponentResponse = "No opponent reply available."
                ),
                difficulty = level.name,
                generatedBy = "LOCAL_ENGINE"
            )

        val second = analysis.secondBestMove
        val r = best.reasoning
        val oppText = best.opponentPrediction?.let { opp ->
            val cont = if (opp.userContinuationSan != null) {
                " You can then follow up with ${opp.userContinuationSan} (resulting eval ${opp.resultingEval.formatDisplay()})."
            } else ""
            "After ${best.san}, your opponent's strongest likely response is ${opp.opponentMoveSan}. ${opp.whyOpponentPlaysIt}$cont Note that chess engines show best play, not guaranteed human choices."
        } ?: "No forced continuation line was returned by the engine."

        val whyBestAdapted = when (level) {
            ExplanationLevel.BEGINNER ->
                "${best.san} is the strongest move here (eval ${best.score.formatDisplay()}). In simple terms, it keeps your pieces safe and improves your position right away: ${r.whyBestSummary}"
            ExplanationLevel.INTERMEDIATE ->
                "${best.san} (${best.score.formatDisplay()}) leads Stockfish's search at depth ${best.depth}. ${r.whyBestSummary}"
            ExplanationLevel.ADVANCED ->
                "${best.san} (${best.score.formatDisplay()}, depth ${best.depth}) tops MultiPV along ${best.principalVariationSan.joinToString(" ")}. ${r.whyBestSummary}"
        }

        val tacticalText = r.bulletSummary(ReasoningCategory.TACTICAL)
        val positionalText = r.bulletSummary(ReasoningCategory.POSITIONAL)
        val defensiveText = r.bulletSummary(ReasoningCategory.DEFENSIVE)
        val strategicText = when (level) {
            ExplanationLevel.ADVANCED -> {
                val pv = best.principalVariationSan.joinToString(" ")
                "${r.bulletSummary(ReasoningCategory.STRATEGIC)} Main engine line: $pv."
            }
            else -> r.bulletSummary(ReasoningCategory.STRATEGIC)
        }

        val comparisonText = second?.inferioritySummary
            ?: if (second != null) {
                "${second.san} (${second.score.formatDisplay()}) is the runner-up move."
            } else {
                "Only one legal candidate move is available in this position."
            }

        return AiExplanationResponse(
            bestMove = best.san,
            evaluation = best.score.formatDisplay(),
            reasoning = ExplanationReasoningSections(
                whyBest = whyBestAdapted,
                tactical = tacticalText,
                positional = positionalText,
                defensive = defensiveText,
                strategic = strategicText,
                opponentResponse = oppText,
                secondBestComparison = comparisonText
            ),
            difficulty = level.name,
            generatedBy = "LOCAL_ENGINE",
            modelName = "Stockfish + ChessReasoningEngine"
        )
    }
}
