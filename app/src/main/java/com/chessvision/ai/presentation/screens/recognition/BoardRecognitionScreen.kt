package com.chessvision.ai.presentation.screens.recognition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCcw
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.NormalizedPoint
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.presentation.components.ChessBoardView
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.components.InfoBanner
import com.chessvision.ai.presentation.components.PastePgnDialog
import com.chessvision.ai.presentation.components.drawChessPiece
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.CharcoalElevated
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.CrimsonAlert
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary

@Composable
fun BoardRecognitionScreen(
    viewModel: BoardRecognitionViewModel,
    onBack: () -> Unit,
    onAnalyzeWithStockfish: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var showFenDialog by remember { mutableStateOf(false) }
    var showPgnDialog by remember { mutableStateOf(false) }
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var fenInput by remember { mutableStateOf(uiState.fen) }
    var fenImportError by remember { mutableStateOf<String?>(null) }

    val allPieces = remember {
        PieceColor.entries.flatMap { color ->
            listOf(
                PieceType.KING,
                PieceType.QUEEN,
                PieceType.ROOK,
                PieceType.BISHOP,
                PieceType.KNIGHT,
                PieceType.PAWN
            ).map { type -> Piece(color, type) }
        }
    }

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = {
            ChessTopBar(
                title = "Setup Board",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewModel.rotateScan180() }) {
                        Icon(
                            Icons.Rounded.Rotate90DegreesCcw,
                            contentDescription = "Rotate 180°",
                            tint = TextSecondary
                        )
                    }
                    IconButton(onClick = { viewModel.flipOrientation() }) {
                        Icon(
                            Icons.Rounded.FlipCameraAndroid,
                            contentDescription = "Flip Board",
                            tint = EmeraldAccent
                        )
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
            // Optional Scanned Preview + Corner Adjuster (clean, zero technical jargon)
            uiState.warpedBitmap?.let { warped ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        border = BorderStroke(0.5.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    bitmap = warped.asImageBitmap(),
                                    contentDescription = "Scanned Board",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(0.5.dp, CharcoalBorder, RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Scanned Board",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Tap any square below to adjust pieces.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            if (uiState.sourceBitmap != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.toggleAdjustCorners() },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(0.5.dp, CharcoalBorder)
                                    ) {
                                        Icon(Icons.Rounded.CropFree, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (uiState.isAdjustingCorners) "Hide Corners" else "Adjust Corners",
                                            color = EmeraldAccent
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.rotateScan180() },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(0.5.dp, CharcoalBorder)
                                    ) {
                                        Text("Rotate 180°", color = TextPrimary)
                                    }
                                }
                            }

                            if (uiState.isAdjustingCorners && uiState.sourceBitmap != null) {
                                DraggableCornersEditor(
                                    sourceBitmap = uiState.sourceBitmap!!,
                                    corners = uiState.editableCorners,
                                    isRescanning = uiState.isRescanning,
                                    onCornerDragged = { idx, pt -> viewModel.updateCorner(idx, pt) },
                                    onRescan = { viewModel.rescanWithAdjustedCorners() }
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Digital Chessboard
            item {
                ChessBoardView(
                    board = uiState.board,
                    theme = uiState.boardTheme,
                    whiteAtBottom = uiState.whiteAtBottom,
                    selectedSquare = uiState.selectedSquare,
                    onSquareClick = { viewModel.onSquareTapped(it) }
                )
            }

            // Side-to-Move + Flip Board Card (auto-faces selected color toward user)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(0.5.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("To Play:", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            PieceColor.entries.forEach { color ->
                                FilterChip(
                                    selected = uiState.board.activeColor == color,
                                    onClick = { viewModel.setActiveColor(color) },
                                    label = { Text(color.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.22f),
                                        selectedLabelColor = EmeraldAccent
                                    )
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.flipOrientation() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, CharcoalBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Flip", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Piece Correction Palette
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(0.5.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Edit Pieces",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.resetStartingPosition() },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, CharcoalBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.clearBoard() },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, CharcoalBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Clear", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = { showPgnDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, CharcoalBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("PGN", color = EmeraldAccent, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (uiState.isEraseMode) CrimsonAlert.copy(alpha = 0.28f) else CharcoalElevated)
                                    .border(
                                        0.5.dp,
                                        if (uiState.isEraseMode) CrimsonAlert else CharcoalBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.toggleEraseMode() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Erase Square",
                                    tint = if (uiState.isEraseMode) CrimsonAlert else TextSecondary
                                )
                            }

                            allPieces.forEach { piece ->
                                val selected = uiState.selectedPalettePiece == piece
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) EmeraldAccent.copy(alpha = 0.28f)
                                            else Color(0xFF9ED19E).copy(alpha = 0.65f)
                                        )
                                        .border(
                                            if (selected) 1.5.dp else 0.5.dp,
                                            if (selected) EmeraldAccent else CharcoalBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { viewModel.selectPalettePiece(piece) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                                        drawChessPiece(piece, Offset.Zero, size.minDimension)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible Castling / En Passant / FEN card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(0.5.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedOptions = !showAdvancedOptions },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Castling & FEN Options",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (showAdvancedOptions) "Hide" else "Show",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldAccent
                            )
                        }

                        if (showAdvancedOptions) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Castling:", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                val cr = uiState.board.castlingRights
                                listOf(
                                    'K' to cr.whiteKingSide,
                                    'Q' to cr.whiteQueenSide,
                                    'k' to cr.blackKingSide,
                                    'q' to cr.blackQueenSide
                                ).forEach { (flag, enabled) ->
                                    FilterChip(
                                        selected = enabled,
                                        onClick = { viewModel.toggleCastling(flag) },
                                        label = { Text(flag.toString()) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("En Passant:", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                val epRank = if (uiState.board.activeColor == PieceColor.WHITE) 5 else 2
                                FilterChip(
                                    selected = uiState.board.enPassantTarget == null,
                                    onClick = { viewModel.setEnPassantTarget(null) },
                                    label = { Text("None") }
                                )
                                (0..7).map { Square(it, epRank) }.forEach { sq ->
                                    FilterChip(
                                        selected = uiState.board.enPassantTarget == sq,
                                        onClick = { viewModel.setEnPassantTarget(sq) },
                                        label = { Text(sq.name) }
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ObsidianBlack,
                                border = BorderStroke(0.5.dp, CharcoalBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = uiState.fen,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = EmeraldAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        fenInput = uiState.fen
                                        fenImportError = null
                                        showFenDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit FEN", tint = GoldPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!uiState.validation.isValid) {
                item {
                    InfoBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        text = uiState.validation.errors.joinToString("\n"),
                        accentColor = CrimsonAlert
                    )
                }
            }

            item {
                Button(
                    onClick = { viewModel.commitAndAnalyze(onAnalyzeWithStockfish) },
                    enabled = uiState.validation.isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldAccent,
                        contentColor = ObsidianBlack,
                        disabledContainerColor = CharcoalElevated,
                        disabledContentColor = TextSecondary
                    )
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Analyze Position",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showFenDialog) {
        AlertDialog(
            onDismissRequest = { showFenDialog = false },
            containerColor = CharcoalSurface,
            title = { Text("Paste FEN", color = TextPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        value = fenInput,
                        onValueChange = { fenInput = it; fenImportError = null },
                        label = { Text("FEN") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (fenImportError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(fenImportError!!, color = CrimsonAlert, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (viewModel.importFen(fenInput)) {
                        showFenDialog = false
                    } else {
                        fenImportError = "Invalid FEN syntax."
                    }
                }) {
                    Text("Apply", color = EmeraldAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFenDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showPgnDialog) {
        PastePgnDialog(
            confirmLabel = "Load PGN",
            onDismiss = { showPgnDialog = false },
            onConfirm = { pgn -> viewModel.importPgn(pgn) }
        )
    }
}

@Composable
private fun DraggableCornersEditor(
    sourceBitmap: android.graphics.Bitmap,
    corners: BoardCorners,
    isRescanning: Boolean,
    onCornerDragged: (Int, NormalizedPoint) -> Unit,
    onRescan: () -> Unit
) {
    val ratio = (sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1)).coerceIn(0.45f, 1.8f)
    var activeCornerIdx by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Drag the 4 handles onto the board corners, then tap Apply.",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(12.dp))
                .border(0.5.dp, CharcoalBorder, RoundedCornerShape(12.dp))
        ) {
            Image(
                bitmap = sourceBitmap.asImageBitmap(),
                contentDescription = "Source scan",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(corners) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val nx = offset.x / w
                                val ny = offset.y / h
                                val list = corners.asList()
                                activeCornerIdx = list.indices.minByOrNull { idx ->
                                    val dx = list[idx].x - nx
                                    val dy = list[idx].y - ny
                                    dx * dx + dy * dy
                                }
                            },
                            onDragEnd = { activeCornerIdx = null },
                            onDragCancel = { activeCornerIdx = null },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val idx = activeCornerIdx ?: return@detectDragGestures
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val current = corners.asList()[idx]
                                onCornerDragged(
                                    idx,
                                    NormalizedPoint(
                                        (current.x + dragAmount.x / w).coerceIn(0f, 1f),
                                        (current.y + dragAmount.y / h).coerceIn(0f, 1f)
                                    )
                                )
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val pts = corners.asList().map { Offset(it.x * w, it.y * h) }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path, color = EmeraldAccent, style = Stroke(width = 4f))
                pts.forEachIndexed { idx, p ->
                    drawCircle(color = ObsidianBlack, radius = 22f, center = p)
                    drawCircle(
                        color = if (activeCornerIdx == idx) GoldPrimary else EmeraldAccent,
                        radius = 18f,
                        center = p
                    )
                }
            }
        }

        Button(
            onClick = onRescan,
            enabled = !isRescanning,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = ObsidianBlack)
        ) {
            if (isRescanning) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianBlack)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Updating...", fontWeight = FontWeight.SemiBold)
            } else {
                Text("Apply Corners", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
