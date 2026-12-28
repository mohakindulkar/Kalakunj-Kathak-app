package app.avartan.ui.parts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.DueState
import app.avartan.ui.guide.GuideList
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.theme.Block
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym

/** True when animation should be skipped: screenshots, or the phone's "remove animations" setting. */
val LocalStill = staticCompositionLocalOf { false }
val LocalSnack = staticCompositionLocalOf { SnackbarHostState() }

val Gutter = 20.dp
private val MaxWidth = 640.dp

/** A pushed screen: back arrow, title, a scrolling column, and an optional pinned action. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    list: LazyListState = rememberLazyListState(),
    /** The colour of the job this page belongs to. */
    block: Block? = null,
    content: LazyListScope.() -> Unit,
) {
    TopBar.Behind(block)
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    GuideList(list)
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = actions,
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = block?.bg ?: MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = block?.bg ?: MaterialTheme.colorScheme.surfaceContainer,
                    navigationIconContentColor = block?.on ?: MaterialTheme.colorScheme.onSurface,
                    titleContentColor = block?.on ?: MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = block?.on ?: MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            if (bottom != null) Surface(color = MaterialTheme.colorScheme.surface) {
                Box(Modifier.fillMaxWidth().imePadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                    Column(Modifier.widthIn(max = MaxWidth).fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp).spot("bottom", pinned = true), verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom)
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnack.current) },
    ) { pad ->
        Box(Modifier.fillMaxSize().then(if (bottom == null) Modifier.imePadding() else Modifier), contentAlignment = Alignment.TopCenter) {
            // The list ends where the button begins. If it ran on underneath, a box hidden there or behind
            // the keyboard would count as on screen, and nothing would bring it up while someone types in it.
            val under = pad.calculateBottomPadding()
            LazyColumn(
                state = list,
                modifier = Modifier.widthIn(max = MaxWidth).fillMaxSize().padding(bottom = if (bottom != null) under else 0.dp),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = pad.calculateTopPadding() + if (block != null) 20.dp else 4.dp, bottom = (if (bottom != null) 0.dp else under) + 24.dp),
                content = content,
            )
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) = IconButton(onClick = onBack) { Symbol(Sym.ArrowBack, label = stringResource(R.string.back)) }

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, action: String? = null, first: Boolean = false, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = if (first) 0.dp else 28.dp, bottom = 8.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** The corners of a row inside a run of rows: round at the ends of the run, tight inside it. */
fun groupShape(index: Int, count: Int, big: Dp = 22.dp, small: Dp = 5.dp): Shape {
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun GroupRow(
    index: Int,
    count: Int,
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    subColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
) {
    val shape = groupShape(index, count)
    val inner: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = subColor, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) { Spacer(Modifier.width(10.dp)); Row(verticalAlignment = Alignment.CenterVertically, content = trailing) }
        }
    }
    val outer = modifier.fillMaxWidth().padding(bottom = if (index == count - 1) 0.dp else 3.dp)
    if (onClick != null) Surface(onClick = onClick, modifier = outer, shape = shape, color = container, content = inner)
    else Surface(modifier = outer, shape = shape, color = container, content = inner)
}

/** A line of a receipt or a profile: what it is on the left, what it says on the right. */
@Composable
fun FactRow(index: Int, count: Int, name: String, value: String, onClick: (() -> Unit)? = null) {
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
        }
    }
    val outer = Modifier.fillMaxWidth().padding(bottom = if (index == count - 1) 0.dp else 3.dp)
    val color = MaterialTheme.colorScheme.surfaceContainer
    if (onClick != null) Surface(onClick = onClick, modifier = outer, shape = groupShape(index, count), color = color, content = body)
    else Surface(modifier = outer, shape = groupShape(index, count), color = color, content = body)
}

@Composable
fun SwitchRow(index: Int, count: Int, sym: Sym, title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) = GroupRow(
    index, count, title, sub = sub, leading = { SymTile(sym) },
    trailing = { Switch(checked = on, onCheckedChange = null) },
    modifier = Modifier.semantics(mergeDescendants = true) { },
    onClick = { onChange(!on) },
)

@Composable
fun SymTile(sym: Sym, bg: Color = MaterialTheme.colorScheme.surfaceContainerHighest, fg: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: Dp = 42.dp, fill: Float = 1f) =
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) { Symbol(sym, size = size * 0.54f, tint = fg, fill = fill) }

/** A bin that asks first. */
@Composable
fun DeleteButton(what: String, onDelete: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    IconButton({ asking = true }) { Symbol(Sym.Delete, label = stringResource(R.string.delete)) }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.delete_q, what)) },
        text = { Text(stringResource(R.string.delete_body)) },
        confirmButton = { TextButton({ asking = false; onDelete() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The one thing this screen is for. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, sym: Sym? = null, enabled: Boolean = true, busy: Boolean = false, block: Block? = null) {
    Button(
        onClick = { if (!busy) onClick() }, modifier = modifier.fillMaxWidth().heightIn(min = 58.dp), enabled = enabled,
        shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
        colors = if (block == null) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = block.act, contentColor = block.onAct),
    ) {
        AnimatedContent(busy, label = "busy") { b ->
            if (b) LoadingIndicator(Modifier.size(28.dp), color = LocalContentColor.current)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (sym != null) { Symbol(sym, size = 22.dp, fill = 1f); Spacer(Modifier.width(9.dp)) }
                Text(text, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, sym: Sym? = null, enabled: Boolean = true) {
    FilledTonalButton(onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
        if (sym != null) { Symbol(sym, size = 20.dp, fill = 1f); Spacer(Modifier.width(8.dp)) }
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
fun StatePill(state: DueState, text: String = stringResource(state.label)) {
    val s = LocalStatus.current
    val (fg, bg, sym) = when (state) {
        DueState.Paid -> Triple(s.paid, s.paidBg, Sym.Check)
        DueState.Due -> Triple(s.due, s.dueBg, Sym.Schedule)
        DueState.Overdue -> Triple(s.late, s.lateBg, Sym.PriorityHigh)
        DueState.Waived, DueState.Upcoming -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHighest, if (state == DueState.Waived) Sym.PauseCircle else Sym.Schedule)
    }
    Pill(text, fg, bg, sym)
}

@Composable
fun Pill(text: String, fg: Color, bg: Color, sym: Sym? = null) {
    Row(Modifier.clip(CircleShape).background(bg).padding(start = if (sym != null) 7.dp else 11.dp, end = 11.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sym != null) { Symbol(sym, size = 16.dp, tint = fg, fill = 1f); Spacer(Modifier.width(4.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

/** The button on a block of colour. */
@Composable
fun BlockButton(block: Block, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, sym: Sym? = null) =
    Button(onClick, modifier = modifier.heightIn(min = 54.dp), shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = block.act, contentColor = block.onAct)) {
        if (sym != null) { Symbol(sym, size = 22.dp, fill = 1f); Spacer(Modifier.width(8.dp)) }
        Text(text, textAlign = TextAlign.Center)
    }

/** The boxes most people never need, folded away until someone asks for them. */
@Composable
fun MoreDetails(open: Boolean, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!open) TextButton(onOpen, Modifier.heightIn(min = 52.dp)) {
        Symbol(Sym.KeyboardArrowDown); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.more_details))
    }
    AnimatedVisibility(open) { Column(Modifier.padding(top = 4.dp), content = content) }
}

/** A row that opens to show what belongs to it, right where it is. */
@Composable
fun Fold(index: Int, count: Int, sym: Sym, title: String, sub: String?, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "arrow")
    val state = stringResource(if (open) R.string.shown else R.string.folded)
    Column {
        GroupRow(
            index, count, title, modifier.semantics(mergeDescendants = true) { stateDescription = state }, sub = sub, leading = { SymTile(sym) },
            trailing = { Symbol(Sym.KeyboardArrowDown, Modifier.graphicsLayer { rotationZ = turn }) }, onClick = onToggle,
        )
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp), content = content) }
    }
}

/** Nothing here yet: what will be, and how to make it so. */
@Composable
fun EmptyNote(sym: Sym, title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ShapeBadge(androidx.compose.material3.MaterialShapes.Cookie9Sided, 84.dp, MaterialTheme.colorScheme.secondaryContainer) {
            Symbol(sym, size = 36.dp, tint = MaterialTheme.colorScheme.onSecondaryContainer, fill = 1f)
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(18.dp)); SoftButton(action, onAction) }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    hint: String? = null, error: String? = null, type: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.Sentences, lines: Int = 1, prefix: String? = null,
) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth().padding(bottom = 12.dp),
        label = { Text(label) }, isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it) } },
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = if (type == KeyboardType.Text) caps else KeyboardCapitalization.None),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

/** Two to four choices side by side; the picked one rounds off. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, picked: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, block: Block? = null) {
    val c = MaterialTheme.colorScheme
    val colors = ToggleButtonColors(c.surfaceContainerHigh, c.onSurface, c.surfaceContainer, c.onSurfaceVariant, block?.act ?: c.primary, block?.onAct ?: c.onPrimary)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, text) ->
            ToggleButton(
                checked = value == picked, onCheckedChange = { onPick(value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = colors,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun <T> Chips(options: List<Pair<T, String>>, on: (T) -> Boolean, onTap: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, text) -> Chip(text, on(value)) { onTap(value) } }
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        selected = on, onClick = onTap, modifier = modifier.heightIn(min = 44.dp),
        shape = if (on) CircleShape else RoundedCornerShape(14.dp),
        color = if (on) c.primary else c.surfaceContainerHigh, contentColor = if (on) c.onPrimary else c.onSurface,
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
fun FormLabel(text: String) = Text(text, Modifier.padding(top = 14.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** How far along a run of pages we are. [at] can fall between two of them. */
@Composable
fun PageBeads(count: Int, at: Float, label: String, modifier: Modifier = Modifier, arrange: Arrangement.Horizontal = Arrangement.Start) {
    val c = MaterialTheme.colorScheme
    Row(modifier.semantics { contentDescription = label }, horizontalArrangement = arrange, verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val near = (1f - kotlin.math.abs(at - i)).coerceIn(0f, 1f)
            Box(Modifier.padding(horizontal = 4.dp).size(width = (9 + 19 * near).dp, height = 9.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(c.outlineVariant, c.primary, near)))
        }
    }
}

/** Gives a little under the finger, then springs back. */
@Composable
fun Modifier.springy(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun SpringCard(onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, shape: Shape = MaterialTheme.shapes.extraLarge, on: Color = MaterialTheme.colorScheme.onSurface, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(onClick = onClick, modifier = modifier.springy(source), shape = shape, color = color, contentColor = on, interactionSource = source, content = content)
}

@Composable
fun NoInsets() = WindowInsets(0, 0, 0, 0)
