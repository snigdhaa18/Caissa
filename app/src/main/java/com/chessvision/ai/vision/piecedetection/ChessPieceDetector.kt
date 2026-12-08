package com.chessvision.ai.vision.piecedetection

import android.graphics.Bitmap
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.DetectorModelStatus
import com.chessvision.ai.data.models.SquareDetection
import com.chessvision.ai.domain.chess.Square

data class PieceDetectionOutput(
    val detections: List<SquareDetection>,
    val modelStatus: DetectorModelStatus,
    val whiteAtBottom: Boolean
)

interface ChessPieceDetector {
    fun getModelStatus(): DetectorModelStatus
    suspend fun detectBoardCorners(sourceBitmap: Bitmap): BoardCorners?
    suspend fun detectPieces(
        warpedBoardBitmap: Bitmap,
        squareBitmaps: Map<Square, Bitmap>,
        whiteAtBottom: Boolean?
    ): PieceDetectionOutput
    fun close()
}
