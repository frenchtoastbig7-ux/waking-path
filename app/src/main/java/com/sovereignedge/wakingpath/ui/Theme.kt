package com.sovereignedge.wakingpath.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The look is the laptop the sequel hands you, in the spirit of the game's fake operating system: a crimson wallpaper
// with slow waves behind the network, dark-red glassy windows with rounded corners, a taskbar that floats above the
// bottom edge, green for addresses and what you have found, teal for "you are here" and bright red for warnings. None
// of it is the game's artwork, logo, icons or wallpaper; every colour and shape here is drawn for this app. The
// "sunset" names are shared with the other guides' code, so they keep their old wording.
val SunsetOrange = Color(0xFF8CF2A0)   // light green
val SunsetPink = Color(0xFF4FD077)     // green
val SunsetViolet = Color(0xFF2A7A45)   // dark green
val SunsetTeal = Color(0xFFC4A9AB)     // rose-grey

/** Green, light to dark, left to right: progress bars. */
fun sunsetBrush(): Brush = Brush.horizontalGradient(listOf(Color(0xFFB8FFC6), SunsetOrange, SunsetPink))

/** The thin line windows are framed with. */
val FrameLine = Color(0xFF4A1A1E)

/** The parts of the desktop that are not Material roles. */
object Desktop {
    /** A window's body. Opaque, so links on the network never show through a box. */
    val Window = Color(0xFF14060A)
    val WindowLit = Color(0xFF2A0C12)
    val TitleBar = Color(0xFF22080C)
    val Taskbar = Color(0xFF16060A)
    /** The colour of "you are here": the prompt in the header and the next step on the network. */
    val Prompt = Color(0xFF4FD8CC)
    val WindowEdge = Color(0x59FF8A8A)
    val Ink = Color(0xFFF3E9EA)
    val InkDim = Color(0xFFCDB4B7)
}

/** The wallpaper behind the network: crimson, with a few slow waves across it, dark or light. */
@Composable
fun Wallpaper(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Canvas(modifier) {
        val sweep = if (dark) listOf(Color(0xFF4A0408), Color(0xFFA30F18), Color(0xFFC7181F), Color(0xFF6B070D))
        else listOf(Color(0xFFF0B3B5), Color(0xFFF7D0D0), Color(0xFFFBE3E2), Color(0xFFF2BDBE))
        drawRect(Brush.linearGradient(sweep, start = Offset(0f, 0f), end = Offset(size.width, size.height)))
        // Waves: broad ribbons that cross the screen on a slant, alternately a little darker and a little lighter.
        val w = size.width
        val h = size.height
        for (i in 0 until 5) {
            val y = h * (0.12f + i * 0.2f)
            val band = h * 0.11f
            val ribbon = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.1f, y)
                cubicTo(w * 0.25f, y - band * 1.6f, w * 0.6f, y + band * 2.2f, w * 1.1f, y - band * 0.4f)
                lineTo(w * 1.1f, y - band * 0.4f + band)
                cubicTo(w * 0.6f, y + band * 3.0f, w * 0.25f, y - band * 0.7f, -w * 0.1f, y + band * 0.9f)
                close()
            }
            val tint = if (i % 2 == 0) Color.Black.copy(alpha = if (dark) 0.11f else 0.04f) else Color.White.copy(alpha = if (dark) 0.05f else 0.22f)
            drawPath(ribbon, tint)
        }
    }
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5BE584),
    onPrimary = Color(0xFF00210C),
    primaryContainer = Color(0xFF12381F),
    onPrimaryContainer = Color(0xFFB6F7C6),
    secondary = Color(0xFFD3B6B9),
    onSecondary = Color(0xFF200A0D),
    secondaryContainer = Color(0xFF4A1218),
    onSecondaryContainer = Color(0xFFFBE4E5),
    tertiary = Desktop.Prompt,
    onTertiary = Color(0xFF00201D),
    error = Color(0xFFFF6B5E),
    errorContainer = Color(0xFF5A1410),
    onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF100407),
    onBackground = Desktop.Ink,
    surface = Color(0xFF100407),
    onSurface = Desktop.Ink,
    surfaceVariant = Color(0xFF2A1014),
    onSurfaceVariant = Color(0xFFBDA4A7),
    surfaceContainerLowest = Color(0xFF0A0204),
    surfaceContainerLow = Color(0xFF18070B),
    surfaceContainer = Color(0xFF1D090E),
    surfaceContainerHigh = Color(0xFF260D12),
    surfaceContainerHighest = Color(0xFF301217),
    outline = Color(0xFF7A4348),
    outlineVariant = FrameLine,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF16733A),
    secondary = Color(0xFF6B4B4E),
    secondaryContainer = Color(0xFFF5D6D7),
    tertiary = Color(0xFF00696B),
    background = Color(0xFFFAF2F2),
    surface = Color(0xFFFAF2F2),
    outlineVariant = Color(0xFFD9BFC1),
)

// Windows have rounded corners.
private val GuideShapes = Shapes(
    extraSmall = RoundedCornerShape(5.dp),
    small = RoundedCornerShape(7.dp),
    medium = RoundedCornerShape(9.dp),
    large = RoundedCornerShape(11.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** Window titles in the system's own sans face. A stock Android font, not the game's lettering. */
private val Display = FontFamily.SansSerif

private val GuideTypography = Typography().let { base ->
    fun display(style: androidx.compose.ui.text.TextStyle) =
        style.copy(fontFamily = Display, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    base.copy(
        displayLarge = display(base.displayLarge),
        displayMedium = display(base.displayMedium),
        displaySmall = display(base.displaySmall),
        headlineLarge = display(base.headlineLarge),
        headlineMedium = display(base.headlineMedium),
        headlineSmall = display(base.headlineSmall),
        titleLarge = display(base.titleLarge),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    )
}

/** Whether the app should draw dark for [themeMode] ("system", "light" or "dark"). */
@Composable
fun isDarkTheme(themeMode: String): Boolean = when (themeMode) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun WakingPathTheme(themeMode: String = "dark", content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDarkTheme(themeMode)) DarkColors else LightColors,
        shapes = GuideShapes,
        typography = GuideTypography,
        content = content,
    )
}

/** A progress bar filled with the sunset gradient. */
@Composable
fun SunsetBar(fraction: Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val filled = size.width * fraction.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(sunsetBrush(), size = Size(filled.coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}
