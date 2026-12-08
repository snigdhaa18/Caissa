package com.chessvision.ai.presentation.screens.recognition

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.BoardRecognitionResult
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.DetectorModelStatus
import com.chessvision.ai.data.models.NormalizedPoint
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.PgnCodec
import com.chessvision.ai.domain.chess.PgnParseResult
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PositionValidationResult
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.vision.boarddetection.PerspectiveTransformer
import com.chessvision.ai.vision.piecedetection.ChessPieceDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BoardRecognitionUiState(
    val board: ChessBoard = ChessBoard.starting(),
    val fen: String = ChessBoard.STARTING_FEN,
    val validation: PositionValidationResult = PositionValidationResult(true),
    val sourceBitmap: Bitmap? = null,
    val warpedBitmap: Bitmap? = null,
    val editableCorners: BoardCorners = BoardCorners.DEFAULT_CENTERED,
    val isAdjustingCorners: Boolean = false,
    val isRescanning: Boolean = false,
    val modelStatus: DetectorModelStatus? = null,
    val lowConfidenceSquares: Set<Square> = emptySet(),
    val whiteAtBottom: Boolean = true,
    val selectedSquare: Square? = null,
    val selectedPalettePiece: Piece? = null,
    val isEraseMode: Boolean = false,
    val boardTheme: BoardTheme = BoardTheme.OBSIDIAN
)

class BoardRecognitionViewModel(
    private val sessionRepository: SessionChessRepository,
    private val settingsRepository: SettingsRepository,
    private val perspectiveTransformer: PerspectiveTransformer,
    private val pieceDetector: ChessPieceDetector
) : ViewModel() {

    private val _board = MutableStateFlow(sessionRepository.currentBoard.value)
    private val _selectedSquare = MutableStateFlow<Square?>(null)
    private val _selectedPalettePiece = MutableStateFlow<Piece?>(null)
    private val _isEraseMode = MutableStateFlow(false)
    private val _whiteAtBottom = MutableStateFlow(
        sessionRepository.recognitionResult.value?.whiteAtBottom ?: true
    )
    private val _editableCorners = MutableStateFlow(
        sessionRepository.recognitionResult.value?.corners ?: BoardCorners.DEFAULT_CENTERED
    )
    private val _isAdjustingCorners = MutableStateFlow(false)
    private val _isRescanning = MutableStateFlow(false)
    private var loadedPgnReplay: Pair<String, List<String>>? = null

    val uiState: StateFlow<BoardRecognitionUiState> = combine(
        _board,
        _selectedSquare,
        _selectedPalettePiece,
        _isEraseMode,
        _whiteAtBottom,
        _editableCorners,
        _isAdjustingCorners,
        _isRescanning,
        sessionRepository.recognitionResult,
        settingsRepository.preferencesFlow
    ) { values ->
        val board = values[0] as ChessBoard
        val selSq = values[1] as Square?
        val palettePiece = values[2] as Piece?
        val eraseMode = values[3] as Boolean
        val whiteBottom = values[4] as Boolean
        val corners = values[5] as BoardCorners
        val adjusting = values[6] as Boolean
        val rescanning = values[7] as Boolean
        val rec = values[8] as BoardRecognitionResult?
        val prefs = values[9] as com.chessvision.ai.data.preferences.UserPreferences

        val lowConf = rec?.squareDetections
            ?.filter { it.piece != null && it.confidence < 0.55f }
            ?.map { it.square }
            ?.toSet()
            ?: emptySet()

        BoardRecognitionUiState(
            board = board,
            fen = FenCodec.encode(board),
            validation = FenCodec.validate(board),
            sourceBitmap = rec?.sourceBitmap,
            warpedBitmap = rec?.warpedBitmap,
            editableCorners = corners,
            isAdjustingCorners = adjusting,
            isRescanning = rescanning,
            modelStatus = rec?.modelStatus,
            lowConfidenceSquares = lowConf,
            whiteAtBottom = whiteBottom,
            selectedSquare = selSq,
            selectedPalettePiece = palettePiece,
            isEraseMode = eraseMode,
            boardTheme = prefs.boardTheme
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        BoardRecognitionUiState()
    )

    fun toggleAdjustCorners() {
        _isAdjustingCorners.value = !_isAdjustingCorners.value
    }

    fun updateCorner(index: Int, point: NormalizedPoint) {
        val c = _editableCorners.value
        val clamped = NormalizedPoint(point.x.coerceIn(0f, 1f), point.y.coerceIn(0f, 1f))
        _editableCorners.value = when (index) {
            0 -> c.copy(topLeft = clamped)
            1 -> c.copy(topRight = clamped)
            2 -> c.copy(bottomRight = clamped)
            else -> c.copy(bottomLeft = clamped)
        }
    }

    fun rescanWithAdjustedCorners() {
        val rec = sessionRepository.recognitionResult.value ?: return
        val source = rec.sourceBitmap
        val corners = _editableCorners.value

        viewModelScope.launch {
            _isRescanning.value = true
            try {
                val prefs = settingsRepository.preferencesFlow.first()
                val warped = withContext(Dispatchers.Default) {
                    perspectiveTransformer.warpBoard(source, corners, 640)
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
                val reconstructed = ChessBoard.fromSquareMap(pieceMap)
                val updated = rec.copy(
                    warpedBitmap = warped,
                    corners = corners,
                    autoCornersDetected = true,
                    modelStatus = output.modelStatus,
                    squareDetections = output.detections,
                    board = reconstructed,
                    whiteAtBottom = output.whiteAtBottom
                )
                sessionRepository.setRecognitionResult(updated, source = sessionRepository.sourceType.value)
                _board.value = reconstructed
                _whiteAtBottom.value = output.whiteAtBottom
                _isAdjustingCorners.value = false
            } finally {
                _isRescanning.value = false
            }
        }
    }

    fun onSquareTapped(square: Square) {
        val current = _board.value
        if (_isEraseMode.value) {
            loadedPgnReplay = null
            _board.value = current.withPiece(square, null)
            _selectedSquare.value = null
            return
        }

        val palette = _selectedPalettePiece.value
        if (palette != null) {
            loadedPgnReplay = null
            _board.value = current.withPiece(square, palette)
            _selectedSquare.value = null
            return
        }

        val prevSelected = _selectedSquare.value
        if (prevSelected == null) {
            if (current[square] != null) {
                _selectedSquare.value = square
            }
        } else if (prevSelected == square) {
            _selectedSquare.value = null
        } else {
            val movingPiece = current[prevSelected]
            loadedPgnReplay = null
            _board.value = current
                .withPiece(prevSelected, null)
                .withPiece(square, movingPiece)
            _selectedSquare.value = null
        }
    }

    fun selectPalettePiece(piece: Piece?) {
        _isEraseMode.value = false
        _selectedSquare.value = null
        _selectedPalettePiece.value = if (_selectedPalettePiece.value == piece) null else piece
    }

    fun toggleEraseMode() {
        _selectedPalettePiece.value = null
        _selectedSquare.value = null
        _isEraseMode.value = !_isEraseMode.value
    }

    fun flipOrientation() {
        _whiteAtBottom.value = !_whiteAtBottom.value
    }

    /**
     * Rotates the entire piece placement 180 degrees (a1 <-> h8) for upside-down scans.
     */
    fun rotateScan180() {
        val current = _board.value
        val rotatedMap = mutableMapOf<Square, Piece>()
        for ((sq, piece) in current.allPieces()) {
            rotatedMap[Square(7 - sq.file, 7 - sq.rank)] = piece
        }
        _board.value = ChessBoard.fromSquareMap(
            pieces = rotatedMap,
            activeColor = current.activeColor,
            castlingRights = current.castlingRights,
            enPassantTarget = current.enPassantTarget?.let { Square(7 - it.file, 7 - it.rank) },
            halfmoveClock = current.halfmoveClock,
            fullmoveNumber = current.fullmoveNumber
        )
        _whiteAtBottom.value = !_whiteAtBottom.value
    }

    fun setActiveColor(color: PieceColor) {
        _board.value = _board.value.copy(activeColor = color)
        // Orient the board so the selected side to move faces the user at the bottom
        _whiteAtBottom.value = (color == PieceColor.WHITE)
    }

    fun toggleCastling(flag: Char) {
        val cr = _board.value.castlingRights
        val updated = when (flag) {
            'K' -> cr.copy(whiteKingSide = !cr.whiteKingSide)
            'Q' -> cr.copy(whiteQueenSide = !cr.whiteQueenSide)
            'k' -> cr.copy(blackKingSide = !cr.blackKingSide)
            'q' -> cr.copy(blackQueenSide = !cr.blackQueenSide)
            else -> cr
        }
        _board.value = _board.value.copy(castlingRights = updated)
    }

    fun setEnPassantTarget(square: Square?) {
        _board.value = _board.value.copy(enPassantTarget = square)
    }

    fun resetStartingPosition() {
        loadedPgnReplay = null
        _board.value = ChessBoard.starting()
        _selectedSquare.value = null
        _selectedPalettePiece.value = null
        _isEraseMode.value = false
    }

    fun clearBoard() {
        loadedPgnReplay = null
        _board.value = ChessBoard.empty()
        _selectedSquare.value = null
        _selectedPalettePiece.value = null
        _isEraseMode.value = false
    }

    fun importFen(fenInput: String): Boolean {
        val decoded = FenCodec.decode(fenInput) ?: return false
        loadedPgnReplay = null
        _board.value = decoded
        _whiteAtBottom.value = (decoded.activeColor == PieceColor.WHITE)
        _selectedSquare.value = null
        return true
    }

    fun importPgn(pgnInput: String): String? {
        return when (val parsed = PgnCodec.parsePgn(pgnInput)) {
            is PgnParseResult.Success -> {
                loadedPgnReplay = parsed.startFen to parsed.moves.map { it.uci }
                _board.value = parsed.finalBoard
                _whiteAtBottom.value = (parsed.finalBoard.activeColor == PieceColor.WHITE)
                _selectedSquare.value = null
                _selectedPalettePiece.value = null
                _isEraseMode.value = false
                null
            }
            is PgnParseResult.Error -> parsed.message
        }
    }

    fun commitAndAnalyze(onValid: () -> Unit) {
        val board = _board.value
        val validation = FenCodec.validate(board)
        if (validation.isValid) {
            val sanitized = board.copy(castlingRights = FenCodec.sanitizeCastlingRights(board))
            val replay = loadedPgnReplay
            if (replay != null) {
                sessionRepository.setReplayPosition(
                    board = sanitized,
                    startFen = replay.first,
                    movesUci = replay.second,
                    source = "PGN"
                )
            } else {
                sessionRepository.setActiveBoard(sanitized, resetHistory = true)
            }
            onValid()
        }
    }
}
