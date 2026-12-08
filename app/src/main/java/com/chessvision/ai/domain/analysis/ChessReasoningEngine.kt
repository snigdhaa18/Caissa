package com.chessvision.ai.domain.analysis

import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.GameStatus
import com.chessvision.ai.domain.chess.Move
import com.chessvision.ai.domain.chess.MoveGenerator
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType
import com.chessvision.ai.domain.chess.SanCodec
import com.chessvision.ai.domain.chess.Square
import kotlin.math.abs

/**
 * Deterministic Chess Reasoning Engine that extracts grounded tactical, positional,
 * defensive, and strategic explanations directly from the board geometry and engine PVs.
 */
object ChessReasoningEngine {

    private val BISHOP_DIRS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

    fun analyzeMove(
        boardBefore: ChessBoard,
        move: Move,
        scoreFromMoverPerspective: EngineScore,
        principalVariationUci: List<String> = emptyList(),
        rank: Int = 1
    ): MoveReasoningReport {
        val moverColor = boardBefore.activeColor
        val enemyColor = moverColor.opposite()
        val movingPiece = boardBefore[move.from]
            ?: return MoveReasoningReport(
                moveSan = move.uci,
                moveUci = move.uci,
                tactical = emptyList(),
                positional = emptyList(),
                defensive = emptyList(),
                strategic = emptyList(),
                whyBestSummary = "Engine-recommended move ${move.uci}."
            )

        val moveSan = SanCodec.toSan(boardBefore, move)
        val boardAfter = MoveGenerator.applyMoveUnchecked(boardBefore, move)
        val statusAfter = MoveGenerator.getGameStatus(boardAfter)

        val tactical = mutableListOf<ReasoningFinding>()
        val positional = mutableListOf<ReasoningFinding>()
        val defensive = mutableListOf<ReasoningFinding>()
        val strategic = mutableListOf<ReasoningFinding>()

        // ---------------- A. TACTICAL REASONING ----------------
        if (statusAfter == GameStatus.CHECKMATE) {
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Checkmate",
                "$moveSan delivers immediate checkmate to the ${enemyColor.displayName} King.",
                listOf(move.to.name)
            )
        } else if (scoreFromMoverPerspective.mateIn != null && scoreFromMoverPerspective.mateIn > 0) {
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Forced Checkmate Sequence",
                "$moveSan initiates a forced checkmate sequence in ${scoreFromMoverPerspective.mateIn} moves.",
                listOf(move.to.name)
            )
        } else if (statusAfter == GameStatus.CHECK) {
            val enemyKing = boardAfter.findKing(enemyColor)
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Check",
                "$moveSan puts the ${enemyColor.displayName} King in check, forcing an immediate response.",
                listOfNotNull(move.to.name, enemyKing?.name)
            )
        }

        val capturedPiece = if (move.isEnPassant) Piece(enemyColor, PieceType.PAWN) else boardBefore[move.to]
        if (capturedPiece != null) {
            val netGain = capturedPiece.type.valueCp
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Material Capture",
                "$moveSan captures the ${enemyColor.displayName} ${capturedPiece.type.displayName} on ${move.to.name}" +
                    if (move.isEnPassant) " en passant." else " (worth ${netGain / 100.0} pawns).",
                listOf(move.to.name)
            )
        }

        if (move.promotion != null) {
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Pawn Promotion",
                "Promotes the pawn on ${move.to.name} to a ${move.promotion.displayName}, dramatically shifting material.",
                listOf(move.to.name)
            )
        }

        // Forks from moved piece
        val placedPiece = boardAfter[move.to] ?: movingPiece
        val targetsFromNewSq = attackedEnemyTargets(boardAfter, move.to, moverColor)
        val valuableForkTargets = targetsFromNewSq.filter { (sq, target) ->
            val defenders = MoveGenerator.getAttackers(boardAfter, sq, enemyColor)
            target.type == PieceType.KING ||
                target.type.valueCp > placedPiece.type.valueCp ||
                defenders.isEmpty()
        }
        if (valuableForkTargets.size >= 2) {
            val names = valuableForkTargets.joinToString(" and ") { "${it.second.type.displayName} on ${it.first.name}" }
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Double Attack / Fork",
                "The ${placedPiece.type.displayName} on ${move.to.name} simultaneously attacks $names.",
                listOf(move.to.name) + valuableForkTargets.map { it.first.name }
            )
        }

        // Pins and skewers created along sliding rays from destination square
        if (placedPiece.type in setOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)) {
            detectPinsAndSkewers(boardAfter, move.to, placedPiece, moverColor, tactical)
        }

        // Discovered attack / discovered check from clearing move.from
        detectDiscoveredAttack(boardBefore, boardAfter, move, moverColor, tactical)

        // Hanging enemy pieces created or newly targeted
        val hangingTargets = findHangingEnemyPieces(boardAfter, moverColor)
        if (hangingTargets.isNotEmpty() && capturedPiece == null) {
            val first = hangingTargets.first()
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Threat Against Undefended Piece",
                "Creates pressure on ${enemyColor.displayName}'s undefended ${first.second.type.displayName} on ${first.first.name}.",
                listOf(first.first.name)
            )
        }

        // Tactical sacrifice detection
        val attackersOnDest = MoveGenerator.getAttackers(boardAfter, move.to, enemyColor)
        val defendersOnDest = MoveGenerator.getAttackers(boardAfter, move.to, moverColor)
        if (attackersOnDest.any { it.second.type.valueCp < placedPiece.type.valueCp } ||
            (attackersOnDest.size > defendersOnDest.size && capturedPiece == null)
        ) {
            val cp = scoreFromMoverPerspective.centipawns ?: 0
            if (cp >= 80 || (scoreFromMoverPerspective.mateIn != null && scoreFromMoverPerspective.mateIn > 0)) {
                tactical += ReasoningFinding(
                    ReasoningCategory.TACTICAL,
                    "Tactical Sacrifice",
                    "$moveSan places the ${placedPiece.type.displayName} on an attacked square (${move.to.name}), offering material for concrete tactical or mating compensation.",
                    listOf(move.to.name)
                )
            }
        }

        // Forced sequence check
        val enemyReplies = MoveGenerator.generateLegalMoves(boardAfter)
        if (enemyReplies.size in 1..3 && statusAfter != GameStatus.CHECKMATE) {
            tactical += ReasoningFinding(
                ReasoningCategory.TACTICAL,
                "Forcing Move",
                "Restricts ${enemyColor.displayName} to only ${enemyReplies.size} legal ${if (enemyReplies.size == 1) "reply" else "replies"}.",
                listOf(move.to.name)
            )
        }

        // ---------------- B. POSITIONAL REASONING ----------------
        val centerBefore = countCenterControl(boardBefore, moverColor)
        val centerAfter = countCenterControl(boardAfter, moverColor)
        if (centerAfter > centerBefore || move.to.isCenter) {
            positional += ReasoningFinding(
                ReasoningCategory.POSITIONAL,
                "Center Control",
                "$moveSan increases control over central squares" +
                    if (move.to.isCenter) " by occupying ${move.to.name}." else " (central influence rises from $centerBefore to $centerAfter).",
                listOf(move.to.name)
            )
        }

        // Piece development
        val backRank = if (moverColor == PieceColor.WHITE) 0 else 7
        if (movingPiece.type in setOf(PieceType.KNIGHT, PieceType.BISHOP) && move.from.rank == backRank && move.to.rank != backRank) {
            positional += ReasoningFinding(
                ReasoningCategory.POSITIONAL,
                "Piece Development",
                "Develops the ${movingPiece.type.displayName} from ${move.from.name} to an active square on ${move.to.name}.",
                listOf(move.from.name, move.to.name)
            )
        }

        // Castling / King safety
        if (move.isCastling) {
            val side = if (move.to.file == 6) "kingside" else "queenside"
            positional += ReasoningFinding(
                ReasoningCategory.POSITIONAL,
                "King Safety & Rook Activation",
                "Castles $side to tuck the King behind pawn cover while bringing the Rook toward the center.",
                listOf(move.from.name, move.to.name)
            )
        }

        // Open / semi-open file for Rooks/Queens
        if (placedPiece.type in setOf(PieceType.ROOK, PieceType.QUEEN)) {
            val fileStatus = evaluateFileOpenness(boardAfter, move.to.file, moverColor)
            if (fileStatus != null) {
                positional += ReasoningFinding(
                    ReasoningCategory.POSITIONAL,
                    "File Control",
                    "Places the ${placedPiece.type.displayName} on the $fileStatus ${move.to.fileChar}-file.",
                    listOf(move.to.name)
                )
            }
        }

        // Outpost detection
        if (placedPiece.type in setOf(PieceType.KNIGHT, PieceType.BISHOP) && isOutpost(boardAfter, move.to, moverColor)) {
            positional += ReasoningFinding(
                ReasoningCategory.POSITIONAL,
                "Strong Outpost",
                "Establishes a protected outpost on ${move.to.name} that cannot easily be challenged by enemy pawns.",
                listOf(move.to.name)
            )
        }

        // Mobility / piece activity
        val mobilityBefore = MoveGenerator.generateLegalMoves(boardBefore).size
        val mobilityBoardAfter = boardAfter.copy(activeColor = moverColor)
        val mobilityAfter = MoveGenerator.generateLegalMoves(mobilityBoardAfter).size
        if (mobilityAfter - mobilityBefore >= 3) {
            positional += ReasoningFinding(
                ReasoningCategory.POSITIONAL,
                "Piece Activity",
                "Expands overall piece mobility from $mobilityBefore to $mobilityAfter available options.",
                listOf(move.to.name)
            )
        }

        // ---------------- C. DEFENSIVE REASONING ----------------
        val wasInCheck = MoveGenerator.isInCheck(boardBefore, moverColor)
        if (wasInCheck) {
            defensive += ReasoningFinding(
                ReasoningCategory.DEFENSIVE,
                "Resolves Check",
                "$moveSan safely neutralizes the check against your King.",
                listOfNotNull(boardAfter.findKing(moverColor)?.name, move.to.name)
            )
        }

        // Escaping an attack
        val attackersBefore = MoveGenerator.getAttackers(boardBefore, move.from, enemyColor)
        val defendersBefore = MoveGenerator.getAttackers(boardBefore, move.from, moverColor)
        val attackersAfterSelf = MoveGenerator.getAttackers(boardAfter, move.to, enemyColor)
        if (attackersBefore.isNotEmpty() && (defendersBefore.isEmpty() || attackersBefore.any { it.second.type.valueCp < movingPiece.type.valueCp })) {
            if (attackersAfterSelf.isEmpty() || capturedPiece != null) {
                defensive += ReasoningFinding(
                    ReasoningCategory.DEFENSIVE,
                    "Escapes Attack",
                    "Moves the threatened ${movingPiece.type.displayName} from ${move.from.name} to a safer square on ${move.to.name}.",
                    listOf(move.from.name, move.to.name)
                )
            } else {
                defensive += ReasoningFinding(
                    ReasoningCategory.DEFENSIVE,
                    "Active Counter-play",
                    "Repositions the attacked ${movingPiece.type.displayName} to ${move.to.name} while generating counter-threats.",
                    listOf(move.from.name, move.to.name)
                )
            }
        }

        // Defending a previously hanging friendly piece
        val newlyProtected = findNewlyProtectedAllies(boardBefore, boardAfter, moverColor)
        if (newlyProtected.isNotEmpty()) {
            val ally = newlyProtected.first()
            defensive += ReasoningFinding(
                ReasoningCategory.DEFENSIVE,
                "Protects Vulnerable Piece",
                "Provides crucial defense to your ${ally.second.type.displayName} on ${ally.first.name}.",
                listOf(move.to.name, ally.first.name)
            )
        }

        // ---------------- D. STRATEGIC REASONING ----------------
        // Pawn break
        if (movingPiece.type == PieceType.PAWN && capturedPiece == null) {
            val pawnDir = if (moverColor == PieceColor.WHITE) 1 else -1
            val attacksEnemyPawn = listOf(-1, 1).any { df ->
                val diag = move.to.offset(df, pawnDir)
                val target = diag?.let { boardAfter[it] }
                target != null && target.color == enemyColor && target.type == PieceType.PAWN
            }
            if (attacksEnemyPawn) {
                strategic += ReasoningFinding(
                    ReasoningCategory.STRATEGIC,
                    "Pawn Break",
                    "Advances ${move.to.name} to challenge the opponent's pawn chain and open lines.",
                    listOf(move.to.name)
                )
            }
            if (isPassedPawn(boardAfter, move.to, moverColor)) {
                strategic += ReasoningFinding(
                    ReasoningCategory.STRATEGIC,
                    "Passed Pawn Advancement",
                    "Advances a passed pawn to ${move.to.name}, creating long-term promotion pressure.",
                    listOf(move.to.name)
                )
            }
        }

        // Piece exchange when ahead
        val material = MaterialEvaluator.evaluate(boardBefore)
        val advantageForMover = if (moverColor == PieceColor.WHITE) material.netWhiteCp else -material.netWhiteCp
        if (capturedPiece != null && advantageForMover >= 200 && capturedPiece.type != PieceType.PAWN) {
            strategic += ReasoningFinding(
                ReasoningCategory.STRATEGIC,
                "Simplification Ahead",
                "Trades material while ahead (+${String.format(java.util.Locale.US, "%.1f", advantageForMover / 100.0)}), steering toward a winning endgame.",
                listOf(move.to.name)
            )
        }

        // King activity in endgame or attacking pressure near enemy King
        val enemyKingSq = boardAfter.findKing(enemyColor)
        if (MaterialEvaluator.isEndgame(boardAfter) && movingPiece.type == PieceType.KING) {
            strategic += ReasoningFinding(
                ReasoningCategory.STRATEGIC,
                "Endgame King Centralization",
                "Activates the King to ${move.to.name} to support pawns and control key endgame squares.",
                listOf(move.to.name)
            )
        } else if (enemyKingSq != null && !MaterialEvaluator.isEndgame(boardAfter)) {
            val dist = maxOf(abs(move.to.file - enemyKingSq.file), abs(move.to.rank - enemyKingSq.rank))
            if (dist <= 2 && movingPiece.type != PieceType.KING && movingPiece.type != PieceType.PAWN) {
                strategic += ReasoningFinding(
                    ReasoningCategory.STRATEGIC,
                    "Kingside / King-Zone Pressure",
                    "Brings the ${movingPiece.type.displayName} close to the ${enemyColor.displayName} King on ${enemyKingSq.name} to build attacking momentum.",
                    listOf(move.to.name, enemyKingSq.name)
                )
            }
        }

        if (strategic.isEmpty() && principalVariationUci.size >= 2) {
            val sanLine = SanCodec.uciLineToSan(boardBefore, principalVariationUci, 4)
            if (sanLine.isNotEmpty()) {
                strategic += ReasoningFinding(
                    ReasoningCategory.STRATEGIC,
                    "Long-Term Plan",
                    "Supports the engine's main plan (${sanLine.joinToString(" ")}), maintaining harmonious piece coordination.",
                    listOf(move.to.name)
                )
            }
        }

        val whyBest = buildWhyBestSummary(
            moveSan = moveSan,
            rank = rank,
            score = scoreFromMoverPerspective,
            tactical = tactical,
            positional = positional,
            defensive = defensive,
            strategic = strategic
        )

        return MoveReasoningReport(
            moveSan = moveSan,
            moveUci = move.uci,
            tactical = tactical,
            positional = positional,
            defensive = defensive,
            strategic = strategic,
            whyBestSummary = whyBest
        )
    }

    fun compareSecondBestToBest(
        bestMoveSan: String,
        bestScore: EngineScore,
        secondBestSan: String,
        secondBestScore: EngineScore,
        bestReport: MoveReasoningReport,
        secondReport: MoveReasoningReport
    ): String {
        val bestPawns = bestScore.toPawnsScore()
        val secondPawns = secondBestScore.toPawnsScore()
        val diff = bestPawns - secondPawns
        val diffText = when {
            bestScore.mateIn != null && bestScore.mateIn > 0 && secondScoreOrNullMate(secondBestScore) == null ->
                "$bestMoveSan forces checkmate in ${bestScore.mateIn}, whereas $secondBestSan only gives an evaluation of ${secondBestScore.formatDisplay()}."
            diff >= 1.5f ->
                "$secondBestSan gives up roughly ${String.format(java.util.Locale.US, "%.2f", diff)} pawns of advantage compared to $bestMoveSan."
            diff >= 0.35f ->
                "$secondBestSan is a solid alternative (${secondBestScore.formatDisplay()}), but trails $bestMoveSan (${bestScore.formatDisplay()}) by ${String.format(java.util.Locale.US, "%.2f", diff)} pawns."
            else ->
                "$secondBestSan (${secondBestScore.formatDisplay()}) is very close in strength to $bestMoveSan (${bestScore.formatDisplay()}), differing by minor positional or tactical nuances."
        }

        val bestUnique = bestReport.allFindings().firstOrNull { f ->
            secondReport.allFindings().none { it.title == f.title }
        }
        return if (bestUnique != null) {
            "$diffText Specifically, $bestMoveSan achieves ${bestUnique.title.lowercase()}: ${bestUnique.detail}"
        } else {
            diffText
        }
    }

    private fun secondScoreOrNullMate(score: EngineScore): Int? = score.mateIn?.takeIf { it > 0 }

    private fun buildWhyBestSummary(
        moveSan: String,
        rank: Int,
        score: EngineScore,
        tactical: List<ReasoningFinding>,
        positional: List<ReasoningFinding>,
        defensive: List<ReasoningFinding>,
        strategic: List<ReasoningFinding>
    ): String {
        val topHighlights = (tactical + defensive + positional + strategic).take(2)
        val prefix = if (rank == 1) {
            "$moveSan (${score.formatDisplay()}) is Stockfish's top choice"
        } else {
            "$moveSan (${score.formatDisplay()}) is a strong alternative"
        }
        return if (topHighlights.isEmpty()) {
            "$prefix because it keeps the position balanced and preserves piece coordination."
        } else {
            "$prefix: ${topHighlights.joinToString(" ") { it.detail }}"
        }
    }

    private fun attackedEnemyTargets(board: ChessBoard, from: Square, moverColor: PieceColor): List<Pair<Square, Piece>> {
        val enemy = moverColor.opposite()
        return board.piecesOf(enemy).filter { (sq, _) ->
            MoveGenerator.getAttackers(board, sq, moverColor).any { it.first == from }
        }
    }

    private fun detectPinsAndSkewers(
        board: ChessBoard,
        from: Square,
        piece: Piece,
        moverColor: PieceColor,
        out: MutableList<ReasoningFinding>
    ) {
        val enemy = moverColor.opposite()
        val dirs = when (piece.type) {
            PieceType.BISHOP -> BISHOP_DIRS
            PieceType.ROOK -> ROOK_DIRS
            PieceType.QUEEN -> BISHOP_DIRS + ROOK_DIRS
            else -> return
        }
        for ((df, dr) in dirs) {
            var curr = from.offset(df, dr)
            var firstEnemy: Pair<Square, Piece>? = null
            while (curr != null) {
                val p = board[curr]
                if (p != null) {
                    if (p.color != moverColor) {
                        if (firstEnemy == null) {
                            firstEnemy = curr to p
                        } else {
                            val (sq1, p1) = firstEnemy
                            val (sq2, p2) = curr to p
                            if (p2.type == PieceType.KING || p2.type.valueCp > p1.type.valueCp) {
                                out += ReasoningFinding(
                                    ReasoningCategory.TACTICAL,
                                    "Pin",
                                    "The ${piece.type.displayName} on ${from.name} pins ${enemy.displayName}'s ${p1.type.displayName} on ${sq1.name} against the ${p2.type.displayName} on ${sq2.name}.",
                                    listOf(from.name, sq1.name, sq2.name)
                                )
                            } else if (p1.type.valueCp > p2.type.valueCp && p1.type.valueCp >= PieceType.ROOK.valueCp) {
                                out += ReasoningFinding(
                                    ReasoningCategory.TACTICAL,
                                    "Skewer",
                                    "The ${piece.type.displayName} on ${from.name} skewers ${enemy.displayName}'s ${p1.type.displayName} on ${sq1.name} with the ${p2.type.displayName} behind it on ${sq2.name}.",
                                    listOf(from.name, sq1.name, sq2.name)
                                )
                            }
                            break
                        }
                    } else {
                        break
                    }
                }
                curr = curr.offset(df, dr)
            }
        }
    }

    private fun detectDiscoveredAttack(
        before: ChessBoard,
        after: ChessBoard,
        move: Move,
        moverColor: PieceColor,
        out: MutableList<ReasoningFinding>
    ) {
        val enemy = moverColor.opposite()
        for ((sq, enemyPiece) in after.piecesOf(enemy)) {
            if (enemyPiece.type.valueCp < PieceType.ROOK.valueCp && enemyPiece.type != PieceType.KING) continue
            val attackersBefore = MoveGenerator.getAttackers(before, sq, moverColor).map { it.first }.toSet()
            val attackersAfter = MoveGenerator.getAttackers(after, sq, moverColor)
            val discovered = attackersAfter.find { (attSq, _) ->
                attSq != move.to && attSq !in attackersBefore
            }
            if (discovered != null) {
                out += ReasoningFinding(
                    ReasoningCategory.TACTICAL,
                    "Discovered Attack",
                    "Moving from ${move.from.name} uncovers an attack by the ${discovered.second.type.displayName} on ${discovered.first.name} against ${enemyPiece.type.displayName} on ${sq.name}.",
                    listOf(discovered.first.name, sq.name)
                )
                break
            }
        }
    }

    private fun findHangingEnemyPieces(board: ChessBoard, moverColor: PieceColor): List<Pair<Square, Piece>> {
        val enemy = moverColor.opposite()
        return board.piecesOf(enemy).filter { (sq, piece) ->
            piece.type != PieceType.KING &&
                MoveGenerator.getAttackers(board, sq, moverColor).isNotEmpty() &&
                MoveGenerator.getAttackers(board, sq, enemy).isEmpty()
        }.sortedByDescending { it.second.type.valueCp }
    }

    private fun findNewlyProtectedAllies(
        before: ChessBoard,
        after: ChessBoard,
        moverColor: PieceColor
    ): List<Pair<Square, Piece>> {
        val enemy = moverColor.opposite()
        return after.piecesOf(moverColor).filter { (sq, piece) ->
            piece.type != PieceType.KING &&
                MoveGenerator.getAttackers(before, sq, enemy).isNotEmpty() &&
                MoveGenerator.getAttackers(before, sq, moverColor).isEmpty() &&
                MoveGenerator.getAttackers(after, sq, moverColor).isNotEmpty()
        }.sortedByDescending { it.second.type.valueCp }
    }

    private fun countCenterControl(board: ChessBoard, color: PieceColor): Int {
        val center = listOf("d4", "d5", "e4", "e5").mapNotNull { Square.fromName(it) }
        return center.sumOf { sq ->
            val occupancyBonus = if (board[sq]?.color == color) 1 else 0
            val attackBonus = MoveGenerator.getAttackers(board, sq, color).size
            occupancyBonus + attackBonus
        }
    }

    private fun evaluateFileOpenness(board: ChessBoard, file: Int, moverColor: PieceColor): String? {
        var ownPawns = 0
        var enemyPawns = 0
        for (r in 0..7) {
            val p = board[Square(file, r)]
            if (p != null && p.type == PieceType.PAWN) {
                if (p.color == moverColor) ownPawns++ else enemyPawns++
            }
        }
        return when {
            ownPawns == 0 && enemyPawns == 0 -> "open"
            ownPawns == 0 && enemyPawns > 0 -> "semi-open"
            else -> null
        }
    }

    private fun isOutpost(board: ChessBoard, sq: Square, color: PieceColor): Boolean {
        val inEnemyHalf = if (color == PieceColor.WHITE) sq.rank in 4..5 else sq.rank in 2..3
        if (!inEnemyHalf) return false
        val pawnSupportDir = if (color == PieceColor.WHITE) -1 else 1
        val supportedByPawn = listOf(-1, 1).any { df ->
            val p = sq.offset(df, pawnSupportDir)?.let { board[it] }
            p != null && p.color == color && p.type == PieceType.PAWN
        }
        if (!supportedByPawn) return false

        val enemy = color.opposite()
        val enemyAdvanceDir = if (enemy == PieceColor.WHITE) 1 else -1
        for (df in listOf(-1, 1)) {
            val f = sq.file + df
            if (f !in 0..7) continue
            for (r in 1..6) {
                val p = board[Square(f, r)]
                if (p != null && p.color == enemy && p.type == PieceType.PAWN) {
                    val canAttack = if (enemy == PieceColor.WHITE) r < sq.rank else r > sq.rank
                    if (canAttack && enemyAdvanceDir != 0) return false
                }
            }
        }
        return true
    }

    private fun isPassedPawn(board: ChessBoard, sq: Square, color: PieceColor): Boolean {
        val enemy = color.opposite()
        for (df in -1..1) {
            val f = sq.file + df
            if (f !in 0..7) continue
            val range = if (color == PieceColor.WHITE) (sq.rank + 1)..7 else 0 until sq.rank
            for (r in range) {
                val p = board[Square(f, r)]
                if (p != null && p.color == enemy && p.type == PieceType.PAWN) {
                    return false
                }
            }
        }
        return true
    }
}
