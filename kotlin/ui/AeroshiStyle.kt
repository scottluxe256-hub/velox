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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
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

// =============================================================================
// 4. IKON LUCIDE MURNI KOTLIN (0 file XML tambahan)
// =============================================================================
object AeroshiIcons {
    val Clapperboard: ImageVector by lazy {
        lucideIcon(
            name = "Clapperboard",
            "M 20.2 6 L 3 11 L 2.1 8.6 C 1.8 7.5 2.4 6.4 3.4 6.1 L 16.9 2.1 C 18 1.8 19.1 2.4 19.4 3.4 Z",
            "M 6.2 5.3 L 9.3 9.2",
            "M 12.4 3.4 L 15.5 7.4",
            "M 3 11 H 21 V 19 A 2 2 0 0 1 19 21 H 5 A 2 2 0 0 1 3 19 Z",
        )
    }

    val Image: ImageVector by lazy {
        lucideIcon(
            name = "Image",
            "M 5 3 H 19 A 2 2 0 0 1 21 5 V 19 A 2 2 0 0 1 19 21 H 5 A 2 2 0 0 1 3 19 V 5 A 2 2 0 0 1 5 3 Z",
            "M 11 9 A 2 2 0 1 1 7 9 A 2 2 0 1 1 11 9 Z",
            "M 21 15 L 17.914 11.914 A 2 2 0 0 0 15.086 11.914 L 6 21",
        )
    }

    val Music: ImageVector by lazy {
        lucideIcon(
            name = "Music",
            "M 9 18 V 5 L 21 3 V 16",
            "M 9 18 A 3 3 0 1 1 3 18 A 3 3 0 1 1 9 18 Z",
            "M 21 16 A 3 3 0 1 1 15 16 A 3 3 0 1 1 21 16 Z",
        )
    }

    val Info: ImageVector by lazy {
        lucideIcon(
            name = "Info",
            "M 22 12 A 10 10 0 1 1 2 12 A 10 10 0 1 1 22 12 Z",
            "M 12 16 V 12",
            "M 12 8 H 12.01",
        )
    }

    val Settings: ImageVector by lazy {
        lucideIcon(
            name = "Settings",
            "M 12.22 2 h -0.44 a 2 2 0 0 0 -2 2 v 0.18 a 2 2 0 0 1 -1 1.73 l -0.43 0.25 a 2 2 0 0 1 -2 0 l -0.15 -0.08 a 2 2 0 0 0 -2.73 0.73 l -0.22 0.38 a 2 2 0 0 0 0.73 2.73 l 0.15 0.1 a 2 2 0 0 1 1 1.72 v 0.51 a 2 2 0 0 1 -1 1.74 l -0.15 0.09 a 2 2 0 0 0 -0.73 2.73 l 0.22 0.38 a 2 2 0 0 0 2.73 0.73 l 0.15 -0.08 a 2 2 0 0 1 2 0 l 0.43 0.25 a 2 2 0 0 1 1 1.73 V 20 a 2 2 0 0 0 2 2 h 0.44 a 2 2 0 0 0 2 -2 v -0.18 a 2 2 0 0 1 1 -1.73 l 0.43 -0.25 a 2 2 0 0 1 2 0 l 0.15 0.08 a 2 2 0 0 0 2.73 -0.73 l 0.22 -0.39 a 2 2 0 0 0 -0.73 -2.73 l -0.15 -0.08 a 2 2 0 0 1 -1 -1.74 v -0.5 a 2 2 0 0 1 1 -1.74 l 0.15 -0.09 a 2 2 0 0 0 0.73 -2.73 l -0.22 -0.38 a 2 2 0 0 0 -2.73 -0.73 l -0.15 0.08 a 2 2 0 0 1 -2 0 l -0.43 -0.25 a 2 2 0 0 1 -1 -1.73 V 4 a 2 2 0 0 0 -2 -2 z",
            "M 15 12 A 3 3 0 1 1 9 12 A 3 3 0 1 1 15 12 Z",
        )
    }

    val Home: ImageVector by lazy {
        lucideIcon(
            name = "Home",
            "M 15 21 v -8 a 1 1 0 0 0 -1 -1 h -4 a 1 1 0 0 0 -1 1 v 8",
            "M 3 10 a 2 2 0 0 1 0.709 -1.528 l 7 -5.999 a 2 2 0 0 1 2.582 0 l 7 5.999 A 2 2 0 0 1 21 10 v 9 a 2 2 0 0 1 -2 2 H 5 a 2 2 0 0 1 -2 -2 z",
        )
    }

    val Archive: ImageVector by lazy {
        lucideIcon(
            name = "Archive",
            "M 3 3 H 21 A 1 1 0 0 1 22 4 V 7 A 1 1 0 0 1 21 8 H 3 A 1 1 0 0 1 2 7 V 4 A 1 1 0 0 1 3 3 Z",
            "M 4 8 v 11 a 2 2 0 0 0 2 2 h 12 a 2 2 0 0 0 2 -2 V 8",
            "M 10 12 h 4",
        )
    }

    val Heart: ImageVector by lazy {
        lucideIcon(
            name = "Heart",
            "M 19 14 c 1.49 -1.46 3 -3.21 3 -5.5 A 5.5 5.5 0 0 0 16.5 3 c -1.76 0 -3 0.5 -4.5 2 c -1.5 -1.5 -2.74 -2 -4.5 -2 A 5.5 5.5 0 0 0 2 8.5 c 0 2.3 1.5 4.05 3 5.5 l 7 7 Z",
        )
    }

    val BookOpen: ImageVector by lazy {
        lucideIcon(
            name = "BookOpen",
            "M 12 7 v 14",
            "M 3 18 a 1 1 0 0 1 -1 -1 V 4 a 1 1 0 0 1 1 -1 h 5 a 4 4 0 0 1 4 4 a 4 4 0 0 1 4 -4 h 5 a 1 1 0 0 1 1 1 v 13 a 1 1 0 0 1 -1 1 h -6 a 3 3 0 0 0 -3 3 a 3 3 0 0 0 -3 -3 z",
        )
    }

    private fun lucideIcon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { d ->
                addPath(
                    pathData = PathParser().parsePathString(d).toNodes(),
                    fill = null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.9f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
