package app.avartan.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.parts.PageBeads
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Something on screen a tip can point at. A pinned one, like a tab, never scrolls. */
class Spot(val pinned: Boolean) { var at: LayoutCoordinates? = null }

/** Knows where the things worth explaining are on the screen that is open now. */
class Guide {
    internal val spots = HashMap<String, Spot>()
    internal var list: LazyListState? = null

    private fun ready(key: String) = spots[key]?.takeIf { s -> s.at?.let { it.isAttached && it.size.width > 0 } == true }

    /** Waits for a spot to appear, looking further down the page if it has to. */
    internal suspend fun find(step: Step): Spot? {
        val key = step.spot ?: return null
        repeat(8) { ready(key)?.let { return it }; delay(40) }
        list?.let { l ->
            for (i in 0 until l.layoutInfo.totalItemsCount) {
                if (l.layoutInfo.visibleItemsInfo.any { it.index == i }) continue
                l.scrollToItem(i); delay(40)
                ready(key)?.let { return it }
            }
            l.scrollToItem(0)
        }
        return step.or?.let(::ready)
    }

    internal suspend fun top() { list?.animateScrollToItem(0) }

    /** Scrolls until the spot is clear of the bars at the top and bottom. */
    internal suspend fun reveal(spot: Spot, top: Float, bottom: Float, still: Boolean, where: () -> Rect?) {
        val l = list ?: return
        val r = where() ?: return
        if (spot.pinned) return
        val by = if (r.bottom > bottom) min(r.bottom - bottom, r.top - top) else if (r.top < top) r.top - top else return
        if (still) l.scrollBy(by) else l.animateScrollBy(by)
    }
}

/** Null outside the app's own frame, such as in a preview: then nothing is recorded. */
val LocalGuide = staticCompositionLocalOf<Guide?> { null }

/** Names this element so that a tip can point at it. */
@Composable
fun Modifier.spot(key: String, pinned: Boolean = false): Modifier {
    val guide = LocalGuide.current ?: return this
    val here = remember(key) { Spot(pinned) }
    DisposableEffect(here) {
        guide.spots[key] = here
        // While one page slides out and the next slides in, both may use the same name.
        onDispose { if (guide.spots[key] === here) guide.spots.remove(key) }
    }
    return onGloballyPositioned { here.at = it }
}

/** Lets the guide scroll this list to reach what it wants to show. */
@Composable
fun GuideList(list: LazyListState) {
    val guide = LocalGuide.current ?: return
    DisposableEffect(list) {
        guide.list = list
        onDispose { if (guide.list === list) guide.list = null }
    }
}

/** Nothing: this page had none of the things to point at, so it can try again another day. */
enum class GuideEnd { Done, Skipped, Nothing }

/**
 * Dims the screen around one real button at a time and says in a line or two what it is for. The
 * light glides from one to the next, so the eye is led there.
 */
@Composable
fun GuideOverlay(guide: Guide, tour: Tour, onTab: (String) -> Unit, onEnd: (GuideEnd) -> Unit) {
    val steps = tour.steps
    val still = LocalStill.current
    val density = LocalDensity.current
    val c = MaterialTheme.colorScheme
    var at by rememberSaveable { mutableIntStateOf(0) }
    var going by remember { mutableIntStateOf(1) }
    var shown by remember { mutableIntStateOf(-1) }
    var hole by remember { mutableStateOf<Rect?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var card by remember { mutableStateOf(IntSize.Zero) }
    val me = remember { Spot(true) }

    fun px(dp: Int) = with(density) { dp.dp.toPx() }
    val insets = WindowInsets.safeDrawing
    val top = insets.getTop(density) + px(16)
    val bottom = size.height - insets.getBottom(density) - px(16)

    /** Where it is, even if that is still below the bottom of the screen. */
    fun whole(s: Spot?): Rect? {
        val mine = me.at?.takeIf { it.isAttached } ?: return null
        val its = s?.at?.takeIf { it.isAttached } ?: return null
        return mine.localBoundingBoxOf(its, clipBounds = false).inflate(px(6))
    }
    fun where(s: Spot?): Rect? {
        val edge = px(4)
        return whole(s)?.intersect(Rect(edge, edge, size.width - edge, size.height - edge))?.takeIf { !it.isEmpty }
    }
    fun go(by: Int) {
        if (shown != at) return
        going = by
        if (at + by > steps.lastIndex) onEnd(GuideEnd.Done) else if (at + by < 0) onEnd(GuideEnd.Skipped) else at += by
    }

    LaunchedEffect(at, size == IntSize.Zero) {
        if (size == IntSize.Zero) return@LaunchedEffect
        val step = steps[at]
        step.tab?.let(onTab)
        if (step.tab != null && step.tab != steps.getOrNull(shown)?.tab) delay(if (still) 60 else 260)
        var spot = guide.find(step)
        if (spot == null && step.spot != null) {
            // Not on this screen today, such as Scan on an old class. Move on in the same direction.
            val next = at + going
            if (next < 0) going = 1
            if (next in steps.indices) at = next
            else if (next < 0 && steps.size > 1) at += 1
            else onEnd(if (shown < 0) GuideEnd.Nothing else GuideEnd.Done)
            return@LaunchedEffect
        }
        // The home pages also have a round button floating above the tabs.
        spot?.let { guide.reveal(it, top, bottom - px(if (step.tab != null) 180 else 96), still) { whole(it) } }
        while (true) {
            // Rows load and pages settle, so keep up with it for as long as it is on show.
            if (spot != null && spot.at?.isAttached != true) spot = guide.find(step)
            val r = where(spot)
            if (r != null || step.spot == null) hole = r
            shown = at
            delay(150)
        }
    }
    BackHandler { if (at > 0) go(-1) else onEnd(GuideEnd.Skipped) }

    val middle = Offset(size.width / 2f, size.height / 2f)
    val light by animateRectAsState(hole ?: Rect(middle, 0f), if (still) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "light")

    // The card goes under what it explains, or over it, wherever there is room.
    val r = hole
    val gap = px(20)
    val under = r != null && bottom - r.bottom - gap >= card.height
    val over = r != null && !under && r.top - gap - top >= card.height
    val y = when {
        r == null -> middle.y - card.height / 2f
        under -> r.bottom + gap
        over -> r.top - gap - card.height
        r.center.y < middle.y -> bottom - card.height
        else -> top
    }.coerceIn(top, max(top, bottom - card.height))
    val x = ((r?.center?.x ?: middle.x) - card.width / 2f).coerceIn(px(16), max(px(16), size.width - px(16) - card.width))
    val place by animateOffsetAsState(Offset(x, y), if (still) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "card")
    val seen by animateFloatAsState(if (shown >= 0 && card.height > 0) 1f else 0f, if (still) snap() else tween(220), label = "seen")
    val pulse = if (still) 0f else rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "pulse").value

    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }.onGloballyPositioned { me.at = it }
            // Touches stop here. Tapping the lit button moves on, since that is what people try first.
            .pointerInput(tour.id) { detectTapGestures { if (hole?.contains(it) == true) go(1) } },
    ) {
        val cardColor = c.surfaceContainerHigh
        Canvas(Modifier.fillMaxSize().alpha(seen)) {
            val round = min(light.minDimension / 2, 26.dp.toPx())
            drawPath(Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, this@Canvas.size))
                if (!light.isEmpty) addRoundRect(RoundRect(light, CornerRadius(round)))
            }, Color.Black.copy(alpha = 0.74f))
            if (r != null) {
                val spread = 14.dp.toPx() * pulse
                if (pulse > 0f) drawRoundRect(c.tertiaryContainer.copy(alpha = 0.7f * (1 - pulse)), light.topLeft - Offset(spread, spread), Size(light.width + 2 * spread, light.height + 2 * spread), CornerRadius(round + spread), Stroke(3.dp.toPx()))
                drawRoundRect(c.tertiaryContainer, light.topLeft, light.size, CornerRadius(round), Stroke(3.dp.toPx()))
                if (under || over) {
                    val tip = light.center.x.coerceIn(place.x + 34.dp.toPx(), max(place.x + 34.dp.toPx(), place.x + card.width - 34.dp.toPx()))
                    val base = if (under) place.y + 1 else place.y + card.height - 1
                    val point = if (under) base - 11.dp.toPx() else base + 11.dp.toPx()
                    drawPath(Path().apply { moveTo(tip - 13.dp.toPx(), base); lineTo(tip, point); lineTo(tip + 13.dp.toPx(), base); close() }, cardColor)
                }
            }
        }
        val step = steps[max(shown, 0)]
        val title = stringResource(step.title)
        Surface(
            Modifier.offset { IntOffset(place.x.roundToInt(), place.y.roundToInt()) }.alpha(seen).padding(end = 32.dp)
                .widthIn(max = 420.dp).fillMaxWidth().heightIn(max = with(density) { ((bottom - top) * 0.66f).coerceAtLeast(1f).toDp() })
                .onSizeChanged { card = it }
                .semantics { paneTitle = title; liveRegion = LiveRegionMode.Polite },
            shape = MaterialTheme.shapes.extraLarge, color = cardColor, contentColor = c.onSurface,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 14.dp)) {
                AnimatedContent(max(shown, 0), label = "tip") { i ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(stringResource(steps[i].title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(5.dp))
                        Text(stringResource(steps[i].body), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (steps.size > 1) {
                    PageBeads(steps.size, max(shown, 0).toFloat(), stringResource(R.string.n_of_m, max(shown, 0) + 1, steps.size))
                    Spacer(Modifier.height(12.dp))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val last = shown == steps.lastIndex
                    if (!last) TextButton({ onEnd(GuideEnd.Skipped) }, Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.skip)) }
                    Spacer(Modifier.weight(1f))
                    if (shown > 0) TextButton({ go(-1) }, Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.back)) }
                    Button({ go(1) }, modifier = Modifier.heightIn(min = 52.dp), shapes = ButtonDefaults.shapes()) { Text(stringResource(if (last) R.string.done else step.next ?: R.string.next)) }
                }
            }
        }
    }
}
