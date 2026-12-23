package app.avartan.ui.welcome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.ui.money
import app.avartan.ui.parts.Bead
import app.avartan.ui.parts.BeadRing
import app.avartan.ui.parts.MarkTile
import app.avartan.ui.parts.QrImage
import app.avartan.ui.parts.ShapeBadge
import app.avartan.ui.parts.Symbol
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import app.avartan.data.Mark
import app.avartan.data.Student
import java.time.LocalDate

// Each scene is the real component from inside the app, running on its own for a moment.

private val people = listOf("Aarohi", "Riya", "Kavya", "Swara", "Rucha", "Nidhi").mapIndexed { i, n ->
    Student("tour-$i", "", n, "", joined = LocalDate.of(2026, 1, 1))
}

@Composable
internal fun RollScene() {
    val t = ticks(8, 700, 5)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        people.chunked(3).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEachIndexed { i, s ->
                    val at = r * 3 + i
                    MarkTile(s, if ((at == 1 && t >= 2) || (at == 5 && t >= 4)) Mark.Absent else Mark.Present, Modifier.weight(1f), size = 78.dp, onTap = null, onLong = null)
                }
            }
        }
    }
}

@Composable
internal fun FeesScene() {
    val t = ticks(18, 260, 11)
    val c = MaterialTheme.colorScheme
    BeadRing(
        List(18) { Bead(it, if (it < t) c.primary else c.outline, if (it < t) 1f else 0f) },
        stringResource(R.string.tour_t2), Modifier.size(240.dp), backing = c.surfaceContainer,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(money(t * 1500), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.n_of_m_paid, t, 18), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun FakeNotification(sym: Sym, title: String, body: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = c.surfaceContainerLowest, shadowElevation = 2.dp) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(MaterialShapes.Circle, 38.dp, c.primary) { Symbol(sym, size = 21.dp, tint = c.onPrimary, fill = 1f) }
            Spacer(Modifier.width(13.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(body, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ReminderScene() {
    val t = ticks(9, 900, 6)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            Triple(1, R.string.tour_day_1, R.string.tour_n1),
            Triple(3, R.string.tour_day_2, R.string.tour_n2),
            Triple(5, R.string.tour_day_3, R.string.tour_n3),
        ).forEach { (at, day, text) ->
            AnimatedVisibility(t >= at, enter = slideInVertically { -it / 2 } + fadeIn(), exit = fadeOut()) {
                FakeNotification(if (at == 5) Sym.CheckCircle else Sym.Payments, stringResource(text), stringResource(day))
            }
        }
    }
}

@Composable
internal fun PayScene() {
    val t = ticks(7, 800, 5)
    val c = MaterialTheme.colorScheme
    val s = LocalStatus.current
    val paid = t >= 3
    val bg by animateColorAsState(if (paid) s.paidBg else s.lateBg, MaterialTheme.motionScheme.slowEffectsSpec(), label = "bg")
    val fg by animateColorAsState(if (paid) s.paid else s.late, MaterialTheme.motionScheme.slowEffectsSpec(), label = "fg")
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(bg).padding(24.dp)) {
        Text(money(1500), style = MaterialTheme.typography.displayMedium, color = fg)
        Text(stringResource(if (paid) R.string.tour_pay_done else R.string.tour_pay_due), style = MaterialTheme.typography.bodyLarge, color = fg)
        Spacer(Modifier.height(20.dp))
        val press by animateFloatAsState(if (t == 2) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape((28 - 14 * press).dp), color = if (paid) s.paid else c.primary) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                val on = if (paid) bg else c.onPrimary
                Symbol(if (paid) Sym.Check else Sym.CurrencyRupee, size = 22.dp, tint = on, fill = 1f)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (paid) R.string.state_paid else R.string.pay_now), style = MaterialTheme.typography.labelLarge, color = on)
            }
        }
    }
}

@Composable
internal fun PassScene() {
    val t = ticks(4, 1600, 0)
    Box(Modifier.size(236.dp).clip(MaterialTheme.shapes.large)) { QrImage("AVH1:tour:$t-${"KATHAK".drop(t)}", Modifier.size(236.dp)) }
}

@Composable
internal fun NoticeScene() {
    val t = ticks(8, 900, 5)
    val items = remember {
        listOf(Triple(1, R.string.tour_notice_1, Sym.EventBusy), Triple(3, R.string.tour_notice_2, Sym.Celebration))
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (at, text, sym) ->
            AnimatedVisibility(t >= at, enter = slideInVertically { -it / 2 } + fadeIn(), exit = fadeOut()) {
                FakeNotification(sym, stringResource(text), stringResource(R.string.just_now))
            }
        }
    }
}
