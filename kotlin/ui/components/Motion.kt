package com.scott.aeroshi.ui

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object AeroshiMotion {
    val Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val ENTER_MS = 380
    const val EXIT_MS = 150
    const val SLIDER_INTRO_MS = 600
    const val POPUP_ENTER_MS = 220
    const val POPUP_EXIT_MS = 130
    const val STAGGER_STEP_MS = 65
}

/**
 * Animasi masuk gaya Framer Motion (opacity 0 -> 1 + slideY -> 0).
 * Selalu diputar ulang (once = false) tiap kali komponen masuk layar / tab dibuka.
 */
fun Modifier.aeroshiEnter(
    delayMs: Int = 0,
    durationMs: Int = AeroshiMotion.ENTER_MS,
    offsetY: Dp = 14.dp,
    startScale: Float = 0.98f,
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    val offsetPx = with(LocalDensity.current) { offsetY.toPx() }

    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        if (delayMs > 0) delay(delayMs.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMs, easing = AeroshiMotion.Easing),
        )
    }

    this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = offsetPx * (1f - p)
        val s = startScale + (1f - startScale) * p
        scaleX = s
        scaleY = s
    }
}
