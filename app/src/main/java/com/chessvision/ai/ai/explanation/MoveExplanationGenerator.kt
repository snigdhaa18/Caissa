package com.chessvision.ai.ai.explanation

import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.ai.api.PromptBuilder
import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.preferences.UserPreferences
import com.chessvision.ai.utils.AppResult
import kotlinx.serialization.json.Json

data class ExplanationOutcome(
    val explanation: AiExplanationResponse,
    val statusNotice: String? = null
)

class MoveExplanationGenerator(
    private val llmApiClient: LlmApiClient,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
) {
    suspend fun generate(
        analysis: PositionAnalysisResult,
        level: ExplanationLevel,
        preferences: UserPreferences
    ): ExplanationOutcome {
        val localBaseline = LocalExplanationComposer.compose(analysis, level)
        val best = analysis.bestMove ?: return ExplanationOutcome(localBaseline)

        if (preferences.localOnlyPrivacyMode) {
            return ExplanationOutcome(
                explanation = localBaseline,
                statusNotice = "Local-only privacy mode enabled — explanation generated strictly on-device."
            )
        }

        if (!preferences.isAiConfigured) {
            return ExplanationOutcome(
                explanation = localBaseline,
                statusNotice = "AI API key not configured in Settings — showing verified on-device Chess Reasoning Engine analysis."
            )
        }

        val messages = PromptBuilder.buildExplanationMessages(
            analysis = analysis,
            level = level,
            language = preferences.language
        )

        return when (val apiResult = llmApiClient.completeChat(
            baseUrl = preferences.aiBaseUrl,
            apiKey = preferences.aiApiKey,
            model = preferences.aiModel,
            messages = messages
        )) {
            is AppResult.Error -> ExplanationOutcome(
                explanation = localBaseline,
                statusNotice = "LLM API unavailable (${apiResult.message}); showing verified on-device explanation."
            )
            is AppResult.Success -> {
                val parsed = parseAndVerifyJson(
                    raw = apiResult.data,
                    expectedBestMove = best.san,
                    expectedEval = best.score.formatDisplay(),
                    level = level,
                    model = preferences.aiModel
                )
                if (parsed != null) {
                    ExplanationOutcome(explanation = parsed)
                } else {
                    ExplanationOutcome(
                        explanation = localBaseline,
                        statusNotice = "LLM response did not match verified JSON schema; showing on-device explanation."
                    )
                }
            }
        }
    }

    fun parseAndVerifyJson(
        raw: String,
        expectedBestMove: String,
        expectedEval: String,
        level: ExplanationLevel,
        model: String
    ): AiExplanationResponse? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        val jsonSlice = cleaned.substring(start, end + 1)

        return runCatching {
            val decoded = json.decodeFromString<AiExplanationResponse>(jsonSlice)
            // Guardrail: enforce verified Stockfish move and evaluation
            decoded.copy(
                bestMove = expectedBestMove,
                evaluation = expectedEval,
                difficulty = level.name,
                generatedBy = "LLM_API",
                modelName = model
            )
        }.getOrNull()
    }
}
