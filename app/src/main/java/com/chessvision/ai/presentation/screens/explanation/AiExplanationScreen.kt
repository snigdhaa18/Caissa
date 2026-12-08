package com.chessvision.ai.presentation.screens.explanation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.presentation.components.CaissaAvatar
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.components.InfoBanner
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.CharcoalElevated
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldContainer
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.OpponentThreat
import com.chessvision.ai.presentation.theme.SilverPrimary
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary
import com.chessvision.ai.utils.CaissaPersona

@Composable
fun AiExplanationScreen(
    viewModel: AiExplanationViewModel,
    onBack: () -> Unit,
    onOpenTutor: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val explanation = uiState.explanation

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = {
            ChessTopBar(
                title = "${CaissaPersona.NAME}'s Analysis",
                onBack = onBack,
                actions = {
                    if (explanation != null) {
                        IconButton(onClick = { viewModel.speakExplanation() }) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Voice Explanation",
                                tint = GoldPrimary
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.regenerate() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate", tint = EmeraldAccent)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Difficulty Selector
            item {
                Column {
                    Text(
                        text = "Explanation Depth",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExplanationLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = uiState.level == lvl,
                                onClick = { viewModel.selectLevel(lvl) },
                                label = { Text(lvl.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = GoldPrimary
                                )
                            )
                        }
                    }
                }
            }

            uiState.statusNotice?.let { notice ->
                item {
                    InfoBanner(
                        icon = Icons.Rounded.Info,
                        text = notice,
                        accentColor = SilverPrimary
                    )
                }
            }

            if (uiState.isLoading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = GoldPrimary, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Generating ${uiState.level.label} explanation...", color = TextPrimary)
                    }
                }
            }

            if (explanation == null) {
                item {
                    Text(
                        text = "Analyze a position first to generate coaching explanations.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                }
            } else {
                // Hero: Why is this the best move?
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CharcoalElevated),
                        border = BorderStroke(0.8.dp, GoldPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = GoldContainer) {
                                    Text(
                                        text = "MAIN OBJECTIVE • ${explanation.bestMove}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldPrimary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = explanation.evaluation,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = explanation.reasoning.whyBest,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // 4 Reasoning Categories
                item {
                    ReasoningCategoryCard(
                        title = "A. Tactical Reasoning",
                        content = explanation.reasoning.tactical,
                        icon = Icons.Rounded.AutoAwesome,
                        accent = GoldPrimary
                    )
                }
                item {
                    ReasoningCategoryCard(
                        title = "B. Positional Reasoning",
                        content = explanation.reasoning.positional,
                        icon = Icons.Rounded.TrendingUp,
                        accent = EmeraldAccent
                    )
                }
                item {
                    ReasoningCategoryCard(
                        title = "C. Defensive Reasoning",
                        content = explanation.reasoning.defensive.ifBlank { "Protects key squares and keeps King safe." },
                        icon = Icons.Rounded.Shield,
                        accent = SilverPrimary
                    )
                }
                item {
                    ReasoningCategoryCard(
                        title = "D. Strategic Reasoning",
                        content = explanation.reasoning.strategic,
                        icon = Icons.Rounded.Psychology,
                        accent = EmeraldAccent
                    )
                }

                item {
                    ReasoningCategoryCard(
                        title = "Opponent's Best Response",
                        content = explanation.reasoning.opponentResponse,
                        icon = Icons.Rounded.CompareArrows,
                        accent = OpponentThreat
                    )
                }

                item {
                    Button(
                        onClick = onOpenTutor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        CaissaAvatar(size = 24.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask ${CaissaPersona.NAME} About This Position", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningCategoryCard(
    title: String,
    content: String,
    icon: ImageVector,
    accent: Color
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}
