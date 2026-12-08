package com.chessvision.ai

import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.ai.explanation.LocalExplanationComposer
import com.chessvision.ai.ai.explanation.MoveExplanationGenerator
import com.chessvision.ai.ai.tutor.ChessTutorService
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.domain.analysis.ChessReasoningEngine
import com.chessvision.ai.domain.analysis.MoveClassification
import com.chessvision.ai.domain.analysis.MoveClassifier
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.utils.CaissaVoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningAndAiExplanationTest {

    @Test
    fun `ChessReasoningEngine identifies Knight fork against King and Rook`() {
        // White knight on d5 moves to c7, forking Black King on e8 and Black Rook on a8
        val board = FenCodec.decode("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1")!!
        val move = Move.fromUci("d5c7")!!
        val report = ChessReasoningEngine.analyzeMove(
            boardBefore = board,
            move = move,
            scoreFromMoverPerspective = EngineScore(centipawns = 520),
            rank = 1
        )
        assertTrue(report.tactical.any { it.title.contains("Fork", ignoreCase = true) })
        assertTrue(report.tactical.any { it.title.contains("Check", ignoreCase = true) })
    }

    @Test
    fun `MoveExplanationGenerator validates JSON and enforces verified Stockfish move and score`() {
        val generator = MoveExplanationGenerator(LlmApiClient())
        val rawJson = """
            ```json
            {
              "best_move": "WRONG_MOVE",
              "evaluation": "+99.9",
              "reasoning": {
                "why_best": "Develops the knight toward the center.",
                "tactical": "Controls e5 and d4.",
                "positional": "Improves piece activity.",
                "defensive": "Prepares kingside castling.",
                "strategic": "Supports central control.",
                "opponent_response": "Black typically replies Nc6.",
                "second_best_comparison": "Bc4 is slightly less flexible."
              }
            }
            ```
        """.trimIndent()

        val parsed = generator.parseAndVerifyJson(
            raw = rawJson,
            expectedBestMove = "Nf3",
            expectedEval = "+0.35",
            level = ExplanationLevel.INTERMEDIATE,
            model = "gpt-4o-mini"
        )
        assertNotNull(parsed)
        assertEquals("Nf3", parsed!!.bestMove)
        assertEquals("+0.35", parsed.evaluation)
        assertEquals("LLM_API", parsed.generatedBy)
    }

    @Test
    fun `LocalExplanationComposer and ChessTutorService generate grounded position answers`() {
        val board = FenCodec.decode("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3")!!
        val move = Move.fromUci("f1b5")!!
        val report = ChessReasoningEngine.analyzeMove(
            boardBefore = board,
            move = move,
            scoreFromMoverPerspective = EngineScore(centipawns = 42),
            principalVariationUci = listOf("f1b5", "a7a6", "b5a4"),
            rank = 1
        )
        val analysis = PositionAnalysisResult(
            fen = FenCodec.encode(board),
            gameStatus = GameStatus.ONGOING,
            materialBalanceCp = 0,
            candidateMoves = listOf(
                CandidateMoveAnalysis(
                    rank = 1,
                    uci = "f1b5",
                    san = "Bb5",
                    fromSquare = "f1",
                    toSquare = "b5",
                    score = EngineScore(centipawns = 42),
                    principalVariationUci = listOf("f1b5", "a7a6", "b5a4"),
                    principalVariationSan = listOf("Bb5", "a6", "Ba4"),
                    depth = 15,
                    reasoning = report
                )
            ),
            engineDurationMs = 120L,
            analysisDepth = 15
        )

        val local = LocalExplanationComposer.compose(analysis, ExplanationLevel.BEGINNER)
        assertEquals("Bb5", local.bestMove)
        assertTrue(local.reasoning.whyBest.contains("Bb5"))

        val tutor = ChessTutorService(LlmApiClient())
        val reply = tutor.answerLocally("Why is this move better?", board, analysis)
        assertTrue(reply.contains("Bb5"))
    }

    @Test
    fun `MoveClassifier classifies all 8 Chess_com move grades and explains non-best moves`() {
        assertEquals(MoveClassification.BRILLIANT, MoveClassifier.classify(isTopMove = true, cpLoss = 0, isSacrifice = true, postMoverCp = 250, gapOverSecond = 40, isBook = false))
        assertEquals(MoveClassification.GREAT, MoveClassifier.classify(isTopMove = true, cpLoss = 0, isSacrifice = false, postMoverCp = 180, gapOverSecond = 150, isBook = false))
        assertEquals(MoveClassification.BEST, MoveClassifier.classify(isTopMove = true, cpLoss = 0, isSacrifice = false, postMoverCp = 40, gapOverSecond = 15, isBook = false))
        assertEquals(MoveClassification.BOOK, MoveClassifier.classify(isTopMove = true, cpLoss = 5, isSacrifice = false, postMoverCp = 30, gapOverSecond = 10, isBook = true))
        assertEquals(MoveClassification.GOOD, MoveClassifier.classify(isTopMove = false, cpLoss = 30, isSacrifice = false, postMoverCp = 10, gapOverSecond = 0, isBook = false))
        assertEquals(MoveClassification.INACCURACY, MoveClassifier.classify(isTopMove = false, cpLoss = 85, isSacrifice = false, postMoverCp = -45, gapOverSecond = 0, isBook = false))
        assertEquals(MoveClassification.MISTAKE, MoveClassifier.classify(isTopMove = false, cpLoss = 190, isSacrifice = false, postMoverCp = -150, gapOverSecond = 0, isBook = false))
        assertEquals(MoveClassification.BLUNDER, MoveClassifier.classify(isTopMove = false, cpLoss = 420, isSacrifice = false, postMoverCp = -380, gapOverSecond = 0, isBook = false))

        // Verify non-best move review explains why it is inferior to the best move
        val start = FenCodec.decode("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")!!
        val e4Report = ChessReasoningEngine.analyzeMove(start, Move.fromUci("e2e4")!!, EngineScore(35))
        val beforeAnalysis = PositionAnalysisResult(
            fen = FenCodec.encode(start),
            gameStatus = GameStatus.ONGOING,
            materialBalanceCp = 0,
            candidateMoves = listOf(
                CandidateMoveAnalysis(
                    rank = 1, uci = "e2e4", san = "e4", fromSquare = "e2", toSquare = "e4",
                    score = EngineScore(35), principalVariationUci = listOf("e2e4", "e7e5"),
                    principalVariationSan = listOf("e4", "e5"), depth = 15, reasoning = e4Report
                )
            ),
            engineDurationMs = 40, analysisDepth = 15
        )
        val afterH3Board = FenCodec.decode("rnbqkbnr/pppppppp/8/8/8/7P/PPPPPPP1/RNBQKBNR b KQkq - 0 1")!!
        val e5Report = ChessReasoningEngine.analyzeMove(afterH3Board, Move.fromUci("e7e5")!!, EngineScore(160))
        val afterAnalysis = PositionAnalysisResult(
            fen = FenCodec.encode(afterH3Board),
            gameStatus = GameStatus.ONGOING,
            materialBalanceCp = 0,
            candidateMoves = listOf(
                CandidateMoveAnalysis(
                    rank = 1, uci = "e7e5", san = "e5", fromSquare = "e7", toSquare = "e5",
                    score = EngineScore(-160), principalVariationUci = listOf("e7e5"),
                    principalVariationSan = listOf("e5"), depth = 15, reasoning = e5Report
                )
            ),
            engineDurationMs = 40, analysisDepth = 15
        )

        val review = MoveClassifier.evaluatePlayedMove(start, Move.fromUci("h2h3")!!, beforeAnalysis, afterAnalysis)
        assertEquals(MoveClassification.MISTAKE, review.classification)
        assertTrue(review.whyNotBestExplanation.contains("e4"))
    }

    @Test
    fun `Caissa responds to arbitrary free-text messages and speech formatting works`() {
        val board = FenCodec.decode("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3")!!
        val report = ChessReasoningEngine.analyzeMove(board, Move.fromUci("f1b5")!!, EngineScore(42))
        val analysis = PositionAnalysisResult(
            fen = FenCodec.encode(board),
            gameStatus = GameStatus.ONGOING,
            materialBalanceCp = 0,
            candidateMoves = listOf(
                CandidateMoveAnalysis(
                    rank = 1, uci = "f1b5", san = "Bb5", fromSquare = "f1", toSquare = "b5",
                    score = EngineScore(42), principalVariationUci = listOf("f1b5", "a7a6"),
                    principalVariationSan = listOf("Bb5", "a6"), depth = 15, reasoning = report
                )
            ),
            engineDurationMs = 50,
            analysisDepth = 15
        )
        val tutor = ChessTutorService(LlmApiClient())

        val intro = tutor.answerLocally("Who are you?", board, analysis)
        assertTrue(intro.contains("Caissa") && intro.contains("goddess of chess"))

        val moveAsk = tutor.answerLocally("What if I play Bc4?", board, analysis)
        assertTrue(moveAsk.contains("Bc4") && moveAsk.contains("Bb5"))

        val squareAsk = tutor.answerLocally("What is on e5?", board, analysis)
        assertTrue(squareAsk.contains("e5") && squareAsk.contains("Black Pawn"))

        val scoreAsk = tutor.answerLocally("Who is winning here?", board, analysis)
        assertTrue(scoreAsk.contains("+0.42") || scoreAsk.contains("balanced"))

        val openEnded = tutor.answerLocally("How should I continue?", board, analysis)
        assertTrue(openEnded.contains("Bb5"))

        val speech = CaissaVoiceManager.formatChessTextForSpeech("Play Nf3 (+0.35) and later O-O or Qxd5+")
        assertTrue(speech.contains("Knight to f3") && speech.contains("castles kingside") && speech.contains("Queen captures on d5, check"))
    }
}
