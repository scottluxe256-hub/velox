package com.scott.aeroshi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scott.aeroshi.R

object AeroshiColors {
    val Oled = Color(0xFF000000)
    val Surface = Color(0xFF0A0B0F)
    val SurfaceActive = Color(0xFF121319)
    val SurfaceCtrl = Color(0xFF161820)
    val PreviewBg = Color(0xFF050608)
    val PreviewBar = Color(0xFF0B0D12)
    val DialogBg = Color(0xFF0E1117)
    val BtnBase = Color(0xFF141822)
    val Hairline = Color.White.copy(0.08f)

    val Slate1 = Color(0xFF434659)
    val Slate2 = Color(0xFF4F546D)
    val Slate3 = Color(0xFF59607E)
    val Slate4 = Color(0xFF646B8E)

    val SlateBorder = Slate4.copy(0.42f)
    val SlateBorderStrong = Slate4.copy(0.78f)
    val SlateBorderPressed = Color(0xFF7C84AA)
    val SpeedBarActive = Color(0xFFA5ACC7)
    val Divider = SlateBorder.copy(0.45f)

    val TextPrimary = Color(0xFFF2F3F7)
    val TextActiveTab = Color(0xFFF4F5FA)
    val TextBadgeActive = Color(0xFFEEF0F6)
    val SliderThumb = Color(0xFFECEEF5)
    val TextMuted = Color(0xFF9BA1B4)
    val CircleIdleBorder = Color.White.copy(0.12f)

    val Danger = Color(0xFFE06C75)
    val Success = Color(0xFF2ED8A3)
    val Warning = Color(0xFFE5A93C)
    val WarningText = Color(0xFFF3CF88)
    val WarningBg = Color(0xFF332612).copy(0.52f)
}

object AeroshiGradients {
    val GlassCard = Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.12f), 0.55f to AeroshiColors.Slate1.copy(0.22f), 1f to AeroshiColors.Slate1.copy(0.30f))
    val GlassCardStrong = Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.14f), 0.55f to AeroshiColors.Slate1.copy(0.24f), 1f to AeroshiColors.Slate1.copy(0.34f))
    val GlassPill = Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.16f), 0.20f to Color(0xFF181A22).copy(0.90f), 0.56f to Color(0xFF0B0C10).copy(0.95f), 1f to Color(0xFF1C1E28).copy(0.92f))
    val GlassCircle = Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.14f), 0.38f to Color(0xFF14161D).copy(0.92f), 1f to Color(0xFF0B0C10).copy(0.96f))
    val GlassLogo = Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.20f), 0.48f to Color(0xFF14161E).copy(0.95f), 1f to Color(0xFF0C0D12).copy(0.98f))
    val NavTabActive = Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.26f), 0.55f to AeroshiColors.Slate1.copy(0.14f), 1f to AeroshiColors.Slate3.copy(0.18f))
    val SegmentedTrack = Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.14f), 1f to AeroshiColors.Slate1.copy(0.28f))
    val SegmentedThumb = Brush.verticalGradient(0f to Color.White.copy(0.13f), 1f to Color.White.copy(0.045f))
    val PopupCard = Brush.verticalGradient(0f to Color(0xFF1B202B).copy(0.96f), 0.28f to Color(0xFF11141C).copy(0.97f), 1f to Color(0xFF0A0C11).copy(0.98f))
    val BottomNavFade = Brush.verticalGradient(0f to Color.Transparent, 0.28f to Color.Black.copy(0.48f), 0.62f to Color.Black.copy(0.92f), 1f to Color.Black)
}

fun horizontalPadFor(width: Dp): Dp = when {
    width >= 430.dp -> 16.dp
    width >= 380.dp -> 14.dp
    else -> 12.dp
}

fun Modifier.fauxGlassSurface(
    shape: Shape, fillBrush: Brush, borderColor: Color,
    topRimAlpha: Float = 0.24f, bottomRimAlpha: Float = 0.12f,
): Modifier = this.clip(shape).background(fillBrush, shape).drawWithCache {
    val rimWidth = 0.85.dp.toPx()
    val inset = 1.dp.toPx()
    val innerW = (size.width - inset * 2f).coerceAtLeast(0f)
    val innerH = (size.height - inset * 2f).coerceAtLeast(0f)
    val outline = if ((topRimAlpha > 0f || bottomRimAlpha > 0f) && innerW > 0f && innerH > 0f) {
        shape.createOutline(Size(innerW, innerH), layoutDirection, this)
    } else null
    val rimBrush = Brush.verticalGradient(0f to Color.White.copy(topRimAlpha), 0.26f to Color.Transparent, 0.74f to Color.Transparent, 1f to Color.White.copy(bottomRimAlpha))
    onDrawWithContent {
        if (outline != null) translate(inset, inset) { drawOutline(outline, rimBrush, style = Stroke(rimWidth)) }
        drawContent()
    }
}.border(1.dp, borderColor, shape)

val IbmPlexSans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_bold, FontWeight.Bold),
)

private val CleanPlatform = PlatformTextStyle(includeFontPadding = false)
private fun baseStyle(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = IbmPlexSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    platformStyle = CleanPlatform,
)

val AeroshiTypography = Typography(
    displayLarge = baseStyle(57, 64, FontWeight.Normal),
    displayMedium = baseStyle(45, 52, FontWeight.Normal),
    displaySmall = baseStyle(36, 44, FontWeight.Normal),
    headlineLarge = baseStyle(32, 40, FontWeight.SemiBold),
    headlineMedium = baseStyle(28, 36, FontWeight.SemiBold),
    headlineSmall = baseStyle(24, 32, FontWeight.SemiBold),
    titleLarge = baseStyle(22, 28, FontWeight.SemiBold),
    titleMedium = baseStyle(15, 20, FontWeight.SemiBold),
    titleSmall = baseStyle(14, 20, FontWeight.Medium),
    bodyLarge = baseStyle(16, 24, FontWeight.Normal),
    bodyMedium = baseStyle(13, 18, FontWeight.Normal),
    bodySmall = baseStyle(12, 16, FontWeight.Normal),
    labelLarge = baseStyle(12, 15, FontWeight.SemiBold),
    labelMedium = baseStyle(11.5f.toInt(), 14, FontWeight.Medium).copy(fontSize = 11.5.sp),
    labelSmall = baseStyle(10.5f.toInt(), 13, FontWeight.Medium).copy(fontSize = 10.5.sp),
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

private val AeroshiColorScheme = darkColorScheme(
    primary = AeroshiColors.Slate4, onPrimary = AeroshiColors.TextPrimary,
    secondary = AeroshiColors.Slate2, onSecondary = AeroshiColors.TextPrimary,
    background = AeroshiColors.Oled, onBackground = AeroshiColors.TextPrimary,
    surface = AeroshiColors.Surface, onSurface = AeroshiColors.TextPrimary,
    surfaceVariant = AeroshiColors.SurfaceCtrl, onSurfaceVariant = AeroshiColors.TextMuted,
    outline = AeroshiColors.SlateBorder,
)

@Composable
fun AeroshiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AeroshiColorScheme, typography = AeroshiTypography, content = content)
}
