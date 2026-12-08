package com.chessvision.ai.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.chessvision.ai.AppContainer
import com.chessvision.ai.presentation.screens.analysis.ChessAnalysisViewModel
import com.chessvision.ai.presentation.screens.explanation.AiExplanationViewModel
import com.chessvision.ai.presentation.screens.history.GameHistoryViewModel
import com.chessvision.ai.presentation.screens.home.HomeViewModel
import com.chessvision.ai.presentation.screens.recognition.BoardRecognitionViewModel
import com.chessvision.ai.presentation.screens.scanner.CameraScanViewModel
import com.chessvision.ai.presentation.screens.settings.SettingsViewModel
import com.chessvision.ai.presentation.screens.tutor.AiTutorViewModel

class ChessVisionViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                historyRepository = container.historyRepository,
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                chessboardDetector = container.chessboardDetector,
                perspectiveTransformer = container.perspectiveTransformer,
                pieceDetector = container.pieceDetector,
                caissaVoiceManager = container.caissaVoiceManager
            ) as T

            modelClass.isAssignableFrom(CameraScanViewModel::class.java) -> CameraScanViewModel(
                chessboardDetector = container.chessboardDetector,
                perspectiveTransformer = container.perspectiveTransformer,
                pieceDetector = container.pieceDetector,
                temporalMoveTracker = container.temporalMoveTracker,
                analyzePositionUseCase = container.analyzePositionUseCase,
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                soundFeedbackManager = container.soundFeedbackManager
            ) as T

            modelClass.isAssignableFrom(BoardRecognitionViewModel::class.java) -> BoardRecognitionViewModel(
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                perspectiveTransformer = container.perspectiveTransformer,
                pieceDetector = container.pieceDetector
            ) as T

            modelClass.isAssignableFrom(ChessAnalysisViewModel::class.java) -> ChessAnalysisViewModel(
                sessionRepository = container.sessionRepository,
                historyRepository = container.historyRepository,
                settingsRepository = container.settingsRepository,
                analyzePositionUseCase = container.analyzePositionUseCase,
                explanationGenerator = container.moveExplanationGenerator,
                soundFeedbackManager = container.soundFeedbackManager,
                caissaVoiceManager = container.caissaVoiceManager
            ) as T

            modelClass.isAssignableFrom(AiExplanationViewModel::class.java) -> AiExplanationViewModel(
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                explanationGenerator = container.moveExplanationGenerator,
                caissaVoiceManager = container.caissaVoiceManager
            ) as T

            modelClass.isAssignableFrom(AiTutorViewModel::class.java) -> AiTutorViewModel(
                sessionRepository = container.sessionRepository,
                historyRepository = container.historyRepository,
                settingsRepository = container.settingsRepository,
                tutorService = container.chessTutorService,
                caissaVoiceManager = container.caissaVoiceManager
            ) as T

            modelClass.isAssignableFrom(GameHistoryViewModel::class.java) -> GameHistoryViewModel(
                historyRepository = container.historyRepository,
                sessionRepository = container.sessionRepository
            ) as T

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                settingsRepository = container.settingsRepository,
                historyRepository = container.historyRepository,
                llmApiClient = container.llmApiClient,
                caissaVoiceManager = container.caissaVoiceManager
            ) as T

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
