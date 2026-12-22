package com.scott.aeroshi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scott.aeroshi.R

// =============================================================================
// 1. TOKEN WARNA — Pure OLED Black + Cool Slate Gray (tanpa biru #0000F1)
// =============================================================================
object AeroshiColors {
    val Oled = Color(0xFF000000)
    val Surface = Color(0xFF0A0B0F)
    val SurfaceActive = Color(0xFF121319)
    val SurfaceCtrl = Color(0xFF161820)
    val Hairline = Color.White.copy(alpha = 0.08f)

    // Palet Cool Slate Gray
    val Slate1 = Color(0xFF434659) // paling gelap
    val Slate2 = Color(0xFF4F546D) // sedang gelap
    val Slate3 = Color(0xFF59607E) // sedang terang
    val Slate4 = Color(0xFF646B8E) // paling terang

    val SlateBorder = Slate4.copy(alpha = 0.42f)
    val SlateBorderStrong = Slate4.copy(alpha = 0.78f)
    val SlateBorderPressed = Color(0xFF7C84AA)
    val SpeedBarActive = Color(0xFFA5ACC7)

    val TextPrimary = Color(0xFFF2F3F7)
    val TextActiveTab = Color(0xFFF4F5FA)
    val TextBadgeActive = Color(0xFFEEF0F6)
    val SliderThumb = Color(0xFFECEEF5)
    val TextMuted = Color(0xFF9BA1B4)

    val CircleIdleBorder = Color.White.copy(alpha = 0.12f)
}

// =============================================================================
// 2. GRADIEN FAUX-GLASS (0% blur, 0% neon glow)
// =============================================================================
object AeroshiGradients {
    val GlassPill = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.16f),
        0.20f to Color(0xFF181A22).copy(alpha = 0.90f),
        0.56f to Color(0xFF0B0C10).copy(alpha = 0.95f),
        1.00f to Color(0xFF1C1E28).copy(alpha = 0.92f),
    )

    val GlassCircle = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.14f),
        0.38f to Color(0xFF14161D).copy(alpha = 0.92f),
        1.00f to Color(0xFF0B0C10).copy(alpha = 0.96f),
    )

    val GlassLogo = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.20f),
        0.48f to Color(0xFF14161E).copy(alpha = 0.95f),
        1.00f to Color(0xFF0C0D12).copy(alpha = 0.98f),
    )

    val NavTabActive = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.26f),
        0.55f to AeroshiColors.Slate1.copy(alpha = 0.14f),
        1.00f to AeroshiColors.Slate3.copy(alpha = 0.18f),
    )

    val CompressGlass = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.24f),
        0.30f to Color(0xFF202330).copy(alpha = 0.95f),
        1.00f to Color(0xFF101219).copy(alpha = 0.98f),
    )

    val PresetCardActive = Brush.verticalGradient(
        0.00f to AeroshiColors.Slate4.copy(alpha = 0.18f),
        0.26f to Color(0xFF181A23).copy(alpha = 0.94f),
        0.68f to Color(0xFF0C0D12).copy(alpha = 0.97f),
        1.00f to Color(0xFF161821).copy(alpha = 0.96f),
    )

    // Gradasi OLED hitam di belakang floating bottom navbar (atas transparan -> bawah pekat)
    val BottomNavFade = Brush.verticalGradient(
        0.00f to Color.Transparent,
        0.28f to Color.Black.copy(alpha = 0.48f),
        0.62f to Color.Black.copy(alpha = 0.92f),
        1.00f to Color.Black,
    )
}

/**
 * Modifier faux-glass 0% blur yang ramah GPU/RAM:
 * fill gradien vertikal + inner specular rim atas/bawah via drawWithCache + border tipis 1dp.
 * Rim digambar sebelum konten supaya tidak pernah menimpa ikon/teks.
 */
fun Modifier.fauxGlassSurface(
    shape: Shape,
    fillBrush: Brush,
    borderColor: Color,
    topRimAlpha: Float = 0.24f,
    bottomRimAlpha: Float = 0.12f,
): Modifier = this
    .clip(shape)
    .background(brush = fillBrush, shape = shape)
    .drawWithCache {
        val rimWidth = 0.85.dp.toPx()
        val inset = 1.dp.toPx()
        val innerW = (size.width - inset * 2f).coerceAtLeast(0f)
        val innerH = (size.height - inset * 2f).coerceAtLeast(0f)
        val showRim = (topRimAlpha > 0f || bottomRimAlpha > 0f) && innerW > 0f && innerH > 0f
        val innerOutline = if (showRim) {
            shape.createOutline(Size(innerW, innerH), layoutDirection, this)
        } else {
            null
        }
        val rimBrush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = topRimAlpha),
            0.26f to Color.Transparent,
            0.74f to Color.Transparent,
            1.00f to Color.White.copy(alpha = bottomRimAlpha),
        )
        onDrawWithContent {
            if (innerOutline != null) {
                translate(left = inset, top = inset) {
                    drawOutline(
                        outline = innerOutline,
                        brush = rimBrush,
                        style = Stroke(width = rimWidth),
                    )
                }
            }
            drawContent()
        }
    }
    .border(width = 1.dp, color = borderColor, shape = shape)

// =============================================================================
// 3. TIPOGRAFI — IBM Plex Sans Lokal + Helper Tabular Numbers (tnum)
// =============================================================================
val IbmPlexSans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_bold, FontWeight.Bold),
)

private val CleanPlatformStyle = PlatformTextStyle(includeFontPadding = false)

val AeroshiTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = IbmPlexSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        platformStyle = CleanPlatformStyle,
    ),
    bodyMedium = TextStyle(
        fontFamily = IbmPlexSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        platformStyle = CleanPlatformStyle,
    ),
    labelLarge = TextStyle(
        fontFamily = IbmPlexSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        platformStyle = CleanPlatformStyle,
    ),
    labelMedium = TextStyle(
        fontFamily = IbmPlexSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        platformStyle = CleanPlatformStyle,
    ),
    labelSmall = TextStyle(
        fontFamily = IbmPlexSans,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        platformStyle = CleanPlatformStyle,
    ),
)

/** Gunakan untuk angka CRF, bitrate, resolusi, fps, dan counter agar lebarnya tetap rata. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

private val AeroshiColorScheme = darkColorScheme(
    primary = AeroshiColors.Slate4,
    onPrimary = AeroshiColors.TextPrimary,
    secondary = AeroshiColors.Slate2,
    onSecondary = AeroshiColors.TextPrimary,
    background = AeroshiColors.Oled,
    onBackground = AeroshiColors.TextPrimary,
    surface = AeroshiColors.Surface,
    onSurface = AeroshiColors.TextPrimary,
    surfaceVariant = AeroshiColors.SurfaceCtrl,
    onSurfaceVariant = AeroshiColors.TextMuted,
    outline = AeroshiColors.SlateBorder,
)

@Composable
fun AeroshiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AeroshiColorScheme,
        typography = AeroshiTypography,
        content = content,
    )
}