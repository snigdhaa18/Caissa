package com.chessvision.ai

import com.chessvision.ai.domain.chess.CastlingRights
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FenCodecAndReconstructionTest {

    @Test
    fun `starting position FEN round-trips identically`() {
        val board = ChessBoard.starting()
        val encoded = FenCodec.encode(board)
        assertEquals(ChessBoard.STARTING_FEN, encoded)
    }

    @Test
    fun `board reconstruction produces standard notation map`() {
        val board = ChessBoard.fromSquareMap(
            mapOf(
                Square.fromName("a1")!! to Piece(PieceColor.WHITE, PieceType.ROOK),
                Square.fromName("e1")!! to Piece(PieceColor.WHITE, PieceType.KING),
                Square.fromName("d8")!! to Piece(PieceColor.BLACK, PieceType.QUEEN),
                Square.fromName("e8")!! to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            activeColor = PieceColor.WHITE,
            castlingRights = CastlingRights(whiteQueenSide = true, whiteKingSide = false, blackKingSide = false, blackQueenSide = false)
        )

        val map = board.toSquareNotationMap()
        assertEquals("white_rook", map["a1"])
        assertEquals("white_king", map["e1"])
        assertEquals("black_queen", map["d8"])
        assertEquals("black_king", map["e8"])
        assertEquals(4, map.size)

        val fen = FenCodec.encode(board)
        assertEquals("3qk3/8/8/8/8/8/8/R3K3 w Q - 0 1", fen)
    }

    @Test
    fun `invalid FENs and illegal board setups are rejected`() {
        assertNull(FenCodec.decode("invalid-fen"))
        assertFalse(FenCodec.isValidFen("8/8/8/8/8/8/8/8 w - - 0 1")) // missing kings
        assertFalse(FenCodec.isValidFen("4k3/4K3/8/8/8/8/8/8 w - - 0 1")) // adjacent kings
        assertFalse(FenCodec.isValidFen("4k3/8/8/8/8/8/8/P3K3 w - - 0 1")) // pawn on rank 1
        assertTrue(FenCodec.isValidFen("4k3/8/8/8/8/8/8/4K2R b - - 0 1")) // Black to move, White not in check -> valid
        assertFalse(FenCodec.isValidFen("4k3/8/8/8/8/8/4R3/4K3 w - - 0 1")) // White to move while Black King is in check
    }

    @Test
    fun `castling rights are sanitized when rook is missing`() {
        val board = ChessBoard.fromSquareMap(
            pieces = mapOf(
                Square.fromName("e1")!! to Piece(PieceColor.WHITE, PieceType.KING),
                Square.fromName("e8")!! to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            castlingRights = CastlingRights.ALL
        )
        val fen = FenCodec.encode(board)
        assertEquals("4k3/8/8/8/8/8/8/4K3 w - - 0 1", fen)
        assertNotNull(FenCodec.decode(fen))
    }
}
