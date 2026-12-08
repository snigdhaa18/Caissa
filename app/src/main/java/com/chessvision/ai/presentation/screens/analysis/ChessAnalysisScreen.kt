package com.chessvision.ai.presentation.screens.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.domain.analysis.MoveClassifier
import com.chessvision.ai.domain.analysis.PlayedMoveReview
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.presentation.components.CaissaAvatar
import com.chessvision.ai.presentation.components.ChessBoardView
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.components.VerticalEngineBar
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalElevated
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.CrimsonAlert
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.OpponentThreat
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary
import com.chessvision.ai.utils.CaissaPersona

@Composable
fun ChessAnalysisScreen(
    viewModel: ChessAnalysisViewModel,
    onBack: () -> Unit,
    onOpenExplanation: () -> Unit,
    onOpenTutor: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val analysis = uiState.analysis
    val best = analysis?.bestMove
    val isUserTurn = uiState.board.activeColor == uiState.userSideColor

    val bestArrow = best?.let { toSquarePair(it.fromSquare, it.toSquare) }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopVoice() }
    }

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = {
            ChessTopBar(
                title = "Analysis",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewModel.flipBoard() }) {
                        Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = "Flip Board", tint = TextPrimary)
                    }
                    IconButton(onClick = { viewModel.runAnalysis(uiState.depthPreset) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = EmeraldAccent)
                    }
                    IconButton(
                        onClick = { viewModel.saveCurrentAnalysisToHistory() },
                        enabled = analysis != null
                    ) {
                        Icon(
                            imageVector = if (uiState.savedConfirmation) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Save",
                            tint = if (uiState.savedConfirmation) EmeraldAccent else TextSecondary
                        )
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.background(Color(0xFF070709))) {
                HorizontalDivider(thickness = 0.5.dp, color = Color(0x16FFFFFF))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.stepReplay(-1) }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous", tint = TextPrimary)
                    }
                    IconButton(onClick = { viewModel.stepReplay(1) }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = TextPrimary)
                    }
                    IconButton(onClick = { viewModel.flipBoard() }) {
                        Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = "Flip", tint = TextSecondary)
                    }
                    TextButton(onClick = onOpenTutor) {
                        CaissaAvatar(size = 18.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ask ${CaissaPersona.NAME}", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val topCardHeight = 122.dp
            val bestBarHeight = 54.dp
            val historyStripHeight = 34.dp
            val verticalSpacing = 10.dp
            val reservedBelowAndAbove = topCardHeight + bestBarHeight + historyStripHeight + (verticalSpacing * 3) + 4.dp
            val boardSize = minOf(
                (maxWidth - 34.dp).coerceAtLeast(200.dp),
                (maxHeight - reservedBelowAndAbove).coerceAtLeast(200.dp)
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(verticalSpacing)
            ) {
                // 1. Fixed-height Apple-style Caissa Box (122.dp exact height, zero jump)
                CoachObjectiveCard(
                    best = best,
                    isUserTurn = isUserTurn,
                    playedMoveReview = uiState.playedMoveReview,
                    explanation = uiState.explanation,
                    errorMessage = uiState.errorMessage,
                    isLoading = uiState.isLoading,
                    voiceEnabled = uiState.caissaVoiceEnabled,
                    isSpeaking = uiState.isCaissaSpeaking,
                    onToggleVoice = { viewModel.toggleCaissaVoice() },
                    onSpeakOrStop = { viewModel.speakOrStopCurrentMove() },
                    onUndoMove = { viewModel.undoLastMove() },
                    onOpenExplanation = onOpenExplanation
                )

                // 2. Fixed-size Engine Bar + Chessboard (mathematically locked in place, zero scroll / zero intrinsic jitter)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(boardSize),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.height(boardSize),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VerticalEngineBar(
                            score = best?.score ?: EngineScore(0),
                            whiteAtBottom = uiState.whiteAtBottom,
                            modifier = Modifier
                                .height(boardSize)
                                .padding(end = 8.dp)
                        )

                        ChessBoardView(
                            board = uiState.board,
                            theme = uiState.boardTheme,
                            whiteAtBottom = uiState.whiteAtBottom,
                            selectedSquare = uiState.selectedSquare,
                            legalTargets = uiState.legalTargets,
                            bestMovePair = bestArrow,
                            moveBadge = uiState.playedMoveReview?.let { it.destinationSquare to it.classification },
                            animatedMove = uiState.animatedMove,
                            animationTrigger = uiState.animationTrigger,
                            onSquareClick = { viewModel.onSquareTapped(it) },
                            modifier = Modifier.size(boardSize)
                        )
                    }
                }

                // 3. Fixed-height Single-Line Best Move Bar (User's Best Move -> Opponent's Best Move)
                SingleLineBestMoveBar(
                    best = best,
                    isLoading = uiState.isLoading,
                    isUserTurn = isUserTurn,
                    sideDisplayName = uiState.board.activeColor.displayName,
                    onPreview = { viewModel.animateBestMove() },
                    onPlay = { viewModel.playBestMove() }
                )

                // 4. Move History Strip below the board (fixed 34.dp height)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(historyStripHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CharcoalSurface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.moveChips.isEmpty()) {
                        Text(
                            text = "Tap any piece or press Play to analyze moves",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    } else {
                        uiState.moveChips.forEach { chip ->
                            val selected = uiState.currentPlyIndex == chip.plyIndex
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) EmeraldAccent else CharcoalElevated,
                                modifier = Modifier.clickable { viewModel.jumpToPly(chip.plyIndex) }
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) ObsidianBlack else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachObjectiveCard(
    best: CandidateMoveAnalysis?,
    isUserTurn: Boolean,
    playedMoveReview: PlayedMoveReview?,
    explanation: AiExplanationResponse?,
    errorMessage: String?,
    isLoading: Boolean,
    voiceEnabled: Boolean,
    isSpeaking: Boolean,
    onToggleVoice: () -> Unit,
    onSpeakOrStop: () -> Unit,
    onUndoMove: () -> Unit,
    onOpenExplanation: () -> Unit
) {
    val accentColor = when {
        playedMoveReview != null -> Color(playedMoveReview.classification.colorHex)
        isUserTurn -> EmeraldAccent
        else -> OpponentThreat
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        modifier = Modifier
            .fillMaxWidth()
            .height(122.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CaissaAvatar(size = 28.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = CaissaPersona.NAME,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (playedMoveReview != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = playedMoveReview.classification.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (playedMoveReview != null) {
                        Surface(shape = RoundedCornerShape(20.dp), color = accentColor) {
                            Text(
                                text = "${playedMoveReview.moveSan} • ${playedMoveReview.classification.label}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    } else if (best != null) {
                        Surface(shape = RoundedCornerShape(20.dp), color = accentColor.copy(alpha = 0.2f)) {
                            Text(
                                text = "${best.san} (${best.score.formatDisplay()})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = if (best != null && voiceEnabled) onSpeakOrStop else onToggleVoice,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isSpeaking -> Icons.Rounded.Stop
                                voiceEnabled -> Icons.AutoMirrored.Rounded.VolumeUp
                                else -> Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = "Caissa Voice",
                            tint = if (voiceEnabled) EmeraldAccent else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Concise, precise objective inside a fixed-weight scrollable container
            val objectiveText = when {
                errorMessage != null -> errorMessage
                isLoading && best == null -> "Analyzing position..."
                playedMoveReview != null -> {
                    if (playedMoveReview.classification == com.chessvision.ai.domain.analysis.MoveClassification.BEST ||
                        playedMoveReview.classification == com.chessvision.ai.domain.analysis.MoveClassification.GREAT ||
                        playedMoveReview.classification == com.chessvision.ai.domain.analysis.MoveClassification.BRILLIANT ||
                        playedMoveReview.classification == com.chessvision.ai.domain.analysis.MoveClassification.BOOK
                    ) {
                        "${playedMoveReview.headline} ${playedMoveReview.whatMoveAccomplished}"
                    } else {
                        playedMoveReview.whyNotBestExplanation
                    }
                }
                best != null -> {
                    val mainObjective = best.reasoning.allFindings().firstOrNull()?.detail
                        ?: explanation?.reasoning?.whyBest
                        ?: best.reasoning.whyBestSummary
                    "${best.san} is best: $mainObjective"
                }
                else -> "Tap a piece to make a move."
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = objectiveText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMessage != null) CrimsonAlert else TextPrimary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (playedMoveReview != null) {
                    Text(
                        text = "Undo",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onUndoMove() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                if (best != null) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenExplanation() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleLineBestMoveBar(
    best: CandidateMoveAnalysis?,
    isLoading: Boolean,
    isUserTurn: Boolean,
    sideDisplayName: String,
    onPreview: () -> Unit,
    onPlay: () -> Unit
) {
    val label = if (isUserTurn) "Best Move ($sideDisplayName)" else "Opponent's Best ($sideDisplayName)"
    val accent = if (isUserTurn) EmeraldAccent else OpponentThreat

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        if (best == null) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = EmeraldAccent,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = if (isLoading) "Finding best move..." else "Ready for analysis",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = best.san,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = best.score.formatDisplay(),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPreview,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(CharcoalElevated)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = TextPrimary, modifier = Modifier.size(17.dp))
                    }
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBlack),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Play", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun toSquarePair(from: String, to: String): Pair<Square, Square>? {
    val f = Square.fromName(from) ?: return null
    val t = Square.fromName(to) ?: return null
    return f to t
}
