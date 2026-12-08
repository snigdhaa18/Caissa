package com.chessvision.ai.vision.tracking

import android.graphics.Bitmap
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.vision.piecedetection.OccupancyHeuristicAnalyzer
import kotlin.math.abs

sealed class TrackingUpdate {
    data object NoChange : TrackingUpdate()
    data class OccludedOrUnstable(val reason: String) : TrackingUpdate()
    data class MoveDetected(
        val move: Move,
        val san: String,
        val newBoard: ChessBoard
    ) : TrackingUpdate()
    data class NeedsConfirmation(
        val candidates: List<Pair<Move, String>>,
        val changedSquares: List<Square>
    ) : TrackingUpdate()
}

/**
 * Temporal move tracker that monitors warped 8x8 square signatures over consecutive frames,
 * rejects hand occlusion and lighting jitter, and validates detected deltas against legal chess moves.
 */
class TemporalMoveTracker(
    private val stabilityFramesRequired: Int = 3,
    private val squareChangeThreshold: Double = 14.0,
    private val frameStabilityTolerance: Double = 5.5
) {
    private var baselineBoard: ChessBoard? = null
    private var baselineSignatures: DoubleArray? = null
    private val recentFrames = ArrayDeque<DoubleArray>()

    fun initialize(board: ChessBoard, squareBitmaps: Map<Square, Bitmap>) {
        baselineBoard = board
        baselineSignatures = computeSignatureVector(squareBitmaps)
        recentFrames.clear()
    }

    fun initializeFromSignatures(board: ChessBoard, signatures: DoubleArray) {
        require(signatures.size == 64)
        baselineBoard = board
        baselineSignatures = signatures.copyOf()
        recentFrames.clear()
    }

    fun updateFromBitmaps(squareBitmaps: Map<Square, Bitmap>): TrackingUpdate {
        return updateFromSignatures(computeSignatureVector(squareBitmaps))
    }

    fun updateFromSignatures(currentSignatures: DoubleArray): TrackingUpdate {
        val board = baselineBoard ?: return TrackingUpdate.NoChange
        val baseline = baselineSignatures ?: return TrackingUpdate.NoChange
        if (currentSignatures.size != 64) return TrackingUpdate.NoChange

        // Compensate for mild global lighting drift via median brightness offset
        val diffs = DoubleArray(64) { i -> currentSignatures[i] - baseline[i] }
        val sortedDiffs = diffs.sorted()
        val globalShift = sortedDiffs[32]
        val normalizedDeltas = DoubleArray(64) { i -> abs(diffs[i] - globalShift) }

        val changedIndices = (0..63).filter { normalizedDeltas[it] > squareChangeThreshold }
        if (changedIndices.isEmpty()) {
            recentFrames.clear()
            return TrackingUpdate.NoChange
        }

        // Hand occlusion or camera bump typically changes >= 6 squares simultaneously
        if (changedIndices.size >= 6) {
            recentFrames.clear()
            return TrackingUpdate.OccludedOrUnstable("Hand or camera movement detected (${changedIndices.size} squares disturbed).")
        }

        // Check temporal stability across last K frames
        val prevFrame = recentFrames.lastOrNull()
        if (prevFrame != null) {
            val interFrameMotion = (0..63).maxOf { i -> abs(currentSignatures[i] - prevFrame[i]) }
            if (interFrameMotion > frameStabilityTolerance) {
                recentFrames.clear()
                recentFrames.addLast(currentSignatures.copyOf())
                return TrackingUpdate.OccludedOrUnstable("Piece in motion — waiting for board to settle.")
            }
        }

        recentFrames.addLast(currentSignatures.copyOf())
        if (recentFrames.size < stabilityFramesRequired) {
            return TrackingUpdate.OccludedOrUnstable("Stabilizing move (${recentFrames.size}/$stabilityFramesRequired)...")
        }
        while (recentFrames.size > stabilityFramesRequired) {
            recentFrames.removeFirst()
        }

        val changedSquares = changedIndices.map { Square.fromIndex(it) }.toSet()
        val legalMoves = MoveGenerator.generateLegalMoves(board)

        val matchingMoves = legalMoves.filter { move ->
            expectedChangedSquares(move).let { expected ->
                expected.all { it in changedSquares } && changedSquares.size <= expected.size + 1
            }
        }

        return when {
            matchingMoves.size == 1 -> {
                val move = matchingMoves.first()
                val san = SanCodec.toSan(board, move)
                val nextBoard = MoveGenerator.applyMoveUnchecked(board, move)
                baselineBoard = nextBoard
                baselineSignatures = currentSignatures.copyOf()
                recentFrames.clear()
                TrackingUpdate.MoveDetected(move, san, nextBoard)
            }
            matchingMoves.size > 1 -> {
                val options = matchingMoves.take(4).map { it to SanCodec.toSan(board, it) }
                TrackingUpdate.NeedsConfirmation(options, changedSquares.toList())
            }
            else -> {
                TrackingUpdate.OccludedOrUnstable("Observed change on ${changedSquares.joinToString { it.name }} does not match a single legal move yet.")
            }
        }
    }

    fun confirmMove(move: Move, currentSignatures: DoubleArray? = null): ChessBoard? {
        val board = baselineBoard ?: return null
        val next = MoveGenerator.applyMove(board, move) ?: return null
        baselineBoard = next
        if (currentSignatures != null && currentSignatures.size == 64) {
            baselineSignatures = currentSignatures.copyOf()
        }
        recentFrames.clear()
        return next
    }

    private fun expectedChangedSquares(move: Move): Set<Square> {
        val set = mutableSetOf(move.from, move.to)
        if (move.isCastling) {
            val rank = move.from.rank
            if (move.to.file == 6) {
                set.add(Square(7, rank))
                set.add(Square(5, rank))
            } else if (move.to.file == 2) {
                set.add(Square(0, rank))
                set.add(Square(3, rank))
            }
        }
        if (move.isEnPassant) {
            set.add(Square(move.to.file, move.from.rank))
        }
        return set
    }

    companion object {
        fun computeSignatureVector(squareBitmaps: Map<Square, Bitmap>): DoubleArray {
            val vec = DoubleArray(64)
            for (sq in Square.ALL) {
                val bmp = squareBitmaps[sq]
                vec[sq.index] = if (bmp != null) OccupancyHeuristicAnalyzer.computeSquareSignature(bmp) else 0.0
            }
            return vec
        }
    }
}
