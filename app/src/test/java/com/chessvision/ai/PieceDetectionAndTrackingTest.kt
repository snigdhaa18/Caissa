package com.chessvision.ai

import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.vision.piecedetection.YoloPostProcessor
import com.chessvision.ai.vision.tracking.TemporalMoveTracker
import com.chessvision.ai.vision.tracking.TrackingUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PieceDetectionAndTrackingTest {

    @Test
    fun `YOLO output tensor decoding applies NMS and maps pieces to squares`() {
        // 16 channels x 3 anchors:
        // Anchor 0: White King at e1 (col 4, row 7 -> cx = 4.5/8, cy = 7.5/8), conf 0.92
        // Anchor 1: Duplicate White King overlapping Anchor 0, conf 0.65 (should be suppressed by NMS)
        // Anchor 2: Black Queen at d8 (col 3, row 0 -> cx = 3.5/8, cy = 0.5/8), conf 0.88
        val tensor = Array(16) { FloatArray(3) }

        // Anchor 0 (class 5 = white_king)
        tensor[0][0] = 4.5f / 8f
        tensor[1][0] = 7.5f / 8f
        tensor[2][0] = 0.10f
        tensor[3][0] = 0.10f
        tensor[4 + 5][0] = 0.92f

        // Anchor 1 overlapping Anchor 0
        tensor[0][1] = 4.52f / 8f
        tensor[1][1] = 7.48f / 8f
        tensor[2][1] = 0.10f
        tensor[3][1] = 0.10f
        tensor[4 + 5][1] = 0.65f

        // Anchor 2 (class 10 = black_queen)
        tensor[0][2] = 3.5f / 8f
        tensor[1][2] = 0.5f / 8f
        tensor[2][2] = 0.10f
        tensor[3][2] = 0.10f
        tensor[4 + 10][2] = 0.88f

        val boxes = YoloPostProcessor.parseYoloOutput(tensor)
        assertEquals(2, boxes.size)

        val detections = YoloPostProcessor.mapBoxesToSquares(
            boxes = boxes,
            labels = YoloPostProcessor.DEFAULT_12_LABELS,
            whiteAtBottom = true
        )
        assertEquals(64, detections.size)
        val e1 = detections.first { it.square == Square.fromName("e1") }
        val d8 = detections.first { it.square == Square.fromName("d8") }
        assertEquals(PieceType.KING, e1.piece?.type)
        assertEquals(PieceColor.WHITE, e1.piece?.color)
        assertEquals(PieceType.QUEEN, d8.piece?.type)
        assertEquals(PieceColor.BLACK, d8.piece?.color)
    }

    @Test
    fun `TemporalMoveTracker detects e2e4 after stability frames and rejects hand occlusion`() {
        val board = ChessBoard.starting()
        val tracker = TemporalMoveTracker(stabilityFramesRequired = 2)
        val baseline = DoubleArray(64) { 100.0 }
        tracker.initializeFromSignatures(board, baseline)

        // Frame with hand occlusion (10 squares disturbed) -> rejected
        val occluded = baseline.copyOf().apply {
            for (i in 0 until 10) this[i] = 160.0
        }
        val occResult = tracker.updateFromSignatures(occluded)
        assertTrue(occResult is TrackingUpdate.OccludedOrUnstable)

        // Frame with e2 and e4 changed (even with +8 global lighting shift!)
        val e2 = Square.fromName("e2")!!.index
        val e4 = Square.fromName("e4")!!.index
        val afterE4 = DoubleArray(64) { 108.0 }.apply {
            this[e2] = 135.0
            this[e4] = 80.0
        }
        val frame1 = tracker.updateFromSignatures(afterE4)
        assertTrue(frame1 is TrackingUpdate.OccludedOrUnstable) // stabilizing 1/2

        val frame2 = tracker.updateFromSignatures(afterE4)
        assertTrue(frame2 is TrackingUpdate.MoveDetected)
        val detected = frame2 as TrackingUpdate.MoveDetected
        assertEquals("e4", detected.san)
        assertEquals("e2e4", detected.move.uci)
    }

    @Test
    fun `13-class YOLOv8 board plus pieces detects Black-at-bottom orientation accurately`() {
        // 17 channels (4 + 13 classes) x 3 anchors:
        // Anchor 0: class 0 ("board") covering full board
        // Anchor 1: class 1 ("white_king") at top row (cy = 0.5/8 -> row 0)
        // Anchor 2: class 7 ("black_king") at bottom row (cy = 7.5/8 -> row 7)
        val tensor = Array(17) { FloatArray(3) }
        tensor[0][0] = 0.5f; tensor[1][0] = 0.5f; tensor[2][0] = 0.9f; tensor[3][0] = 0.9f; tensor[4 + 0][0] = 0.95f
        tensor[0][1] = 4.5f / 8f; tensor[1][1] = 0.5f / 8f; tensor[2][1] = 0.1f; tensor[3][1] = 0.1f; tensor[4 + 1][1] = 0.91f
        tensor[0][2] = 6.5f / 8f; tensor[1][2] = 7.5f / 8f; tensor[2][2] = 0.1f; tensor[3][2] = 0.1f; tensor[4 + 7][2] = 0.93f

        val boxes = YoloPostProcessor.parseYoloOutput(tensor, numClasses = 13)
        val labels = YoloPostProcessor.DEFAULT_13_LABELS
        val boardCorners = YoloPostProcessor.extractBoardCorners(boxes, labels)
        assertTrue(boardCorners != null)

        val whiteAtBottom = YoloPostProcessor.estimateWhiteAtBottomFromBoxes(boxes, labels)
        assertEquals(false, whiteAtBottom)

        val mapped = YoloPostProcessor.mapBoxesToSquares(boxes, labels, whiteAtBottom = whiteAtBottom)
        // With whiteAtBottom=false: col 4, row 0 -> file = 7-4 = 3 ('d'), rank = 0 ('1') => d1!
        val d1 = mapped.first { it.square == Square.fromName("d1") }
        // col 6, row 7 -> file = 7-6 = 1 ('b')? Wait: col 6 -> 7-6 = 1 ('b'), rank = 7 ('8') => b8
        val b8 = mapped.first { it.square == Square.fromName("b8") }
        assertEquals(PieceType.KING, d1.piece?.type)
        assertEquals(PieceColor.WHITE, d1.piece?.color)
        assertEquals(PieceType.KING, b8.piece?.type)
        assertEquals(PieceColor.BLACK, b8.piece?.color)
    }
}
