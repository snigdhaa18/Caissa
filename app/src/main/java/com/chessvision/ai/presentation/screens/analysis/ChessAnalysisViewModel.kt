package com.chessvision.ai.presentation.screens.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.ai.explanation.MoveExplanationGenerator
import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.analysis.MoveClassifier
import com.chessvision.ai.domain.analysis.PlayedMoveReview
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.domain.usecases.AnalyzePositionUseCase
import com.chessvision.ai.utils.AppResult
import com.chessvision.ai.utils.CaissaVoiceManager
import com.chessvision.ai.utils.SoundFeedbackManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MoveHistoryChip(
    val plyIndex: Int,
    val label: String
)

data class ChessAnalysisUiState(
    val board: ChessBoard = ChessBoard.starting(),
    val fen: String = ChessBoard.STARTING_FEN,
    val analysis: PositionAnalysisResult? = null,
    val playedMoveReview: PlayedMoveReview? = null,
    val explanation: AiExplanationResponse? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val depthPreset: AnalysisDepthPreset = AnalysisDepthPreset.BALANCED,
    val userSideColor: PieceColor = PieceColor.WHITE,
    val whiteAtBottom: Boolean = true,
    val boardTheme: BoardTheme = BoardTheme.OBSIDIAN,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val animatedMove: Pair<Square, Square>? = null,
    val animationTrigger: Int = 0,
    val savedConfirmation: Boolean = false,
    val moveChips: List<MoveHistoryChip> = emptyList(),
    val currentPlyIndex: Int = 0,
    val caissaVoiceEnabled: Boolean = true,
    val isCaissaSpeaking: Boolean = false
)

class ChessAnalysisViewModel(
    private val sessionRepository: SessionChessRepository,
    private val historyRepository: AnalysisHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val analyzePositionUseCase: AnalyzePositionUseCase,
    private val explanationGenerator: MoveExplanationGenerator,
    private val soundFeedbackManager: SoundFeedbackManager,
    private val caissaVoiceManager: CaissaVoiceManager? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _depthPreset = MutableStateFlow(AnalysisDepthPreset.BALANCED)
    private val _userSideColor = MutableStateFlow(sessionRepository.currentBoard.value.activeColor)
    private val _whiteAtBottom = MutableStateFlow(sessionRepository.currentBoard.value.activeColor == PieceColor.WHITE)
    private val _selectedSquare = MutableStateFlow<Square?>(null)
    private val _animatedMove = MutableStateFlow<Pair<Square, Square>?>(null)
    private val _animationTrigger = MutableStateFlow(0)
    private val _savedConfirmation = MutableStateFlow(false)
    private val _currentPlyIndex = MutableStateFlow(0)
    private val _playedMoveReview = MutableStateFlow<PlayedMoveReview?>(null)
    private val speakingFlow = caissaVoiceManager?.isSpeaking ?: MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val prefs = settingsRepository.preferencesFlow.first()
            val board = sessionRepository.currentBoard.value
            _depthPreset.value = prefs.analysisDepth
            _userSideColor.value = board.activeColor
            _whiteAtBottom.value = (board.activeColor == PieceColor.WHITE)
            _currentPlyIndex.value = sessionRepository.movesHistoryUci.value.size
            if (sessionRepository.analysisResult.value == null) {
                runAnalysis(prefs.analysisDepth)
            }
        }
    }

    val uiState: StateFlow<ChessAnalysisUiState> = combine(
        sessionRepository.currentBoard,
        sessionRepository.analysisResult,
        sessionRepository.explanation,
        sessionRepository.movesHistoryUci,
        sessionRepository.startFen,
        settingsRepository.preferencesFlow,
        _isLoading,
        _errorMessage,
        _depthPreset,
        _userSideColor,
        _whiteAtBottom,
        _selectedSquare,
        _animatedMove,
        _animationTrigger,
        _savedConfirmation,
        _currentPlyIndex,
        _playedMoveReview,
        speakingFlow
    ) { values ->
        val board = values[0] as ChessBoard
        val analysis = values[1] as PositionAnalysisResult?
        val explanation = values[2] as AiExplanationResponse?
        @Suppress("UNCHECKED_CAST")
        val movesUci = values[3] as List<String>
        val startFen = values[4] as String
        val prefs = values[5] as com.chessvision.ai.data.preferences.UserPreferences
        val loading = values[6] as Boolean
        val error = values[7] as String?
        val depth = values[8] as AnalysisDepthPreset
        val userSide = values[9] as PieceColor
        val whiteBottom = values[10] as Boolean
        val selSq = values[11] as Square?
        @Suppress("UNCHECKED_CAST")
        val animMove = values[12] as Pair<Square, Square>?
        val animTrig = values[13] as Int
        val saved = values[14] as Boolean
        val plyIdx = values[15] as Int
        val moveReview = values[16] as PlayedMoveReview?
        val speaking = values[17] as Boolean

        val targets = if (selSq != null) {
            MoveGenerator.generateLegalMovesFrom(board, selSq).map { it.to }.toSet()
        } else emptySet()

        ChessAnalysisUiState(
            board = board,
            fen = FenCodec.encode(board),
            analysis = analysis,
            playedMoveReview = moveReview,
            explanation = explanation,
            isLoading = loading,
            errorMessage = error,
            depthPreset = depth,
            userSideColor = userSide,
            whiteAtBottom = whiteBottom,
            boardTheme = prefs.boardTheme,
            selectedSquare = selSq,
            legalTargets = targets,
            animatedMove = animMove,
            animationTrigger = animTrig,
            savedConfirmation = saved,
            moveChips = buildMoveChips(startFen, movesUci),
            currentPlyIndex = plyIdx,
            caissaVoiceEnabled = prefs.caissaVoiceEnabled,
            isCaissaSpeaking = speaking
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ChessAnalysisUiState()
    )

    fun runAnalysis(
        preset: AnalysisDepthPreset = _depthPreset.value,
        reviewMoveContext: Triple<ChessBoard, Move, PositionAnalysisResult?>? = null
    ) {
        _depthPreset.value = preset
        val board = sessionRepository.currentBoard.value
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _savedConfirmation.value = false

            // Request MultiPV=2 internally only for Great-vs-Best grading; UI shows only the single best move
            when (val res = analyzePositionUseCase(board, preset, multiPvCount = 2)) {
                is AppResult.Success -> {
                    sessionRepository.setAnalysisResult(res.data)
                    if (reviewMoveContext != null) {
                        val (boardBefore, playedMove, analysisBefore) = reviewMoveContext
                        _playedMoveReview.value = MoveClassifier.evaluatePlayedMove(
                            boardBefore = boardBefore,
                            playedMove = playedMove,
                            analysisBefore = analysisBefore,
                            analysisAfter = res.data
                        )
                    }
                    val prefs = settingsRepository.preferencesFlow.first()
                    soundFeedbackManager.playAnalysisDoneTone(prefs.soundEnabled)

                    val outcome = explanationGenerator.generate(res.data, prefs.explanationLevel, prefs)
                    sessionRepository.setExplanation(outcome.explanation, outcome.statusNotice)

                    val spokenText = buildSpokenSummary(res.data, _playedMoveReview.value, outcome.explanation)
                    if (spokenText.isNotBlank()) {
                        caissaVoiceManager?.speakMoveExplanation(spokenText, enabled = prefs.caissaVoiceEnabled)
                    }
                }
                is AppResult.Error -> {
                    _errorMessage.value = res.message
                }
            }
            _isLoading.value = false
        }
    }

    private fun buildSpokenSummary(
        analysis: PositionAnalysisResult,
        review: PlayedMoveReview?,
        explanation: AiExplanationResponse?
    ): String {
        if (review != null) {
            return if (review.classification == com.chessvision.ai.domain.analysis.MoveClassification.BEST ||
                review.classification == com.chessvision.ai.domain.analysis.MoveClassification.GREAT ||
                review.classification == com.chessvision.ai.domain.analysis.MoveClassification.BRILLIANT ||
                review.classification == com.chessvision.ai.domain.analysis.MoveClassification.BOOK
            ) {
                "${review.headline}. ${review.whatMoveAccomplished}"
            } else {
                review.whyNotBestExplanation
            }
        }
        val best = analysis.bestMove ?: return ""
        val reason = best.reasoning.allFindings().firstOrNull()?.detail
            ?: explanation?.reasoning?.whyBest
            ?: best.reasoning.whyBestSummary
        return "${best.san} is the strongest move. $reason"
    }

    fun speakOrStopCurrentMove() {
        val voice = caissaVoiceManager ?: return
        if (voice.isSpeaking.value) {
            voice.stop()
            return
        }
        val state = uiState.value
        val analysis = state.analysis ?: return
        val spokenText = buildSpokenSummary(analysis, state.playedMoveReview, state.explanation)
        voice.speakMoveExplanation(spokenText, enabled = true)
    }

    fun toggleCaissaVoice() {
        viewModelScope.launch {
            val current = settingsRepository.preferencesFlow.first().caissaVoiceEnabled
            settingsRepository.setCaissaVoiceEnabled(!current)
            if (current) {
                caissaVoiceManager?.stop()
            } else {
                val state = uiState.value
                val analysis = state.analysis
                if (analysis != null) {
                    val spokenText = buildSpokenSummary(analysis, state.playedMoveReview, state.explanation)
                    caissaVoiceManager?.speakMoveExplanation(spokenText, enabled = true)
                }
            }
        }
    }

    fun stopVoice() {
        caissaVoiceManager?.stop()
    }

    fun animateBestMove() {
        val best = uiState.value.analysis?.bestMove ?: return
        val from = Square.fromName(best.fromSquare) ?: return
        val to = Square.fromName(best.toSquare) ?: return
        _animatedMove.value = from to to
        _animationTrigger.value += 1
    }

    fun playBestMove() {
        val best = uiState.value.analysis?.bestMove ?: return
        val boardBefore = sessionRepository.currentBoard.value
        val analysisBefore = sessionRepository.analysisResult.value
        val legal = MoveGenerator.findMatchingLegalMove(boardBefore, best.uci) ?: return
        executeMoveAndReview(boardBefore, legal, analysisBefore)
    }

    fun undoLastMove() {
        _playedMoveReview.value = null
        _selectedSquare.value = null
        sessionRepository.undoLastMove() ?: return
        _currentPlyIndex.value = sessionRepository.movesHistoryUci.value.size
        runAnalysis(_depthPreset.value)
    }

    private fun executeMoveAndReview(
        boardBefore: ChessBoard,
        chosenMove: Move,
        analysisBefore: PositionAnalysisResult?
    ) {
        _playedMoveReview.value = null
        val nextBoard = MoveGenerator.applyMoveUnchecked(boardBefore, chosenMove)
        _selectedSquare.value = null
        sessionRepository.recordPlayedMove(nextBoard, chosenMove.uci)
        _currentPlyIndex.value = sessionRepository.movesHistoryUci.value.size
        viewModelScope.launch {
            val prefs = settingsRepository.preferencesFlow.first()
            soundFeedbackManager.playMoveTone(prefs.soundEnabled)
        }
        runAnalysis(
            preset = _depthPreset.value,
            reviewMoveContext = Triple(boardBefore, chosenMove, analysisBefore)
        )
    }

    fun flipBoard() {
        _whiteAtBottom.value = !_whiteAtBottom.value
    }

    fun onSquareTapped(square: Square) {
        val board = sessionRepository.currentBoard.value
        val prev = _selectedSquare.value
        if (prev == null) {
            if (board[square]?.color == board.activeColor) {
                _playedMoveReview.value = null
                _selectedSquare.value = square
            }
            return
        }

        if (prev == square) {
            _selectedSquare.value = null
            return
        }

        val legalMoves = MoveGenerator.generateLegalMovesFrom(board, prev)
        val matching = legalMoves.filter { it.to == square }
        if (matching.isNotEmpty()) {
            val chosen = matching.find { it.promotion == PieceType.QUEEN } ?: matching.first()
            val analysisBefore = sessionRepository.analysisResult.value
            executeMoveAndReview(board, chosen, analysisBefore)
        } else if (board[square]?.color == board.activeColor) {
            _playedMoveReview.value = null
            _selectedSquare.value = square
        } else {
            _selectedSquare.value = null
        }
    }

    fun saveCurrentAnalysisToHistory() {
        val analysis = sessionRepository.analysisResult.value ?: return
        viewModelScope.launch {
            historyRepository.saveAnalysis(
                result = analysis,
                explanation = sessionRepository.explanation.value,
                movesUci = sessionRepository.movesHistoryUci.value,
                startFen = sessionRepository.startFen.value,
                sourceType = sessionRepository.sourceType.value
            )
            _savedConfirmation.value = true
        }
    }

    fun jumpToPly(targetPly: Int) {
        _playedMoveReview.value = null
        val moves = sessionRepository.movesHistoryUci.value
        val clamped = targetPly.coerceIn(0, moves.size)
        _currentPlyIndex.value = clamped

        var board = FenCodec.decode(sessionRepository.startFen.value) ?: ChessBoard.starting()
        for (i in 0 until clamped) {
            val mv = MoveGenerator.findMatchingLegalMove(board, moves[i]) ?: break
            board = MoveGenerator.applyMoveUnchecked(board, mv)
        }
        sessionRepository.setActiveBoard(board, resetHistory = false)
        runAnalysis(_depthPreset.value)
    }

    fun stepReplay(delta: Int) {
        jumpToPly(_currentPlyIndex.value + delta)
    }

    private fun buildMoveChips(startFen: String, movesUci: List<String>): List<MoveHistoryChip> {
        if (movesUci.isEmpty()) return emptyList()
        var board = FenCodec.decode(startFen) ?: ChessBoard.starting()
        val chips = mutableListOf<MoveHistoryChip>()
        movesUci.forEachIndexed { idx, uci ->
            val mv = MoveGenerator.findMatchingLegalMove(board, uci) ?: return@forEachIndexed
            val san = SanCodec.toSan(board, mv)
            val prefix = if (board.activeColor == PieceColor.WHITE) "${board.fullmoveNumber}." else ""
            chips.add(MoveHistoryChip(plyIndex = idx + 1, label = "$prefix$san"))
            board = MoveGenerator.applyMoveUnchecked(board, mv)
        }
        return chips
    }
}
