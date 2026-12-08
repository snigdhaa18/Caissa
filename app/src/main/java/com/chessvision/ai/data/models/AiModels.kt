package com.chessvision.ai.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ExplanationReasoningSections(
    @SerialName("why_best") val whyBest: String,
    val tactical: String,
    val positional: String,
    val defensive: String = "",
    val strategic: String,
    @SerialName("opponent_response") val opponentResponse: String,
    @SerialName("second_best_comparison") val secondBestComparison: String = ""
)

@Serializable
data class AiExplanationResponse(
    @SerialName("best_move") val bestMove: String,
    val evaluation: String,
    val reasoning: ExplanationReasoningSections,
    val difficulty: String = "INTERMEDIATE",
    val generatedBy: String = "LOCAL_ENGINE", // "LLM_API" or "LOCAL_ENGINE"
    val modelName: String? = null
)

enum class TutorRole {
    USER,
    ASSISTANT
}

@Serializable
data class TutorChatMessage(
    val id: String,
    val role: TutorRole,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val sourceLabel: String = ""
)
