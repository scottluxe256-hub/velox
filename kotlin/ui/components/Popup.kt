package com.scott.aeroshi.ui

import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val POPUP_ENTER_MS = AeroshiMotion.POPUP_ENTER_MS
private const val POPUP_EXIT_MS = AeroshiMotion.POPUP_EXIT_MS
private val POPUP_EASING = AeroshiMotion.Easing

data class SheetOption<T>(
    val value: T, val label: String, val subtitle: String? = null,
    val badge: String? = null, val enabled: Boolean = true,
)

@Composable
fun <T> AeroshiOptionBottomSheet(
    title: String, subtitle: String? = null, options: List<SheetOption<T>>,
    selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit,
    closeContentDescription: String = "Close",
) = AeroshiOptionPopup(title, subtitle, options, selected, onSelect, onDismiss, closeContentDescription)

@Composable
fun <T> AeroshiOptionPopup(
    title: String, subtitle: String? = null, options: List<SheetOption<T>>,
    selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit,
    closeContentDescription: String = "Close",
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(POPUP_ENTER_MS, easing = POPUP_EASING)) }

    fun dismissAnimated(afterSelect: (() -> Unit)? = null) {
        if (isClosing) return; isClosing = true; afterSelect?.invoke()
        scope.launch { progress.animateTo(0f, tween(POPUP_EXIT_MS, easing = POPUP_EASING)); onDismiss() }
    }

    val cardShape = RoundedCornerShape(22.dp); val rowShape = RoundedCornerShape(14.dp)
    val scrollState = rememberScrollState(); val density = LocalDensity.current
    val fadePx = with(density) { 20.dp.toPx() }.coerceAtLeast(1f)
    val selectedIndex = remember(options, selected) { options.indexOfFirst { it.value == selected } }
    var selectedTopPx by remember { mutableIntStateOf(-1) }; var didAutoScroll by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTopPx) {
        if (!didAutoScroll && selectedIndex >= 3 && selectedTopPx > 0) {
            didAutoScroll = true; scrollState.scrollTo((selectedTopPx - with(density) { 56.dp.roundToPx() }).coerceAtLeast(0))
        }
    }

    Dialog({ dismissAnimated() }, DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { dismissAnimated() }.padding(20.dp, 28.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 400.dp).heightIn(max = (maxHeight * 0.72f).coerceAtMost(500.dp))
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = p
                        translationY = (1f - p) * 28f
                        val s = 0.94f + 0.06f * p
                        scaleX = s; scaleY = s
                    }
                    .fauxGlassSurface(cardShape, AeroshiGradients.PopupCard, AeroshiColors.SlateBorderStrong.copy(0.72f), 0.30f, 0.10f)
                    .clip(cardShape).clickable(remember { MutableInteractionSource() }, null) {},
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = AeroshiColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!subtitle.isNullOrBlank()) Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(12.dp))
                    AeroshiIconButton(Lucide.X, closeContentDescription, { dismissAnimated() }, size = 30.dp, iconSize = 14.dp, shape = CircleShape, glass = true, tint = AeroshiColors.TextPrimary.copy(0.80f), borderColor = AeroshiColors.SlateBorder.copy(0.72f))
                }
                AeroshiDivider()
                Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    Column(Modifier.fillMaxWidth().verticalScroll(scrollState).padding(12.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.forEach { opt ->
                            val isSelected = opt.value == selected
                            val rowMod = if (isSelected && opt.enabled) Modifier.fillMaxWidth().clip(rowShape).background(AeroshiColors.Slate4.copy(0.22f)).border(1.dp, AeroshiColors.SlateBorderStrong, rowShape) else Modifier.fillMaxWidth().clip(rowShape)
                            Row(
                                rowMod.onGloballyPositioned { if (isSelected && selectedTopPx < 0) selectedTopPx = it.positionInParent().y.roundToInt() }
                                    .graphicsLayer { alpha = if (opt.enabled) 1f else 0.42f }
                                    .clickable(enabled = opt.enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { dismissAnimated { onSelect(opt.value) } }
                                    .padding(14.dp, 13.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(opt.label, color = if (isSelected && opt.enabled) AeroshiColors.TextActiveTab else AeroshiColors.TextPrimary.copy(0.90f), style = TextStyle(fontFamily = IbmPlexSans, fontSize = 14.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium).tabular())
                                        if (!opt.badge.isNullOrBlank()) {
                                            Box(Modifier.clip(CircleShape).background(AeroshiColors.Slate1.copy(0.50f)).border(1.dp, AeroshiColors.SlateBorder, CircleShape).padding(7.dp, 2.dp)) {
                                                Text(opt.badge, color = AeroshiColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    if (!opt.subtitle.isNullOrBlank()) Text(opt.subtitle, color = AeroshiColors.TextMuted, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(12.dp))
                                if (isSelected && opt.enabled) {
                                    Box(Modifier.size(20.dp).clip(CircleShape).background(AeroshiColors.Slate4), contentAlignment = Alignment.Center) { Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                                } else {
                                    Box(Modifier.size(20.dp).clip(CircleShape).border(1.5.dp, AeroshiColors.Slate3.copy(if (opt.enabled) 0.55f else 0.25f), CircleShape))
                                }
                            }
                        }
                    }
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(20.dp).graphicsLayer { alpha = (scrollState.value / fadePx).coerceIn(0f, 1f) }.background(Brush.verticalGradient(0f to Color(0xFF121620), 1f to Color.Transparent)))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp).graphicsLayer { val m = scrollState.maxValue; alpha = if (m <= 0 || m == Int.MAX_VALUE) 0f else ((m - scrollState.value) / fadePx).coerceIn(0f, 1f) }.background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0A0C11))))
                }
            }
        }
    }
}

@Composable
fun AeroshiConfirmDialog(
    title: String, message: String, confirmLabel: String, cancelLabel: String,
    onConfirm: () -> Unit, onCancel: () -> Unit, highlightText: String? = null,
    confirmIcon: ImageVector = Lucide.Trash2, confirmAccent: Color = AeroshiColors.Danger,
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(POPUP_ENTER_MS, easing = POPUP_EASING)) }

    fun dismissAnimated(after: () -> Unit) {
        if (isClosing) return; isClosing = true
        scope.launch {
            progress.animateTo(0f, tween(POPUP_EXIT_MS, easing = POPUP_EASING))
            after()
        }
    }

    Dialog(onDismissRequest = { dismissAnimated(onCancel) }) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = p
                    translationY = (1f - p) * 24f
                    val s = 0.94f + 0.06f * p
                    scaleX = s; scaleY = s
                }
                .clip(shape).background(AeroshiColors.DialogBg).border(1.dp, AeroshiColors.SlateBorderStrong, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (!highlightText.isNullOrBlank()) Text(highlightText, color = AeroshiColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(message, color = AeroshiColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AeroshiGlassButton(cancelLabel, Lucide.X, { dismissAnimated(onCancel) }, Modifier.weight(1f), height = 38.dp)
                AeroshiGlassButton(confirmLabel, confirmIcon, { dismissAnimated(onConfirm) }, Modifier.weight(1f), accentColor = confirmAccent, height = 38.dp)
            }
        }
    }
}
