package com.chessvision.ai.data.repository

import com.chessvision.ai.data.database.SavedAnalysisDao
import com.chessvision.ai.data.database.SavedAnalysisEntity
import com.chessvision.ai.data.database.TutorMessageDao
import com.chessvision.ai.data.database.TutorMessageEntity
import com.chessvision.ai.data.models.AiExplanationResponse
import com.chessvision.ai.data.models.PositionAnalysisResult
import com.chessvision.ai.data.models.TutorChatMessage
import com.chessvision.ai.data.models.TutorRole
import com.chessvision.ai.domain.chess.PgnCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AnalysisHistoryRepository(
    private val analysisDao: SavedAnalysisDao,
    private val tutorDao: TutorMessageDao,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
) {
    fun observeAllAnalyses(): Flow<List<SavedAnalysisEntity>> = analysisDao.observeAll()

    fun observeRecentAnalyses(limit: Int = 5): Flow<List<SavedAnalysisEntity>> = analysisDao.observeRecent(limit)

    suspend fun getAnalysisById(id: Long): SavedAnalysisEntity? = analysisDao.getById(id)

    suspend fun saveAnalysis(
        result: PositionAnalysisResult,
        explanation: AiExplanationResponse?,
        movesUci: List<String>,
        startFen: String = result.fen,
        sourceType: String = "MANUAL",
        title: String? = null
    ): Long {
        val best = result.bestMove ?: return -1L
        val second = result.secondBestMove
        val pgn = PgnCodec.toPgn(startFen = startFen, uciMoves = movesUci)
        val explanationJson = explanation?.let { json.encodeToString(it) } ?: "{}"
        val movesJson = json.encodeToString(movesUci)

        val autoTitle = title ?: buildString {
            append(best.san)
            append(" (")
            append(best.score.formatDisplay())
            append(")")
        }

        return analysisDao.insert(
            SavedAnalysisEntity(
                createdAt = result.timestamp,
                title = autoTitle,
                fen = result.fen,
                pgn = pgn,
                movesHistoryJson = movesJson,
                bestMoveSan = best.san,
                bestMoveUci = best.uci,
                bestEvalDisplay = best.score.formatDisplay(),
                bestPvSan = best.principalVariationSan.joinToString(" "),
                secondBestMoveSan = second?.san,
                secondBestMoveUci = second?.uci,
                secondBestEvalDisplay = second?.score?.formatDisplay(),
                secondBestPvSan = second?.principalVariationSan?.joinToString(" "),
                opponentBestResponseSan = best.opponentPrediction?.opponentMoveSan,
                explanationJson = explanationJson,
                analysisDepth = result.analysisDepth,
                sourceType = sourceType
            )
        )
    }

    suspend fun deleteAnalysis(id: Long) = analysisDao.deleteById(id)

    suspend fun clearAllHistory() {
        analysisDao.deleteAll()
        tutorDao.deleteAll()
    }

    fun observeTutorMessages(fen: String): Flow<List<TutorChatMessage>> =
        tutorDao.observeForFen(fen).map { list ->
            list.map {
                TutorChatMessage(
                    id = it.id,
                    role = runCatching { TutorRole.valueOf(it.role) }.getOrDefault(TutorRole.ASSISTANT),
                    content = it.content,
                    timestamp = it.timestamp,
                    sourceLabel = it.sourceLabel
                )
            }
        }

    suspend fun saveTutorMessage(fen: String, msg: TutorChatMessage) {
        tutorDao.insert(
            TutorMessageEntity(
                id = msg.id,
                sessionFen = fen,
                role = msg.role.name,
                content = msg.content,
                sourceLabel = msg.sourceLabel,
                timestamp = msg.timestamp
            )
        )
    }

    suspend fun clearTutorForFen(fen: String) = tutorDao.clearForFen(fen)
}
