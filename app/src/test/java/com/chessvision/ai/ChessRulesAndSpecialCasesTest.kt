package com.chessvision.ai

import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.PgnCodec
import com.chessvision.ai.domain.chess.PgnParseResult
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesAndSpecialCasesTest {

    @Test
    fun `starting position has 20 legal moves`() {
        val board = FenCodec.decode("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")!!
        val moves = MoveGenerator.generateLegalMoves(board)
        assertEquals(20, moves.size)
    }

    @Test
    fun `check and checkmate are detected accurately (Fool's Mate)`() {
        var board = FenCodec.decode("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")!!
        for (uci in listOf("f2f3", "e7e5", "g2g4", "d8h4")) {
            val move = MoveGenerator.findMatchingLegalMove(board, uci)
            assertNotNull("Expected $uci to be legal", move)
            board = MoveGenerator.applyMove(board, move!!)!!
        }
        assertTrue(MoveGenerator.isInCheck(board, PieceColor.WHITE))
        assertEquals(GameStatus.CHECKMATE, MoveGenerator.getGameStatus(board))
    }

    @Test
    fun `stalemate is detected accurately`() {
        // Black king on h8, White queen on f7, White king on g6 -> Black to move has 0 legal moves and is not in check
        val board = FenCodec.decode("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")!!
        assertFalse(MoveGenerator.isInCheck(board, PieceColor.BLACK))
        assertEquals(GameStatus.STALEMATE, MoveGenerator.getGameStatus(board))
    }

    @Test
    fun `castling works when legal and is blocked when passing through check`() {
        // Legal kingside & queenside castling
        val legalBoard = FenCodec.decode("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        val legalMoves = MoveGenerator.generateLegalMoves(legalBoard)
        assertTrue(legalMoves.any { it.uci == "e1g1" && it.isCastling })
        assertTrue(legalMoves.any { it.uci == "e1c1" && it.isCastling })

        val afterCastle = MoveGenerator.applyMove(legalBoard, Move.fromUci("e1g1")!!)!!
        assertEquals(PieceType.KING, afterCastle["g1"]?.type)
        assertEquals(PieceType.ROOK, afterCastle["f1"]?.type)

        // Blocked by enemy rook attacking f1
        val attackedBoard = FenCodec.decode("5r2/8/8/8/8/8/8/4K2R w K - 0 1")!!
        assertFalse(MoveGenerator.generateLegalMoves(attackedBoard).any { it.uci == "e1g1" })
    }

    @Test
    fun `en passant capture removes opposing pawn`() {
        val board = FenCodec.decode("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")!!
        val epMove = MoveGenerator.findMatchingLegalMove(board, "e5d6")
        assertNotNull(epMove)
        assertTrue(epMove!!.isEnPassant)

        val after = MoveGenerator.applyMove(board, epMove)!!
        assertNull(after["d5"])
        assertEquals(PieceType.PAWN, after["d6"]?.type)
        assertEquals(PieceColor.WHITE, after["d6"]?.color)
    }

    @Test
    fun `pawn promotion supports Queen Rook Bishop Knight`() {
        val board = FenCodec.decode("7k/4P3/8/8/8/8/8/4K3 w - - 0 1")!!
        val promos = MoveGenerator.generateLegalMovesFrom(board, Square.fromName("e7")!!)
        assertEquals(4, promos.size)
        assertTrue(promos.any { it.promotion == PieceType.QUEEN })
        assertTrue(promos.any { it.promotion == PieceType.KNIGHT })

        val qMove = promos.first { it.promotion == PieceType.QUEEN }
        assertEquals("e8=Q+", SanCodec.toSan(board, qMove))
    }

    @Test
    fun `draw positions (50-move rule and insufficient material) are detected`() {
        val fiftyMove = FenCodec.decode("4k3/8/8/8/8/8/4R3/4K3 w - - 100 60")!!
        assertEquals(GameStatus.DRAW_FIFTY_MOVE, MoveGenerator.getGameStatus(fiftyMove))

        val kvk = FenCodec.decode("4k3/8/8/8/8/8/8/4K3 w - - 0 1")!!
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, MoveGenerator.getGameStatus(kvk))

        val kbvk = FenCodec.decode("4k3/8/8/8/8/8/4B3/4K3 w - - 0 1")!!
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, MoveGenerator.getGameStatus(kbvk))
    }

    @Test
    fun `PGN codec round-trips Italian Game opening`() {
        val uciMoves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")
        val pgn = PgnCodec.toPgn(uciMoves = uciMoves)
        assertTrue(pgn.contains("1. e4 e5 2. Nf3 Nc6 3. Bc4"))
        val parsed = PgnCodec.parseSanMoves(pgn)
        assertEquals(uciMoves, parsed.map { it.uci })
    }

    @Test
    fun `PGN parser handles comments, variations, NAGs, zero-castling and FEN header`() {
        val realWorldPgn = """
            [Event "Club Game"]
            [White "Alice"]
            [Black "Bob"]
            [Result "1-0"]

            1. e4 {[%clk 0:09:58]} e5 $1 2. Nf3 (2. f4 exf4) Nc6!? 3. Bb5 a6 4. Ba4 Nf6 5. 0-0 Be7 1-0
        """.trimIndent()

        val result = PgnCodec.parsePgn(realWorldPgn)
        assertTrue(result is PgnParseResult.Success)
        val ok = result as PgnParseResult.Success
        assertEquals(
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7"),
            ok.moves.map { it.uci }
        )
        assertEquals(PieceColor.WHITE, ok.finalBoard.activeColor)

        val fenPgn = """
            [SetUp "1"]
            [FEN "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"]

            1... c5 2. Nf3 Nc6 *
        """.trimIndent()
        val fenResult = PgnCodec.parsePgn(fenPgn)
        assertTrue(fenResult is PgnParseResult.Success)
        val fenOk = fenResult as PgnParseResult.Success
        assertEquals(listOf("c7c5", "g1f3", "b8c6"), fenOk.moves.map { it.uci })
        assertEquals(PieceColor.WHITE, fenOk.finalBoard.activeColor)

        val badResult = PgnCodec.parsePgn("1. e4 Qx99")
        assertTrue(badResult is PgnParseResult.Error)
    }
}
