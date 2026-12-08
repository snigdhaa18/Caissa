package com.chessvision.ai.vision.piecedetection

import android.graphics.Bitmap
import android.graphics.Color
import com.chessvision.ai.data.models.SquareDetection
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.Square
import kotlin.math.abs

/**
 * Pixel-level square occupancy & light/dark piece estimator used when no trained
 * YOLOv8 TFLite weights are bundled. Never fabricates confident piece types;
 * marks uncertain squares so the user can review and correct on the Recognition Screen.
 */
object OccupancyHeuristicAnalyzer {

    data class SquareStats(
        val edgeVariance: Float,
        val centerLuminance: Float,
        val borderLuminance: Float,
        val occupiedScore: Float
    )

    fun analyzeSquares(
        squareBitmaps: Map<Square, Bitmap>
    ): List<SquareDetection> {
        val statsMap = squareBitmaps.mapValues { (_, bmp) -> computeSquareStats(bmp) }

        return Square.ALL.map { sq ->
            val stats = statsMap[sq]
            if (stats == null || stats.occupiedScore < 0.34f) {
                SquareDetection(
                    square = sq,
                    piece = null,
                    confidence = 0.72f,
                    occupiedScore = stats?.occupiedScore ?: 0f
                )
            } else {
                // Estimate piece color from center luminance relative to border & threshold
                val pieceColor = if (stats.centerLuminance > 132f || (stats.centerLuminance - stats.borderLuminance) > 22f) {
                    PieceColor.WHITE
                } else {
                    PieceColor.BLACK
                }
                // Without a trained classifier, default uncertain occupied pieces to Pawn (rank-aware hint)
                // and mark confidence low so UI highlights manual confirmation.
                val inferredType = inferConservativePieceHint(sq, pieceColor)
                SquareDetection(
                    square = sq,
                    piece = Piece(pieceColor, inferredType),
                    confidence = 0.38f,
                    occupiedScore = stats.occupiedScore
                )
            }
        }
    }

    fun estimateWhiteAtBottom(detections: List<SquareDetection>): Boolean {
        var bottomWhite = 0
        var topWhite = 0
        for (d in detections) {
            val p = d.piece ?: continue
            if (p.color == PieceColor.WHITE) {
                if (d.square.rank <= 2) bottomWhite++ else if (d.square.rank >= 5) topWhite++
            }
        }
        return bottomWhite >= topWhite
    }

    fun computeSquareSignature(bitmap: Bitmap): Double {
        var sum = 0.0
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var count = 0
        for (y in stepY until h - stepY step stepY) {
            for (x in stepX until w - stepX step stepX) {
                val px = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                sum += lum
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    private fun inferConservativePieceHint(sq: Square, color: PieceColor): PieceType {
        val homeRank = if (color == PieceColor.WHITE) 0 else 7
        if (sq.rank == homeRank) {
            return when (sq.file) {
                0, 7 -> PieceType.ROOK
                1, 6 -> PieceType.KNIGHT
                2, 5 -> PieceType.BISHOP
                3 -> PieceType.QUEEN
                else -> PieceType.KING
            }
        }
        return PieceType.PAWN
    }

    private fun computeSquareStats(bitmap: Bitmap): SquareStats {
        val w = bitmap.width
        val h = bitmap.height
        val marginX = (w * 0.22f).toInt().coerceAtLeast(1)
        val marginY = (h * 0.22f).toInt().coerceAtLeast(1)

        var centerSum = 0.0
        var centerSqSum = 0.0
        var centerCount = 0
        var borderSum = 0.0
        var borderCount = 0
        var edgeDiffSum = 0.0
        var edgeCount = 0

        val step = (w / 16).coerceAtLeast(1)
        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val px = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                val inCenter = x in marginX until (w - marginX) && y in marginY until (h - marginY)
                if (inCenter) {
                    centerSum += lum
                    centerSqSum += lum * lum
                    centerCount++
                    if (x + step < w) {
                        val nx = bitmap.getPixel(x + step, y)
                        val nLum = 0.299 * Color.red(nx) + 0.587 * Color.green(nx) + 0.114 * Color.blue(nx)
                        edgeDiffSum += abs(lum - nLum)
                        edgeCount++
                    }
                } else {
                    borderSum += lum
                    borderCount++
                }
            }
        }

        val cMean = if (centerCount > 0) (centerSum / centerCount).toFloat() else 0f
        val cVar = if (centerCount > 0) ((centerSqSum / centerCount) - cMean * cMean).toFloat().coerceAtLeast(0f) else 0f
        val bMean = if (borderCount > 0) (borderSum / borderCount).toFloat() else cMean
        val avgEdge = if (edgeCount > 0) (edgeDiffSum / edgeCount).toFloat() else 0f

        val contrastScore = (abs(cMean - bMean) / 50f).coerceIn(0f, 1f)
        val textureScore = ((avgEdge / 18f) * 0.6f + (kotlin.math.sqrt(cVar) / 45f) * 0.4f).coerceIn(0f, 1f)
        val occupied = (contrastScore * 0.45f + textureScore * 0.55f).coerceIn(0f, 1f)

        return SquareStats(
            edgeVariance = cVar,
            centerLuminance = cMean,
            borderLuminance = bMean,
            occupiedScore = occupied
        )
    }
}
