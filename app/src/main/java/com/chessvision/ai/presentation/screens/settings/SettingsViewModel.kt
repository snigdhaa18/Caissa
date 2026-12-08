package com.chessvision.ai.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.preferences.UserPreferences
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.utils.AppResult
import com.chessvision.ai.utils.CaissaVoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: AnalysisHistoryRepository,
    private val llmApiClient: LlmApiClient,
    private val caissaVoiceManager: CaissaVoiceManager? = null
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    fun setExplanationLevel(level: ExplanationLevel) {
        viewModelScope.launch { settingsRepository.setExplanationLevel(level) }
    }

    fun setAnalysisDepth(depth: AnalysisDepthPreset) {
        viewModelScope.launch { settingsRepository.setAnalysisDepth(depth) }
    }

    fun setCandidateMovesCount(count: Int) {
        viewModelScope.launch { settingsRepository.setCandidateMovesCount(count) }
    }

    fun setCameraOrientation(orientation: CameraOrientation) {
        viewModelScope.launch { settingsRepository.setCameraOrientation(orientation) }
    }

    fun setBoardTheme(theme: BoardTheme) {
        viewModelScope.launch { settingsRepository.setBoardTheme(theme) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEnabled(enabled) }
    }

    fun setCaissaVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCaissaVoiceEnabled(enabled)
            if (!enabled) caissaVoiceManager?.stop()
        }
    }

    fun playCaissaIntroduction() {
        caissaVoiceManager?.speakIntroduction()
    }

    fun setLanguage(language: String) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setLocalOnlyPrivacyMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLocalOnlyPrivacyMode(enabled) }
    }

    fun saveAiConfig(baseUrl: String, model: String, apiKey: String) {
        viewModelScope.launch {
            settingsRepository.updateAiConfig(baseUrl, model, apiKey)
            _apiTestStatus.value = "API configuration saved."
        }
    }

    fun testAiConnection(baseUrl: String, model: String, apiKey: String) {
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestStatus.value = null
            settingsRepository.updateAiConfig(baseUrl, model, apiKey)
            when (val res = llmApiClient.testConnection(baseUrl, apiKey, model)) {
                is AppResult.Success -> _apiTestStatus.value = "Connection verified (${res.data.take(32)})."
                is AppResult.Error -> _apiTestStatus.value = "Connection failed: ${res.message}"
            }
            _isTestingApi.value = false
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
            _apiTestStatus.value = "All local game history cleared."
        }
    }

    fun resetOnboarding(onReset: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(false)
            onReset()
        }
    }
}
