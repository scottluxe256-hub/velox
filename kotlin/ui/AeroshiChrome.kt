package com.scott.aeroshi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.scott.aeroshi.R
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Settings
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.scott.aeroshi.logics.DraftMediaType
import com.scott.aeroshi.logics.rememberDraftTabState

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
    val sidePadding: Dp,
    val logoSize: Dp,
    val circleBtnSize: Dp,
    val circleIconSize: Dp,
    val rightGap: Dp,
    val pillOuterPad: Dp,
    val tabHPad: Dp,
    val tabVPad: Dp,
    val tabFontSize: TextUnit,
    val tabIconSize: Dp,
    val tabIconGap: Dp,
)

/**
 * Shell utama Aeroshi (tahap navigasi hardcoded):
 * Top Header + area tengah OLED #000000 kosong + Floating Bottom Navbar.
 */

@Composable
fun AeroshiShell(
    onInfoClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
) {
    var selectedMode by rememberSaveable { mutableStateOf(AeroshiMode.VIDEO) }
    var selectedNavTab by rememberSaveable { mutableStateOf(AeroshiNavTab.HOME) }

    val draftState = rememberDraftTabState()

    LaunchedEffect(selectedNavTab) {
        if (selectedNavTab == AeroshiNavTab.DRAFT) draftState.refresh()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AeroshiColors.Oled),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AeroshiTopHeader(
                selectedMode = selectedMode,
                onModeSelect = { selectedMode = it },
                onInfoClick = onInfoClick,
                onSettingsClick = onSettingsClick,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val horizontalPad = when {
                    maxWidth >= 430.dp -> 16.dp
                    maxWidth >= 380.dp -> 14.dp
                    else -> 12.dp
                }

                when {
                    selectedNavTab == AeroshiNavTab.HOME && selectedMode == AeroshiMode.VIDEO -> {
                        AeroshiHomeScreen(draftState = draftState)
                    }
                    selectedNavTab == AeroshiNavTab.DRAFT -> {
                        val draftFilter = when (selectedMode) {
                            AeroshiMode.VIDEO -> DraftMediaType.VIDEO
                            AeroshiMode.PHOTO -> DraftMediaType.PHOTO
                            AeroshiMode.AUDIO -> DraftMediaType.AUDIO
                        }
                        AeroshiDraftScreen(
                            state = draftState,
                            activeFilter = draftFilter,
                            horizontalPad = horizontalPad,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        val labelRes = if (selectedNavTab != AeroshiNavTab.HOME) {
                            selectedNavTab.labelRes
                        } else {
                            selectedMode.labelRes
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.coming_next_fmt, stringResource(labelRes)),
                                color = AeroshiColors.TextMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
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

// =============================================================================
// TOP HEADER: Logo Bulat (Start) | Pill Video·Photo·Audio (Center) | Info & Settings (End)
// =============================================================================
@Composable
fun AeroshiTopHeader(
    selectedMode: AeroshiMode,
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
        val metrics = when {
            maxWidth >= 430.dp -> HeaderMetrics(
                sidePadding = 16.dp,
                logoSize = 40.dp,
                circleBtnSize = 40.dp,
                circleIconSize = 18.dp,
                rightGap = 7.dp,
                pillOuterPad = 3.5.dp,
                tabHPad = 11.dp,
                tabVPad = 7.dp,
                tabFontSize = 12.5.sp,
                tabIconSize = 15.dp,
                tabIconGap = 5.dp,
            )
            maxWidth >= 380.dp -> HeaderMetrics(
                sidePadding = 14.dp,
                logoSize = 38.dp,
                circleBtnSize = 38.dp,
                circleIconSize = 17.dp,
                rightGap = 6.dp,
                pillOuterPad = 3.dp,
                tabHPad = 9.5.dp,
                tabVPad = 6.5.dp,
                tabFontSize = 11.5.sp,
                tabIconSize = 14.dp,
                tabIconGap = 4.dp,
            )
            else -> HeaderMetrics(
                sidePadding = 12.dp,
                logoSize = 36.dp,
                circleBtnSize = 36.dp,
                circleIconSize = 16.dp,
                rightGap = 5.dp,
                pillOuterPad = 3.dp,
                tabHPad = 7.5.dp,
                tabVPad = 6.dp,
                tabFontSize = 11.sp,
                tabIconSize = 13.dp,
                tabIconGap = 3.dp,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.sidePadding),
        ) {
            AppLogoBadge(
                size = metrics.logoSize,
                modifier = Modifier.align(Alignment.CenterStart),
            )

            ModeSwitchPill(
                selectedMode = selectedMode,
                onModeSelect = onModeSelect,
                metrics = metrics,
                modifier = Modifier.align(Alignment.Center),
            )

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(metrics.rightGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircleIconButton(
                    icon = Lucide.Info,
                    contentDescription = stringResource(R.string.cd_info),
                    buttonSize = metrics.circleBtnSize,
                    iconSize = metrics.circleIconSize,
                    onClick = onInfoClick,
                )
                GlassCircleIconButton(
                    icon = Lucide.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    buttonSize = metrics.circleBtnSize,
                    iconSize = metrics.circleIconSize,
                    onClick = onSettingsClick,
                )
            }
        }
    }
}

@Composable
private fun AppLogoBadge(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .fauxGlassSurface(
                shape = CircleShape,
                fillBrush = AeroshiGradients.GlassLogo,
                borderColor = AeroshiColors.SlateBorderStrong,
                topRimAlpha = 0.22f,
                bottomRimAlpha = 0.08f,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Zoom tipis 1.05f + CircleShape menghilangkan sisa sudut putih dari ic_launcher_art.webp
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_art),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .graphicsLayer {
                    scaleX = 1.05f
                    scaleY = 1.05f
                },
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

    val iconSlotPx = remember(metrics, density) {
        ceil(with(density) { (metrics.tabIconSize + metrics.tabIconGap).toPx() })
    }
    val tabHPadPx = remember(metrics, density) {
        with(density) { metrics.tabHPad.toPx() }
    }
    val tabTextStyle = remember(metrics.tabFontSize) {
        TextStyle(
            fontFamily = IbmPlexSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = metrics.tabFontSize,
            lineHeight = (metrics.tabFontSize.value + 2.5f).sp,
        )
    }
    // Ukur sekali dengan SemiBold agar lebar container luar konstan & teks tidak lompat
    val baseWidthsPx = remember(metrics, textMeasurer, density, layoutDirection, modeLabels) {
        modeLabels.map { label ->
            val measured = textMeasurer.measure(
                text = label,
                style = tabTextStyle,
                maxLines = 1,
                softWrap = false,
            )
            ceil(measured.size.width.toFloat() + tabHPadPx * 2f + 2f)
        }
    }
    val totalInnerWidthPx = remember(baseWidthsPx, iconSlotPx) {
        baseWidthsPx.sum() + iconSlotPx
    }

    fun targetLeftFor(index: Int): Float {
        val before = (0 until index).sumOf { baseWidthsPx[it].toDouble() }.toFloat()
        return if (layoutDirection == LayoutDirection.Rtl) {
            totalInnerWidthPx - before - (baseWidthsPx[index] + iconSlotPx)
        } else {
            before
        }
    }

    fun targetWidthFor(index: Int): Float = baseWidthsPx[index] + iconSlotPx

    val progress = remember { Animatable(1f) }
    var activeIndex by remember { mutableIntStateOf(selectedIndex) }
    var fromWeights by remember {
        mutableStateOf(List(modes.size) { if (it == selectedIndex) 1f else 0f })
    }
    var toWeights by remember { mutableStateOf(fromWeights) }
    var fromPillLeft by remember(metrics, layoutDirection, modeLabels) {
        mutableFloatStateOf(targetLeftFor(selectedIndex))
    }
    var fromPillWidth by remember(metrics, layoutDirection, modeLabels) {
        mutableFloatStateOf(targetWidthFor(selectedIndex))
    }

    // 1 progress tunggal menggerakkan pill, lebar tab, dan ikon bersamaan (zero chase-lag)
    LaunchedEffect(selectedIndex) {
        if (selectedIndex == activeIndex && progress.value >= 1f) return@LaunchedEffect
        val p = progress.value
        val curTargetLeft = targetLeftFor(activeIndex)
        val curTargetWidth = targetWidthFor(activeIndex)

        fromWeights = List(modes.size) { i -> lerpF(fromWeights[i], toWeights[i], p) }
        toWeights = List(modes.size) { i -> if (i == selectedIndex) 1f else 0f }
        fromPillLeft = lerpF(fromPillLeft, curTargetLeft, p)
        fromPillWidth = lerpF(fromPillWidth, curTargetWidth, p)
        activeIndex = selectedIndex

        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 250,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            ),
        )
    }

    Box(
        modifier = modifier
            .fauxGlassSurface(
                shape = CircleShape,
                fillBrush = AeroshiGradients.GlassPill,
                borderColor = AeroshiColors.SlateBorder,
                topRimAlpha = 0.24f,
                bottomRimAlpha = 0.12f,
            )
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
                        startY = 0f,
                        endY = h,
                    )
                    val rimBrush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.26f),
                        0.26f to Color.Transparent,
                        0.74f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = 0.10f),
                        startY = rimInset,
                        endY = (h - rimInset).coerceAtLeast(rimInset),
                    )

                    onDrawBehind {
                        val p = progress.value
                        val drawLeft = lerpF(fromPillLeft, targetLeftFor(activeIndex), p)
                        val drawWidth = lerpF(fromPillWidth, targetWidthFor(activeIndex), p)
                        if (drawWidth <= 0f || h <= 0f) return@onDrawBehind

                        drawRoundRect(
                            brush = fillBrush,
                            topLeft = Offset(drawLeft, 0f),
                            size = Size(drawWidth, h),
                            cornerRadius = radius,
                        )

                        val rimW = (drawWidth - rimInset * 2f).coerceAtLeast(0f)
                        val rimH = (h - rimInset * 2f).coerceAtLeast(0f)
                        if (rimW > 0f && rimH > 0f) {
                            drawRoundRect(
                                brush = rimBrush,
                                topLeft = Offset(drawLeft + rimInset, rimInset),
                                size = Size(rimW, rimH),
                                cornerRadius = CornerRadius(rimH / 2f, rimH / 2f),
                                style = Stroke(width = rimPx),
                            )
                        }

                        val bW = (drawWidth - borderPx).coerceAtLeast(0f)
                        val bH = (h - borderPx).coerceAtLeast(0f)
                        if (bW > 0f && bH > 0f) {
                            drawRoundRect(
                                color = AeroshiColors.SlateBorderStrong,
                                topLeft = Offset(drawLeft + borderInset, borderInset),
                                size = Size(bW, bH),
                                cornerRadius = CornerRadius(bH / 2f, bH / 2f),
                                style = Stroke(width = borderPx),
                            )
                        }
                    }
                },
        ) {
            val pNow = progress.value
            val reveals = List(modes.size) { i -> lerpF(fromWeights[i], toWeights[i], pNow) }
            // Pembulatan kumulatif supaya jumlah lebar 3 tab selalu pas dengan totalInnerWidthPx
            val totalInt = totalInnerWidthPx.roundToInt()
            var acc = 0f
            val tabWidthsPx = IntArray(modes.size)
            var prevEdge = 0
            for (i in modes.indices) {
                acc += baseWidthsPx[i] + iconSlotPx * reveals[i]
                val nextEdge = if (i == modes.lastIndex) totalInt else acc.roundToInt()
                tabWidthsPx[i] = (nextEdge - prevEdge).coerceAtLeast(0)
                prevEdge = nextEdge
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                modes.forEachIndexed { index, mode ->
                    ModeTabItem(
                        mode = mode,
                        label = modeLabels[index],
                        selected = index == selectedIndex,
                        reveal = reveals[index],
                        tabWidthPx = tabWidthsPx[index],
                        baseWidthPx = baseWidthsPx[index].roundToInt(),
                        metrics = metrics,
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

    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "modeTabScale",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> AeroshiColors.TextActiveTab
            pressed -> AeroshiColors.TextPrimary
            else -> AeroshiColors.TextMuted
        },
        animationSpec = tween(durationMillis = 160),
        label = "modeTabColor",
    )
    val pressedBorderColor by animateColorAsState(
        targetValue = if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "modeTabBorder",
    )

    val iconSlotPx = (tabWidthPx - baseWidthPx).coerceAtLeast(0)

    Row(
        modifier = Modifier
            .width(with(density) { tabWidthPx.toDp() })
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .border(width = 1.dp, color = pressedBorderColor, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = metrics.tabHPad, vertical = metrics.tabVPad),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reveal > 0.01f && iconSlotPx > 0) {
            Box(
                modifier = Modifier
                    .width(with(density) { iconSlotPx.toDp() })
                    .clipToBounds(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = mode.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .requiredSize(metrics.tabIconSize)
                        .graphicsLayer {
                            alpha = reveal
                            val iconScale = 0.8f + 0.2f * reveal
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = metrics.tabFontSize,
            lineHeight = (metrics.tabFontSize.value + 2.5f).sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun lerpF(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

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

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "circleBtnScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) AeroshiColors.Slate4 else AeroshiColors.CircleIdleBorder,
        animationSpec = tween(durationMillis = 120),
        label = "circleBtnBorder",
    )
    val iconColor by animateColorAsState(
        targetValue = if (pressed) AeroshiColors.TextPrimary else AeroshiColors.TextMuted,
        animationSpec = tween(durationMillis = 120),
        label = "circleBtnIcon",
    )

    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .fauxGlassSurface(
                shape = CircleShape,
                fillBrush = AeroshiGradients.GlassCircle,
                borderColor = borderColor,
                topRimAlpha = 0.20f,
                bottomRimAlpha = 0.06f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

// =============================================================================
// FLOATING BOTTOM NAVBAR: Gradasi OLED Fade + Pill 4 Tab
// =============================================================================
@Composable
fun AeroshiBottomNav(
    selectedTab: AeroshiNavTab,
    onTabSelect: (AeroshiNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabCount = AeroshiNavTab.entries.size
    val selectedIndex = AeroshiNavTab.entries.indexOf(selectedTab).coerceAtLeast(0)
    var rowHeightPx by remember { mutableIntStateOf(0) }

    val animatedIndex = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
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
                .fauxGlassSurface(
                    shape = CircleShape,
                    fillBrush = AeroshiGradients.GlassPill,
                    borderColor = AeroshiColors.SlateBorder,
                    topRimAlpha = 0.24f,
                    bottomRimAlpha = 0.12f,
                )
                .padding(4.dp),
        ) {
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val slotWidth = maxWidth / tabCount

            if (rowHeightPx > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(
                            width = slotWidth,
                            height = with(density) { rowHeightPx.toDp() },
                        )
                        .graphicsLayer {
                            val dir = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                            translationX = dir * animatedIndex.value * slotWidth.toPx()
                        }
                        .fauxGlassSurface(
                            shape = CircleShape,
                            fillBrush = AeroshiGradients.NavTabActive,
                            borderColor = AeroshiColors.SlateBorderStrong,
                            topRimAlpha = 0.26f,
                            bottomRimAlpha = 0.10f,
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onPlaced { rowHeightPx = it.size.height },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AeroshiNavTab.entries.forEach { tab ->
                    BottomNavItem(
                        tab = tab,
                        selected = tab == selectedTab,
                        onClick = { onTabSelect(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: AeroshiNavTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "navItemScale",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> AeroshiColors.TextActiveTab
            pressed -> AeroshiColors.TextPrimary
            else -> AeroshiColors.TextMuted
        },
        animationSpec = tween(durationMillis = 150),
        label = "navItemColor",
    )
    val pressedBorderColor by animateColorAsState(
        targetValue = if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "navItemBorder",
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .border(width = 1.dp, color = pressedBorderColor, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = stringResource(tab.labelRes),
            color = contentColor,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
