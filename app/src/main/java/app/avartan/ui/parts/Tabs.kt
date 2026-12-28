package app.avartan.ui.parts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.avartan.ui.guide.GuideList
import app.avartan.ui.guide.spot
import app.avartan.ui.theme.Block
import app.avartan.ui.theme.Sym
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow

data class TabSpec(val key: String, val label: String, val sym: Sym, val block: Block, val badge: Int = 0)

/** The frame both portals share: tabs along the bottom, one of them open. */
@Composable
fun TabShell(
    tabs: List<TabSpec>, picked: String, onPick: (String) -> Unit, jump: MutableStateFlow<String?>,
    fab: @Composable (String) -> Unit = {},
    content: @Composable (String, PaddingValues) -> Unit,
) {
    LaunchedEffect(tabs.map { it.key }) {
        jump.collect { to ->
            if (to == null) return@collect
            jump.value = null
            onPick(tabs.firstOrNull { it.key == to }?.key ?: tabs.first().key)
        }
    }
    // The labels share one line, so they stop growing before they would be cut off.
    val density = LocalDensity.current
    val labels = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.15f)) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabs.forEach { t ->
                    ShortNavigationBarItem(
                        selected = t.key == picked, onClick = { onPick(t.key) }, modifier = Modifier.spot("tab-${t.key}", pinned = true),
                        colors = ShortNavigationBarItemDefaults.colors(selectedIconColor = t.block.on, selectedIndicatorColor = t.block.bg),
                        icon = {
                            BadgedBox(badge = { if (t.badge > 0) CompositionLocalProvider(LocalDensity provides labels) { Badge(Modifier.offset(x = 7.dp)) { Text("${t.badge}") } } }) { FillingSymbol(t.sym, t.key == picked) }
                        },
                        label = { CompositionLocalProvider(LocalDensity provides labels) { Text(t.label, color = if (t.key == picked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1) } },
                    )
                }
            }
        },
        floatingActionButton = { fab(picked) },
        snackbarHost = { SnackbarHost(LocalSnack.current) },
    ) { pad ->
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            picked, Modifier.fillMaxSize(),
            transitionSpec = { (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.97f)) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "tab",
        ) { key -> content(key, pad) }
    }
}

/** Whether something deep lies behind the status bar, so that its icons have to be white. */
object TopBar {
    private var deepPages by mutableIntStateOf(0)
    val deep: Boolean get() = deepPages > 0

    @Composable
    fun Behind(block: Block?, showing: Boolean = true) {
        // Counted, because while one page slides over another both are there.
        if (showing && block != null && block.bg.luminance() < 0.25f) DisposableEffect(Unit) {
            deepPages++
            onDispose { deepPages-- }
        }
    }
}

/**
 * A tab's page. The top is a block in the colour of what the tab is about, with the one thing worth
 * knowing in it, and it scrolls away with the rest.
 */
@Composable
fun TabPage(
    pad: PaddingValues, block: Block, title: String, sub: String? = null, action: (@Composable () -> Unit)? = null,
    extraBottom: Boolean = false, top: (@Composable ColumnScope.() -> Unit)? = null, content: LazyListScope.() -> Unit,
) {
    val list = rememberLazyListState()
    GuideList(list)
    val bar = with(LocalDensity.current) { pad.calculateTopPadding().toPx() }
    val covered by remember(list, bar) {
        derivedStateOf { list.layoutInfo.visibleItemsInfo.firstOrNull()?.let { it.index == 0 && it.offset + it.size > bar } ?: true }
    }
    TopBar.Behind(block, covered)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list, modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = pad.calculateBottomPadding() + if (extraBottom) 96.dp else 24.dp),
        ) {
            item(key = "title") {
                Surface(Modifier.edgeToEdge().padding(bottom = 18.dp), shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp), color = block.bg, contentColor = block.on) {
                    Box {
                        TurningBeads(block.on, Modifier.matchParentSize()) { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 0f }
                        Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = pad.calculateTopPadding() + 10.dp, bottom = 22.dp)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                                    if (sub != null) Text(sub, style = MaterialTheme.typography.bodyLarge)
                                }
                                if (action != null) { Spacer(Modifier.width(12.dp)); action() }
                            }
                            top?.invoke(this)
                        }
                    }
                }
            }
            content()
        }
    }
}

/** Reaches past the page's margins to both sides. */
private fun Modifier.edgeToEdge() = layout { it, limits ->
    val side = Gutter.roundToPx()
    val placed = it.measure(limits.copy(minWidth = limits.maxWidth + 2 * side, maxWidth = limits.maxWidth + 2 * side))
    layout(limits.maxWidth, placed.height) { placed.place(-side, 0) }
}

/** The app's ring, faint and far too big for its corner. It rolls in with the page and turns with the scroll. */
@Composable
private fun TurningBeads(color: Color, modifier: Modifier, scrolled: () -> Float) {
    val still = LocalStill.current
    val roll = remember { Animatable(if (still) 0f else -70f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) { roll.animateTo(0f, spec) }
    // Only the drawing reads the scroll, so nothing is laid out again while it moves.
    Canvas(modifier.clearAndSetSemantics { }) {
        val r = 150.dp.toPx()
        val middle = Offset(size.width - 26.dp.toPx(), 118.dp.toPx())
        val turn = roll.value + scrolled() / density * 0.22f
        val faint = color.copy(alpha = 0.13f)
        drawCircle(faint, r, middle, style = Stroke(1.5.dp.toPx()))
        repeat(16) { i ->
            val a = Math.toRadians(i * 22.5 + turn)
            drawCircle(faint, (if (i % 4 == 0) 15 else 9).dp.toPx(), middle + Offset(r * cos(a).toFloat(), r * sin(a).toFloat()))
        }
    }
}

/** Very large text: whatever only decorates makes room for the words. */
@Composable
fun bigText() = LocalDensity.current.fontScale > 1.3f

/** The page that goes with this tab, or the settings: a quiet button at the end of the title. */
@Composable
fun CornerButton(sym: Sym, text: String, block: Block, modifier: Modifier = Modifier, wide: Boolean = true, onClick: () -> Unit) {
    // With very large text there is no room for the words next to the title.
    val wide = wide && !bigText()
    Surface(onClick = onClick, shape = CircleShape, color = block.on.copy(alpha = 0.14f), contentColor = block.on, modifier = if (wide) modifier else modifier.semantics { contentDescription = text }) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = if (wide) 16.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(sym, fill = 1f)
            if (wide) { Spacer(Modifier.width(8.dp)); Text(text, style = MaterialTheme.typography.labelLarge) }
        }
    }
}
