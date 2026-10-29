package com.televault.core.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.ObsidianSurfaceHigh

@Composable
fun rememberShimmerBrush(
    shimmerColors: List<Color> = listOf(
        ObsidianSurfaceElevated,
        ObsidianSurfaceHigh,
        ObsidianSurfaceElevated
    )
): Brush {
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslateAnim"
    )

    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 300f, translateAnim - 300f),
        end = Offset(translateAnim + 300f, translateAnim + 300f)
    )
}

fun Modifier.shimmerPlaceholder(
    brush: Brush,
    shape: Shape = CardShape
): Modifier = this
    .clip(shape)
    .background(brush, shape)

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = CardShape
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush, shape)
    )
}
