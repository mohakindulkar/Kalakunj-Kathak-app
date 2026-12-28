package app.avartan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * One job, one colour, on both sides of the app: blue is classes, green is fees, sky is people and
 * yellow is news. "Tap the green one" is then all the help anyone needs. Red is kept for late and
 * for mistakes. [bg] is the block, [on] what is written on it, [act] and [onAct] its button.
 */
@Immutable
data class Block(val bg: Color, val on: Color, val act: Color, val onAct: Color)

@Immutable
data class Blocks(val classes: Block, val fees: Block, val people: Block, val news: Block, val faces: List<Pair<Color, Color>>)

private val Cobalt = Color(0xFF1746D1)
private val Parrot = Color(0xFFB6E840)
private val Sky = Color(0xFF9FDCFF)
private val Lemon = Color(0xFFFFE14D)
private val Leaf = Color(0xFF17330A)
private val Navy = Color(0xFF06304A)
private val Bark = Color(0xFF3B2F00)

internal val LightBlocks = Blocks(
    classes = Block(Cobalt, Color.White, Lemon, Bark),
    fees = Block(Parrot, Leaf, Leaf, Color(0xFFDDF9A0)),
    people = Block(Sky, Navy, Navy, Color(0xFFD3EFFF)),
    news = Block(Lemon, Bark, Bark, Color(0xFFFFF0A8)),
    faces = listOf(Parrot to Leaf, Sky to Navy, Lemon to Bark, Color(0xFFFFB9AD) to Color(0xFF5A1208), Color(0xFFC6D3FF) to Color(0xFF0A2270)),
)

/** The same four, deep, so that nothing glares at night. */
internal val DarkBlocks = Blocks(
    classes = Block(Color(0xFF1B3A9E), Color(0xFFE2E8FF), Color(0xFFFFE670), Bark),
    fees = Block(Color(0xFF35520B), Color(0xFFDAF895), Color(0xFFC6F05A), Leaf),
    people = Block(Color(0xFF0B4A6B), Color(0xFFCDECFF), Color(0xFFA9E0FF), Navy),
    news = Block(Color(0xFF574700), Color(0xFFFFEC8C), Color(0xFFFFE670), Bark),
    faces = listOf(
        Color(0xFF35520B) to Color(0xFFDAF895), Color(0xFF0B4A6B) to Color(0xFFCDECFF), Color(0xFF574700) to Color(0xFFFFEC8C),
        Color(0xFF7A2A1D) to Color(0xFFFFDAD3), Color(0xFF2A3F8F) to Color(0xFFDCE4FF),
    ),
)

val blocks: Blocks @Composable @ReadOnlyComposable get() = LocalBlocks.current

// What is left for Material: buttons, switches and quiet cards on plain white. A teacher's are blue
// and a student's green, like the two doors on the first screen.

private fun light(primary: Color, container: Color, onContainer: Color, inverse: Color): ColorScheme = lightColorScheme(
    primary = primary, onPrimary = Color.White, primaryContainer = container, onPrimaryContainer = onContainer, inversePrimary = inverse,
    secondary = Color(0xFF1F5F86), onSecondary = Color.White, secondaryContainer = Color(0xFFD3EFFF), onSecondaryContainer = Navy,
    tertiary = Color(0xFF6B5800), onTertiary = Color.White, tertiaryContainer = Lemon, onTertiaryContainer = Bark,
    background = Color.White, onBackground = Color(0xFF141824), surface = Color.White, onSurface = Color(0xFF141824),
    surfaceVariant = Color(0xFFE2E6F0), onSurfaceVariant = Color(0xFF4A5061), surfaceTint = primary,
    inverseSurface = Color(0xFF2A2F3C), inverseOnSurface = Color(0xFFF1F3FA),
    error = Color(0xFFB3190F), onError = Color.White, errorContainer = Color(0xFFFFDAD4), onErrorContainer = Color(0xFF560701),
    outline = Color(0xFF717789), outlineVariant = Color(0xFFCDD2DF), scrim = Color.Black,
    surfaceBright = Color.White, surfaceDim = Color(0xFFD9DDE8), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F9FD),
    surfaceContainer = Color(0xFFF1F4FA), surfaceContainerHigh = Color(0xFFE8ECF5), surfaceContainerHighest = Color(0xFFDFE4EF),
)

private fun dark(primary: Color, onPrimary: Color, container: Color, onContainer: Color, inverse: Color): ColorScheme = darkColorScheme(
    primary = primary, onPrimary = onPrimary, primaryContainer = container, onPrimaryContainer = onContainer, inversePrimary = inverse,
    secondary = Color(0xFFA9E0FF), onSecondary = Navy, secondaryContainer = Color(0xFF0B4A6B), onSecondaryContainer = Color(0xFFCDECFF),
    tertiary = Color(0xFFFFE670), onTertiary = Bark, tertiaryContainer = Color(0xFF574700), onTertiaryContainer = Color(0xFFFFEC8C),
    background = Color(0xFF10131B), onBackground = Color(0xFFE6E9F2), surface = Color(0xFF10131B), onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF424858), onSurfaceVariant = Color(0xFFC1C7D7), surfaceTint = primary,
    inverseSurface = Color(0xFFE6E9F2), inverseOnSurface = Color(0xFF2A2F3C),
    error = Color(0xFFFFB4A8), onError = Color(0xFF690A03), errorContainer = Color(0xFF7D1A10), onErrorContainer = Color(0xFFFFE3DE),
    outline = Color(0xFF8B91A3), outlineVariant = Color(0xFF424858), scrim = Color.Black,
    surfaceBright = Color(0xFF363B49), surfaceDim = Color(0xFF0C0F16), surfaceContainerLowest = Color(0xFF0A0D13), surfaceContainerLow = Color(0xFF161A24),
    surfaceContainer = Color(0xFF1C212C), surfaceContainerHigh = Color(0xFF262B38), surfaceContainerHighest = Color(0xFF313746),
)

internal val TeacherLight = light(Cobalt, Color(0xFFDCE4FF), Color(0xFF0A2270), Color(0xFFB4C5FF))
internal val StudentLight = light(Color(0xFF176B2C), Color(0xFFD4F3D3), Color(0xFF052E0F), Color(0xFF93DA98))
internal val TeacherDark = dark(Color(0xFFB4C5FF), Color(0xFF0A2270), Color(0xFF2A3F8F), Color(0xFFDCE4FF), Cobalt)
internal val StudentDark = dark(Color(0xFF93DA98), Color(0xFF052E0F), Color(0xFF1B5128), Color(0xFFD4F3D3), Color(0xFF176B2C))
