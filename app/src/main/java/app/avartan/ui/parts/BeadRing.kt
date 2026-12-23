package app.avartan.ui.parts

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** One bead: a student, or a class day. [fill] 1 is solid, 0 a hollow ring, in between part-filled. */
data class Bead(val key: Any, val color: Color, val fill: Float, val crossed: Boolean = false)

private const val PER_RING = 32

/**
 * The app's signature: one full cycle drawn as beads on a string, like the matras of a taal.
 * Each bead is a real thing you can count and tap, not a slice of a percentage.
 */
@Composable
fun BeadRing(
    beads: List<Bead>,
    description: String,
    modifier: Modifier = Modifier,
    thread: Color = MaterialTheme.colorScheme.outlineVariant,
    /** What the ring sits on, so hollow beads hide the thread behind them. */
    backing: Color = MaterialTheme.colorScheme.surface,
    onTap: ((Int) -> Unit)? = null,
    center: @Composable BoxScope.() -> Unit = {},
) {
    val still = LocalInspectionMode.current || LocalStill.current
    val sweep = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(900, 80, LinearEasing)) }

    val shown = beads.map { b ->
        key(b.key) {
            val color = animateColorAsState(b.color, MaterialTheme.motionScheme.slowEffectsSpec(), label = "bead")
            val fill = animateFloatAsState(b.fill, MaterialTheme.motionScheme.slowSpatialSpec(), label = "fill")
            Triple(color, fill, b.crossed)
        }
    }
    val rings = beads.indices.chunked(if (beads.size <= PER_RING + 8) maxOf(beads.size, 1) else PER_RING)
    val tap = rememberUpdatedState(onTap)

    fun layout(w: Float, h: Float): Pair<List<Offset>, Float> {
        val outer = min(w, h) / 2
        val most = rings.maxOfOrNull { it.size } ?: 1
        // Beads never touch: each gets its share of the circle and uses about two thirds of it.
        val bead = min(outer * 0.085f, (PI * outer / maxOf(most, 8) * 0.62).toFloat())
        val spots = ArrayList<Offset>(beads.size)
        rings.forEachIndexed { r, ring ->
            val radius = outer - bead * 1.15f - r * bead * 2.7f
            ring.forEachIndexed { i, _ ->
                val a = -PI / 2 + 2 * PI * i / ring.size
                spots += Offset(w / 2 + radius * cos(a).toFloat(), h / 2 + radius * sin(a).toFloat())
            }
        }
        return spots to bead
    }

    Box(modifier.aspectRatio(1f).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().then(
                if (onTap == null) Modifier else Modifier.pointerInput(beads.size) {
                    detectTapGestures { at ->
                        val (spots, bead) = layout(size.width.toFloat(), size.height.toFloat())
                        val hit = spots.indices.minByOrNull { (spots[it] - at).getDistance() } ?: return@detectTapGestures
                        if ((spots[hit] - at).getDistance() < bead * 3.2f) tap.value?.invoke(hit)
                    }
                }
            )
        ) {
            val (spots, bead) = layout(size.width, size.height)
            rings.forEach { ring ->
                val first = spots.getOrNull(ring.first()) ?: return@forEach
                val radius = hypot(first.x - size.width / 2, first.y - size.height / 2)
                drawArc(
                    thread, -90f, 360f * sweep.value, false,
                    topLeft = Offset(size.width / 2 - radius, size.height / 2 - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                    style = Stroke(bead * 0.16f, cap = StrokeCap.Round),
                )
            }
            shown.forEachIndexed { i, (color, fill, crossed) ->
                // Each bead lands as the sweep passes it, a touch oversized before it settles.
                val t = ((sweep.value * (shown.size + 5) - i) / 5f).coerceIn(0f, 1f)
                if (t <= 0f) return@forEachIndexed
                val pop = if (t < 0.6f) t / 0.6f * 1.25f else 1.25f - (t - 0.6f) / 0.4f * 0.25f
                val r = bead * pop
                val at = spots[i]
                drawCircle(backing, r, at)
                drawCircle(color.value, r - bead * 0.12f, at, style = Stroke(bead * 0.24f))
                val inner = r * fill.value.coerceIn(0f, 1.1f)
                if (inner > 0.5f) drawCircle(color.value, inner.coerceAtMost(r), at)
                if (crossed) {
                    val d = r * 0.42f
                    drawLine(Color.White, at + Offset(-d, -d), at + Offset(d, d), bead * 0.26f, StrokeCap.Round)
                    drawLine(Color.White, at + Offset(-d, d), at + Offset(d, -d), bead * 0.26f, StrokeCap.Round)
                }
            }
        }
        center()
    }
}
