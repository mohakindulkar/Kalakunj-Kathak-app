package app.avartan

import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue

/** WCAG contrast between two colours, from 1 (the same) to 21 (black on white). */
private fun contrast(a: Int, b: Int): Float {
    val (hi, lo) = listOf(Color.luminance(a), Color.luminance(b)).sortedDescending()
    return (hi + 0.05f) / (lo + 0.05f)
}

private fun SemanticsNode.off(): Boolean = generateSequence(this) { it.parent }.any { it.config.contains(SemanticsProperties.Disabled) }

/**
 * Looks at the picture just taken: every piece of text has to stand out from whatever is behind it.
 * Measured on pixels rather than on colours in code, because the code can be wrong about what is
 * behind the text. Smoothed edges cost thin letters a little, so this asks for 4 where the
 * guideline says 4.5, and for 2.8 instead of 3 when the text is large.
 *
 * [merged] looks only at what a screen reader would find, which leaves out a page behind a tip.
 */
fun ComposeTestRule.assertReadable(file: String, merged: Boolean = false) {
    val pic = BitmapFactory.decodeFile(file) ?: error("no picture at $file")
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = !merged).fetchSemanticsNodes()
    // Whatever has been scrolled under the tab bar is not on show; the tabs' own words are.
    val tabs = onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab), useUnmergedTree = true).fetchSemanticsNodes()
    fun covered(n: SemanticsNode) = tabs.any { it.boundsInRoot.overlaps(n.boundsInRoot) } && generateSequence(n) { it.parent }.none { p -> tabs.any { it.id == p.id } }
    val pale = texts.mapNotNull { n ->
        val r = n.boundsInRoot
        val x0 = r.left.roundToInt().coerceIn(0, pic.width); val x1 = r.right.roundToInt().coerceIn(0, pic.width)
        val y0 = r.top.roundToInt().coerceIn(0, pic.height); val y1 = r.bottom.roundToInt().coerceIn(0, pic.height)
        val text = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
        if (text.isBlank() || x1 - x0 < 8 || y1 - y0 < 8 || n.off() || covered(n)) return@mapNotNull null
        // Half scrolled away, or with a bar of buttons lying over it.
        if (r.height < n.size.height - 1 || texts.any { it.id != n.id && it.boundsInRoot.overlaps(r) }) return@mapNotNull null
        val px = IntArray((x1 - x0) * (y1 - y0)).also { pic.getPixels(it, 0, x1 - x0, x0, y0, x1 - x0, y1 - y0) }
        val seen = px.toList().groupingBy { it }.eachCount()
        // One flat colour: something is drawn on top, such as the tab bar over a list.
        if (seen.size < 5) return@mapNotNull null
        val behind = seen.maxBy { it.value }.key
        val best = seen.keys.maxOf { contrast(it, behind) }
        val need = if (r.height / density.density >= 30 * density.fontScale && '\n' !in text) 2.8f else 4f
        if (best < need) "“${text.take(40)}” %.1f".format(best) else null
    }
    assertTrue("Hard to read in ${file.substringAfterLast('/')}: $pale", pale.isEmpty())
}
