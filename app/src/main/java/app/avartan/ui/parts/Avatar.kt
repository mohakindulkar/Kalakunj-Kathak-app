package app.avartan.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import app.avartan.data.Student
import app.avartan.ui.theme.Wide
import kotlin.math.absoluteValue

/** Any point between two Material shapes, usable as a clip. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        morph.asCubics(progress).forEachIndexed { i, c ->
            if (i == 0) path.moveTo(c.anchor0X, c.anchor0Y)
            path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
        }
        path.close()
        val b = path.getBounds()
        val m = Matrix()
        val s = minOf(size.width / b.width, size.height / b.height)
        m.translate(size.width / 2, size.height / 2)
        m.scale(s, s)
        m.translate(-b.center.x, -b.center.y)
        path.transform(m)
        return Outline.Generic(path)
    }
}

object StudentShapes {
    private val all: List<RoundedPolygon> by lazy {
        listOf(
            MaterialShapes.Cookie9Sided, MaterialShapes.Cookie6Sided, MaterialShapes.Clover8Leaf, MaterialShapes.Cookie12Sided,
            MaterialShapes.Cookie4Sided, MaterialShapes.Sunny, MaterialShapes.Cookie7Sided, MaterialShapes.Flower,
        )
    }
    fun of(id: String): RoundedPolygon = all[id.hashCode().absoluteValue % all.size]
    val rest: RoundedPolygon get() = MaterialShapes.Circle
}

/** Everyone keeps the same shape and colour everywhere, so a face-free list is still easy to scan. */
@Composable
fun Avatar(student: Student, size: Dp, modifier: Modifier = Modifier) {
    val shape = remember(student.id) { MorphShape(Morph(StudentShapes.of(student.id), StudentShapes.rest), 0f) }
    val (bg, fg) = avatarColors(student.id)
    Initials(student.initials, size, bg, fg, modifier, shape)
}

@Composable
fun Initials(text: String, size: Dp, bg: Color, fg: Color, modifier: Modifier = Modifier, shape: Shape) {
    val sp = with(LocalDensity.current) { (size * 0.34f).toSp() }
    Box(modifier.size(size).clip(shape).background(bg).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        BasicText(
            text, maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.titleMedium.copy(color = fg, fontSize = sp, lineHeight = sp * 1.2f, fontFamily = Wide, fontWeight = FontWeight(700)),
        )
    }
}

@Composable
fun avatarColors(id: String): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (id.hashCode().absoluteValue / 8 % 3) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        else -> c.tertiaryContainer to c.onTertiaryContainer
    }
}

@Composable
fun ShapeBadge(polygon: RoundedPolygon, size: Dp, bg: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = remember(polygon) { MorphShape(Morph(polygon, polygon), 0f) }
    Box(modifier.size(size).clip(shape).background(bg), contentAlignment = Alignment.Center) { content() }
}
