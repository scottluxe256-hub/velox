package com.scott.aeroshi.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*

@Composable
fun AeroshiGlassCard(
    modifier: Modifier = Modifier, cornerRadius: Dp = 18.dp,
    fillBrush: Brush = AeroshiGradients.GlassCard,
    borderColor: Color = AeroshiColors.SlateBorder,
    topRimAlpha: Float = 0.16f, bottomRimAlpha: Float = 0.08f,
    enabled: Boolean = true, contentPadding: PaddingValues = PaddingValues(0.dp),
    enterDelayMs: Int = 40,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .aeroshiEnter(delayMs = enterDelayMs, offsetY = 18.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .fauxGlassSurface(shape, fillBrush, borderColor, topRimAlpha, bottomRimAlpha)
            .clip(shape).padding(contentPadding),
        content = content,
    )
}

@Composable
fun AeroshiGridDropdownCard(
    icon: ImageVector, label: String, value: String, enabled: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier, isPlaceholder: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val border by animateColorAsState(if (pressed && enabled) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, tween(120), label = "gridBorder")
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .aeroshiEnter(delayMs = 20)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .fauxGlassSurface(shape, AeroshiGradients.GlassCardStrong, border, 0.18f, 0.08f)
            .clip(shape).clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            AeroshiIconBadge(icon, if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextActiveTab, size = 30.dp, iconSize = 15.dp, cornerRadius = 9.dp)
            Icon(Lucide.ChevronsUpDown, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(14.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextPrimary, style = TextStyle(fontFamily = IbmPlexSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold).tabular(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun AeroshiMediaPickerCard(
    title: String, subtitle: String, fallbackIcon: ImageVector, hasItem: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier, thumbnail: Bitmap? = null,
    isLoading: Boolean = false, enabled: Boolean = true, isWarning: Boolean = false,
    onClear: (() -> Unit)? = null, clearContentDescription: String = "Clear",
    badgeSize: Dp = 38.dp, cornerRadius: Dp = 16.dp,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.985f else 1f, tween(100), label = "pickerScale")
    val border by animateColorAsState(
        when {
            pressed && enabled -> AeroshiColors.SlateBorderStrong
            hasItem -> AeroshiColors.SlateBorderStrong.copy(0.72f)
            isWarning -> AeroshiColors.Warning.copy(0.60f)
            else -> AeroshiColors.SlateBorder
        },
        tween(140), label = "pickerBorder",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val badgeShape = RoundedCornerShape(if (badgeSize >= 36.dp) 11.dp else 10.dp)

    Row(
        modifier = modifier
            .aeroshiEnter(delayMs = 0)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.65f }
            .fauxGlassSurface(shape, AeroshiGradients.GlassCardStrong, border, 0.18f, 0.08f)
            .clip(shape).clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(badgeSize).fauxGlassSurface(badgeShape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.20f, 0.06f).clip(badgeShape),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) Image(thumbnail.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(fallbackIcon, null, tint = if (hasItem) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, modifier = Modifier.size(if (badgeSize >= 36.dp) 18.dp else 16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (hasItem || isLoading) AeroshiColors.TextPrimary else AeroshiColors.TextActiveTab, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = AeroshiColors.TextMuted, style = TextStyle(fontFamily = IbmPlexSans, fontSize = 10.5.sp, fontWeight = FontWeight.Medium).tabular(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hasItem && !isLoading && enabled && onClear != null) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(0.06f))
                    .border(1.dp, AeroshiColors.SlateBorder.copy(0.65f), CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClear),
                contentAlignment = Alignment.Center,
            ) { Icon(Lucide.X, clearContentDescription, tint = AeroshiColors.TextMuted, modifier = Modifier.size(13.dp)) }
        }
    }
}
