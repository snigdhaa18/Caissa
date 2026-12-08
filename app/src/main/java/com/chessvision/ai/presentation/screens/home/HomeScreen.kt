package com.chessvision.ai.presentation.screens.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvision.ai.data.database.SavedAnalysisEntity
import com.chessvision.ai.presentation.components.CaissaAvatar
import com.chessvision.ai.presentation.components.InfoBanner
import com.chessvision.ai.presentation.components.PastePgnDialog
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalElevated
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.CrimsonAlert
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary
import com.chessvision.ai.utils.CaissaPersona
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Hairline = Color(0x16FFFFFF)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onStartCameraScan: () -> Unit,
    onNavigateToRecognition: () -> Unit,
    onNavigateToAnalysis: () -> Unit,
    onOpenTutor: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val recent by viewModel.recentAnalyses.collectAsState()
    val isProcessing by viewModel.isProcessingImage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val isCaissaSpeaking by viewModel.isCaissaSpeaking.collectAsState()
    var showPastePgnDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopCaissaVoice() }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.processUploadedImage(context, uri, onReady = onNavigateToRecognition)
        }
    }

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = CaissaPersona.NAME,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CharcoalSurface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        bottomBar = {
            Column(modifier = Modifier.background(Color(0xFF070709))) {
                HorizontalDivider(thickness = 0.5.dp, color = Hairline)
                NavigationBar(
                    containerColor = Color(0xFF070709),
                    contentColor = TextPrimary,
                    tonalElevation = 0.dp
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = TextPrimary,
                        selectedTextColor = TextPrimary,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                    NavigationBarItem(
                        selected = true,
                        onClick = {},
                        icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                        label = { Text("Home") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = onStartCameraScan,
                        icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = "Scan") },
                        label = { Text("Scan") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = onNavigateToAnalysis,
                        icon = { Icon(Icons.Rounded.Insights, contentDescription = "Analyze") },
                        label = { Text("Analyze") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = onOpenTutor,
                        icon = { CaissaAvatar(size = 22.dp) },
                        label = { Text(CaissaPersona.NAME) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = onOpenHistory,
                        icon = { Icon(Icons.Rounded.History, contentDescription = "History") },
                        label = { Text("History") },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Primary Scan CTA
            item {
                Button(
                    onClick = onStartCameraScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldAccent,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scan Board",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (errorMessage != null) {
                item {
                    InfoBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        text = errorMessage!!,
                        accentColor = CrimsonAlert
                    )
                }
            }

            // Inset Grouped Workspace Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("BOARD & IMPORT")
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CharcoalSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            GroupedRow(
                                icon = Icons.Rounded.PhotoLibrary,
                                title = "Upload Photo",
                                subtitle = "Detect a board from your library",
                                isLoading = isProcessing,
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            InsetDivider()
                            GroupedRow(
                                icon = Icons.Rounded.Edit,
                                title = "Board Editor",
                                subtitle = "Arrange pieces manually or paste FEN",
                                onClick = { viewModel.startManualPosition(onNavigateToRecognition) }
                            )
                            InsetDivider()
                            GroupedRow(
                                icon = Icons.Rounded.ContentPaste,
                                title = "Paste PGN",
                                subtitle = "Analyze a full game move by move",
                                onClick = { showPastePgnDialog = true }
                            )
                            InsetDivider()
                            GroupedRow(
                                icon = Icons.Rounded.GridView,
                                title = "Analysis Board",
                                subtitle = "Explore moves with best-line arrow",
                                onClick = onNavigateToAnalysis
                            )
                        }
                    }
                }
            }

            // Caissa Section (minimal inset grouped row)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(CaissaPersona.NAME.uppercase())
                    Surface(
                        onClick = onOpenTutor,
                        shape = RoundedCornerShape(16.dp),
                        color = CharcoalSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CaissaAvatar(size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = CaissaPersona.NAME,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${CaissaPersona.TITLE} • Ask anything about a position",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleCaissaIntro() },
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(CharcoalElevated)
                            ) {
                                Icon(
                                    imageVector = if (isCaissaSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Hear Caissa Introduction",
                                    tint = if (isCaissaSpeaking) EmeraldAccent else GoldPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextSecondary.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Recent Games Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("RECENT")
                        if (recent.isNotEmpty()) {
                            Text(
                                text = "See All",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenHistory() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CharcoalSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (recent.isEmpty()) {
                            Text(
                                text = "Your analyzed boards and pasted PGN games will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            Column {
                                recent.forEachIndexed { idx, entity ->
                                    RecentRow(
                                        entity = entity,
                                        onClick = { viewModel.openSavedAnalysis(entity, onNavigateToAnalysis) }
                                    )
                                    if (idx < recent.lastIndex) {
                                        InsetDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPastePgnDialog) {
        PastePgnDialog(
            confirmLabel = "Analyze Game",
            onDismiss = { showPastePgnDialog = false },
            onConfirm = { pgn ->
                val error = viewModel.loadPgn(pgn)
                if (error == null) {
                    onNavigateToAnalysis()
                }
                error
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.7.sp,
        color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun InsetDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Hairline,
        modifier = Modifier.padding(start = 52.dp)
    )
}

@Composable
private fun GroupedRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CharcoalElevated),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = TextPrimary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun RecentRow(
    entity: SavedAnalysisEntity,
    onClick: () -> Unit
) {
    val dateStr = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(entity.createdAt))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Best ${entity.bestMoveSan} (${entity.bestEvalDisplay})",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            Text(
                text = "${entity.sourceType.lowercase().replaceFirstChar { it.uppercase() }} • $dateStr",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp)
        )
    }
}
