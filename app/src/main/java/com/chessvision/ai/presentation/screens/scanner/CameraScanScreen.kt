package com.chessvision.ai.presentation.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Radar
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.OpponentThreat
import com.chessvision.ai.presentation.theme.SilverPrimary
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary
import com.chessvision.ai.vision.camera.ImageProxyUtils
import java.util.concurrent.Executors

@Composable
fun CameraScanScreen(
    viewModel: CameraScanViewModel,
    onBack: () -> Unit,
    onRecognitionReady: () -> Unit,
    onOpenFullAnalysis: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    LaunchedEffect(uiState.torchEnabled, cameraRef) {
        cameraRef?.cameraControl?.enableTorch(uiState.torchEnabled)
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            ChessTopBar(
                title = "Camera Board Scanner",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewModel.toggleTorch() }) {
                        Icon(
                            imageVector = if (uiState.torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Toggle Flash",
                            tint = if (uiState.torchEnabled) GoldPrimary else TextSecondary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Camera Permission Required",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ChessVision AI needs rear camera access to detect physical chessboards and track moves in real time.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldAccent,
                                    contentColor = ObsidianBlack
                                )
                            ) {
                                Text("Grant Camera Permission", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                // Camera Preview + Quad Overlay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val imageAnalysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also { analysis ->
                                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                            val bmp = ImageProxyUtils.imageProxyToBitmap(imageProxy)
                                            imageProxy.close()
                                            if (bmp != null) {
                                                viewModel.onFrameAvailable(bmp)
                                            }
                                        }
                                    }

                                runCatching {
                                    provider.unbindAll()
                                    cameraRef = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageAnalysis
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    BoardQuadOverlay(
                        corners = uiState.detectedCorners,
                        autoDetected = uiState.autoCornersDetected,
                        frameWidth = uiState.frameWidth,
                        frameHeight = uiState.frameHeight,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top Status Pill
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianBlack.copy(alpha = 0.78f),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.autoCornersDetected) EmeraldAccent else GoldPrimary
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = if (uiState.isTrackingMode) {
                                uiState.trackingStatus
                            } else if (uiState.autoCornersDetected) {
                                "Board Ready"
                            } else {
                                "Align Chessboard"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Bottom Controls Panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CharcoalSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.pendingConfirmMoves.isNotEmpty()) {
                        Text(
                            text = "Confirm Detected Move:",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.pendingConfirmMoves.forEach { (move, san) ->
                                OutlinedButton(
                                    onClick = { viewModel.confirmTrackedMove(move, san) },
                                    border = BorderStroke(1.dp, GoldPrimary),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldPrimary)
                                ) {
                                    Text(san, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    uiState.liveAnalysis?.let { live ->
                        val best = live.bestMove
                        if (uiState.isTrackingMode && best != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ObsidianBlack,
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Best: ${best.san} (${best.score.formatDisplay()})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        live.secondBestMove?.let { sec ->
                                            Text(
                                                text = "2nd: ${sec.san} (${sec.score.formatDisplay()})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SilverPrimary
                                            )
                                        }
                                    }
                                    OutlinedButton(onClick = onOpenFullAnalysis) {
                                        Text("Details", color = EmeraldAccent)
                                    }
                                }
                            }
                        }
                    }

                    uiState.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = OpponentThreat)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = uiState.isTrackingMode,
                            onClick = { viewModel.toggleTrackingMode() },
                            label = {
                                Text(if (uiState.isTrackingMode) "Tracking On" else "Auto Track")
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldAccent.copy(alpha = 0.22f),
                                selectedLabelColor = EmeraldAccent,
                                selectedLeadingIconColor = EmeraldAccent
                            )
                        )

                        Button(
                            onClick = { viewModel.captureAndRecognize(onRecognitionReady) },
                            enabled = !uiState.isCapturing,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldAccent,
                                contentColor = ObsidianBlack
                            )
                        ) {
                            if (uiState.isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBlack
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Processing...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Scan & Reconstruct", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardQuadOverlay(
    corners: BoardCorners,
    autoDetected: Boolean,
    frameWidth: Int,
    frameHeight: Int,
    modifier: Modifier = Modifier
) {
    val tlX by animateFloatAsState(corners.topLeft.x, tween(130), label = "tlX")
    val tlY by animateFloatAsState(corners.topLeft.y, tween(130), label = "tlY")
    val trX by animateFloatAsState(corners.topRight.x, tween(130), label = "trX")
    val trY by animateFloatAsState(corners.topRight.y, tween(130), label = "trY")
    val brX by animateFloatAsState(corners.bottomRight.x, tween(130), label = "brX")
    val brY by animateFloatAsState(corners.bottomRight.y, tween(130), label = "brY")
    val blX by animateFloatAsState(corners.bottomLeft.x, tween(130), label = "blX")
    val blY by animateFloatAsState(corners.bottomLeft.y, tween(130), label = "blY")

    val lineColor = if (autoDetected) EmeraldAccent else GoldPrimary.copy(alpha = 0.78f)
    Canvas(modifier = modifier) {
        val canvasW = size.width
        val canvasH = size.height
        val drawnW: Float
        val drawnH: Float
        val offsetX: Float
        val offsetY: Float
        if (frameWidth > 0 && frameHeight > 0) {
            val scale = maxOf(canvasW / frameWidth.toFloat(), canvasH / frameHeight.toFloat())
            drawnW = frameWidth * scale
            drawnH = frameHeight * scale
            offsetX = (canvasW - drawnW) / 2f
            offsetY = (canvasH - drawnH) / 2f
        } else {
            drawnW = canvasW
            drawnH = canvasH
            offsetX = 0f
            offsetY = 0f
        }

        val pts = listOf(
            Offset(tlX * drawnW + offsetX, tlY * drawnH + offsetY),
            Offset(trX * drawnW + offsetX, trY * drawnH + offsetY),
            Offset(brX * drawnW + offsetX, brY * drawnH + offsetY),
            Offset(blX * drawnW + offsetX, blY * drawnH + offsetY)
        )
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            lineTo(pts[1].x, pts[1].y)
            lineTo(pts[2].x, pts[2].y)
            lineTo(pts[3].x, pts[3].y)
            close()
        }
        drawPath(path, color = lineColor.copy(alpha = 0.85f), style = Stroke(width = 4.5f))
        pts.forEach { p ->
            drawCircle(color = ObsidianBlack, radius = 13f, center = p)
            drawCircle(color = lineColor, radius = 9f, center = p)
        }
    }
}
