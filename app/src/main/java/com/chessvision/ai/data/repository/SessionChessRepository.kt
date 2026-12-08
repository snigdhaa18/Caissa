package com.chessvision.ai.data.repository

import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.BoardRecognitionResult
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.chess.ChessBoard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-memory session state connecting Camera Scanning -> Board Recognition ->
 * Stockfish Analysis -> AI Explanation -> AI Tutor -> History Replay.
 */
class SessionChessRepository {
    private val _currentBoard = MutableStateFlow(ChessBoard.starting())
    val currentBoard: StateFlow<ChessBoard> = _currentBoard.asStateFlow()

    private val _recognitionResult = MutableStateFlow<BoardRecognitionResult?>(null)
    val recognitionResult: StateFlow<BoardRecognitionResult?> = _recognitionResult.asStateFlow()

    private val _analysisResult = MutableStateFlow<PositionAnalysisResult?>(null)
    val analysisResult: StateFlow<PositionAnalysisResult?> = _analysisResult.asStateFlow()

    private val _explanation = MutableStateFlow<AiExplanationResponse?>(null)
    val explanation: StateFlow<AiExplanationResponse?> = _explanation.asStateFlow()

    private val _explanationNotice = MutableStateFlow<String?>(null)
    val explanationNotice: StateFlow<String?> = _explanationNotice.asStateFlow()

    private val _sourceType = MutableStateFlow("MANUAL")
    val sourceType: StateFlow<String> = _sourceType.asStateFlow()

    private val _startFen = MutableStateFlow(ChessBoard.STARTING_FEN)
    val startFen: StateFlow<String> = _startFen.asStateFlow()

    private val _movesHistoryUci = MutableStateFlow<List<String>>(emptyList())
    val movesHistoryUci: StateFlow<List<String>> = _movesHistoryUci.asStateFlow()

    fun setRecognitionResult(result: BoardRecognitionResult, source: String) {
        _recognitionResult.value = result
        _currentBoard.value = result.board
        _sourceType.value = source
        _analysisResult.value = null
        _explanation.value = null
        _explanationNotice.value = null
    }

    fun setActiveBoard(
        board: ChessBoard,
        source: String = _sourceType.value,
        resetHistory: Boolean = true
    ) {
        _currentBoard.value = board
        _sourceType.value = source
        if (resetHistory) {
            _startFen.value = com.chessvision.ai.domain.chess.FenCodec.encode(board)
            _movesHistoryUci.value = emptyList()
        }
        _analysisResult.value = null
        _explanation.value = null
        _explanationNotice.value = null
    }

    fun recordPlayedMove(newBoard: ChessBoard, moveUci: String) {
        _currentBoard.value = newBoard
        _movesHistoryUci.value = _movesHistoryUci.value + moveUci
        _analysisResult.value = null
        _explanation.value = null
    }

    fun undoLastMove(): ChessBoard? {
        val currentMoves = _movesHistoryUci.value
        if (currentMoves.isEmpty()) return null
        val trimmed = currentMoves.dropLast(1)
        var board = com.chessvision.ai.domain.chess.FenCodec.decode(_startFen.value) ?: ChessBoard.starting()
        for (uci in trimmed) {
            val mv = com.chessvision.ai.domain.chess.MoveGenerator.findMatchingLegalMove(board, uci) ?: break
            board = com.chessvision.ai.domain.chess.MoveGenerator.applyMoveUnchecked(board, mv)
        }
        _movesHistoryUci.value = trimmed
        _currentBoard.value = board
        _analysisResult.value = null
        _explanation.value = null
        return board
    }

    fun setReplayPosition(
        board: ChessBoard,
        startFen: String,
        movesUci: List<String>,
        source: String = "HISTORY"
    ) {
        _currentBoard.value = board
        _startFen.value = startFen
        _movesHistoryUci.value = movesUci
        _sourceType.value = source
        _analysisResult.value = null
        _explanation.value = null
        _explanationNotice.value = null
    }

    fun setAnalysisResult(result: PositionAnalysisResult) {
        _analysisResult.value = result
    }

    fun setExplanation(response: AiExplanationResponse, notice: String?) {
        _explanation.value = response
        _explanationNotice.value = notice
    }
}
