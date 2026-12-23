package app.avartan.ui.parts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.ui.theme.Sym
import kotlin.math.roundToInt

private const val STEPS = 6

@OptIn(ExperimentalTextApi::class)
private val families: List<FontFamily> = List(STEPS + 1) { i ->
    FontFamily(
        Font(
            R.font.symbols, FontWeight.Normal,
            variationSettings = FontVariation.Settings(FontVariation.Setting("FILL", i / STEPS.toFloat()), FontVariation.weight(500)),
        )
    )
}

/** An icon. [fill] runs from outline (0) to solid (1); give it [label] only if it stands alone. */
@Composable
fun Symbol(sym: Sym, modifier: Modifier = Modifier, size: Dp = 24.dp, fill: Float = 0f, tint: Color = LocalContentColor.current, label: String? = null) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Box(
        modifier.size(size).clearAndSetSemantics { if (label != null) contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = String(Character.toChars(sym.code)),
            style = TextStyle(
                color = tint, fontSize = sp, lineHeight = sp,
                fontFamily = families[(fill.coerceIn(0f, 1f) * STEPS).roundToInt()],
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
            softWrap = false,
            maxLines = 1,
        )
    }
}

/** An icon that fills itself in when it becomes the chosen one. */
@Composable
fun FillingSymbol(sym: Sym, on: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current, label: String? = null) {
    val fill by animateFloatAsState(if (on) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "fill")
    Symbol(sym, modifier, size, fill, tint, label)
}
