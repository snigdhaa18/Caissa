package com.chessvision.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.chessvision.ai.data.database.ChessVisionDatabase
import com.chessvision.ai.data.models.CandidateMoveAnalysis
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.models.TutorChatMessage
import com.chessvision.ai.data.models.TutorRole
import com.chessvision.ai.data.repository.AnalysisHistoryRepository
import com.chessvision.ai.domain.analysis.ChessReasoningEngine
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.FenCodec
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.Move
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DatabaseRepositoryTest {

    private lateinit var db: ChessVisionDatabase
    private lateinit var repository: AnalysisHistoryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ChessVisionDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AnalysisHistoryRepository(db.savedAnalysisDao(), db.tutorMessageDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `saving, querying, and deleting analysis and tutor messages works`() = runTest {
        val board = ChessBoard.starting()
        val fen = FenCodec.encode(board)
        val move = Move.fromUci("e2e4")!!
        val report = ChessReasoningEngine.analyzeMove(board, move, EngineScore(35))
        val result = PositionAnalysisResult(
            fen = fen,
            gameStatus = GameStatus.ONGOING,
            materialBalanceCp = 0,
            candidateMoves = listOf(
                CandidateMoveAnalysis(
                    rank = 1,
                    uci = "e2e4",
                    san = "e4",
                    fromSquare = "e2",
                    toSquare = "e4",
                    score = EngineScore(35),
                    principalVariationUci = listOf("e2e4", "e7e5"),
                    principalVariationSan = listOf("e4", "e5"),
                    depth = 15,
                    reasoning = report
                )
            ),
            engineDurationMs = 50L,
            analysisDepth = 15
        )

        val id = repository.saveAnalysis(result, null, listOf("e2e4"), sourceType = "MANUAL")
        val all = repository.observeAllAnalyses().first()
        assertEquals(1, all.size)
        assertEquals("e4", all.first().bestMoveSan)
        assertNotNull(repository.getAnalysisById(id))

        repository.saveTutorMessage(
            fen,
            TutorChatMessage("m1", TutorRole.USER, "Why e4?", sourceLabel = "You")
        )
        val msgs = repository.observeTutorMessages(fen).first()
        assertEquals(1, msgs.size)
        assertEquals("Why e4?", msgs.first().content)

        repository.deleteAnalysis(id)
        assertNull(repository.getAnalysisById(id))
    }
}
