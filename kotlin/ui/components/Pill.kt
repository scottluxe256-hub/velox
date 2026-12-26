package com.scott.aeroshi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun <T> AeroshiPillSelector(
    options: List<Pair<T, String>>, selected: T, enabled: Boolean,
    onSelect: (T) -> Unit, modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val compact = options.size >= 4
    Row(
        modifier = modifier.then(if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (item, label) ->
            val active = item == selected
            val border by animateColorAsState(if (active) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, tween(140), label = "pillBorder")
            val bg by animateColorAsState(if (active) AeroshiColors.Slate4.copy(0.28f) else AeroshiColors.Slate1.copy(0.28f), tween(140), label = "pillBg")
            val text by animateColorAsState(if (active) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "pillText")
            Box(
                Modifier.clip(shape).background(bg).border(1.dp, border, shape)
                    .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(item) }
                    .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = text, fontSize = if (compact) 11.sp else 11.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
fun <T> AeroshiSegmentedPill(
    options: List<Triple<T, String, ImageVector>>, selected: T,
    onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 38.dp,
) {
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier.fillMaxWidth().height(height)
            .fauxGlassSurface(CircleShape, AeroshiGradients.SegmentedTrack, AeroshiColors.SlateBorder, 0.16f, 0.06f)
            .clip(CircleShape).padding(3.dp),
    ) {
        val segW = maxWidth / options.size.coerceAtLeast(1)
        val thumbOffset by animateDpAsState(segW * selectedIndex, tween(220), label = "segThumb")
        Box(Modifier.offset(x = thumbOffset).width(segW).fillMaxHeight().clip(CircleShape).background(AeroshiGradients.SegmentedThumb).border(1.dp, Color.White.copy(0.18f), CircleShape))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            options.forEach { (value, label, icon) ->
                val isSelected = value == selected
                val tint by animateColorAsState(if (isSelected) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(160), label = "segTint")
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(value) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(13.5.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(label, color = tint, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
