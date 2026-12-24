package app.avartan.ui.parts

import app.avartan.ui.guide.GuideList
import app.avartan.ui.guide.spot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.ui.theme.Sym
import kotlinx.coroutines.flow.MutableStateFlow

data class TabSpec(val key: String, val label: String, val sym: Sym, val badge: Int = 0)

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
    // Five labels share one line, so they stop growing before they would be cut off.
    val density = LocalDensity.current
    val labels = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.15f)) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabs.forEach { t ->
                    ShortNavigationBarItem(
                        selected = t.key == picked, onClick = { onPick(t.key) }, modifier = Modifier.spot("tab-${t.key}", pinned = true),
                        icon = {
                            BadgedBox(badge = { if (t.badge > 0) CompositionLocalProvider(LocalDensity provides labels) { Badge(Modifier.offset(x = 7.dp)) { Text("${t.badge}") } } }) { FillingSymbol(t.sym, t.key == picked) }
                        },
                        label = { CompositionLocalProvider(LocalDensity provides labels) { Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) } },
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

/** A tab's page: big title that scrolls away with the content, and the way into settings. */
@Composable
fun TabPage(pad: PaddingValues, title: String, sub: String? = null, onSettings: (() -> Unit)?, extraBottom: Boolean = false, content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    GuideList(list)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list, modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + if (extraBottom) 96.dp else 24.dp),
        ) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                        if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (onSettings != null) {
                        val label = stringResource(R.string.settings)
                        Surface(onClick = onSettings, shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.spot("settings").semantics { contentDescription = label }) {
                            Symbol(Sym.Settings, Modifier.padding(12.dp))
                        }
                    }
                }
            }
            content()
        }
    }
}
