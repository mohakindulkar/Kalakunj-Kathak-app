package app.avartan.ui.student

import android.app.Activity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Checkin
import app.avartan.data.Classes
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.classData
import app.avartan.ui.longDay
import app.avartan.ui.monthYear
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.BeadRing
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.QrImage
import app.avartan.ui.parts.Symbol
import app.avartan.ui.teacher.beatBeads
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import kotlinx.coroutines.delay
import java.time.YearMonth

/** Held up at the door. The code changes every 30 seconds, so a screenshot sent to a friend is useless. */
@Composable
fun MyPassPage(nav: Nav) {
    val repo = LocalRepo.current
    val s = me() ?: return Gone(nav)
    val data = classData()
    var now by remember { mutableLongStateOf(repo.millis()) }
    LaunchedEffect(Unit) { while (true) { now = repo.millis(); delay(1000 - now % 1000) } }
    val left = 1f - (now % Checkin.STEP_MS) / Checkin.STEP_MS.toFloat()
    val shown by animateFloatAsState(left, if (left > 0.97f) tween(200) else tween(1000, easing = LinearEasing), label = "left")

    // Scanners like a bright screen; put it back on the way out.
    val window = (LocalContext.current as? Activity)?.window
    DisposableEffect(window) {
        val before = window?.attributes?.screenBrightness ?: -1f
        window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } }
        onDispose { window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = before } } }
    }
    Page(stringResource(R.string.my_pass), nav::back) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(s, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(s.name, style = MaterialTheme.typography.titleLarge)
                        Text(listOfNotNull(data.batchOf(s)?.name, s.code).joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(24.dp))
                QrImage(Checkin.code(s, now), Modifier.size(300.dp).clip(MaterialTheme.shapes.extraLarge))
                Spacer(Modifier.height(22.dp))
                LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.width(260.dp))
                Spacer(Modifier.height(22.dp))
                Text(stringResource(R.string.pass_how), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.pass_why), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun MyAttendancePage(nav: Nav) {
    val repo = LocalRepo.current
    val data = classData()
    val s = me() ?: return Gone(nav)
    val today = repo.today()
    val now = YearMonth.from(today)
    var monthText by rememberSaveable { mutableStateOf(now.toString()) }
    val month = YearMonth.parse(monthText)
    val beats = remember(data, month) { Classes.beats(data, s, month, today) }
    val att = remember(data, month) { Classes.attendance(data, s, month) }
    val first = remember(data) { data.sessions.minOfOrNull { YearMonth.from(it.date) } ?: now }
    val st = LocalStatus.current
    val c = MaterialTheme.colorScheme
    Page(stringResource(R.string.my_attendance), nav::back) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({ monthText = month.minusMonths(1).toString() }, enabled = month > first) { Symbol(Sym.ChevronLeft, label = stringResource(R.string.month_before)) }
                Text(monthYear(month), style = MaterialTheme.typography.titleLarge)
                IconButton({ monthText = month.plusMonths(1).toString() }, enabled = month < now) { Symbol(Sym.ChevronRight, label = stringResource(R.string.month_after)) }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                BeadRing(beatBeads(beats), stringResource(R.string.came_to, att.came, att.held), Modifier.size(248.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(att.percent?.let { "$it%" } ?: "–", style = MaterialTheme.typography.displaySmall)
                        Text(stringResource(R.string.came_to, att.came, att.held), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                }
            }
            Text(stringResource(R.string.bead_a_class), Modifier.fillMaxWidth().padding(bottom = 16.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        val past = beats.filter { it.second != Classes.Beat.Coming }.asReversed()
        past.forEachIndexed { i, (d, b) ->
            item(key = d.toString()) {
                val topic = data.session(s.batchId, d)?.topic.orEmpty()
                GroupRow(i, past.size, longDay(d), sub = topic, trailing = {
                    when (b) {
                        Classes.Beat.Present -> Pill(stringResource(R.string.mark_here), st.paid, st.paidBg, Sym.Check)
                        Classes.Beat.Late -> Pill(stringResource(R.string.mark_late), st.due, st.dueBg, Sym.Schedule)
                        Classes.Beat.Absent -> Pill(stringResource(R.string.mark_away), st.late, st.lateBg, Sym.Close)
                        Classes.Beat.Cancelled -> Pill(stringResource(R.string.cancelled), c.onSurfaceVariant, c.surfaceContainerHighest)
                        else -> Pill(stringResource(R.string.mark_none), c.onSurfaceVariant, c.surfaceContainerHighest)
                    }
                })
            }
        }
    }
}
