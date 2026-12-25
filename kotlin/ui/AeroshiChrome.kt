package com.scott.aeroshi.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.rememberDraftTabState
import com.scott.aeroshi.logics.rememberOneGeneralState
import com.scott.aeroshi.logics.rememberOneTopState
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class AeroshiMode(@StringRes val labelRes: Int, val icon: ImageVector) {
    VIDEO(R.string.mode_video, Lucide.Clapperboard),
    PHOTO(R.string.mode_photo, Lucide.Image),
    AUDIO(R.string.mode_audio, Lucide.Music),
}

enum class AeroshiNavTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Lucide.House),
    DRAFT(R.string.nav_draft, Lucide.Archive),
    SUPPORT(R.string.nav_support, Lucide.Heart),
    GUIDE(R.string.nav_guide, Lucide.BookOpen),
}

private data class HeaderMetrics(
    val sidePadding: Dp, val logoSize: Dp, val circleBtnSize: Dp, val circleIconSize: Dp, val rightGap: Dp,
    val pillOuterPad: Dp, val tabHPad: Dp, val tabVPad: Dp, val tabFontSize: TextUnit, val tabIconSize: Dp, val tabIconGap: Dp,
)

@Composable
fun AeroshiShell(onInfoClick: () -> Unit = {}, onSettingsClick: () -> Unit = {}) {
    var selectedMode by rememberSaveable { mutableStateOf(AeroshiMode.VIDEO) }
    var selectedNavTab by rememberSaveable { mutableStateOf(AeroshiNavTab.HOME) }
    val draftState = rememberDraftTabState()
    val oneTopState = rememberOneTopState()
    val generalState = rememberOneGeneralState(oneTopState)

    LaunchedEffect(selectedNavTab) {
        if (selectedNavTab == AeroshiNavTab.DRAFT) draftState.refresh()
    }

    Box(modifier = Modifier.fillMaxSize().background(AeroshiColors.Oled)) {
        Column(modifier = Modifier.fillMaxSize()) {
            AeroshiTopHeader(
                selectedMode = selectedMode,
                showModeSwitch = selectedNavTab == AeroshiNavTab.HOME,
                onModeSelect = { selectedMode = it },
                onInfoClick = onInfoClick,
                onSettingsClick = onSettingsClick,
            )

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val horizontalPad = when {
                    maxWidth >= 430.dp -> 16.dp
                    maxWidth >= 380.dp -> 14.dp
                    else -> 12.dp
                }

                when {
                    selectedNavTab == AeroshiNavTab.HOME && selectedMode == AeroshiMode.VIDEO -> {                        AeroshiHomeScreen(
                            draftState = draftState,
                            oneTopState = oneTopState,
                            generalState = generalState,
                        )
                    }
                    selectedNavTab == AeroshiNavTab.DRAFT -> {
                         AeroshiDraftScreen(
                            state = draftState,
                            horizontalPad = horizontalPad,
                            isCompressing = oneTopState.isCompressing,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        val labelRes = if (selectedNavTab != AeroshiNavTab.HOME) selectedNavTab.labelRes else selectedMode.labelRes
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(text = stringResource(R.string.coming_next_fmt, stringResource(labelRes)), color = AeroshiColors.TextMuted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        AeroshiBottomNav(
            selectedTab = selectedNavTab,
            onTabSelect = { selectedNavTab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
fun AeroshiTopHeader(
    selectedMode: AeroshiMode,
    showModeSwitch: Boolean,
    onModeSelect: (AeroshiMode) -> Unit,
    onInfoClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 14.dp, bottom = 8.dp),
    ) {
        // Urutan: side, logo, btn, icon, rightGap | pillPad, tabH, tabV, font, tabIcon, tabGap
        val metrics = when {
            maxWidth >= 430.dp -> HeaderMetrics(16.dp, 40.dp, 40.dp, 18.dp, 7.dp, 3.5.dp, 11.dp, 7.dp, 12.5.sp, 15.dp, 5.dp)
            maxWidth >= 380.dp -> HeaderMetrics(14.dp, 38.dp, 38.dp, 17.dp, 6.dp, 3.dp, 9.5.dp, 6.5.dp, 11.5.sp, 14.dp, 4.dp)
            else -> HeaderMetrics(12.dp, 36.dp, 36.dp, 16.dp, 5.dp, 3.dp, 7.5.dp, 6.dp, 11.sp, 13.dp, 3.dp)
        }
        val rightClusterWidth = metrics.circleBtnSize * 2 + metrics.rightGap
        val maxSideBlock = maxOf(metrics.logoSize, rightClusterWidth)
        val maxCenterWidth = (maxWidth - metrics.sidePadding * 2 - maxSideBlock * 2 - 16.dp).coerceAtLeast(80.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(metrics.circleBtnSize)
                .padding(horizontal = metrics.sidePadding),
        ) {
            AnimatedContent(
                targetState = showModeSwitch,
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    (fadeIn(tween(180)) togetherWith fadeOut(tween(140)))
                        .using(SizeTransform(clip = false))
                },
                label = "topBarCenter",
                modifier = Modifier.align(Alignment.Center),
            ) { isHome ->
                if (isHome) {
                    ModeSwitchPill(selectedMode = selectedMode, onModeSelect = onModeSelect, metrics = metrics)
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_wordmark),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(metrics.circleBtnSize).widthIn(max = maxCenterWidth),
                    )
                }
            }

            AppLogoBadge(size = metrics.logoSize, modifier = Modifier.align(Alignment.CenterStart))

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(metrics.rightGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircleIconButton(icon = Lucide.Info, contentDescription = stringResource(R.string.cd_info), buttonSize = metrics.circleBtnSize, iconSize = metrics.circleIconSize, onClick = onInfoClick)
                GlassCircleIconButton(icon = Lucide.Settings, contentDescription = stringResource(R.string.cd_settings), buttonSize = metrics.circleBtnSize, iconSize = metrics.circleIconSize, onClick = onSettingsClick)
            }
        }
    }
}

@Composable
private fun AppLogoBadge(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .fauxGlassSurface(CircleShape, AeroshiGradients.GlassLogo, AeroshiColors.SlateBorderStrong, topRimAlpha = 0.22f, bottomRimAlpha = 0.08f),
        contentAlignment = Alignment.Center,
    ) {
        // Jika safe margin monogram terasa terlalu kecil di lingkaran 36–40.dp, sesuaikan scale/padding di sini
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_art),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
    }
}

@Composable
private fun ModeSwitchPill(
    selectedMode: AeroshiMode,
    onModeSelect: (AeroshiMode) -> Unit,
    metrics: HeaderMetrics,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val modes = AeroshiMode.entries
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)
    val modeLabels = modes.map { stringResource(it.labelRes) }

    val iconSlotPx = remember(metrics, density) { ceil(with(density) { (metrics.tabIconSize + metrics.tabIconGap).toPx() }) }
    val tabHPadPx = remember(metrics, density) { with(density) { metrics.tabHPad.toPx() } }
    val tabTextStyle = remember(metrics.tabFontSize) {
        TextStyle(fontFamily = IbmPlexSans, fontWeight = FontWeight.SemiBold, fontSize = metrics.tabFontSize, lineHeight = (metrics.tabFontSize.value + 2.5f).sp)
    }
    val baseWidthsPx = remember(metrics, textMeasurer, density, layoutDirection, modeLabels) {
        modeLabels.map { label ->
            ceil(textMeasurer.measure(text = label, style = tabTextStyle, maxLines = 1, softWrap = false).size.width.toFloat() + tabHPadPx * 2f + 2f)
        }
    }
    val totalInnerWidthPx = remember(baseWidthsPx, iconSlotPx) { baseWidthsPx.sum() + iconSlotPx }

    fun targetLeftFor(index: Int): Float {
        val before = (0 until index).sumOf { baseWidthsPx[it].toDouble() }.toFloat()
        return if (layoutDirection == LayoutDirection.Rtl) totalInnerWidthPx - before - (baseWidthsPx[index] + iconSlotPx) else before
    }
    fun targetWidthFor(index: Int): Float = baseWidthsPx[index] + iconSlotPx

    val progress = remember { Animatable(1f) }
    var activeIndex by remember { mutableIntStateOf(selectedIndex) }
    var fromWeights by remember { mutableStateOf(List(modes.size) { if (it == selectedIndex) 1f else 0f }) }
    var toWeights by remember { mutableStateOf(fromWeights) }
    var fromPillLeft by remember(metrics, layoutDirection, modeLabels) { mutableFloatStateOf(targetLeftFor(selectedIndex)) }
    var fromPillWidth by remember(metrics, layoutDirection, modeLabels) { mutableFloatStateOf(targetWidthFor(selectedIndex)) }

    LaunchedEffect(selectedIndex) {
        if (selectedIndex == activeIndex && progress.value >= 1f) return@LaunchedEffect
        val p = progress.value
        fromWeights = List(modes.size) { i -> lerpF(fromWeights[i], toWeights[i], p) }
        toWeights = List(modes.size) { i -> if (i == selectedIndex) 1f else 0f }
        fromPillLeft = lerpF(fromPillLeft, targetLeftFor(activeIndex), p)
        fromPillWidth = lerpF(fromPillWidth, targetWidthFor(activeIndex), p)
        activeIndex = selectedIndex
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 250, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
    }

    Box(
        modifier = modifier
            .fauxGlassSurface(CircleShape, AeroshiGradients.GlassPill, AeroshiColors.SlateBorder, topRimAlpha = 0.24f, bottomRimAlpha = 0.12f)
            .padding(metrics.pillOuterPad),
    ) {
        Box(
            modifier = Modifier
                .width(with(density) { totalInnerWidthPx.toDp() })
                .drawWithCache {
                    val h = size.height
                    val radius = CornerRadius(h / 2f, h / 2f)
                    val borderPx = 1.dp.toPx()
                    val rimPx = 0.85.dp.toPx()
                    val rimInset = 1.dp.toPx() + rimPx / 2f
                    val borderInset = borderPx / 2f
                    val fillBrush = Brush.verticalGradient(
                        0.00f to AeroshiColors.Slate4.copy(alpha = 0.26f),
                        0.55f to AeroshiColors.Slate1.copy(alpha = 0.14f),
                        1.00f to AeroshiColors.Slate3.copy(alpha = 0.18f),
                        startY = 0f, endY = h,
                    )
                    val rimBrush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.26f),
                        0.26f to Color.Transparent,
                        0.74f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = 0.10f),
                        startY = rimInset, endY = (h - rimInset).coerceAtLeast(rimInset),
                    )

                    onDrawBehind {
                        val p = progress.value
                        val drawLeft = lerpF(fromPillLeft, targetLeftFor(activeIndex), p)
                        val drawWidth = lerpF(fromPillWidth, targetWidthFor(activeIndex), p)
                        if (drawWidth <= 0f || h <= 0f) return@onDrawBehind

                        drawRoundRect(brush = fillBrush, topLeft = Offset(drawLeft, 0f), size = Size(drawWidth, h), cornerRadius = radius)
                        val rimW = (drawWidth - rimInset * 2f).coerceAtLeast(0f)
                        val rimH = (h - rimInset * 2f).coerceAtLeast(0f)
                        if (rimW > 0f && rimH > 0f) {
                            drawRoundRect(brush = rimBrush, topLeft = Offset(drawLeft + rimInset, rimInset), size = Size(rimW, rimH), cornerRadius = CornerRadius(rimH / 2f, rimH / 2f), style = Stroke(width = rimPx))
                        }
                        val bW = (drawWidth - borderPx).coerceAtLeast(0f)
                        val bH = (h - borderPx).coerceAtLeast(0f)
                        if (bW > 0f && bH > 0f) {
                            drawRoundRect(color = AeroshiColors.SlateBorderStrong, topLeft = Offset(drawLeft + borderInset, borderInset), size = Size(bW, bH), cornerRadius = CornerRadius(bH / 2f, bH / 2f), style = Stroke(width = borderPx))
                        }
                    }
                },
        ) {
            val pNow = progress.value
            val reveals = List(modes.size) { i -> lerpF(fromWeights[i], toWeights[i], pNow) }
            val totalInt = totalInnerWidthPx.roundToInt()
            var acc = 0f
            var prevEdge = 0
            val tabWidthsPx = IntArray(modes.size)
            for (i in modes.indices) {
                acc += baseWidthsPx[i] + iconSlotPx * reveals[i]
                val nextEdge = if (i == modes.lastIndex) totalInt else acc.roundToInt()
                tabWidthsPx[i] = (nextEdge - prevEdge).coerceAtLeast(0)
                prevEdge = nextEdge
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                modes.forEachIndexed { index, mode ->
                    ModeTabItem(
                        mode = mode, label = modeLabels[index], selected = index == selectedIndex,
                        reveal = reveals[index], tabWidthPx = tabWidthsPx[index],
                        baseWidthPx = baseWidthsPx[index].roundToInt(), metrics = metrics,
                        onClick = { onModeSelect(mode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTabItem(
    mode: AeroshiMode,
    label: String,
    selected: Boolean,
    reveal: Float,
    tabWidthPx: Int,
    baseWidthPx: Int,
    metrics: HeaderMetrics,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.96f else 1f, tween(100), label = "modeTabScale")
    val contentColor by animateColorAsState(
        when {
            selected -> AeroshiColors.TextActiveTab
            pressed -> AeroshiColors.TextPrimary
            else -> AeroshiColors.TextMuted
        },
        tween(160), label = "modeTabColor",
    )
    val pressedBorderColor by animateColorAsState(
        if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent,
        tween(120), label = "modeTabBorder",
    )
    val iconSlotPx = (tabWidthPx - baseWidthPx).coerceAtLeast(0)

    Row(
        modifier = Modifier
            .width(with(density) { tabWidthPx.toDp() })
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .border(1.dp, pressedBorderColor, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = metrics.tabHPad, vertical = metrics.tabVPad),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reveal > 0.01f && iconSlotPx > 0) {
            Box(
                modifier = Modifier.width(with(density) { iconSlotPx.toDp() }).clipToBounds(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = mode.icon, contentDescription = null, tint = contentColor,
                    modifier = Modifier.requiredSize(metrics.tabIconSize).graphicsLayer {
                        alpha = reveal
                        val s = 0.8f + 0.2f * reveal
                        scaleX = s
                        scaleY = s
                    },
                )
            }
        }
        Text(
            text = label, color = contentColor,
            fontSize = metrics.tabFontSize, lineHeight = (metrics.tabFontSize.value + 2.5f).sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        )
    }
}

private fun lerpF(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

@Composable
private fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(100), label = "circleBtnScale")
    val borderColor by animateColorAsState(if (pressed) AeroshiColors.Slate4 else AeroshiColors.CircleIdleBorder, tween(120), label = "circleBtnBorder")
    val iconColor by animateColorAsState(if (pressed) AeroshiColors.TextPrimary else AeroshiColors.TextMuted, tween(120), label = "circleBtnIcon")

    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .fauxGlassSurface(CircleShape, AeroshiGradients.GlassCircle, borderColor, topRimAlpha = 0.20f, bottomRimAlpha = 0.06f)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = iconColor, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun AeroshiBottomNav(selectedTab: AeroshiNavTab, onTabSelect: (AeroshiNavTab) -> Unit, modifier: Modifier = Modifier) {
    val tabCount = AeroshiNavTab.entries.size
    val selectedIndex = AeroshiNavTab.entries.indexOf(selectedTab).coerceAtLeast(0)
    var rowHeightPx by remember { mutableIntStateOf(0) }
    val animatedIndex = animateFloatAsState(
        selectedIndex.toFloat(),
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "bottomNavIndicatorIndex",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AeroshiGradients.BottomNavFade)
            .navigationBarsPadding()
            .padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 12.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .fauxGlassSurface(CircleShape, AeroshiGradients.GlassPill, AeroshiColors.SlateBorder, topRimAlpha = 0.24f, bottomRimAlpha = 0.12f)
                .padding(4.dp),
        ) {
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val slotWidth = maxWidth / tabCount

            if (rowHeightPx > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = slotWidth, height = with(density) { rowHeightPx.toDp() })
                        .graphicsLayer {
                            translationX = (if (layoutDirection == LayoutDirection.Rtl) -1f else 1f) * animatedIndex.value * slotWidth.toPx()
                        }
                        .fauxGlassSurface(CircleShape, AeroshiGradients.NavTabActive, AeroshiColors.SlateBorderStrong, topRimAlpha = 0.26f, bottomRimAlpha = 0.10f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().onPlaced { rowHeightPx = it.size.height },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AeroshiNavTab.entries.forEach { tab ->
                    BottomNavItem(tab = tab, selected = tab == selectedTab, onClick = { onTabSelect(tab) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(tab: AeroshiNavTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.95f else 1f, tween(100), label = "navItemScale")
    val contentColor by animateColorAsState(
        when {
            selected -> AeroshiColors.TextActiveTab
            pressed -> AeroshiColors.TextPrimary
            else -> AeroshiColors.TextMuted
        },
        tween(150), label = "navItemColor",
    )
    val pressedBorderColor by animateColorAsState(
        if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent,
        tween(120), label = "navItemBorder",
    )

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .border(1.dp, pressedBorderColor, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Tab, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(imageVector = tab.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(17.dp))
        Text(
            text = stringResource(tab.labelRes), color = contentColor,
            fontSize = 10.5.sp, lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        )
    }
}
