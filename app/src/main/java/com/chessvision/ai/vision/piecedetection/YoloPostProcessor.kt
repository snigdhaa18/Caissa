package com.chessvision.ai.vision.piecedetection

import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.NormalizedPoint
import com.chessvision.ai.data.models.SquareDetection
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.Square
import kotlin.math.max
import kotlin.math.min

data class YoloDetectionBox(
    val cx: Float, // normalized 0..1
    val cy: Float, // normalized 0..1
    val width: Float,
    val height: Float,
    val classIndex: Int,
    val confidence: Float
)

object YoloPostProcessor {

    val DEFAULT_12_LABELS = listOf(
        "white_pawn",
        "white_knight",
        "white_bishop",
        "white_rook",
        "white_queen",
        "white_king",
        "black_pawn",
        "black_knight",
        "black_bishop",
        "black_rook",
        "black_queen",
        "black_king"
    )

    val DEFAULT_13_LABELS = listOf(
        "board",
        "white_king",
        "white_queen",
        "white_rook",
        "white_bishop",
        "white_knight",
        "white_pawn",
        "black_king",
        "black_queen",
        "black_rook",
        "black_bishop",
        "black_knight",
        "black_pawn"
    )

    /**
     * Parses transposed YOLOv8 output [4 + numClasses][numAnchors] into NMS-filtered boxes.
     * Supports both normalized [0..1] and pixel-space [0..inputSize] coordinates.
     */
    fun parseYoloOutput(
        channelsFirstOutput: Array<FloatArray>,
        numClasses: Int = (channelsFirstOutput.size - 4).coerceAtLeast(12),
        inputSize: Float = 640f,
        confidenceThreshold: Float = 0.28f,
        iouThreshold: Float = 0.45f
    ): List<YoloDetectionBox> {
        if (channelsFirstOutput.size < 4 + numClasses) return emptyList()
        val numAnchors = channelsFirstOutput[0].size
        val candidates = mutableListOf<YoloDetectionBox>()

        for (a in 0 until numAnchors) {
            var bestClass = -1
            var bestScore = 0f
            for (c in 0 until numClasses) {
                val score = channelsFirstOutput[4 + c][a]
                if (score > bestScore) {
                    bestScore = score
                    bestClass = c
                }
            }
            if (bestClass >= 0 && bestScore >= confidenceThreshold) {
                var cx = channelsFirstOutput[0][a]
                var cy = channelsFirstOutput[1][a]
                var w = channelsFirstOutput[2][a]
                var h = channelsFirstOutput[3][a]
                if (cx > 1.5f || cy > 1.5f || w > 1.5f || h > 1.5f) {
                    cx /= inputSize
                    cy /= inputSize
                    w /= inputSize
                    h /= inputSize
                }
                candidates.add(
                    YoloDetectionBox(
                        cx = cx.coerceIn(0f, 1f),
                        cy = cy.coerceIn(0f, 1f),
                        width = w.coerceIn(0f, 1f),
                        height = h.coerceIn(0f, 1f),
                        classIndex = bestClass,
                        confidence = bestScore
                    )
                )
            }
        }

        return nonMaxSuppression(candidates, iouThreshold)
    }

    fun nonMaxSuppression(
        boxes: List<YoloDetectionBox>,
        iouThreshold: Float = 0.45f
    ): List<YoloDetectionBox> {
        val sorted = boxes.sortedByDescending { it.confidence }
        val kept = mutableListOf<YoloDetectionBox>()
        val suppressed = BooleanArray(sorted.size)

        for (i in sorted.indices) {
            if (suppressed[i]) continue
            val a = sorted[i]
            kept.add(a)
            for (j in (i + 1) until sorted.size) {
                if (suppressed[j]) continue
                // Don't suppress pieces with the "board" bbox
                if ((a.classIndex == 0 || sorted[j].classIndex == 0) && a.classIndex != sorted[j].classIndex) {
                    continue
                }
                if (iou(a, sorted[j]) > iouThreshold) {
                    suppressed[j] = true
                }
            }
        }
        return kept
    }

    fun extractBoardCorners(
        boxes: List<YoloDetectionBox>,
        labels: List<String>
    ): BoardCorners? {
        val boardBox = boxes
            .filter { labels.getOrNull(it.classIndex) == "board" }
            .maxByOrNull { it.confidence }
            ?: return null

        val x1 = (boardBox.cx - boardBox.width / 2f).coerceIn(0f, 1f)
        val y1 = (boardBox.cy - boardBox.height / 2f).coerceIn(0f, 1f)
        val x2 = (boardBox.cx + boardBox.width / 2f).coerceIn(0f, 1f)
        val y2 = (boardBox.cy + boardBox.height / 2f).coerceIn(0f, 1f)
        if (x2 - x1 < 0.15f || y2 - y1 < 0.15f) return null

        return BoardCorners(
            topLeft = NormalizedPoint(x1, y1),
            topRight = NormalizedPoint(x2, y1),
            bottomRight = NormalizedPoint(x2, y2),
            bottomLeft = NormalizedPoint(x1, y2)
        )
    }

    fun estimateWhiteAtBottomFromBoxes(
        boxes: List<YoloDetectionBox>,
        labels: List<String>
    ): Boolean {
        var whiteSumY = 0f
        var whiteCount = 0
        var blackSumY = 0f
        var blackCount = 0

        for (box in boxes) {
            val label = labels.getOrNull(box.classIndex) ?: continue
            val piece = Piece.fromNotationName(label) ?: continue
            if (piece.color == PieceColor.WHITE) {
                whiteSumY += box.cy
                whiteCount++
            } else {
                blackSumY += box.cy
                blackCount++
            }
        }
        if (whiteCount == 0 || blackCount == 0) return true
        val whiteAvgY = whiteSumY / whiteCount
        val blackAvgY = blackSumY / blackCount
        return whiteAvgY >= blackAvgY
    }

    fun mapBoxesToSquares(
        boxes: List<YoloDetectionBox>,
        labels: List<String> = DEFAULT_12_LABELS,
        whiteAtBottom: Boolean = true
    ): List<SquareDetection> {
        val bestPerSquare = mutableMapOf<Square, Pair<Piece, Float>>()

        for (box in boxes) {
            val label = labels.getOrNull(box.classIndex) ?: continue
            if (label == "board") continue
            val piece = Piece.fromNotationName(label) ?: continue

            // Bias slightly toward the piece base (+8% of box height) for angled 3D pieces while staying dead-center on 2D
            val anchorY = (box.cy + box.height * 0.08f).coerceIn(0f, 0.999f)
            val col = (box.cx * 8f).toInt().coerceIn(0, 7)
            val row = (anchorY * 8f).toInt().coerceIn(0, 7)
            val file = if (whiteAtBottom) col else 7 - col
            val rank = if (whiteAtBottom) 7 - row else row
            val square = Square(file, rank)

            val existing = bestPerSquare[square]
            if (existing == null || box.confidence > existing.second) {
                bestPerSquare[square] = piece to box.confidence
            }
        }

        return Square.ALL.map { sq ->
            val found = bestPerSquare[sq]
            SquareDetection(
                square = sq,
                piece = found?.first,
                confidence = found?.second ?: 0.92f,
                occupiedScore = found?.second ?: 0f
            )
        }
    }

    fun iou(a: YoloDetectionBox, b: YoloDetectionBox): Float {
        val ax1 = a.cx - a.width / 2f
        val ay1 = a.cy - a.height / 2f
        val ax2 = a.cx + a.width / 2f
        val ay2 = a.cy + a.height / 2f

        val bx1 = b.cx - b.width / 2f
        val by1 = b.cy - b.height / 2f
        val bx2 = b.cx + b.width / 2f
        val by2 = b.cy + b.height / 2f

        val interX1 = max(ax1, bx1)
        val interY1 = max(ay1, by1)
        val interX2 = min(ax2, bx2)
        val interY2 = min(ay2, by2)

        val interArea = max(0f, interX2 - interX1) * max(0f, interY2 - interY1)
        val areaA = a.width * a.height
        val areaB = b.width * b.height
        val unionArea = areaA + areaB - interArea
        return if (unionArea <= 1e-6f) 0f else interArea / unionArea
    }
}
