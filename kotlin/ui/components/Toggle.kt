package com.scott.aeroshi.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import kotlin.math.absoluteValue

@Composable
fun AeroshiGlassToggle(
    checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val thumbProgress = animateFloatAsState(if (checked) 1f else 0f, spring(Spring.DampingRatioNoBouncy, 480f), label = "toggleThumb")
    val pressProgress = animateFloatAsState(if (pressed) 1f else 0f, spring(Spring.DampingRatioNoBouncy, 750f), label = "togglePress")
    val trackOff = AeroshiColors.Slate1.copy(0.58f); val trackOn = AeroshiColors.Slate4.copy(0.65f)
    val borderOff = AeroshiColors.SlateBorder; val borderOn = AeroshiColors.SlateBorderStrong
    val thumbOff = AeroshiColors.TextMuted.copy(0.78f); val thumbOn = AeroshiColors.TextActiveTab

    Box(
        modifier = modifier.clip(CircleShape)
            .clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.size(40.dp, 22.dp).drawWithCache {
                val trackW = size.width; val trackH = size.height
                val radius = CornerRadius(trackH / 2f, trackH / 2f)
                val pad = 3.dp.toPx(); val thumbSize = (trackH - pad * 2f).coerceAtLeast(0f)
                val thumbRadius = CornerRadius(thumbSize / 2f, thumbSize / 2f)
                val borderPx = 1.dp.toPx(); val bInset = borderPx / 2f
                val maxPress = 3.dp.toPx(); val maxGlide = 2.dp.toPx()
                val stroke = Stroke(borderPx); val rimStroke = Stroke(0.75.dp.toPx())
                val rimInset = 1.dp.toPx() + 0.375.dp.toPx()
                val rimBrush = Brush.verticalGradient(0f to Color.White.copy(0.22f), 0.4f to Color.Transparent, 1f to Color.White.copy(0.06f), startY = rimInset, endY = (trackH - rimInset).coerceAtLeast(rimInset))

                onDrawBehind {
                    val p = thumbProgress.value.coerceIn(0f, 1f); val pr = pressProgress.value.coerceIn(0f, 1f)
                    val mid = 1f - (p * 2f - 1f).absoluteValue
                    drawRoundRect(lerp(trackOff, trackOn, p), cornerRadius = radius)
                    val rw = (trackW - rimInset * 2f).coerceAtLeast(0f); val rh = (trackH - rimInset * 2f).coerceAtLeast(0f)
                    if (rw > 0f && rh > 0f) drawRoundRect(rimBrush, Offset(rimInset, rimInset), Size(rw, rh), CornerRadius(rh / 2f, rh / 2f), style = rimStroke)
                    drawRoundRect(lerp(borderOff, borderOn, p), Offset(bInset, bInset), Size((trackW - borderPx).coerceAtLeast(0f), (trackH - borderPx).coerceAtLeast(0f)), CornerRadius((trackH - borderPx) / 2f, (trackH - borderPx) / 2f), style = stroke)
                    val tw = (thumbSize + pr * maxPress + mid * maxGlide).coerceAtMost(trackW - pad * 2f)
                    val tx = if (layoutDirection == LayoutDirection.Rtl) 1f - p else p
                    drawRoundRect(lerp(thumbOff, thumbOn, p), Offset(pad + tx * (trackW - pad * 2f - tw).coerceAtLeast(0f), pad), Size(tw, thumbSize), thumbRadius)
                }
            },
        )
    }
}
