package com.chessvision.ai.presentation.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.database.SavedAnalysisEntity
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.CrimsonAlert
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.EmeraldSoft
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GameHistoryScreen(
    viewModel: GameHistoryViewModel,
    onBack: () -> Unit,
    onReopenToAnalysis: () -> Unit,
    onReopenToTutor: () -> Unit
) {
    val items by viewModel.analyses.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = {
            ChessTopBar(
                title = "Game History",
                onBack = onBack,
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear All", tint = CrimsonAlert)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No saved analyses or game replays yet. Bookmark any analysis to inspect or replay it here.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { entity ->
                    HistoryAnalysisCard(
                        entity = entity,
                        onOpenAnalysis = { viewModel.reopenPosition(entity, onReopenToAnalysis) },
                        onOpenTutor = { viewModel.reopenPosition(entity, onReopenToTutor) },
                        onDelete = { viewModel.deleteAnalysis(entity.id) }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = CharcoalSurface,
            title = { Text("Clear Game History?", color = TextPrimary) },
            text = { Text("This deletes all saved analyses and tutor conversations stored locally.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAll()
                    confirmClear = false
                }) {
                    Text("Delete All", color = CrimsonAlert)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun HistoryAnalysisCard(
    entity: SavedAnalysisEntity,
    onOpenAnalysis: () -> Unit,
    onOpenTutor: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()).format(Date(entity.createdAt))
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(6.dp), color = EmeraldSoft) {
                        Text(
                            text = entity.sourceType.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = TextSecondary)
                }
            }

            Text(
                text = "Best Move: ${entity.bestMoveSan} (${entity.bestEvalDisplay})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = GoldPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenAnalysis,
                    border = BorderStroke(0.5.dp, EmeraldAccent.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = EmeraldAccent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Board", color = EmeraldAccent)
                }
                OutlinedButton(
                    onClick = onOpenTutor,
                    border = BorderStroke(0.5.dp, GoldPrimary.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = GoldPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ask Caissa", color = GoldPrimary)
                }
            }
        }
    }
}
