package com.scott.aeroshi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun AeroshiIconButton(
    icon: ImageVector, contentDescription: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, size: Dp = 38.dp, iconSize: Dp = 16.dp,
    shape: Shape = RoundedCornerShape(12.dp), glass: Boolean = false,
    tint: Color = AeroshiColors.TextMuted, activeTint: Color = AeroshiColors.TextActiveTab,
    borderColor: Color = AeroshiColors.SlateBorder, enabled: Boolean = true,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.93f else 1f, tween(100), label = "iconBtnScale")
    val border by animateColorAsState(if (pressed && enabled) activeTint.copy(0.50f) else borderColor, tween(120), label = "iconBtnBorder")
    val iconTint by animateColorAsState(if (pressed && enabled) activeTint else tint, tween(120), label = "iconBtnTint")

    val base = modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }
    val styled = if (glass) {
        base.fauxGlassSurface(shape, AeroshiGradients.GlassCircle, border, 0.20f, 0.06f)
    } else {
        base.clip(shape).background(Color.White.copy(if (pressed && enabled) 0.11f else 0.055f)).border(1.dp, border, shape)
    }
    Box(styled.clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = iconTint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun AeroshiGlassButton(
    label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier,
    loading: Boolean = false, enabled: Boolean = true, accentColor: Color? = null,
    height: Dp = 40.dp, cornerRadius: Dp = 12.dp, fontSize: TextUnit = 12.sp, iconSize: Dp = 15.dp,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.96f else 1f, tween(100), label = "glassBtnScale")
    val shape = RoundedCornerShape(cornerRadius)
    val border by animateColorAsState(
        when {
            accentColor != null -> accentColor.copy(0.55f)
            pressed && enabled -> Color.White.copy(0.32f)
            else -> AeroshiColors.SlateBorder
        },
        tween(120), label = "glassBtnBorder",
    )
    val fill = remember(accentColor) {
        Brush.verticalGradient(
            if (accentColor != null) listOf(accentColor.copy(0.20f), accentColor.copy(0.08f))
            else listOf(Color.White.copy(0.11f), Color.White.copy(0.035f)),
        )
    }
    val tint = accentColor ?: AeroshiColors.TextActiveTab

    Row(
        modifier = modifier.height(height).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape).background(AeroshiColors.BtnBase).background(fill).border(1.dp, border, shape)
            .clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(iconSize - 1.dp), strokeWidth = 2.dp, color = tint)
        else Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
