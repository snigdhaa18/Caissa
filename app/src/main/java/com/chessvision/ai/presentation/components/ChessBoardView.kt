package com.chessvision.ai.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.domain.analysis.MoveClassification
import com.chessvision.ai.domain.chess.ChessBoard
import com.chessvision.ai.domain.chess.Square
import com.chessvision.ai.presentation.theme.CandidateBlue
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.OpponentThreat
import com.chessvision.ai.presentation.theme.SilverPrimary
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class BoardArrow(
    val from: Square,
    val to: Square,
    val color: Color,
    val strokeFactor: Float = 0.14f,
    val alpha: Float = 0.90f
)

@Composable
fun ChessBoardView(
    board: ChessBoard,
    modifier: Modifier = Modifier,
    theme: BoardTheme = BoardTheme.OBSIDIAN,
    whiteAtBottom: Boolean = true,
    selectedSquare: Square? = null,
    legalTargets: Set<Square> = emptySet(),
    bestMovePair: Pair<Square, Square>? = null,
    secondMovePair: Pair<Square, Square>? = null,
    additionalMovePairs: List<Pair<Square, Square>> = emptyList(),
    focusedMovePair: Pair<Square, Square>? = null,
    opponentMovePair: Pair<Square, Square>? = null,
    opponentThreatPair: Pair<Square, Square>? = null,
    moveBadge: Pair<Square, MoveClassification>? = null,
    lowConfidenceSquares: Set<Square> = emptySet(),
    animatedMove: Pair<Square, Square>? = null,
    animationTrigger: Int = 0,
    onSquareClick: ((Square) -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val animProgress = remember { Animatable(1f) }

    LaunchedEffect(animatedMove, animationTrigger) {
        if (animatedMove != null && animationTrigger > 0) {
            animProgress.snapTo(0f)
            animProgress.animateTo(1f, animationSpec = tween(durationMillis = 520))
        } else {
            animProgress.snapTo(1f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, CharcoalBorder, RoundedCornerShape(8.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(whiteAtBottom, onSquareClick) {
                    if (onSquareClick != null) {
                        detectTapGestures { offset ->
                            val sqSize = size.width / 8f
                            val col = (offset.x / sqSize).toInt().coerceIn(0, 7)
                            val row = (offset.y / sqSize).toInt().coerceIn(0, 7)
                            val file = if (whiteAtBottom) col else 7 - col
                            val rank = if (whiteAtBottom) 7 - row else row
                            onSquareClick(Square(file, rank))
                        }
                    }
                }
        ) {
            val sqSize = size.width / 8f
            val lightColor = Color(theme.lightSquareHex)
            val darkColor = Color(theme.darkSquareHex)

            // 1. Draw squares & highlights
            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (whiteAtBottom) col else 7 - col
                    val rank = if (whiteAtBottom) 7 - row else row
                    val sq = Square(file, rank)
                    val topLeft = Offset(col * sqSize, row * sqSize)

                    val baseColor = if (sq.isLightSquare) lightColor else darkColor
                    drawRect(color = baseColor, topLeft = topLeft, size = Size(sqSize, sqSize))

                    if (sq in lowConfidenceSquares) {
                        drawRect(
                            color = OpponentThreat.copy(alpha = 0.28f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (secondMovePair != null && (sq == secondMovePair.first || sq == secondMovePair.second)) {
                        drawRect(
                            color = SilverPrimary.copy(alpha = 0.30f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (bestMovePair != null && (sq == bestMovePair.first || sq == bestMovePair.second)) {
                        drawRect(
                            color = GoldPrimary.copy(alpha = 0.42f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (focusedMovePair != null && (sq == focusedMovePair.first || sq == focusedMovePair.second)) {
                        drawRect(
                            color = EmeraldAccent.copy(alpha = 0.38f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (opponentMovePair != null && (sq == opponentMovePair.first || sq == opponentMovePair.second)) {
                        drawRect(
                            color = OpponentThreat.copy(alpha = 0.34f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (sq == selectedSquare) {
                        drawRect(
                            color = EmeraldAccent.copy(alpha = 0.50f),
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                    }

                    if (sq in legalTargets) {
                        val center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                        if (board[sq] != null) {
                            drawCircle(
                                color = Color(0xFF1B1A17).copy(alpha = 0.35f),
                                radius = sqSize * 0.44f,
                                center = center,
                                style = Stroke(width = sqSize * 0.08f)
                            )
                        } else {
                            drawCircle(
                                color = Color(0xFF1B1A17).copy(alpha = 0.25f),
                                radius = sqSize * 0.16f,
                                center = center
                            )
                        }
                    }
                }
            }

            // 2. Coordinate labels on edge squares
            drawBoardCoordinates(textMeasurer, sqSize, whiteAtBottom, lightColor, darkColor)

            // 3. Pieces
            val isAnimating = animatedMove != null && animProgress.value < 1f
            for (sq in Square.ALL) {
                if (isAnimating && sq == animatedMove?.first) continue
                val piece = board[sq] ?: continue
                val topLeft = squareTopLeft(sq, sqSize, whiteAtBottom)
                drawChessPiece(piece, topLeft, sqSize)
            }

            if (isAnimating && animatedMove != null) {
                val movingPiece = board[animatedMove.first]
                if (movingPiece != null) {
                    val start = squareTopLeft(animatedMove.first, sqSize, whiteAtBottom)
                    val end = squareTopLeft(animatedMove.second, sqSize, whiteAtBottom)
                    val t = animProgress.value
                    val current = Offset(
                        x = start.x + (end.x - start.x) * t,
                        y = start.y + (end.y - start.y) * t
                    )
                    drawChessPiece(movingPiece, current, sqSize)
                }
            }

            // 4. Arrows (Additional #3+ moves -> #2 Silver -> #1 Gold -> Focused -> Opponent)
            val arrows = buildList {
                additionalMovePairs.forEach { pair ->
                    add(BoardArrow(pair.first, pair.second, CandidateBlue, strokeFactor = 0.09f, alpha = 0.62f))
                }
                secondMovePair?.let {
                    add(BoardArrow(it.first, it.second, SilverPrimary, strokeFactor = 0.11f, alpha = 0.80f))
                }
                bestMovePair?.let {
                    add(BoardArrow(it.first, it.second, GoldPrimary, strokeFactor = 0.15f, alpha = 0.94f))
                }
                focusedMovePair?.let {
                    if (it != bestMovePair && it != secondMovePair) {
                        add(BoardArrow(it.first, it.second, EmeraldAccent, strokeFactor = 0.14f, alpha = 0.92f))
                    }
                }
                opponentMovePair?.let {
                    add(BoardArrow(it.first, it.second, OpponentThreat, strokeFactor = 0.12f, alpha = 0.90f))
                }
                opponentThreatPair?.let {
                    add(BoardArrow(it.first, it.second, OpponentThreat, strokeFactor = 0.12f, alpha = 0.78f))
                }
            }
            arrows.forEach { arrow ->
                drawArrow(arrow, sqSize, whiteAtBottom)
            }

            // 5. Chess.com-style Move Classification Badge on top-right corner of the moved piece
            if (moveBadge != null && !isAnimating) {
                drawMoveClassificationBadge(
                    textMeasurer = textMeasurer,
                    square = moveBadge.first,
                    classification = moveBadge.second,
                    sqSize = sqSize,
                    whiteAtBottom = whiteAtBottom
                )
            }
        }
    }
}

private fun squareTopLeft(sq: Square, sqSize: Float, whiteAtBottom: Boolean): Offset {
    val col = if (whiteAtBottom) sq.file else 7 - sq.file
    val row = if (whiteAtBottom) 7 - sq.rank else sq.rank
    return Offset(col * sqSize, row * sqSize)
}

private fun squareCenter(sq: Square, sqSize: Float, whiteAtBottom: Boolean): Offset {
    val tl = squareTopLeft(sq, sqSize, whiteAtBottom)
    return Offset(tl.x + sqSize / 2f, tl.y + sqSize / 2f)
}

private fun DrawScope.drawArrow(arrow: BoardArrow, sqSize: Float, whiteAtBottom: Boolean) {
    val start = squareCenter(arrow.from, sqSize, whiteAtBottom)
    val end = squareCenter(arrow.to, sqSize, whiteAtBottom)
    val dx = end.x - start.x
    val dy = end.y - start.y
    val angle = atan2(dy, dx)
    val headLen = sqSize * 0.34f
    val headWidth = sqSize * 0.24f

    val lineEnd = Offset(
        x = end.x - cos(angle) * (headLen * 0.65f),
        y = end.y - sin(angle) * (headLen * 0.65f)
    )
    val lineStart = Offset(
        x = start.x + cos(angle) * (sqSize * 0.12f),
        y = start.y + sin(angle) * (sqSize * 0.12f)
    )

    drawLine(
        color = arrow.color.copy(alpha = arrow.alpha),
        start = lineStart,
        end = lineEnd,
        strokeWidth = sqSize * arrow.strokeFactor,
        cap = StrokeCap.Round
    )

    val tip = Offset(
        x = end.x - cos(angle) * (sqSize * 0.06f),
        y = end.y - sin(angle) * (sqSize * 0.06f)
    )
    val leftWing = Offset(
        x = tip.x - cos(angle) * headLen + sin(angle) * headWidth,
        y = tip.y - sin(angle) * headLen - cos(angle) * headWidth
    )
    val rightWing = Offset(
        x = tip.x - cos(angle) * headLen - sin(angle) * headWidth,
        y = tip.y - sin(angle) * headLen + cos(angle) * headWidth
    )

    val headPath = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(headPath, color = arrow.color.copy(alpha = arrow.alpha))
}

private fun DrawScope.drawBoardCoordinates(
    textMeasurer: TextMeasurer,
    sqSize: Float,
    whiteAtBottom: Boolean,
    lightColor: Color,
    darkColor: Color
) {
    val fontSize = maxOf((sqSize * 0.19f).toSp().value, 8f).sp
    for (i in 0..7) {
        val rankIdx = if (whiteAtBottom) 7 - i else i
        val fileIdx = if (whiteAtBottom) i else 7 - i

        val rankLabel = "${rankIdx + 1}"
        val rankSqIsLight = Square(if (whiteAtBottom) 0 else 7, rankIdx).isLightSquare
        val rankTextColor = if (rankSqIsLight) darkColor else lightColor
        drawText(
            textMeasurer = textMeasurer,
            text = rankLabel,
            topLeft = Offset(sqSize * 0.06f, i * sqSize + sqSize * 0.04f),
            style = TextStyle(color = rankTextColor, fontSize = fontSize, fontWeight = FontWeight.Bold)
        )

        val fileLabel = "${'a' + fileIdx}"
        val fileSqIsLight = Square(fileIdx, if (whiteAtBottom) 0 else 7).isLightSquare
        val fileTextColor = if (fileSqIsLight) darkColor else lightColor
        drawText(
            textMeasurer = textMeasurer,
            text = fileLabel,
            topLeft = Offset((i + 1) * sqSize - sqSize * 0.22f, 8 * sqSize - sqSize * 0.26f),
            style = TextStyle(color = fileTextColor, fontSize = fontSize, fontWeight = FontWeight.Bold)
        )
    }
}

private fun DrawScope.drawMoveClassificationBadge(
    textMeasurer: TextMeasurer,
    square: Square,
    classification: MoveClassification,
    sqSize: Float,
    whiteAtBottom: Boolean
) {
    val tl = squareTopLeft(square, sqSize, whiteAtBottom)
    val radius = sqSize * 0.21f
    val center = Offset(
        x = (tl.x + sqSize - radius * 0.85f).coerceAtMost(sqSize * 8f - radius),
        y = (tl.y + radius * 0.85f).coerceAtLeast(radius)
    )

    drawCircle(
        color = Color.Black.copy(alpha = 0.35f),
        radius = radius * 1.08f,
        center = Offset(center.x + 1.5f, center.y + 2f)
    )
    drawCircle(
        color = Color(classification.colorHex),
        radius = radius,
        center = center
    )
    drawCircle(
        color = Color.White,
        radius = radius,
        center = center,
        style = Stroke(width = (sqSize * 0.032f).coerceAtLeast(1.5f))
    )

    val label = if (classification == MoveClassification.BOOK) "B" else classification.badgeText
    val fontSize = maxOf((sqSize * (if (label.length >= 2) 0.17f else 0.21f)).toSp().value, 7.5f).sp
    val measured = textMeasurer.measure(
        text = label,
        style = TextStyle(
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold
        )
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            x = center.x - measured.size.width / 2f,
            y = center.y - measured.size.height / 2f
        )
    )
}
