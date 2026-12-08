package com.chessvision.ai.data.preferences

import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.ExplanationLevel

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val explanationLevel: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val analysisDepth: AnalysisDepthPreset = AnalysisDepthPreset.BALANCED,
    val candidateMovesCount: Int = 3,
    val cameraOrientation: CameraOrientation = CameraOrientation.AUTO,
    val boardTheme: BoardTheme = BoardTheme.OBSIDIAN,
    val soundEnabled: Boolean = true,
    val caissaVoiceEnabled: Boolean = true,
    val language: String = "English",
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiModel: String = "gpt-4o-mini",
    val aiApiKey: String = "",
    val localOnlyPrivacyMode: Boolean = false
) {
    val isAiConfigured: Boolean
        get() = !localOnlyPrivacyMode && aiApiKey.isNotBlank() && aiBaseUrl.isNotBlank()
}
