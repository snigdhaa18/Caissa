package com.chessvision.ai.domain.analysis

import kotlinx.serialization.Serializable

@Serializable
data class ReasoningFinding(
    val category: ReasoningCategory,
    val title: String,
    val detail: String,
    val squares: List<String> = emptyList()
)

@Serializable
enum class ReasoningCategory {
    TACTICAL,
    POSITIONAL,
    DEFENSIVE,
    STRATEGIC
}

@Serializable
data class MoveReasoningReport(
    val moveSan: String,
    val moveUci: String,
    val tactical: List<ReasoningFinding>,
    val positional: List<ReasoningFinding>,
    val defensive: List<ReasoningFinding>,
    val strategic: List<ReasoningFinding>,
    val whyBestSummary: String
) {
    fun allFindings(): List<ReasoningFinding> = tactical + positional + defensive + strategic

    fun bulletSummary(category: ReasoningCategory): String {
        val list = when (category) {
            ReasoningCategory.TACTICAL -> tactical
            ReasoningCategory.POSITIONAL -> positional
            ReasoningCategory.DEFENSIVE -> defensive
            ReasoningCategory.STRATEGIC -> strategic
        }
        return if (list.isEmpty()) {
            when (category) {
                ReasoningCategory.TACTICAL -> "No immediate tactical combination; maintains clean piece safety."
                ReasoningCategory.POSITIONAL -> "Maintains current piece placement and pawn structure balance."
                ReasoningCategory.DEFENSIVE -> "Keeps the King and key pieces adequately protected."
                ReasoningCategory.STRATEGIC -> "Preserves strategic flexibility for upcoming plans."
            }
        } else {
            list.joinToString(" ") { it.detail }
        }
    }
}
