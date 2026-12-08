package com.chessvision.ai.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.domain.analysis.ReasoningCategory
import com.chessvision.ai.presentation.theme.CandidateBlue
import com.chessvision.ai.presentation.theme.CharcoalElevated
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.EmeraldSoft
import com.chessvision.ai.presentation.theme.GoldContainer
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.OpponentThreat
import com.chessvision.ai.presentation.theme.SilverContainer
import com.chessvision.ai.presentation.theme.SilverPrimary
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary

@Composable
fun CandidateMoveCard(
    candidate: CandidateMoveAnalysis,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onAnimateMove: () -> Unit,
    onPlayMove: (() -> Unit)? = null,
    isOpponentThreatCard: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = when {
        isOpponentThreatCard -> OpponentThreat
        candidate.rank == 1 -> GoldPrimary
        candidate.rank == 2 -> SilverPrimary
        candidate.rank == 3 -> EmeraldAccent
        else -> CandidateBlue
    }
    val badgeBg = when {
        isOpponentThreatCard -> OpponentThreat.copy(alpha = 0.2f)
        candidate.rank == 1 -> GoldContainer
        candidate.rank == 2 -> SilverContainer
        candidate.rank == 3 -> EmeraldSoft
        else -> CandidateBlue.copy(alpha = 0.18f)
    }
    val title = when {
        isOpponentThreatCard -> "OPPONENT THREAT #${candidate.rank}"
        candidate.rank == 1 -> "GOLD • BEST MOVE"
        candidate.rank == 2 -> "SILVER • 2ND BEST MOVE"
        else -> "LINE #${candidate.rank} • CANDIDATE MOVE"
    }

    Card(
        onClick = onSelect,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) CharcoalElevated else CharcoalSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.6.dp else 1.dp,
            color = if (isSelected) accent else accent.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(shape = RoundedCornerShape(6.dp), color = accent) {
                    Text(
                        text = candidate.score.formatDisplay(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianBlack,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#${candidate.rank}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = candidate.san,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Depth ${candidate.depth} • ${candidate.principalVariationSan.take(5).joinToString(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onAnimateMove,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview move", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Preview", style = MaterialTheme.typography.labelSmall)
                    }
                    if (onPlayMove != null) {
                        OutlinedButton(
                            onClick = onPlayMove,
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldAccent)
                        ) {
                            Text("Play", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (candidate.rank == 1 && !isOpponentThreatCard) "Why this move is best" else "Assessment & comparison",
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = if (candidate.rank == 1 || isOpponentThreatCard) {
                    candidate.reasoning.whyBestSummary
                } else {
                    candidate.inferioritySummary ?: candidate.reasoning.whyBestSummary
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            ReasoningMiniRow(
                icon = Icons.Rounded.AutoAwesome,
                label = "Tactical",
                text = candidate.reasoning.bulletSummary(ReasoningCategory.TACTICAL),
                tint = accent
            )
            Spacer(modifier = Modifier.height(5.dp))
            ReasoningMiniRow(
                icon = Icons.Rounded.TrendingUp,
                label = "Positional",
                text = candidate.reasoning.bulletSummary(ReasoningCategory.POSITIONAL),
                tint = accent
            )

            candidate.opponentPrediction?.let { opp ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OpponentThreat.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, OpponentThreat.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = OpponentThreat,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val altText = opp.alternativeOpponentReplySan?.let { alt ->
                                " (alt: $alt ${opp.alternativeOpponentEval?.formatDisplay() ?: ""})"
                            } ?: ""
                            Text(
                                text = "Opponent best reply: ${opp.opponentMoveSan} (${opp.resultingEval.formatDisplay()})$altText",
                                style = MaterialTheme.typography.labelLarge,
                                color = OpponentThreat
                            )
                            Text(
                                text = opp.whyOpponentPlaysIt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningMiniRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    text: String,
    tint: Color
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp).padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}
