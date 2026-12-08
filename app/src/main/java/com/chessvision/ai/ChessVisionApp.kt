package com.chessvision.ai

import android.app.Application
import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.ai.explanation.MoveExplanationGenerator
import com.chessvision.ai.ai.tutor.ChessTutorService
import com.chessvision.ai.data.database.ChessVisionDatabase
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.usecases.AnalyzePositionUseCase
import com.chessvision.ai.engine.stockfish.StockfishEngine
import com.chessvision.ai.utils.CaissaVoiceManager
import com.chessvision.ai.utils.SoundFeedbackManager
import com.chessvision.ai.vision.boarddetection.ChessboardDetector
import com.chessvision.ai.vision.boarddetection.OpenCvInitializer
import com.chessvision.ai.vision.boarddetection.PerspectiveTransformer
import com.chessvision.ai.vision.piecedetection.TFLiteYoloPieceDetector
import com.chessvision.ai.vision.tracking.TemporalMoveTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val settingsRepository = SettingsRepository(application)
    val database = ChessVisionDatabase.getInstance(application)
    val historyRepository = AnalysisHistoryRepository(
        database.savedAnalysisDao(),
        database.tutorMessageDao()
    )
    val sessionRepository = SessionChessRepository()

    val stockfishEngine = StockfishEngine(application)
    val analyzePositionUseCase = AnalyzePositionUseCase(stockfishEngine)

    val llmApiClient = LlmApiClient()
    val moveExplanationGenerator = MoveExplanationGenerator(llmApiClient)
    val chessTutorService = ChessTutorService(llmApiClient)

    val chessboardDetector = ChessboardDetector()
    val perspectiveTransformer = PerspectiveTransformer()
    val pieceDetector = TFLiteYoloPieceDetector(application)
    val temporalMoveTracker = TemporalMoveTracker()
    val soundFeedbackManager = SoundFeedbackManager()
    val caissaVoiceManager = CaissaVoiceManager(
        context = application,
        llmApiClient = llmApiClient,
        settingsRepository = settingsRepository
    )
}

class ChessVisionApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        OpenCvInitializer.ensureInitialized()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        appScope.launch { container.stockfishEngine.shutdown() }
        container.pieceDetector.close()
        container.soundFeedbackManager.release()
        container.caissaVoiceManager.release()
    }
}
