package com.chessvision.ai.presentation.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.chessvision.ai.domain.chess.Piece
import com.chessvision.ai.domain.chess.PieceColor
import com.chessvision.ai.domain.chess.PieceType

/**
 * Draws minimalist flat vector chess pieces inspired by the reference Neo/Flat set:
 * - White pieces: crisp white fill with clean dark-charcoal outlines and structured base tiers.
 * - Black pieces: solid matte dark-charcoal silhouettes with crisp light internal details & clean tier gaps.
 */
fun DrawScope.drawChessPiece(
    piece: Piece,
    topLeft: Offset,
    squareSize: Float,
    alpha: Float = 1f
) {
    val isWhite = piece.color == PieceColor.WHITE
    val charcoal = Color(0xFF3A3A3A).copy(alpha = alpha)
    val whiteFill = Color(0xFFFFFFFF).copy(alpha = alpha)
    val blackRim = Color(0xFF222222).copy(alpha = alpha)
    val detailCut = Color(0xFFF3F3F0).copy(alpha = alpha)

    val fillColor = if (isWhite) whiteFill else charcoal
    val outlineColor = if (isWhite) charcoal else blackRim
    val innerMarkColor = if (isWhite) charcoal else detailCut

    val pad = squareSize * 0.11f
    val x0 = topLeft.x + pad
    val y0 = topLeft.y + pad
    val s = squareSize - pad * 2f
    val strokeW = (squareSize * 0.044f).coerceAtLeast(1.5f)
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
    val roundStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun drawTieredBase(leftX: Float, rightX: Float, topY: Float, botY: Float) {
        val baseRect = Path().apply {
            moveTo(x0 + s * leftX, y0 + s * topY)
            lineTo(x0 + s * rightX, y0 + s * topY)
            lineTo(x0 + s * rightX, y0 + s * botY)
            lineTo(x0 + s * leftX, y0 + s * botY)
            close()
        }
        drawPath(baseRect, color = fillColor, style = Fill)
        if (isWhite) {
            drawPath(baseRect, color = outlineColor, style = stroke)
        } else {
            // Crisp separator line between body and base like the reference silhouette
            drawLine(
                color = detailCut.copy(alpha = alpha * 0.85f),
                start = Offset(x0 + s * (leftX + 0.02f), y0 + s * topY),
                end = Offset(x0 + s * (rightX - 0.02f), y0 + s * topY),
                strokeWidth = (strokeW * 0.65f).coerceAtLeast(1f)
            )
        }
    }

    when (piece.type) {
        PieceType.PAWN -> {
            // Head circle
            val headCenter = Offset(x0 + s * 0.50f, y0 + s * 0.25f)
            val headR = s * 0.145f
            drawCircle(color = fillColor, radius = headR, center = headCenter)
            if (isWhite) drawCircle(color = outlineColor, radius = headR, center = headCenter, style = stroke)

            // Collar pill
            val collarTop = y0 + s * 0.405f
            val collarH = s * 0.068f
            val collarLeft = x0 + s * 0.34f
            val collarW = s * 0.32f
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(collarLeft, collarTop),
                size = Size(collarW, collarH),
                cornerRadius = CornerRadius(collarH / 2f, collarH / 2f)
            )
            if (isWhite) {
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(collarLeft, collarTop),
                    size = Size(collarW, collarH),
                    cornerRadius = CornerRadius(collarH / 2f, collarH / 2f),
                    style = stroke
                )
            } else {
                drawLine(
                    color = detailCut.copy(alpha = alpha * 0.85f),
                    start = Offset(x0 + s * 0.36f, collarTop),
                    end = Offset(x0 + s * 0.64f, collarTop),
                    strokeWidth = (strokeW * 0.6f).coerceAtLeast(1f)
                )
            }

            // Concave stem
            val stem = Path().apply {
                moveTo(x0 + s * 0.38f, y0 + s * 0.475f)
                lineTo(x0 + s * 0.62f, y0 + s * 0.475f)
                cubicTo(
                    x0 + s * 0.62f, y0 + s * 0.64f,
                    x0 + s * 0.68f, y0 + s * 0.74f,
                    x0 + s * 0.75f, y0 + s * 0.81f
                )
                lineTo(x0 + s * 0.25f, y0 + s * 0.81f)
                cubicTo(
                    x0 + s * 0.32f, y0 + s * 0.74f,
                    x0 + s * 0.38f, y0 + s * 0.64f,
                    x0 + s * 0.38f, y0 + s * 0.475f
                )
                close()
            }
            drawPath(stem, color = fillColor, style = Fill)
            if (isWhite) drawPath(stem, color = outlineColor, style = stroke)

            drawTieredBase(0.20f, 0.80f, 0.815f, 0.905f)
        }

        PieceType.KING -> {
            // Top cross
            val crossW = (strokeW * 1.05f).coerceAtLeast(1.8f)
            drawLine(
                color = outlineColor,
                start = Offset(x0 + s * 0.50f, y0 + s * 0.05f),
                end = Offset(x0 + s * 0.50f, y0 + s * 0.24f),
                strokeWidth = crossW
            )
            drawLine(
                color = outlineColor,
                start = Offset(x0 + s * 0.415f, y0 + s * 0.125f),
                end = Offset(x0 + s * 0.585f, y0 + s * 0.125f),
                strokeWidth = crossW
            )

            // 3-lobe rounded crown
            val crown = Path().apply {
                moveTo(x0 + s * 0.25f, y0 + s * 0.54f)
                cubicTo(
                    x0 + s * 0.06f, y0 + s * 0.34f,
                    x0 + s * 0.24f, y0 + s * 0.18f,
                    x0 + s * 0.44f, y0 + s * 0.34f
                )
                cubicTo(
                    x0 + s * 0.47f, y0 + s * 0.22f,
                    x0 + s * 0.53f, y0 + s * 0.22f,
                    x0 + s * 0.56f, y0 + s * 0.34f
                )
                cubicTo(
                    x0 + s * 0.76f, y0 + s * 0.18f,
                    x0 + s * 0.94f, y0 + s * 0.34f,
                    x0 + s * 0.75f, y0 + s * 0.54f
                )
                close()
            }
            drawPath(crown, color = fillColor, style = Fill)
            if (isWhite) {
                drawPath(crown, color = outlineColor, style = roundStroke)
                // Inner center arch accent lines
                val arch = Path().apply {
                    moveTo(x0 + s * 0.39f, y0 + s * 0.54f)
                    cubicTo(
                        x0 + s * 0.43f, y0 + s * 0.35f,
                        x0 + s * 0.57f, y0 + s * 0.35f,
                        x0 + s * 0.61f, y0 + s * 0.54f
                    )
                }
                drawPath(arch, color = outlineColor, style = roundStroke)
            }

            // Middle collar band
            drawTieredBase(0.24f, 0.76f, 0.545f, 0.625f)

            // Lower waist
            val waist = Path().apply {
                moveTo(x0 + s * 0.26f, y0 + s * 0.635f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.635f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.81f)
                lineTo(x0 + s * 0.23f, y0 + s * 0.81f)
                close()
            }
            drawPath(waist, color = fillColor, style = Fill)
            if (isWhite) drawPath(waist, color = outlineColor, style = stroke)

            drawTieredBase(0.18f, 0.82f, 0.815f, 0.905f)
        }

        PieceType.QUEEN -> {
            // Single floating orb above center peak
            val orbCenter = Offset(x0 + s * 0.50f, y0 + s * 0.135f)
            val orbR = s * 0.058f
            drawCircle(color = fillColor, radius = orbR, center = orbCenter)
            if (isWhite) drawCircle(color = outlineColor, radius = orbR, center = orbCenter, style = stroke)

            // 5 sharp crown spikes
            val crown = Path().apply {
                moveTo(x0 + s * 0.23f, y0 + s * 0.59f)
                lineTo(x0 + s * 0.11f, y0 + s * 0.26f)
                lineTo(x0 + s * 0.29f, y0 + s * 0.44f)
                lineTo(x0 + s * 0.31f, y0 + s * 0.22f)
                lineTo(x0 + s * 0.41f, y0 + s * 0.43f)
                lineTo(x0 + s * 0.50f, y0 + s * 0.22f)
                lineTo(x0 + s * 0.59f, y0 + s * 0.43f)
                lineTo(x0 + s * 0.69f, y0 + s * 0.22f)
                lineTo(x0 + s * 0.71f, y0 + s * 0.44f)
                lineTo(x0 + s * 0.89f, y0 + s * 0.26f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.59f)
                close()
            }
            drawPath(crown, color = fillColor, style = Fill)
            if (isWhite) drawPath(crown, color = outlineColor, style = stroke)

            // Collar tier + pedestal body + flat base
            drawTieredBase(0.22f, 0.78f, 0.595f, 0.665f)
            val body = Path().apply {
                moveTo(x0 + s * 0.25f, y0 + s * 0.675f)
                lineTo(x0 + s * 0.75f, y0 + s * 0.675f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.81f)
                lineTo(x0 + s * 0.23f, y0 + s * 0.81f)
                close()
            }
            drawPath(body, color = fillColor, style = Fill)
            if (isWhite) drawPath(body, color = outlineColor, style = stroke)

            drawTieredBase(0.18f, 0.82f, 0.815f, 0.905f)
        }

        PieceType.BISHOP -> {
            // Top finial dot
            val tipCenter = Offset(x0 + s * 0.50f, y0 + s * 0.125f)
            val tipR = s * 0.048f
            drawCircle(color = fillColor, radius = tipR, center = tipCenter)
            if (isWhite) drawCircle(color = outlineColor, radius = tipR, center = tipCenter, style = stroke)

            // Pointed miter dome
            val dome = Path().apply {
                moveTo(x0 + s * 0.50f, y0 + s * 0.19f)
                cubicTo(
                    x0 + s * 0.76f, y0 + s * 0.34f,
                    x0 + s * 0.81f, y0 + s * 0.55f,
                    x0 + s * 0.72f, y0 + s * 0.68f
                )
                lineTo(x0 + s * 0.28f, y0 + s * 0.68f)
                cubicTo(
                    x0 + s * 0.19f, y0 + s * 0.55f,
                    x0 + s * 0.24f, y0 + s * 0.34f,
                    x0 + s * 0.50f, y0 + s * 0.19f
                )
                close()
            }
            drawPath(dome, color = fillColor, style = Fill)
            if (isWhite) drawPath(dome, color = outlineColor, style = roundStroke)

            // Centered upright cross inside miter
            val crossStroke = (strokeW * 0.92f).coerceAtLeast(1.4f)
            drawLine(
                color = innerMarkColor,
                start = Offset(x0 + s * 0.50f, y0 + s * 0.35f),
                end = Offset(x0 + s * 0.50f, y0 + s * 0.57f),
                strokeWidth = crossStroke
            )
            drawLine(
                color = innerMarkColor,
                start = Offset(x0 + s * 0.40f, y0 + s * 0.445f),
                end = Offset(x0 + s * 0.60f, y0 + s * 0.445f),
                strokeWidth = crossStroke
            )

            // Lower collar with ring detail
            val collar = Path().apply {
                moveTo(x0 + s * 0.27f, y0 + s * 0.685f)
                lineTo(x0 + s * 0.73f, y0 + s * 0.685f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.81f)
                lineTo(x0 + s * 0.23f, y0 + s * 0.81f)
                close()
            }
            drawPath(collar, color = fillColor, style = Fill)
            if (isWhite) {
                drawPath(collar, color = outlineColor, style = stroke)
            } else {
                drawLine(
                    color = detailCut.copy(alpha = alpha * 0.85f),
                    start = Offset(x0 + s * 0.28f, y0 + s * 0.685f),
                    end = Offset(x0 + s * 0.72f, y0 + s * 0.685f),
                    strokeWidth = (strokeW * 0.6f).coerceAtLeast(1f)
                )
            }
            drawCircle(
                color = innerMarkColor,
                radius = s * 0.042f,
                center = Offset(x0 + s * 0.50f, y0 + s * 0.75f),
                style = Stroke(width = (strokeW * 0.8f).coerceAtLeast(1.2f))
            )

            drawTieredBase(0.18f, 0.82f, 0.815f, 0.905f)
        }

        PieceType.KNIGHT -> {
            // Geometric horse head + stepped mane profile matching reference
            val knight = Path().apply {
                moveTo(x0 + s * 0.24f, y0 + s * 0.81f)
                lineTo(x0 + s * 0.24f, y0 + s * 0.75f)
                lineTo(x0 + s * 0.45f, y0 + s * 0.56f)
                lineTo(x0 + s * 0.37f, y0 + s * 0.52f)
                lineTo(x0 + s * 0.24f, y0 + s * 0.55f)
                lineTo(x0 + s * 0.16f, y0 + s * 0.45f)
                lineTo(x0 + s * 0.33f, y0 + s * 0.24f)
                lineTo(x0 + s * 0.35f, y0 + s * 0.12f)
                lineTo(x0 + s * 0.46f, y0 + s * 0.19f)
                lineTo(x0 + s * 0.52f, y0 + s * 0.13f)
                lineTo(x0 + s * 0.58f, y0 + s * 0.21f)
                // Stepped angular mane notches on right
                lineTo(x0 + s * 0.72f, y0 + s * 0.28f)
                lineTo(x0 + s * 0.68f, y0 + s * 0.32f)
                lineTo(x0 + s * 0.79f, y0 + s * 0.42f)
                lineTo(x0 + s * 0.73f, y0 + s * 0.46f)
                lineTo(x0 + s * 0.81f, y0 + s * 0.58f)
                lineTo(x0 + s * 0.73f, y0 + s * 0.62f)
                lineTo(x0 + s * 0.76f, y0 + s * 0.81f)
                close()
            }
            drawPath(knight, color = fillColor, style = Fill)
            if (isWhite) {
                drawPath(knight, color = outlineColor, style = roundStroke)
            }
            // Eye dot & subtle jawline
            drawCircle(
                color = innerMarkColor,
                radius = s * 0.036f,
                center = Offset(x0 + s * 0.40f, y0 + s * 0.31f)
            )
            if (isWhite) {
                drawLine(
                    color = outlineColor,
                    start = Offset(x0 + s * 0.46f, y0 + s * 0.56f),
                    end = Offset(x0 + s * 0.54f, y0 + s * 0.46f),
                    strokeWidth = (strokeW * 0.85f).coerceAtLeast(1.2f)
                )
            }

            drawTieredBase(0.19f, 0.81f, 0.815f, 0.905f)
        }

        PieceType.ROOK -> {
            // Crenellated turret top + straight tapered tower
            val turret = Path().apply {
                moveTo(x0 + s * 0.23f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.35f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.35f, y0 + s * 0.235f)
                lineTo(x0 + s * 0.44f, y0 + s * 0.235f)
                lineTo(x0 + s * 0.44f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.56f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.56f, y0 + s * 0.235f)
                lineTo(x0 + s * 0.65f, y0 + s * 0.235f)
                lineTo(x0 + s * 0.65f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.35f)
                lineTo(x0 + s * 0.68f, y0 + s * 0.41f)
                lineTo(x0 + s * 0.32f, y0 + s * 0.41f)
                lineTo(x0 + s * 0.23f, y0 + s * 0.35f)
                close()
            }
            drawPath(turret, color = fillColor, style = Fill)
            if (isWhite) drawPath(turret, color = outlineColor, style = stroke)

            val tower = Path().apply {
                moveTo(x0 + s * 0.32f, y0 + s * 0.415f)
                lineTo(x0 + s * 0.68f, y0 + s * 0.415f)
                lineTo(x0 + s * 0.73f, y0 + s * 0.81f)
                lineTo(x0 + s * 0.27f, y0 + s * 0.81f)
                close()
            }
            drawPath(tower, color = fillColor, style = Fill)
            if (isWhite) {
                drawPath(tower, color = outlineColor, style = stroke)
            } else {
                drawLine(
                    color = detailCut.copy(alpha = alpha * 0.85f),
                    start = Offset(x0 + s * 0.31f, y0 + s * 0.415f),
                    end = Offset(x0 + s * 0.69f, y0 + s * 0.415f),
                    strokeWidth = (strokeW * 0.6f).coerceAtLeast(1f)
                )
            }

            drawTieredBase(0.19f, 0.81f, 0.815f, 0.905f)
        }
    }
}
