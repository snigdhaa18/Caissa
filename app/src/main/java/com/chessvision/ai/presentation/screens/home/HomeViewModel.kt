package com.chessvision.ai.presentation.screens.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.data.database.SavedAnalysisEntity
import com.chessvision.ai.data.models.BoardRecognitionResult
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.PgnCodec
import com.chessvision.ai.domain.chess.PgnParseResult
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.utils.CaissaVoiceManager
import com.chessvision.ai.utils.ImageUtils
import com.chessvision.ai.vision.boarddetection.ChessboardDetector
import com.chessvision.ai.vision.boarddetection.PerspectiveTransformer
import com.chessvision.ai.vision.piecedetection.ChessPieceDetector
import com.chessvision.ai.vision.piecedetection.OccupancyHeuristicAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(
    private val historyRepository: AnalysisHistoryRepository,
    private val sessionRepository: SessionChessRepository,
    private val settingsRepository: SettingsRepository,
    private val chessboardDetector: ChessboardDetector,
    private val perspectiveTransformer: PerspectiveTransformer,
    private val pieceDetector: ChessPieceDetector,
    private val caissaVoiceManager: CaissaVoiceManager? = null
) : ViewModel() {

    val isCaissaSpeaking: StateFlow<Boolean> =
        caissaVoiceManager?.isSpeaking ?: MutableStateFlow(false)

    fun toggleCaissaIntro() {
        val voice = caissaVoiceManager ?: return
        if (voice.isSpeaking.value) {
            voice.stop()
        } else {
            voice.speakIntroduction()
        }
    }

    fun stopCaissaVoice() {
        caissaVoiceManager?.stop()
    }

    val recentAnalyses: StateFlow<List<SavedAnalysisEntity>> =
        historyRepository.observeRecentAnalyses(limit = 5)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isProcessingImage = MutableStateFlow(false)
    val isProcessingImage: StateFlow<Boolean> = _isProcessingImage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun processUploadedImage(context: Context, uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            _isProcessingImage.value = true
            _errorMessage.value = null
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    ImageUtils.loadBitmapFromUri(context, uri, maxDimension = 1280)
                }
                if (bitmap == null) {
                    _errorMessage.value = "Could not decode the selected chessboard image."
                    return@launch
                }

                val prefs = settingsRepository.preferencesFlow.first()
                var detection = withContext(Dispatchers.Default) {
                    chessboardDetector.detectCorners(bitmap)
                }
                if (!detection.autoDetected) {
                    val yoloSeed = pieceDetector.detectBoardCorners(bitmap)
                    if (yoloSeed != null) {
                        detection = withContext(Dispatchers.Default) {
                            chessboardDetector.refineSeedCorners(bitmap, yoloSeed)
                        }
                    }
                }
                val warped = withContext(Dispatchers.Default) {
                    perspectiveTransformer.warpBoard(bitmap, detection.corners, 640)
                }

                val requestedWhiteBottom: Boolean? = when (prefs.cameraOrientation) {
                    CameraOrientation.WHITE_BOTTOM -> true
                    CameraOrientation.BLACK_BOTTOM -> false
                    CameraOrientation.AUTO -> null
                }
                val squareBitmaps = withContext(Dispatchers.Default) {
                    perspectiveTransformer.sliceIntoSquares(warped, requestedWhiteBottom ?: true)
                }
                val pieceOutput = pieceDetector.detectPieces(warped, squareBitmaps, requestedWhiteBottom)

                val pieceMap = mutableMapOf<Square, Piece>()
                pieceOutput.detections.forEach { d ->
                    if (d.piece != null) pieceMap[d.square] = d.piece
                }

                val board = ChessBoard.fromSquareMap(pieceMap)
                val result = BoardRecognitionResult(
                    sourceBitmap = bitmap,
                    warpedBitmap = warped,
                    corners = detection.corners,
                    autoCornersDetected = detection.autoDetected,
                    modelStatus = pieceOutput.modelStatus,
                    squareDetections = pieceOutput.detections,
                    board = board,
                    whiteAtBottom = pieceOutput.whiteAtBottom,
                    summaryMessage = if (detection.autoDetected) {
                        "Board detected automatically (${pieceMap.size} pieces recognized)."
                    } else {
                        "Auto corner detection was uncertain; adjust corners or verify pieces manually."
                    }
                )
                sessionRepository.setRecognitionResult(result, source = "GALLERY")
                onReady()
            } catch (e: Exception) {
                _errorMessage.value = "Image recognition error: ${e.message}"
            } finally {
                _isProcessingImage.value = false
            }
        }
    }

    fun startManualPosition(onReady: () -> Unit) {
        sessionRepository.setActiveBoard(ChessBoard.starting(), source = "MANUAL", resetHistory = true)
        onReady()
    }

    fun loadPgn(pgnText: String): String? {
        return when (val parsed = PgnCodec.parsePgn(pgnText)) {
            is PgnParseResult.Success -> {
                sessionRepository.setReplayPosition(
                    board = parsed.finalBoard,
                    startFen = parsed.startFen,
                    movesUci = parsed.moves.map { it.uci },
                    source = "PGN"
                )
                null
            }
            is PgnParseResult.Error -> parsed.message
        }
    }

    fun openSavedAnalysis(entity: SavedAnalysisEntity, onReady: () -> Unit) {
        val board = FenCodec.decode(entity.fen) ?: ChessBoard.starting()
        sessionRepository.setActiveBoard(board, source = entity.sourceType, resetHistory = true)
        onReady()
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
