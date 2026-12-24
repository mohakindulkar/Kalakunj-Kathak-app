package app.avartan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.avartan.R
import app.avartan.data.Role
import app.avartan.data.ThemeMode

/**
 * Anek, drawn in Mumbai by Ek Type for Indian scripts and Latin together, so Marathi and English
 * sit on the same line without one looking borrowed. Its width axis does the work of a second
 * typeface: headings and money run wide, everything you read runs normal. The two widths are separate
 * files because Android 8 spaces letters wrongly in a font that varies in more than one way.
 */
@OptIn(ExperimentalTextApi::class)
private fun anek(file: Int, weight: Int) = Font(file, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Reading = FontFamily(listOf(400, 500, 600, 700).map { anek(R.font.anek, it) })
val Wide = FontFamily(listOf(500, 600, 700, 800).map { anek(R.font.anek_wide, it) })

private fun type(family: FontFamily, weight: Int, size: TextUnit, line: TextUnit, spacing: TextUnit = 0.sp) = TextStyle(
    fontFamily = family, fontWeight = FontWeight(weight), fontSize = size, lineHeight = line, letterSpacing = if (Build.VERSION.SDK_INT < 28) 0.sp else spacing,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

private val type = Typography(
    displayLarge = type(Wide, 700, 52.sp, 56.sp, (-1).sp),
    displayMedium = type(Wide, 700, 42.sp, 46.sp, (-0.8).sp),
    displaySmall = type(Wide, 700, 34.sp, 40.sp, (-0.5).sp),
    headlineLarge = type(Wide, 700, 30.sp, 36.sp, (-0.4).sp),
    headlineMedium = type(Wide, 700, 26.sp, 32.sp, (-0.3).sp),
    headlineSmall = type(Wide, 700, 22.sp, 28.sp, (-0.2).sp),
    titleLarge = type(Wide, 600, 20.sp, 26.sp, (-0.1).sp),
    titleMedium = type(Reading, 600, 17.sp, 23.sp),
    titleSmall = type(Reading, 600, 15.sp, 20.sp),
    bodyLarge = type(Reading, 400, 17.sp, 25.sp),
    bodyMedium = type(Reading, 400, 15.sp, 22.sp),
    bodySmall = type(Reading, 500, 13.5.sp, 19.sp),
    labelLarge = type(Reading, 600, 16.sp, 20.sp),
    labelMedium = type(Reading, 600, 13.5.sp, 17.sp),
    labelSmall = type(Reading, 600, 12.sp, 15.sp),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Colours with a fixed meaning everywhere: settled money, money that's waiting, money that's late. */
@Immutable
data class Status(val paid: Color, val paidBg: Color, val due: Color, val dueBg: Color, val late: Color, val lateBg: Color)

private val lightStatus = Status(Color(0xFF14663B), Color(0xFFCDEED8), Color(0xFF7A4B00), Color(0xFFFFE2AE), Color(0xFFB3190F), Color(0xFFFFDAD4))
private val darkStatus = Status(Color(0xFF8AD8A6), Color(0xFF123F27), Color(0xFFFFC565), Color(0xFF4A3000), Color(0xFFFFB4A8), Color(0xFF5E130B))

val LocalStatus = staticCompositionLocalOf { lightStatus }

@Composable
fun AvartanTheme(role: Role?, mode: ThemeMode = ThemeMode.System, dynamic: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> LocalContext.current.let { if (dark) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it) }
        role == Role.Student -> if (dark) RaniDark else RaniLight
        else -> if (dark) PeacockDark else PeacockLight
    }
    CompositionLocalProvider(LocalStatus provides if (dark) darkStatus else lightStatus) {
        MaterialExpressiveTheme(
            colorScheme = scheme.gliding(),
            motionScheme = MotionScheme.expressive(),
            shapes = shapes,
            typography = type,
        ) {
            // Compose starts text off as black. Set here, a screen without its own Surface still reads in the dark.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}

/** Crossing from one portal to the other, the main colours glide rather than snap. */
@Composable
private fun ColorScheme.gliding(): ColorScheme = copy(
    primary = animateColorAsState(primary, label = "primary").value,
    onPrimary = animateColorAsState(onPrimary, label = "onPrimary").value,
    primaryContainer = animateColorAsState(primaryContainer, label = "primaryContainer").value,
    onPrimaryContainer = animateColorAsState(onPrimaryContainer, label = "onPrimaryContainer").value,
    surface = animateColorAsState(surface, label = "surface").value,
    background = animateColorAsState(background, label = "background").value,
)
