package com.chessvision.ai.presentation.screens.explanation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.ai.explanation.MoveExplanationGenerator
import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.utils.CaissaVoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AiExplanationUiState(
    val analysis: PositionAnalysisResult? = null,
    val explanation: AiExplanationResponse? = null,
    val level: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val isLoading: Boolean = false,
    val statusNotice: String? = null,
    val formattedJson: String = "{}"
)

class AiExplanationViewModel(
    private val sessionRepository: SessionChessRepository,
    private val settingsRepository: SettingsRepository,
    private val explanationGenerator: MoveExplanationGenerator,
    private val caissaVoiceManager: CaissaVoiceManager? = null
) : ViewModel() {

    val isSpeaking: StateFlow<Boolean> = caissaVoiceManager?.isSpeaking ?: MutableStateFlow(false)

    fun speakExplanation() {
        val exp = uiState.value.explanation ?: return
        val script = "${exp.bestMove} is best. ${exp.reasoning.whyBest} ${exp.reasoning.opponentResponse}"
        if (isSpeaking.value) {
            caissaVoiceManager?.stop()
        } else {
            caissaVoiceManager?.speakMoveExplanation(script, enabled = true)
        }
    }

    private val json = Json { prettyPrint = true; encodeDefaults = true }
    private val _selectedLevel = MutableStateFlow(ExplanationLevel.INTERMEDIATE)
    private val _isLoading = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val prefs = settingsRepository.preferencesFlow.first()
            _selectedLevel.value = prefs.explanationLevel
            if (sessionRepository.explanation.value == null && sessionRepository.analysisResult.value != null) {
                regenerate(prefs.explanationLevel)
            }
        }
    }

    val uiState: StateFlow<AiExplanationUiState> = combine(
        sessionRepository.analysisResult,
        sessionRepository.explanation,
        sessionRepository.explanationNotice,
        _selectedLevel,
        _isLoading
    ) { analysis, explanation, notice, level, loading ->
        AiExplanationUiState(
            analysis = analysis,
            explanation = explanation,
            level = level,
            isLoading = loading,
            statusNotice = notice,
            formattedJson = explanation?.let { json.encodeToString(it) } ?: "{}"
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AiExplanationUiState()
    )

    fun selectLevel(level: ExplanationLevel) {
        _selectedLevel.value = level
        viewModelScope.launch {
            settingsRepository.setExplanationLevel(level)
            regenerate(level)
        }
    }

    fun regenerate(level: ExplanationLevel = _selectedLevel.value) {
        val analysis = sessionRepository.analysisResult.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            val prefs = settingsRepository.preferencesFlow.first()
            val outcome = explanationGenerator.generate(analysis, level, prefs)
            sessionRepository.setExplanation(outcome.explanation, outcome.statusNotice)
            _isLoading.value = false
        }
    }
}
