package com.chessvision.ai.domain.usecases

import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.data.models.OpponentResponsePrediction
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.analysis.ChessReasoningEngine
import com.chessvision.ai.domain.analysis.MaterialEvaluator
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.engine.stockfish.StockfishEngine
import com.chessvision.ai.engine.uci.UciInfoLine
import com.chessvision.ai.utils.AppResult

class AnalyzePositionUseCase(
    private val stockfishEngine: StockfishEngine
) {
    suspend operator fun invoke(
        board: ChessBoard,
        depthPreset: AnalysisDepthPreset = AnalysisDepthPreset.BALANCED,
        multiPvCount: Int = 3
    ): AppResult<PositionAnalysisResult> {
        val validation = FenCodec.validate(board)
        if (!validation.isValid) {
            return AppResult.Error(validation.errors.joinToString("\n"))
        }

        val fen = FenCodec.encode(board)
        val status = MoveGenerator.getGameStatus(board)
        val materialBalanceCp = MaterialEvaluator.evaluate(board).netWhiteCp

        if (status == GameStatus.CHECKMATE || status == GameStatus.STALEMATE) {
            return AppResult.Success(
                PositionAnalysisResult(
                    fen = fen,
                    gameStatus = status,
                    materialBalanceCp = materialBalanceCp,
                    candidateMoves = emptyList(),
                    opponentThreatMoves = emptyList(),
                    engineDurationMs = 0L,
                    analysisDepth = 0,
                    requestedMultiPv = multiPvCount
                )
            )
        }

        val legalMovesCount = MoveGenerator.generateLegalMoves(board).size.coerceAtLeast(1)
        val effectiveMultiPv = multiPvCount.coerceIn(1, legalMovesCount)

        val engineResult = stockfishEngine.analyze(
            fen = fen,
            depth = depthPreset.depth,
            multiPv = effectiveMultiPv
        )

        if (engineResult is AppResult.Error) {
            return AppResult.Error(engineResult.message, engineResult.cause)
        }

        val uciResult = (engineResult as AppResult.Success).data
        val orderedLines = uciResult.lines.entries
            .sortedBy { it.key }
            .map { it.value }
            .ifEmpty {
                uciResult.bestMoveUci?.let {
                    listOf(UciInfoLine(depthPreset.depth, 1, EngineScore(centipawns = 0), listOf(it)))
                } ?: emptyList()
            }

        if (orderedLines.isEmpty()) {
            return AppResult.Error("Stockfish did not return any candidate moves for this position.")
        }

        val candidates = mutableListOf<CandidateMoveAnalysis>()
        var bestLineScore: EngineScore? = null
        var bestReport: com.chessvision.ai.domain.analysis.MoveReasoningReport? = null

        for ((index, line) in orderedLines.withIndex()) {
            val rank = index + 1
            val built = buildCandidateAnalysis(
                board = board,
                rank = rank,
                line = line,
                predictionDepth = (depthPreset.depth - 4).coerceAtLeast(7)
            ) ?: continue

            if (rank == 1) {
                bestLineScore = line.score
                bestReport = built.reasoning
                candidates.add(built)
            } else {
                val comparison = if (bestLineScore != null && bestReport != null) {
                    ChessReasoningEngine.compareSecondBestToBest(
                        bestMoveSan = candidates.first().san,
                        bestScore = bestLineScore,
                        secondBestSan = built.san,
                        secondBestScore = line.score,
                        bestReport = bestReport,
                        secondReport = built.reasoning
                    )
                } else null
                candidates.add(built.copy(inferioritySummary = comparison))
            }
        }

        if (candidates.isEmpty()) {
            return AppResult.Error("Engine returned no valid legal moves.")
        }

        // Also analyze Opponent's best immediate moves/threats in the current position (both sides)
        val opponentThreats = analyzeOpponentSideThreats(
            board = board,
            threatDepth = (depthPreset.depth - 5).coerceAtLeast(7),
            maxMoves = effectiveMultiPv.coerceAtMost(3)
        )

        return AppResult.Success(
            PositionAnalysisResult(
                fen = fen,
                gameStatus = status,
                materialBalanceCp = materialBalanceCp,
                candidateMoves = candidates,
                opponentThreatMoves = opponentThreats,
                engineDurationMs = uciResult.durationMs,
                analysisDepth = orderedLines.first().depth,
                requestedMultiPv = effectiveMultiPv
            )
        )
    }

    private suspend fun analyzeOpponentSideThreats(
        board: ChessBoard,
        threatDepth: Int,
        maxMoves: Int
    ): List<CandidateMoveAnalysis> {
        if (MoveGenerator.isInCheck(board, board.activeColor)) {
            return emptyList()
        }
        val flipped = board.copy(
            activeColor = board.activeColor.opposite(),
            enPassantTarget = null
        )
        if (!FenCodec.validate(flipped).isValid) {
            return emptyList()
        }

        val oppRes = stockfishEngine.analyze(
            fen = FenCodec.encode(flipped),
            depth = threatDepth,
            multiPv = maxMoves,
            timeoutMs = 10_000L
        )
        val uci = (oppRes as? AppResult.Success)?.data ?: return emptyList()
        return uci.lines.entries.sortedBy { it.key }.mapIndexedNotNull { idx, (_, line) ->
            val uciMove = line.pvMovesUci.firstOrNull() ?: return@mapIndexedNotNull null
            val legalMove = MoveGenerator.findMatchingLegalMove(flipped, uciMove) ?: return@mapIndexedNotNull null
            val san = SanCodec.toSan(flipped, legalMove)
            val pvSan = SanCodec.uciLineToSan(flipped, line.pvMovesUci, maxPlies = 6)
            val reasoning = ChessReasoningEngine.analyzeMove(
                boardBefore = flipped,
                move = legalMove,
                scoreFromMoverPerspective = line.score,
                principalVariationUci = line.pvMovesUci,
                rank = idx + 1
            )
            CandidateMoveAnalysis(
                rank = idx + 1,
                uci = legalMove.uci,
                san = san,
                fromSquare = legalMove.from.name,
                toSquare = legalMove.to.name,
                score = toWhitePerspective(line.score, flipped.activeColor),
                principalVariationUci = line.pvMovesUci,
                principalVariationSan = pvSan,
                depth = line.depth,
                reasoning = reasoning,
                opponentPrediction = null
            )
        }
    }

    private suspend fun buildCandidateAnalysis(
        board: ChessBoard,
        rank: Int,
        line: UciInfoLine,
        predictionDepth: Int
    ): CandidateMoveAnalysis? {
        val uciMove = line.pvMovesUci.firstOrNull() ?: return null
        val legalMove = MoveGenerator.findMatchingLegalMove(board, uciMove) ?: return null
        val san = SanCodec.toSan(board, legalMove)
        val pvSan = SanCodec.uciLineToSan(board, line.pvMovesUci, maxPlies = 8)
        val whiteScore = toWhitePerspective(line.score, board.activeColor)

        val reasoning = ChessReasoningEngine.analyzeMove(
            boardBefore = board,
            move = legalMove,
            scoreFromMoverPerspective = line.score,
            principalVariationUci = line.pvMovesUci,
            rank = rank
        )

        val opponentPrediction = predictOpponentResponse(
            boardBefore = board,
            candidateMoveUci = legalMove.uci,
            fallbackPvUci = line.pvMovesUci,
            predictionDepth = predictionDepth
        )

        return CandidateMoveAnalysis(
            rank = rank,
            uci = legalMove.uci,
            san = san,
            fromSquare = legalMove.from.name,
            toSquare = legalMove.to.name,
            score = whiteScore,
            principalVariationUci = line.pvMovesUci,
            principalVariationSan = pvSan,
            depth = line.depth,
            reasoning = reasoning,
            opponentPrediction = opponentPrediction
        )
    }

    private suspend fun predictOpponentResponse(
        boardBefore: ChessBoard,
        candidateMoveUci: String,
        fallbackPvUci: List<String>,
        predictionDepth: Int
    ): OpponentResponsePrediction? {
        val candidateMove = MoveGenerator.findMatchingLegalMove(boardBefore, candidateMoveUci) ?: return null
        val boardAfterCandidate = MoveGenerator.applyMoveUnchecked(boardBefore, candidateMove)
        val statusAfter = MoveGenerator.getGameStatus(boardAfterCandidate)
        if (statusAfter == GameStatus.CHECKMATE || statusAfter == GameStatus.STALEMATE) {
            return null
        }

        val afterFen = FenCodec.encode(boardAfterCandidate)
        val oppAnalysis = stockfishEngine.analyze(
            fen = afterFen,
            depth = predictionDepth,
            multiPv = 2,
            timeoutMs = 10_000L
        )

        val oppLines = (oppAnalysis as? AppResult.Success)?.data?.lines
        val oppLine = oppLines?.get(1)
        val oppAltLine = oppLines?.get(2)
        val oppMoveUci = oppLine?.pvMovesUci?.firstOrNull()
            ?: fallbackPvUci.getOrNull(1)
            ?: return null

        val oppLegalMove = MoveGenerator.findMatchingLegalMove(boardAfterCandidate, oppMoveUci) ?: return null
        val oppSan = SanCodec.toSan(boardAfterCandidate, oppLegalMove)
        val oppScoreMover = oppLine?.score ?: EngineScore(centipawns = 0)
        val oppReasoning = ChessReasoningEngine.analyzeMove(
            boardBefore = boardAfterCandidate,
            move = oppLegalMove,
            scoreFromMoverPerspective = oppScoreMover,
            principalVariationUci = oppLine?.pvMovesUci ?: emptyList(),
            rank = 1
        )

        val altOppMove = oppAltLine?.pvMovesUci?.firstOrNull()?.let {
            MoveGenerator.findMatchingLegalMove(boardAfterCandidate, it)
        }
        val altOppSan = altOppMove?.let { SanCodec.toSan(boardAfterCandidate, it) }
        val altOppEval = oppAltLine?.score?.let { toWhitePerspective(it, boardAfterCandidate.activeColor) }

        val boardAfterOpp = MoveGenerator.applyMoveUnchecked(boardAfterCandidate, oppLegalMove)
        val userContinuationUci = oppLine?.pvMovesUci?.getOrNull(1) ?: fallbackPvUci.getOrNull(2)
        val userContinuationMove = userContinuationUci?.let { MoveGenerator.findMatchingLegalMove(boardAfterOpp, it) }
        val userContinuationSan = userContinuationMove?.let { SanCodec.toSan(boardAfterOpp, it) }

        val continuationLineSan = SanCodec.uciLineToSan(
            boardAfterCandidate,
            oppLine?.pvMovesUci ?: fallbackPvUci.drop(1),
            maxPlies = 6
        )

        val whyOpponentPlays = oppReasoning.allFindings().take(2).joinToString(" ") { it.detail }
            .ifBlank { "Develops counterplay and contests key squares in response." }

        return OpponentResponsePrediction(
            opponentMoveUci = oppLegalMove.uci,
            opponentMoveSan = oppSan,
            opponentFromSquare = oppLegalMove.from.name,
            opponentToSquare = oppLegalMove.to.name,
            whyOpponentPlaysIt = whyOpponentPlays,
            userContinuationUci = userContinuationMove?.uci,
            userContinuationSan = userContinuationSan,
            resultingEval = toWhitePerspective(oppScoreMover, boardAfterCandidate.activeColor),
            continuationLineSan = continuationLineSan,
            alternativeOpponentReplySan = altOppSan,
            alternativeOpponentEval = altOppEval
        )
    }

    companion object {
        fun toWhitePerspective(scoreFromMover: EngineScore, moverColor: PieceColor): EngineScore {
            if (moverColor == PieceColor.WHITE) return scoreFromMover
            return EngineScore(
                centipawns = scoreFromMover.centipawns?.let { -it },
                mateIn = scoreFromMover.mateIn?.let { -it }
            )
        }
    }
}
