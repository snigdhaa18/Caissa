package com.chessvision.ai.presentation.screens.scanner

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.BoardRecognitionResult
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.domain.usecases.AnalyzePositionUseCase
import com.chessvision.ai.utils.AppResult
import com.chessvision.ai.utils.SoundFeedbackManager
import com.chessvision.ai.vision.boarddetection.ChessboardDetector
import com.chessvision.ai.vision.boarddetection.PerspectiveTransformer
import com.chessvision.ai.vision.piecedetection.ChessPieceDetector
import com.chessvision.ai.vision.piecedetection.OccupancyHeuristicAnalyzer
import com.chessvision.ai.vision.tracking.TemporalMoveTracker
import com.chessvision.ai.vision.tracking.TrackingUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class CameraScanUiState(
    val detectedCorners: BoardCorners = BoardCorners.DEFAULT_CENTERED,
    val autoCornersDetected: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val isCapturing: Boolean = false,
    val torchEnabled: Boolean = false,
    val isTrackingMode: Boolean = false,
    val trackingStatus: String = "Align chessboard inside the frame",
    val pendingConfirmMoves: List<Pair<Move, String>> = emptyList(),
    val lastTrackedMoveSan: String? = null,
    val liveAnalysis: PositionAnalysisResult? = null,
    val errorMessage: String? = null
)

class CameraScanViewModel(
    private val chessboardDetector: ChessboardDetector,
    private val perspectiveTransformer: PerspectiveTransformer,
    private val pieceDetector: ChessPieceDetector,
    private val temporalMoveTracker: TemporalMoveTracker,
    private val analyzePositionUseCase: AnalyzePositionUseCase,
    private val sessionRepository: SessionChessRepository,
    private val settingsRepository: SettingsRepository,
    private val soundFeedbackManager: SoundFeedbackManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraScanUiState())
    val uiState: StateFlow<CameraScanUiState> = _uiState.asStateFlow()

    private val frameBusy = AtomicBoolean(false)
    private var lastAnalyzedTimestamp = 0L
    private var missedDetections = 0
    @Volatile
    private var latestFrameBitmap: Bitmap? = null

    fun onFrameAvailable(bitmap: Bitmap) {
        latestFrameBitmap = bitmap
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedTimestamp < 180L) return
        if (!frameBusy.compareAndSet(false, true)) return
        lastAnalyzedTimestamp = now

        viewModelScope.launch {
            try {
                var detection = withContext(Dispatchers.Default) {
                    chessboardDetector.detectCorners(bitmap)
                }
                if (!detection.autoDetected && missedDetections >= 2) {
                    val yoloSeed = pieceDetector.detectBoardCorners(bitmap)
                    if (yoloSeed != null) {
                        detection = withContext(Dispatchers.Default) {
                            chessboardDetector.refineSeedCorners(bitmap, yoloSeed)
                        }
                    }
                }
                val currentState = _uiState.value
                val nextCorners: BoardCorners
                val nextLocked: Boolean
                if (detection.autoDetected) {
                    missedDetections = 0
                    nextCorners = if (currentState.autoCornersDetected) {
                        blendCorners(currentState.detectedCorners, detection.corners, alpha = 0.35f)
                    } else {
                        detection.corners
                    }
                    nextLocked = true
                } else {
                    missedDetections++
                    if (missedDetections <= 3 && currentState.autoCornersDetected) {
                        // Brief hold-over to avoid jitter during focus shifts
                        nextCorners = currentState.detectedCorners
                        nextLocked = true
                    } else {
                        nextCorners = blendCorners(currentState.detectedCorners, BoardCorners.DEFAULT_CENTERED, alpha = 0.35f)
                        nextLocked = false
                    }
                }
                _uiState.value = currentState.copy(
                    detectedCorners = nextCorners,
                    autoCornersDetected = nextLocked,
                    frameWidth = bitmap.width,
                    frameHeight = bitmap.height
                )

                if (_uiState.value.isTrackingMode) {
                    processTrackingFrame(bitmap, nextCorners)
                }
            } finally {
                frameBusy.set(false)
            }
        }
    }

    private fun blendCorners(prev: BoardCorners, target: BoardCorners, alpha: Float): BoardCorners {
        fun lerpPt(a: com.chessvision.ai.data.models.NormalizedPoint, b: com.chessvision.ai.data.models.NormalizedPoint) =
            com.chessvision.ai.data.models.NormalizedPoint(
                x = a.x + (b.x - a.x) * alpha,
                y = a.y + (b.y - a.y) * alpha
            )
        return BoardCorners(
            topLeft = lerpPt(prev.topLeft, target.topLeft),
            topRight = lerpPt(prev.topRight, target.topRight),
            bottomRight = lerpPt(prev.bottomRight, target.bottomRight),
            bottomLeft = lerpPt(prev.bottomLeft, target.bottomLeft)
        )
    }

    private suspend fun processTrackingFrame(bitmap: Bitmap, corners: BoardCorners) {
        val prefs = settingsRepository.preferencesFlow.first()
        val whiteBottom = prefs.cameraOrientation != CameraOrientation.BLACK_BOTTOM
        val squareBitmaps = withContext(Dispatchers.Default) {
            val warped = perspectiveTransformer.warpBoard(bitmap, corners, 480)
            perspectiveTransformer.sliceIntoSquares(warped, whiteBottom)
        }
        val update = withContext(Dispatchers.Default) {
            temporalMoveTracker.updateFromBitmaps(squareBitmaps)
        }

        when (update) {
            is TrackingUpdate.NoChange -> {
                _uiState.value = _uiState.value.copy(
                    trackingStatus = "Monitoring board — ready for next move"
                )
            }
            is TrackingUpdate.OccludedOrUnstable -> {
                _uiState.value = _uiState.value.copy(trackingStatus = update.reason)
            }
            is TrackingUpdate.MoveDetected -> {
                soundFeedbackManager.playMoveTone(prefs.soundEnabled)
                sessionRepository.recordPlayedMove(update.newBoard, update.move.uci)
                _uiState.value = _uiState.value.copy(
                    trackingStatus = "Move detected: ${update.san} — analyzing...",
                    lastTrackedMoveSan = update.san,
                    pendingConfirmMoves = emptyList()
                )
                runLiveStockfish(update.newBoard)
            }
            is TrackingUpdate.NeedsConfirmation -> {
                _uiState.value = _uiState.value.copy(
                    trackingStatus = "Multiple moves match visual change — please confirm:",
                    pendingConfirmMoves = update.candidates
                )
            }
        }
    }

    fun toggleTrackingMode() {
        val enabling = !_uiState.value.isTrackingMode
        if (!enabling) {
            _uiState.value = _uiState.value.copy(
                isTrackingMode = false,
                trackingStatus = "Align chessboard inside the frame",
                pendingConfirmMoves = emptyList()
            )
            return
        }

        val frame = latestFrameBitmap
        if (frame == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Waiting for camera frame before starting move tracking.")
            return
        }

        viewModelScope.launch {
            val prefs = settingsRepository.preferencesFlow.first()
            val whiteBottom = prefs.cameraOrientation != CameraOrientation.BLACK_BOTTOM
            val corners = _uiState.value.detectedCorners
            val squareBitmaps = withContext(Dispatchers.Default) {
                val warped = perspectiveTransformer.warpBoard(frame, corners, 480)
                perspectiveTransformer.sliceIntoSquares(warped, whiteBottom)
            }
            val currentBoard = sessionRepository.currentBoard.value
            temporalMoveTracker.initialize(currentBoard, squareBitmaps)
            _uiState.value = _uiState.value.copy(
                isTrackingMode = true,
                trackingStatus = "Live tracking locked on current board (${currentBoard.activeColor.displayName} to move)",
                errorMessage = null
            )
        }
    }

    fun confirmTrackedMove(move: Move, san: String) {
        viewModelScope.launch {
            val frame = latestFrameBitmap
            val prefs = settingsRepository.preferencesFlow.first()
            val whiteBottom = prefs.cameraOrientation != CameraOrientation.BLACK_BOTTOM
            val sigs = frame?.let {
                withContext(Dispatchers.Default) {
                    val warped = perspectiveTransformer.warpBoard(it, _uiState.value.detectedCorners, 480)
                    val sqs = perspectiveTransformer.sliceIntoSquares(warped, whiteBottom)
                    TemporalMoveTracker.computeSignatureVector(sqs)
                }
            }
            val newBoard = temporalMoveTracker.confirmMove(move, sigs)
            if (newBoard != null) {
                soundFeedbackManager.playMoveTone(prefs.soundEnabled)
                sessionRepository.recordPlayedMove(newBoard, move.uci)
                _uiState.value = _uiState.value.copy(
                    pendingConfirmMoves = emptyList(),
                    lastTrackedMoveSan = san,
                    trackingStatus = "Confirmed $san — analyzing..."
                )
                runLiveStockfish(newBoard)
            }
        }
    }

    private suspend fun runLiveStockfish(board: ChessBoard) {
        val prefs = settingsRepository.preferencesFlow.first()
        when (val res = analyzePositionUseCase(board, AnalysisDepthPreset.FAST, prefs.candidateMovesCount)) {
            is AppResult.Success -> {
                sessionRepository.setAnalysisResult(res.data)
                _uiState.value = _uiState.value.copy(
                    liveAnalysis = res.data,
                    trackingStatus = res.data.bestMove?.let {
                        "Best: ${it.san} (${it.score.formatDisplay()})"
                    } ?: "Position updated"
                )
            }
            is AppResult.Error -> {
                _uiState.value = _uiState.value.copy(trackingStatus = res.message)
            }
        }
    }

    fun captureAndRecognize(onReady: () -> Unit) {
        val frame = latestFrameBitmap
        if (frame == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Camera frame not ready yet.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCapturing = true, errorMessage = null)
            try {
                val prefs = settingsRepository.preferencesFlow.first()
                var detection = withContext(Dispatchers.Default) {
                    chessboardDetector.detectCorners(frame)
                }
                if (!detection.autoDetected) {
                    val yoloSeed = pieceDetector.detectBoardCorners(frame)
                    if (yoloSeed != null) {
                        detection = withContext(Dispatchers.Default) {
                            chessboardDetector.refineSeedCorners(frame, yoloSeed)
                        }
                    }
                }
                val corners = if (detection.autoDetected) detection.corners else _uiState.value.detectedCorners
                val warped = withContext(Dispatchers.Default) {
                    perspectiveTransformer.warpBoard(frame, corners, 640)
                }
                val requestedWhiteBottom: Boolean? = when (prefs.cameraOrientation) {
                    CameraOrientation.WHITE_BOTTOM -> true
                    CameraOrientation.BLACK_BOTTOM -> false
                    CameraOrientation.AUTO -> null
                }
                val squareBitmaps = withContext(Dispatchers.Default) {
                    perspectiveTransformer.sliceIntoSquares(warped, requestedWhiteBottom ?: true)
                }
                val output = pieceDetector.detectPieces(warped, squareBitmaps, requestedWhiteBottom)

                val pieceMap = mutableMapOf<Square, Piece>()
                output.detections.forEach { d ->
                    if (d.piece != null) pieceMap[d.square] = d.piece
                }

                val result = BoardRecognitionResult(
                    sourceBitmap = frame,
                    warpedBitmap = warped,
                    corners = corners,
                    autoCornersDetected = detection.autoDetected || _uiState.value.autoCornersDetected,
                    modelStatus = output.modelStatus,
                    squareDetections = output.detections,
                    board = ChessBoard.fromSquareMap(pieceMap),
                    whiteAtBottom = output.whiteAtBottom,
                    summaryMessage = if (detection.autoDetected) {
                        "Board scanned (${pieceMap.size} pieces detected)."
                    } else {
                        "Captured board. Adjust corners or tap squares to refine."
                    }
                )
                sessionRepository.setRecognitionResult(result, source = "CAMERA")
                onReady()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "Capture failed: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isCapturing = false)
            }
        }
    }

    fun toggleTorch() {
        _uiState.value = _uiState.value.copy(torchEnabled = !_uiState.value.torchEnabled)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
