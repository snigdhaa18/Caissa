package com.chessvision.ai.presentation.screens.tutor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessvision.ai.ai.tutor.ChessTutorService
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.models.TutorChatMessage
import com.chessvision.ai.data.models.TutorRole
import com.chessvision.ai.data.preferences.SettingsRepository
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.data.repository.SessionChessRepository
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.utils.CaissaPersona
import com.chessvision.ai.utils.CaissaVoiceManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class AiTutorUiState(
    val fen: String = ChessBoard.STARTING_FEN,
    val analysis: PositionAnalysisResult? = null,
    val messages: List<TutorChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val isApiConfigured: Boolean = false,
    val activeModelLabel: String = "${CaissaPersona.NAME} • ${CaissaPersona.TITLE}",
    val caissaVoiceEnabled: Boolean = true,
    val isCaissaSpeaking: Boolean = false
)

class AiTutorViewModel(
    private val sessionRepository: SessionChessRepository,
    private val historyRepository: AnalysisHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val tutorService: ChessTutorService,
    private val caissaVoiceManager: CaissaVoiceManager? = null
) : ViewModel() {

    private val _isSending = MutableStateFlow(false)
    private val speakingFlow = caissaVoiceManager?.isSpeaking ?: MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val messagesFlow = sessionRepository.currentBoard.flatMapLatest { board ->
        historyRepository.observeTutorMessages(FenCodec.encode(board))
    }

    val uiState: StateFlow<AiTutorUiState> = combine(
        sessionRepository.currentBoard,
        sessionRepository.analysisResult,
        messagesFlow,
        settingsRepository.preferencesFlow,
        _isSending,
        speakingFlow
    ) { values ->
        val board = values[0] as ChessBoard
        val analysis = values[1] as PositionAnalysisResult?
        @Suppress("UNCHECKED_CAST")
        val messages = values[2] as List<TutorChatMessage>
        val prefs = values[3] as com.chessvision.ai.data.preferences.UserPreferences
        val sending = values[4] as Boolean
        val speaking = values[5] as Boolean

        AiTutorUiState(
            fen = FenCodec.encode(board),
            analysis = analysis,
            messages = messages,
            isSending = sending,
            isApiConfigured = prefs.isAiConfigured,
            activeModelLabel = if (prefs.isAiConfigured) {
                "${CaissaPersona.NAME} • ${prefs.aiModel}"
            } else {
                "${CaissaPersona.NAME} • ${CaissaPersona.TITLE}"
            },
            caissaVoiceEnabled = prefs.caissaVoiceEnabled,
            isCaissaSpeaking = speaking
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AiTutorUiState()
    )

    fun sendMessage(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isSending.value) return

        val board = sessionRepository.currentBoard.value
        val fen = FenCodec.encode(board)
        val analysis = sessionRepository.analysisResult.value
        val history = uiState.value.messages

        viewModelScope.launch {
            _isSending.value = true
            val userMsg = TutorChatMessage(
                id = UUID.randomUUID().toString(),
                role = TutorRole.USER,
                content = trimmed,
                sourceLabel = "You"
            )
            historyRepository.saveTutorMessage(fen, userMsg)

            val prefs = settingsRepository.preferencesFlow.first()
            val (reply, sourceLabel) = tutorService.askQuestion(
                question = trimmed,
                board = board,
                analysis = analysis,
                history = history + userMsg,
                preferences = prefs
            )

            val assistantMsg = TutorChatMessage(
                id = UUID.randomUUID().toString(),
                role = TutorRole.ASSISTANT,
                content = reply,
                sourceLabel = sourceLabel
            )
            historyRepository.saveTutorMessage(fen, assistantMsg)
            _isSending.value = false
            caissaVoiceManager?.speakMessage(reply, enabled = prefs.caissaVoiceEnabled)
        }
    }

    fun speakMessage(text: String) {
        val voice = caissaVoiceManager ?: return
        if (voice.isSpeaking.value) {
            voice.stop()
        } else {
            voice.speakMessage(text, enabled = true)
        }
    }

    fun toggleVoice() {
        viewModelScope.launch {
            val current = settingsRepository.preferencesFlow.first().caissaVoiceEnabled
            settingsRepository.setCaissaVoiceEnabled(!current)
            if (current) {
                caissaVoiceManager?.stop()
            }
        }
    }

    fun stopVoice() {
        caissaVoiceManager?.stop()
    }

    fun clearChat() {
        val fen = uiState.value.fen
        viewModelScope.launch {
            historyRepository.clearTutorForFen(fen)
        }
    }
}
