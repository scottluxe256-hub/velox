package com.scott.aeroshi.ui

import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlin.math.*

enum class AeroshiMode(@StringRes val labelRes: Int, val icon: ImageVector) {
    VIDEO(R.string.mode_video, Lucide.Clapperboard), PHOTO(R.string.mode_photo, Lucide.Image), AUDIO(R.string.mode_audio, Lucide.Music),
}

enum class AeroshiNavTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Lucide.House), DRAFT(R.string.nav_draft, Lucide.Archive),
    SUPPORT(R.string.nav_support, Lucide.Heart), GUIDE(R.string.nav_guide, Lucide.BookOpen),
}

private data class HeaderMetrics(
    val sidePadding: Dp, val logoSize: Dp, val circleBtnSize: Dp, val circleIconSize: Dp, val rightGap: Dp,
    val pillOuterPad: Dp, val tabHPad: Dp, val tabVPad: Dp, val tabFontSize: TextUnit, val tabIconSize: Dp, val tabIconGap: Dp,
)

private fun lerpF(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

@Composable
fun AeroshiShell(onInfoClick: () -> Unit = {}, onSettingsClick: () -> Unit = {}) {
    var selectedMode by rememberSaveable { mutableStateOf(AeroshiMode.VIDEO) }
    var selectedNavTab by rememberSaveable { mutableStateOf(AeroshiNavTab.HOME) }
    val draftState = rememberDraftTabState()
    val oneTopState = rememberOneTopState()
    LaunchedEffect(selectedNavTab) { if (selectedNavTab == AeroshiNavTab.DRAFT) draftState.refresh() }

    Box(Modifier.fillMaxSize().background(AeroshiColors.Oled)) {
        Column(Modifier.fillMaxSize()) {
            AeroshiTopHeader(selectedMode, selectedNavTab == AeroshiNavTab.HOME, { selectedMode = it }, onInfoClick, onSettingsClick)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val hPad = horizontalPadFor(maxWidth)
                when {
                    selectedNavTab == AeroshiNavTab.HOME && selectedMode == AeroshiMode.VIDEO -> AeroshiHomeScreen(draftState = draftState, oneTopState = oneTopState) 
                    selectedNavTab == AeroshiNavTab.HOME && selectedMode == AeroshiMode.PHOTO -> AeroshiPhotoHomeScreen(draftState = draftState)
                    selectedNavTab == AeroshiNavTab.HOME && selectedMode == AeroshiMode.AUDIO -> AeroshiAudioHomeScreen(draftState = draftState)
                    selectedNavTab == AeroshiNavTab.DRAFT -> AeroshiDraftScreen(isCompressing = oneTopState.isCompressing, state = draftState, horizontalPad = hPad, modifier = Modifier.fillMaxSize())
                    else -> {
                        val labelRes = if (selectedNavTab != AeroshiNavTab.HOME) selectedNavTab.labelRes else selectedMode.labelRes
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.coming_next_fmt, stringResource(labelRes)), color = AeroshiColors.TextMuted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        AeroshiBottomNav(selectedNavTab, { selectedNavTab = it }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun AeroshiTopHeader(
    selectedMode: AeroshiMode, showModeSwitch: Boolean, onModeSelect: (AeroshiMode) -> Unit,
    onInfoClick: () -> Unit, onSettingsClick: () -> Unit, modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().statusBarsPadding().padding(top = 14.dp, bottom = 8.dp)) {
        val m = when {
            maxWidth >= 430.dp -> HeaderMetrics(16.dp, 40.dp, 40.dp, 18.dp, 7.dp, 3.5.dp, 11.dp, 7.dp, 12.5.sp, 15.dp, 5.dp)
            maxWidth >= 380.dp -> HeaderMetrics(14.dp, 38.dp, 38.dp, 17.dp, 6.dp, 3.dp, 9.5.dp, 6.5.dp, 11.5.sp, 14.dp, 4.dp)
            else -> HeaderMetrics(12.dp, 36.dp, 36.dp, 16.dp, 5.dp, 3.dp, 7.5.dp, 6.dp, 11.sp, 13.dp, 3.dp)
        }
        val maxSide = maxOf(m.logoSize, m.circleBtnSize * 2 + m.rightGap)
        val maxCenterW = (maxWidth - m.sidePadding * 2 - maxSide * 2 - 16.dp).coerceAtLeast(80.dp)

        Box(Modifier.fillMaxWidth().height(m.circleBtnSize).padding(horizontal = m.sidePadding)) {
            AnimatedContent(
                targetState = showModeSwitch, contentAlignment = Alignment.Center, label = "topBarCenter",
                transitionSpec = { (fadeIn(tween(180)) togetherWith fadeOut(tween(140))).using(SizeTransform(clip = false)) },
                modifier = Modifier.align(Alignment.Center),
            ) { isHome ->
                if (isHome) ModeSwitchPill(selectedMode, onModeSelect, m)
                else Image(painterResource(R.drawable.ic_launcher_wordmark), stringResource(R.string.app_name), contentScale = ContentScale.Fit, modifier = Modifier.height(m.circleBtnSize).widthIn(max = maxCenterW))
            }
            Box(Modifier.align(Alignment.CenterStart).size(m.logoSize).fauxGlassSurface(CircleShape, AeroshiGradients.GlassLogo, AeroshiColors.SlateBorderStrong, 0.22f, 0.08f), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_art), stringResource(R.string.app_name), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clip(CircleShape))
            }
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(m.rightGap), verticalAlignment = Alignment.CenterVertically) {
                AeroshiIconButton(Lucide.Info, stringResource(R.string.cd_info), onInfoClick, size = m.circleBtnSize, iconSize = m.circleIconSize, shape = CircleShape, glass = true, activeTint = AeroshiColors.TextPrimary, borderColor = AeroshiColors.CircleIdleBorder)
                AeroshiIconButton(Lucide.Settings, stringResource(R.string.cd_settings), onSettingsClick, size = m.circleBtnSize, iconSize = m.circleIconSize, shape = CircleShape, glass = true, activeTint = AeroshiColors.TextPrimary, borderColor = AeroshiColors.CircleIdleBorder)
            }
        }
    }
}

@Composable
private fun ModeSwitchPill(selectedMode: AeroshiMode, onModeSelect: (AeroshiMode) -> Unit, metrics: HeaderMetrics, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val dir = LocalLayoutDirection.current
    val modes = AeroshiMode.entries; val selectedIdx = modes.indexOf(selectedMode).coerceAtLeast(0)
    val labels = modes.map { stringResource(it.labelRes) }
    val iconSlotPx = remember(metrics, density) { ceil(with(density) { (metrics.tabIconSize + metrics.tabIconGap).toPx() }) }
    val tabHPadPx = remember(metrics, density) { with(density) { metrics.tabHPad.toPx() } }
    val baseStyle = androidx.compose.material3.LocalTextStyle.current
    val tabStyle = remember(metrics.tabFontSize, baseStyle) { baseStyle.copy(fontWeight = FontWeight.SemiBold, fontSize = metrics.tabFontSize, lineHeight = (metrics.tabFontSize.value + 2.5f).sp) }
    val baseW = remember(metrics, measurer, density, dir, labels) { labels.map { ceil(measurer.measure(it, tabStyle, maxLines = 1, softWrap = false).size.width + tabHPadPx * 2f + 2f) } }
    val totalW = remember(baseW, iconSlotPx) { baseW.sum() + iconSlotPx }

    fun leftFor(i: Int): Float { val b = (0 until i).sumOf { baseW[it].toDouble() }.toFloat(); return if (dir == LayoutDirection.Rtl) totalW - b - (baseW[i] + iconSlotPx) else b }
    fun widthFor(i: Int) = baseW[i] + iconSlotPx

    val progress = remember { Animatable(1f) }
    var activeIdx by remember { mutableIntStateOf(selectedIdx) }
    var fromW by remember { mutableStateOf(List(modes.size) { if (it == selectedIdx) 1f else 0f }) }
    var toW by remember { mutableStateOf(fromW) }
    var fromLeft by remember(metrics, dir, labels) { mutableFloatStateOf(leftFor(selectedIdx)) }
    var fromPillW by remember(metrics, dir, labels) { mutableFloatStateOf(widthFor(selectedIdx)) }

    LaunchedEffect(selectedIdx) {
        if (selectedIdx == activeIdx && progress.value >= 1f) return@LaunchedEffect
        val p = progress.value
        fromW = List(modes.size) { lerpF(fromW[it], toW[it], p) }; toW = List(modes.size) { if (it == selectedIdx) 1f else 0f }
        fromLeft = lerpF(fromLeft, leftFor(activeIdx), p); fromPillW = lerpF(fromPillW, widthFor(activeIdx), p)
        activeIdx = selectedIdx; progress.snapTo(0f)
        progress.animateTo(1f, tween(250, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
    }

    Box(modifier.fauxGlassSurface(CircleShape, AeroshiGradients.GlassPill, AeroshiColors.SlateBorder, 0.24f, 0.12f).padding(metrics.pillOuterPad)) {
        Box(
            Modifier.width(with(density) { totalW.toDp() }).drawWithCache {
                val h = size.height; val r = CornerRadius(h / 2f, h / 2f)
                val bPx = 1.dp.toPx(); val rimPx = 0.85.dp.toPx(); val rimIn = 1.dp.toPx() + rimPx / 2f; val bIn = bPx / 2f
                val fill = Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.26f), 0.55f to AeroshiColors.Slate1.copy(0.14f), 1f to AeroshiColors.Slate3.copy(0.18f), startY = 0f, endY = h)
                val rim = Brush.verticalGradient(0f to Color.White.copy(0.26f), 0.26f to Color.Transparent, 0.74f to Color.Transparent, 1f to Color.White.copy(0.10f), startY = rimIn, endY = (h - rimIn).coerceAtLeast(rimIn))
                onDrawBehind {
                    val p = progress.value; val dl = lerpF(fromLeft, leftFor(activeIdx), p); val dw = lerpF(fromPillW, widthFor(activeIdx), p)
                    if (dw <= 0f || h <= 0f) return@onDrawBehind
                    drawRoundRect(fill, Offset(dl, 0f), Size(dw, h), r)
                    val rw = (dw - rimIn * 2f).coerceAtLeast(0f); val rh = (h - rimIn * 2f).coerceAtLeast(0f)
                    if (rw > 0f && rh > 0f) drawRoundRect(rim, Offset(dl + rimIn, rimIn), Size(rw, rh), CornerRadius(rh / 2f, rh / 2f), style = Stroke(rimPx))
                    val bw = (dw - bPx).coerceAtLeast(0f); val bh = (h - bPx).coerceAtLeast(0f)
                    if (bw > 0f && bh > 0f) drawRoundRect(AeroshiColors.SlateBorderStrong, Offset(dl + bIn, bIn), Size(bw, bh), CornerRadius(bh / 2f, bh / 2f), style = Stroke(bPx))
                }
            },
        ) {
            val reveals = List(modes.size) { lerpF(fromW[it], toW[it], progress.value) }
            val totalInt = totalW.roundToInt(); var acc = 0f; var prev = 0; val tabW = IntArray(modes.size)
            for (i in modes.indices) { acc += baseW[i] + iconSlotPx * reveals[i]; val next = if (i == modes.lastIndex) totalInt else acc.roundToInt(); tabW[i] = (next - prev).coerceAtLeast(0); prev = next }
            Row(verticalAlignment = Alignment.CenterVertically) {
                modes.forEachIndexed { i, mode -> ModeTabItem(mode, labels[i], i == selectedIdx, reveals[i], tabW[i], baseW[i].roundToInt(), metrics) { onModeSelect(mode) } }
            }
        }
    }
}

@Composable
private fun ModeTabItem(mode: AeroshiMode, label: String, selected: Boolean, reveal: Float, tabWPx: Int, baseWPx: Int, m: HeaderMetrics, onClick: () -> Unit) {
    val density = LocalDensity.current; val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(100), label = "modeScale")
    val tint by animateColorAsState(when { selected -> AeroshiColors.TextActiveTab; pressed -> AeroshiColors.TextPrimary; else -> AeroshiColors.TextMuted }, tween(160), label = "modeColor")
    val border by animateColorAsState(if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent, tween(120), label = "modeBorder")
    val slotPx = (tabWPx - baseWPx).coerceAtLeast(0)

    Row(
        Modifier.width(with(density) { tabWPx.toDp() }).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape).border(1.dp, border, CircleShape).clickable(src, null, role = Role.Tab, onClick = onClick)
            .padding(m.tabHPad, m.tabVPad),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reveal > 0.01f && slotPx > 0) {
            Box(Modifier.width(with(density) { slotPx.toDp() }).clipToBounds(), contentAlignment = Alignment.CenterStart) {
                Icon(mode.icon, null, tint = tint, modifier = Modifier.requiredSize(m.tabIconSize).graphicsLayer { alpha = reveal; val s = 0.8f + 0.2f * reveal; scaleX = s; scaleY = s })
            }
        }
        Text(label, color = tint, fontSize = m.tabFontSize, lineHeight = (m.tabFontSize.value + 2.5f).sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

@Composable
fun AeroshiBottomNav(selectedTab: AeroshiNavTab, onTabSelect: (AeroshiNavTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = AeroshiNavTab.entries; val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    var rowHPx by remember { mutableIntStateOf(0) }
    val animIdx by animateFloatAsState(selectedIdx.toFloat(), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium), label = "navIdx")

    Box(modifier.fillMaxWidth().background(AeroshiGradients.BottomNavFade).navigationBarsPadding().padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().fauxGlassSurface(CircleShape, AeroshiGradients.GlassPill, AeroshiColors.SlateBorder, 0.24f, 0.12f).padding(4.dp)) {
            val density = LocalDensity.current; val dir = LocalLayoutDirection.current; val slotW = maxWidth / tabs.size
            if (rowHPx > 0) {
                Box(Modifier.align(Alignment.CenterStart).size(slotW, with(density) { rowHPx.toDp() })
                    .graphicsLayer { translationX = (if (dir == LayoutDirection.Rtl) -1f else 1f) * animIdx * slotW.toPx() }
                    .fauxGlassSurface(CircleShape, AeroshiGradients.NavTabActive, AeroshiColors.SlateBorderStrong, 0.26f, 0.10f))
            }
            Row(Modifier.fillMaxWidth().onPlaced { rowHPx = it.size.height }, verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { tab -> BottomNavItem(tab, tab == selectedTab, { onTabSelect(tab) }, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BottomNavItem(tab: AeroshiNavTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(100), label = "navScale")
    val tint by animateColorAsState(when { selected -> AeroshiColors.TextActiveTab; pressed -> AeroshiColors.TextPrimary; else -> AeroshiColors.TextMuted }, tween(150), label = "navColor")
    val border by animateColorAsState(if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent, tween(120), label = "navBorder")

    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).border(1.dp, border, CircleShape)
            .clickable(src, null, role = Role.Tab, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(tab.icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Text(stringResource(tab.labelRes), color = tint, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}
