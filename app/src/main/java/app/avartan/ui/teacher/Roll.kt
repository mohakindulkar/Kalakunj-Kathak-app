package app.avartan.ui.teacher

import app.avartan.ui.guide.spot
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Checkin
import app.avartan.data.Mark
import app.avartan.data.Repo
import app.avartan.data.Slot
import app.avartan.data.Student
import app.avartan.notify.Notifier
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.longDay
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.MarkTile
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.QrReader
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.Symbol
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import java.time.LocalDate

/**
 * Attendance the quick way: everyone starts as here, and you tap the few who aren't. A class of
 * fifteen with two away is two taps and Save.
 */
@Composable
fun RollPage(nav: Nav, batchId: String, date: LocalDate) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val batch = data.batch(batchId)
    val session = data.session(batchId, date)
    val haptic = LocalHapticFeedback.current
    val students = remember(data, batchId, date) { data.inBatch(batchId).filter { it.joined <= date || session?.marks?.containsKey(it.id) == true } }
    // Survives a turned phone or a call in the middle of the roll.
    val marks = rememberSaveable(session, students.map { it.id }, saver = MarksSaver) {
        mutableStateMapOf<String, Mark>().apply { students.forEach { put(it.id, session?.marks?.get(it.id) ?: Mark.Present) } }
    }
    var topic by rememberSaveable(session?.topic) { mutableStateOf(session?.topic.orEmpty()) }
    var saved by rememberSaveable { mutableStateOf(false) }

    if (batch == null) return Gone(nav)
    val here = students.count { marks[it.id] != Mark.Absent }
    val away = students.filter { marks[it.id] == Mark.Absent }

    Page(
        batch.name, nav::back,
        bottom = if (students.isEmpty() || session?.cancelled == true) null else ({
            if (saved) MainButton(stringResource(R.string.done), nav::back, sym = Sym.Check)
            else MainButton(
                if (away.isEmpty()) stringResource(R.string.save_everyone) else pluralStringResource(R.plurals.save_roll, away.size, here, away.size),
                {
                    repo.saveSession(batchId, date, marks.toMap(), topic)
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    Notifier.clear(ctx, "attendance", 3)
                    Notifier.live(ctx, Slot(batch, date, repo.data.value.session(batchId, date)), students.size, repo.now())
                    if (away.isEmpty()) nav.back() else saved = true
                },
                sym = Sym.HowToReg,
            )
        }),
    ) {
        item {
            Text("${longDay(date)}, ${clockTime(batch.start)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
        }
        when {
            session?.cancelled == true -> item {
                EmptyNote(Sym.EventBusy, stringResource(R.string.class_cancelled), stringResource(R.string.class_cancelled_body), action = stringResource(R.string.class_back_on)) { repo.restoreClass(batchId, date) }
            }
            students.isEmpty() -> item {
                EmptyNote(Sym.PersonAdd, stringResource(R.string.batch_empty), stringResource(R.string.batch_empty_body), action = stringResource(R.string.add_student)) { nav.go(Route.EditStudent(batchId = batchId)) }
            }
            saved -> {
                item {
                    Text(stringResource(R.string.roll_saved), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.n_of_m_here, here, students.size), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Heading(stringResource(R.string.tell_families))
                }
                away.forEachIndexed { i, s ->
                    item(key = s.id) {
                        val text = stringResource(R.string.absent_message, s.first, batch.name, data.institute?.name.orEmpty()) +
                            topic.takeIf { it.isNotBlank() }?.let { "\n" + stringResource(R.string.absent_topic, it) }.orEmpty()
                        GroupRow(i, away.size, s.name, leading = { Avatar(s, 44.dp) }, trailing = { SoftButton(stringResource(R.string.message), { Send.message(ctx, s.phone, text) }, sym = Sym.Chat) })
                    }
                }
            }
            else -> {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AnimatedContent(here, label = "here") { Text(stringResource(R.string.n_of_m_here, it, students.size), style = MaterialTheme.typography.headlineMedium) }
                            Text(stringResource(R.string.roll_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (date == repo.today()) {
                            Spacer(Modifier.width(12.dp))
                            SoftButton(stringResource(R.string.scan), { nav.go(Route.ScanPasses(batchId, date.toString())) }, Modifier.spot("scan"), sym = Sym.QrCodeScanner)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
                students.chunked(3).forEach { row ->
                    item(key = row.first().id) {
                        val line = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        Row(if (row.first() == students.first()) line.spot("tiles") else line, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { s ->
                                MarkTile(s, marks[s.id] ?: Mark.Present, Modifier.weight(1f), onTap = {
                                    val next = if (marks[s.id] == Mark.Present) Mark.Absent else Mark.Present
                                    marks[s.id] = next
                                    haptic.performHapticFeedback(if (next == Mark.Present) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                }, onLong = {
                                    marks[s.id] = Mark.Late
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                })
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(16.dp))
                    Field(topic, { topic = it }, stringResource(R.string.covered), hint = stringResource(R.string.covered_hint))
                }
            }
        }
    }
}

private val MarksSaver = listSaver<SnapshotStateMap<String, Mark>, String>(
    save = { m -> m.map { "${it.value.name} ${it.key}" } },
    restore = { l -> mutableStateMapOf(*l.map { it.substringAfter(' ') to Mark.valueOf(it.substringBefore(' ')) }.toTypedArray()) },
)

/**
 * The hands-free way: prop the phone by the door and students hold up their passes as they walk
 * in. Whoever is scanned is here; the rest of the batch is away until they are.
 */
@Composable
fun ScanPage(nav: Nav, batchId: String, date: LocalDate) {
    val repo = LocalRepo.current
    val data = classData()
    val batch = data.batch(batchId)
    val students = data.inBatch(batchId)
    val session = data.session(batchId, date)
    val haptic = LocalHapticFeedback.current
    val scan = rememberScanner(repo, batchId, date)
    val status = LocalStatus.current
    if (batch == null) return Gone(nav)
    val here = students.filter { s -> session?.marks?.get(s.id).let { it != null && it != Mark.Absent } }

    Page(stringResource(R.string.scan_title), nav::back, bottom = { MainButton(stringResource(R.string.done), nav::back, sym = Sym.Check) }) {
        item {
            QrReader(Modifier.fillMaxWidth().height(320.dp)) { text ->
                when (scan.take(text)) {
                    is Scan.Welcome -> haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    is Scan.Stale, Scan.Stranger, is Scan.OtherBatch -> haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    else -> Unit
                }
            }
            Spacer(Modifier.height(14.dp))
            AnimatedContent(scan.last, label = "scan") { r ->
                val (text, bg, fg) = when (r) {
                    is Scan.Welcome -> Triple(stringResource(if (r.late) R.string.scan_late else R.string.scan_welcome, r.student.first), status.paidBg, status.paid)
                    is Scan.Already -> Triple(stringResource(R.string.scan_already, r.student.first), status.paidBg, status.paid)
                    is Scan.Stale -> Triple(stringResource(R.string.scan_stale, r.student.first), status.lateBg, status.late)
                    is Scan.OtherBatch -> Triple(stringResource(R.string.scan_other, r.student.first), status.dueBg, status.due)
                    Scan.Stranger -> Triple(stringResource(R.string.scan_unknown), status.lateBg, status.late)
                    null -> Triple(stringResource(R.string.scan_hint), MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = MaterialTheme.shapes.large, color = bg, contentColor = fg, modifier = Modifier.fillMaxWidth()) {
                    Text(text, Modifier.padding(horizontal = 18.dp, vertical = 16.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            Heading(stringResource(R.string.n_of_m_here, here.size, students.size))
        }
        here.forEachIndexed { i, s ->
            item(key = s.id) {
                GroupRow(i, here.size, s.name, Modifier.animateItem(), leading = { Avatar(s, 44.dp) },
                    trailing = { Symbol(Sym.CheckCircle, tint = status.paid, fill = 1f) })
            }
        }
    }
}

sealed interface Scan {
    data class Welcome(val student: Student, val late: Boolean) : Scan
    data class Already(val student: Student) : Scan
    data class Stale(val student: Student) : Scan
    data class OtherBatch(val student: Student) : Scan
    data object Stranger : Scan
}

/** Marks students as their passes are read. Kept apart from the camera so it can be tested. */
class Scanner(private val repo: Repo, private val batchId: String, private val date: LocalDate, private val beep: () -> Unit) {
    var last by mutableStateOf<Scan?>(null)
        private set
    private var lastText = ""
    private var lastAt by mutableLongStateOf(0L)

    /** Null while the camera is still looking at the same pass. */
    fun take(text: String): Scan? {
        val now = repo.millis()
        if (text == lastText && now - lastAt < 4000) return null
        lastText = text
        lastAt = now
        val data = repo.data.value
        val r = when (val v = Checkin.verify(text, data.active, now)) {
            Checkin.Result.Unknown -> Scan.Stranger
            is Checkin.Result.Stale -> Scan.Stale(v.student)
            is Checkin.Result.Ok -> mark(v.student)
        }
        last = r
        if (r is Scan.Welcome) beep()
        return r
    }

    private fun mark(s: Student): Scan {
        if (s.batchId != batchId) return Scan.OtherBatch(s)
        val data = repo.data.value
        val old = data.session(batchId, date)
        if (old?.marks?.get(s.id).let { it != null && it != Mark.Absent }) return Scan.Already(s)
        val batch = data.batch(batchId) ?: return Scan.Stranger
        // Ten minutes of grace, then an arrival counts as late.
        val late = repo.now() > date.atTime(batch.start).plusMinutes(10)
        val marks = data.inBatch(batchId).associate { it.id to (old?.marks?.get(it.id) ?: Mark.Absent) } + (s.id to if (late) Mark.Late else Mark.Present)
        repo.saveSession(batchId, date, marks, old?.topic.orEmpty())
        return Scan.Welcome(s, late)
    }
}

@Composable
private fun rememberScanner(repo: Repo, batchId: String, date: LocalDate): Scanner {
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    return remember(batchId, date) { Scanner(repo, batchId, date) { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 160) } }
}
