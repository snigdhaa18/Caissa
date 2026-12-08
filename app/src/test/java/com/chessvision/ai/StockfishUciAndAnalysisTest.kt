package com.chessvision.ai

import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.usecases.AnalyzePositionUseCase
import com.chessvision.ai.engine.stockfish.StockfishEngine
import com.chessvision.ai.engine.uci.UciParser
import com.chessvision.ai.engine.uci.UciTransport
import com.chessvision.ai.utils.AppResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockfishUciAndAnalysisTest {

    @Test
    fun `UCI parser extracts MultiPV 1 to N centipawn and mate scores`() {
        val line1 = "info depth 18 seldepth 24 multipv 1 score cp 124 nodes 540000 nps 900000 pv g1f3 b8c6 f1c4"
        val line2 = "info depth 18 seldepth 22 multipv 2 score cp 82 nodes 540000 nps 900000 pv f1c4 g8f6 d2d3"
        val line4 = "info depth 18 seldepth 21 multipv 4 score cp 41 nodes 540000 nps 900000 pv d2d4 d7d5"
        val mateLine = "info depth 12 multipv 1 score mate 3 pv d8h4 g2g3 h4e4"

        val parsed1 = UciParser.parseInfoLine(line1)!!
        assertEquals(18, parsed1.depth)
        assertEquals(1, parsed1.multiPvIndex)
        assertEquals(124, parsed1.score.centipawns)
        assertEquals("+1.24", parsed1.score.formatDisplay())
        assertEquals(listOf("g1f3", "b8c6", "f1c4"), parsed1.pvMovesUci)

        val parsed2 = UciParser.parseInfoLine(line2)!!
        assertEquals(2, parsed2.multiPvIndex)
        assertEquals(82, parsed2.score.centipawns)

        val parsed4 = UciParser.parseInfoLine(line4)!!
        assertEquals(4, parsed4.multiPvIndex)
        assertEquals(41, parsed4.score.centipawns)

        val parsedMate = UciParser.parseInfoLine(mateLine)!!
        assertEquals(3, parsedMate.score.mateIn)
        assertEquals("M3", parsedMate.score.formatDisplay())

        val best = UciParser.parseBestMove("bestmove g1f3 ponder b8c6")!!
        assertEquals("g1f3", best.first)
        assertEquals("b8c6", best.second)
    }

    @Test
    fun `StockfishEngine and AnalyzePositionUseCase extract N moves and predictions for both sides`() = runTest {
        val scriptedTransport = ScriptedUciTransport()
        val engine = StockfishEngine(transportFactory = { AppResult.Success(scriptedTransport) })
        val useCase = AnalyzePositionUseCase(engine)

        val board = ChessBoard.starting()
        val result = useCase(board, AnalysisDepthPreset.FAST, multiPvCount = 4)
        assertTrue(result is AppResult.Success)
        val analysis = (result as AppResult.Success).data

        assertEquals(4, analysis.candidateMoves.size)
        assertEquals("e4", analysis.candidateMoves[0].san)
        assertEquals("d4", analysis.candidateMoves[1].san)
        assertEquals("Nf3", analysis.candidateMoves[2].san)
        assertEquals("c4", analysis.candidateMoves[3].san)

        // Best & second-best getters work seamlessly
        assertNotNull(analysis.bestMove)
        assertNotNull(analysis.secondBestMove)
        assertEquals("+0.35", analysis.bestMove!!.score.formatDisplay())

        // Opponent prediction includes top reply AND alternative reply
        val opp = analysis.bestMove!!.opponentPrediction!!
        assertEquals("e5", opp.opponentMoveSan)
        assertEquals("c5", opp.alternativeOpponentReplySan)

        // Opponent immediate threats (flipped turn) also populated
        assertTrue(analysis.opponentThreatMoves.isNotEmpty())
        assertEquals("e5", analysis.opponentThreatMoves.first().san)

        engine.shutdown()
    }

    private class ScriptedUciTransport : UciTransport {
        private val outQueue = ArrayDeque<String>()
        private var currentFen: String = ""
        private var multiPv: Int = 2
        override var isAlive: Boolean = false
            private set

        override fun start() {
            isAlive = true
        }

        override fun sendCommand(command: String) {
            when {
                command == "uci" -> {
                    outQueue.addLast("") // simulate JNI timeout tick before output
                    outQueue.addLast("id name Stockfish-Test")
                    outQueue.addLast("uciok")
                }
                command == "isready" -> {
                    outQueue.addLast("") // simulate JNI timeout tick
                    outQueue.addLast("readyok")
                }
                command.startsWith("setoption name MultiPV value ") -> {
                    multiPv = command.removePrefix("setoption name MultiPV value ").trim().toIntOrNull() ?: 2
                }
                command.startsWith("position fen ") -> {
                    currentFen = command.removePrefix("position fen ").trim()
                }
                command.startsWith("go depth ") -> {
                    when {
                        currentFen.startsWith("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w") -> {
                            outQueue.addLast("info depth 10 multipv 1 score cp 35 pv e2e4 e7e5 g1f3 b8c6")
                            if (multiPv >= 2) outQueue.addLast("info depth 10 multipv 2 score cp 25 pv d2d4 d7d5 c2c4")
                            if (multiPv >= 3) outQueue.addLast("info depth 10 multipv 3 score cp 20 pv g1f3 d7d5 d2d4")
                            if (multiPv >= 4) outQueue.addLast("info depth 10 multipv 4 score cp 15 pv c2c4 e7e5 b1c3")
                            outQueue.addLast("bestmove e2e4 ponder e7e5")
                        }
                        currentFen.startsWith("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b") -> {
                            outQueue.addLast("info depth 7 multipv 1 score cp 30 pv e7e5 g1f3")
                            outQueue.addLast("bestmove e7e5")
                        }
                        else -> {
                            outQueue.addLast("info depth 8 multipv 1 score cp -30 pv e7e5 g1f3 b8c6")
                            if (multiPv >= 2) outQueue.addLast("info depth 8 multipv 2 score cp -24 pv c7c5 g1f3 d7d6")
                            outQueue.addLast("bestmove e7e5 ponder g1f3")
                        }
                    }
                }
            }
        }

        override fun readLine(): String? = outQueue.removeFirstOrNull()

        override fun close() {
            isAlive = false
        }
    }
}
