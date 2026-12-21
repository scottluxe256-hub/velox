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
            .padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 8.dp),
    ) {
        // Jaga jarak aman pill tengah pada layar kecil (~360dp) supaya tidak menyentuh tombol kanan
        val isCompact = maxWidth < 360.dp

        AppLogoBadge(
            modifier = Modifier.align(Alignment.CenterStart),
        )

        ModeSwitchPill(
            selectedMode = selectedMode,
            onModeSelect = onModeSelect,
            isCompact = isCompact,
            modifier = Modifier.align(Alignment.Center),
        )

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassCircleIconButton(
                icon = AeroshiIcons.Info,
                contentDescription = "Info",
                onClick = onInfoClick,
            )
            GlassCircleIconButton(
                icon = AeroshiIcons.Settings,
                contentDescription = "Settings",
                onClick = onSettingsClick,
            )
        }
    }
}

@Composable
private fun AppLogoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(36.dp)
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
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fauxGlassSurface(
                shape = CircleShape,
                fillBrush = AeroshiGradients.GlassPill,
                borderColor = AeroshiColors.SlateBorder,
                topRimAlpha = 0.24f,
                bottomRimAlpha = 0.12f,
            )
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AeroshiMode.entries.forEach { mode ->
            ModeTabItem(
                mode = mode,
                selected = mode == selectedMode,
                isCompact = isCompact,
                onClick = { onModeSelect(mode) },
            )
        }
    }
}

@Composable
private fun ModeTabItem(
    mode: AeroshiMode,
    selected: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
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
        animationSpec = tween(durationMillis = 120),
        label = "modeTabColor",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> AeroshiColors.SlateBorderStrong
            pressed -> AeroshiColors.SlateBorder
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "modeTabBorder",
    )

    val horizontalPad: Dp = if (isCompact) 8.dp else 10.dp
    val fontSize: TextUnit = if (isCompact) 11.sp else 11.5.sp
    val iconSize: Dp = if (isCompact) 13.dp else 13.5.dp

    val containerModifier = if (selected) {
        Modifier.fauxGlassSurface(
            shape = CircleShape,
            fillBrush = AeroshiGradients.NavTabActive,
            borderColor = borderColor,
            topRimAlpha = 0.26f,
            bottomRimAlpha = 0.10f,
        )
    } else {
        Modifier
            .clip(CircleShape)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
    }

    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(containerModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPad, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = mode.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(iconSize),
            )
        }
        Text(
            text = mode.label,
            color = contentColor,
            fontSize = fontSize,
            lineHeight = 14.sp,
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
            .size(36.dp)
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
            modifier = Modifier.size(16.dp),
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AeroshiGradients.BottomNavFade)
            .navigationBarsPadding()
            .padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 12.dp),
    ) {
        Row(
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

@Composable
private fun BottomNavItem(
    tab: AeroshiNavTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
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
        animationSpec = tween(durationMillis = 120),
        label = "navItemColor",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> AeroshiColors.SlateBorderStrong
            pressed -> AeroshiColors.SlateBorder
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "navItemBorder",
    )

    val containerModifier = if (selected) {
        Modifier.fauxGlassSurface(
            shape = CircleShape,
            fillBrush = AeroshiGradients.NavTabActive,
            borderColor = borderColor,
            topRimAlpha = 0.26f,
            bottomRimAlpha = 0.10f,
        )
    } else {
        Modifier
            .clip(CircleShape)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(containerModifier)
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
