package com.chessvision.ai.data.models

import android.graphics.Bitmap
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.Square

data class NormalizedPoint(
    val x: Float, // 0f..1f
    val y: Float  // 0f..1f
)

data class BoardCorners(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    companion object {
        val DEFAULT_CENTERED = BoardCorners(
            topLeft = NormalizedPoint(0.12f, 0.18f),
            topRight = NormalizedPoint(0.88f, 0.18f),
            bottomRight = NormalizedPoint(0.88f, 0.82f),
            bottomLeft = NormalizedPoint(0.12f, 0.82f)
        )
    }
}

enum class DetectorModelStatus(val message: String) {
    READY("YOLOv8 TFLite model active"),
    MISSING("Trained YOLOv8 model not found in assets/models/chess_yolov8n.tflite — using OpenCV occupancy & color estimation; verify pieces manually."),
    LOAD_ERROR("Failed to load TFLite model — using OpenCV fallback.")
}

data class SquareDetection(
    val square: Square,
    val piece: Piece?,
    val confidence: Float,
    val occupiedScore: Float = 0f
)

data class BoardRecognitionResult(
    val sourceBitmap: Bitmap,
    val warpedBitmap: Bitmap,
    val corners: BoardCorners,
    val autoCornersDetected: Boolean,
    val modelStatus: DetectorModelStatus,
    val squareDetections: List<SquareDetection>,
    val board: ChessBoard,
    val whiteAtBottom: Boolean,
    val summaryMessage: String
)
