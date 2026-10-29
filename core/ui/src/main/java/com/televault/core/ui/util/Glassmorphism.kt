package com.televault.core.ui.util

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.ObsidianSurfaceElevated

/**
 * Applies a cinematic glassmorphism effect.
 * Uses real RenderEffect blur on Android 12+ (API 31+), and a lightweight translucent surface on older APIs.
 */
fun Modifier.glassmorphic(
    shape: Shape = CardShape,
    backgroundColor: Color = ObsidianSurfaceElevated.copy(alpha = 0.85f),
    borderColor: Color = BorderSubtle.copy(alpha = 0.6f),
    borderWidth: Dp = 1.dp,
    blurRadius: Dp = 16.dp
): Modifier = this
    .clip(shape)
    .then(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(blurRadius)
        } else {
            Modifier
        }
    )
    .background(backgroundColor, shape)
    .border(borderWidth, borderColor, shape)

/**
 * Spring-based press feedback modifier that subtly scales the composable on press.
 */
@Composable
fun Modifier.springPressFeedback(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "springPressFeedbackScale"
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            if (enabled) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        val released = try {
                            tryAwaitRelease()
                        } finally {
                            isPressed = false
                        }
                        if (released) {
                            onClick()
                        }
                    }
                )
            }
        }
}
