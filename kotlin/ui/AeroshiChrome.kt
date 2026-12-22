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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.scott.aeroshi.R

enum class AeroshiMode(val label: String, val icon: ImageVector) {
    VIDEO("Video", AeroshiIcons.Clapperboard),
    PHOTO("Photo", AeroshiIcons.Image),
    AUDIO("Audio", AeroshiIcons.Music),
}

enum class AeroshiNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", AeroshiIcons.Home),
    DRAFT("Draft", AeroshiIcons.Archive),
    SUPPORT("Support", AeroshiIcons.Heart),
    GUIDE("Guide", AeroshiIcons.BookOpen),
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AeroshiColors.Oled),
    ) {
        // Area konten sengaja dibiarkan kosong dulu pada tahap shell navigasi.

        AeroshiTopHeader(
            selectedMode = selectedMode,
            onModeSelect = { selectedMode = it },
            onInfoClick = onInfoClick,
            onSettingsClick = onSettingsClick,
            modifier = Modifier.align(Alignment.TopCenter),
        )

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
                    icon = AeroshiIcons.Info,
                    contentDescription = "Info",
                    buttonSize = metrics.circleBtnSize,
                    iconSize = metrics.circleIconSize,
                    onClick = onInfoClick,
                )
                GlassCircleIconButton(
                    icon = AeroshiIcons.Settings,
                    contentDescription = "Settings",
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
            contentDescription = "Aeroshi",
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
    val tabBounds = remember { mutableStateMapOf<AeroshiMode, Pair<Float, Float>>() }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    val pillLeft = remember { Animatable(0f) }
    val pillWidth = remember { Animatable(0f) }
    var isInitialized by remember { mutableStateOf(false) }

    val selectedBounds = tabBounds[selectedMode]
    LaunchedEffect(selectedMode, selectedBounds) {
        val (left, width) = selectedBounds ?: return@LaunchedEffect
        if (!isInitialized) {
            pillLeft.snapTo(left)
            pillWidth.snapTo(width)
            isInitialized = true
        } else {
            val slideSpec = spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            )
            launch { pillLeft.animateTo(left, slideSpec) }
            launch { pillWidth.animateTo(width, slideSpec) }
        }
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
        if (isInitialized && rowHeightPx > 0) {
            Box(
                modifier = Modifier
                    .align(AbsoluteAlignment.CenterLeft)
                    .graphicsLayer {
                        translationX = pillLeft.value
                    }
                    .layout { measurable, _ ->
                        val w = pillWidth.value.roundToInt().coerceAtLeast(0)
                        val h = rowHeightPx.coerceAtLeast(0)
                        val placeable = measurable.measure(
                            Constraints.fixed(width = w, height = h),
                        )
                        layout(width = w, height = h) {
                            placeable.place(0, 0)
                        }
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
            modifier = Modifier.onPlaced { rowHeightPx = it.size.height },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AeroshiMode.entries.forEach { mode ->
                ModeTabItem(
                    mode = mode,
                    selected = mode == selectedMode,
                    metrics = metrics,
                    onBoundsChange = { left, width ->
                        val current = tabBounds[mode]
                        if (
                            current == null ||
                            abs(current.first - left) > 0.5f ||
                            abs(current.second - width) > 0.5f
                        ) {
                            tabBounds[mode] = left to width
                        }
                    },
                    onClick = { onModeSelect(mode) },
                )
            }
        }
    }
}

@Composable
private fun ModeTabItem(
    mode: AeroshiMode,
    selected: Boolean,
    metrics: HeaderMetrics,
    onBoundsChange: (left: Float, width: Float) -> Unit,
    onClick: () -> Unit,
) {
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
        animationSpec = tween(durationMillis = 150),
        label = "modeTabColor",
    )
    val pressedBorderColor by animateColorAsState(
        targetValue = if (pressed && !selected) AeroshiColors.SlateBorder else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "modeTabBorder",
    )

    Row(
        modifier = Modifier
            .onPlaced { coords ->
                onBoundsChange(coords.positionInParent().x, coords.size.width.toFloat())
            }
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(durationMillis = 170, easing = FastOutSlowInEasing)) +
                expandHorizontally(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Start,
                ),
            exit = fadeOut(tween(durationMillis = 110)) +
                shrinkHorizontally(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Start,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = mode.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(metrics.tabIconSize),
                )
                Spacer(modifier = Modifier.width(metrics.tabIconGap))
            }
        }
        Text(
            text = mode.label,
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
            text = tab.label,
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
