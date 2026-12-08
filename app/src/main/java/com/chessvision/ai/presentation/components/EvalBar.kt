package com.chessvision.ai.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvision.ai.data.models.EngineScore
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.TextPrimary

/**
 * Chess.com-style vertical evaluation bar placed on the LEFT side of the chessboard.
 */
@Composable
fun VerticalEngineBar(
    score: EngineScore,
    whiteAtBottom: Boolean = true,
    modifier: Modifier = Modifier
) {
    val whiteFraction = score.toWinBarFraction()
    val animatedWhite by animateFloatAsState(
        targetValue = whiteFraction,
        animationSpec = tween(durationMillis = 480),
        label = "verticalEval"
    )
    val whiteWinning = whiteFraction >= 0.5f
    val label = score.formatCompact()

    val topFraction = if (whiteAtBottom) (1f - animatedWhite) else animatedWhite
    val bottomFraction = if (whiteAtBottom) animatedWhite else (1f - animatedWhite)
    val topIsWhite = !whiteAtBottom
    val bottomIsWhite = whiteAtBottom

    val darkBarColor = Color(0xFF403D39)
    val lightBarColor = Color(0xFFF3F3F0)

    Column(
        modifier = modifier
            .width(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, CharcoalBorder, RoundedCornerShape(6.dp))
    ) {
        Box(
            modifier = Modifier
                .weight(topFraction.coerceIn(0.04f, 0.96f))
                .fillMaxWidth()
                .background(if (topIsWhite) lightBarColor else darkBarColor),
            contentAlignment = Alignment.TopCenter
        ) {
            if ((topIsWhite && whiteWinning) || (!topIsWhite && !whiteWinning)) {
                Text(
                    text = label,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (topIsWhite) Color(0xFF1B1A17) else Color(0xFFFFFFFF),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(bottomFraction.coerceIn(0.04f, 0.96f))
                .fillMaxWidth()
                .background(if (bottomIsWhite) lightBarColor else darkBarColor),
            contentAlignment = Alignment.BottomCenter
        ) {
            if ((bottomIsWhite && whiteWinning) || (!bottomIsWhite && !whiteWinning)) {
                Text(
                    text = label,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (bottomIsWhite) Color(0xFF1B1A17) else Color(0xFFFFFFFF),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
fun EvaluationBar(
    score: EngineScore,
    modifier: Modifier = Modifier
) {
    val targetFraction = score.toWinBarFraction()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 500),
        label = "evalBar"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF403D39))
                .border(1.dp, CharcoalBorder, RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(animatedFraction.coerceIn(0.05f, 0.95f))
                    .fillMaxHeight()
                    .background(Color(0xFFF3F3F0))
            )
            Box(
                modifier = Modifier
                    .weight((1f - animatedFraction).coerceIn(0.05f, 0.95f))
                    .fillMaxHeight()
                    .background(Color(0xFF403D39))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "White",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
            Text(
                text = "Eval ${score.formatDisplay()}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = EmeraldAccent
            )
            Text(
                text = "Black",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB8B5B0)
            )
        }
    }
}
