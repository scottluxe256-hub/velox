package com.scott.aeroshi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Lucide

@Composable
fun AeroshiDivider(horizontalPadding: Dp = 0.dp, color: Color = AeroshiColors.Divider) {
    Box(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding).height(1.dp).background(color))
}

@Composable
fun AeroshiIconBadge(
    icon: ImageVector, tint: Color = AeroshiColors.TextMuted,
    size: Dp = 28.dp, iconSize: Dp = 14.dp, cornerRadius: Dp? = null,
) {
    val shape = if (cornerRadius == null) CircleShape else RoundedCornerShape(cornerRadius)
    Box(
        Modifier.size(size).fauxGlassSurface(shape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.16f, 0.05f),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize)) }
}

@Composable
fun AeroshiSettingRow(
    icon: ImageVector, label: String, value: String, enabled: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier, isPlaceholder: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()

    Row(
        modifier = modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(RoundedCornerShape(12.dp)).background(AeroshiColors.Slate3.copy(if (pressed && enabled) 0.14f else 0f))
            .clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiIconBadge(icon)
            Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextActiveTab, style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium).tabular(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Lucide.ChevronsUpDown, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(13.dp))
        }
    }
}
