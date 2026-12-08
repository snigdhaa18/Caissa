package com.chessvision.ai.presentation.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.data.database.SavedAnalysisEntity
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class GameHistoryViewModel(
    private val historyRepository: AnalysisHistoryRepository,
    private val sessionRepository: SessionChessRepository
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    val analyses: StateFlow<List<SavedAnalysisEntity>> =
        historyRepository.observeAllAnalyses()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun reopenPosition(entity: SavedAnalysisEntity, onReady: () -> Unit) {
        val board = FenCodec.decode(entity.fen) ?: ChessBoard.starting()
        val moves = runCatching {
            json.decodeFromString<List<String>>(entity.movesHistoryJson)
        }.getOrDefault(emptyList())

        if (moves.isNotEmpty()) {
            sessionRepository.setReplayPosition(
                board = board,
                startFen = ChessBoard.STARTING_FEN,
                movesUci = moves
            )
        } else {
            sessionRepository.setActiveBoard(board, source = entity.sourceType, resetHistory = true)
        }
        onReady()
    }

    fun deleteAnalysis(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteAnalysis(id)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
        }
    }
}
