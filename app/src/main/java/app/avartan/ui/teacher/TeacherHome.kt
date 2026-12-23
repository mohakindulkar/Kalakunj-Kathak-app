package app.avartan.ui.teacher

import app.avartan.ui.theme.onHero
import app.avartan.ui.theme.hero
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Classes
import app.avartan.data.DueState
import app.avartan.data.Ledger
import app.avartan.data.Notice
import app.avartan.data.NoticeKind
import app.avartan.data.Slot
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.dayLabel
import app.avartan.ui.longDay
import app.avartan.ui.money
import app.avartan.ui.monthName
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.Bead
import app.avartan.ui.parts.BeadRing
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.SpringCard
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.parts.TabPage
import app.avartan.ui.parts.TabShell
import app.avartan.ui.parts.TabSpec
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import app.avartan.update.UpdateState
import app.avartan.update.Updater
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Duration
import java.time.LocalDateTime
import java.time.YearMonth

@Composable
fun TeacherHome(nav: Nav, jump: MutableStateFlow<String?>) {
    val data = classData()
    var tab by rememberSaveable { mutableStateOf("home") }
    TabShell(
        listOf(
            TabSpec("home", stringResource(R.string.tab_today), Sym.Today),
            TabSpec("students", stringResource(R.string.tab_students), Sym.Groups),
            TabSpec("fees", stringResource(R.string.tab_fees), Sym.Payments, data.claims.size),
            TabSpec("notices", stringResource(R.string.tab_notices), Sym.Campaign),
            TabSpec("study", stringResource(R.string.tab_study), Sym.MenuBook),
        ),
        tab, { tab = it }, jump,
        fab = { t ->
            when (t) {
                "students" -> Fab(stringResource(R.string.add_student), Sym.PersonAdd) { nav.go(Route.EditStudent()) }
                "fees" -> Fab(stringResource(R.string.record_payment), Sym.CurrencyRupee) { nav.go(Route.RecordPayment()) }
                "notices" -> Fab(stringResource(R.string.new_notice), Sym.Campaign) { nav.go(Route.NewNotice()) }
                "study" -> Fab(stringResource(R.string.share_something), Sym.Add) { nav.go(Route.NewMaterial) }
            }
        },
    ) { t, pad ->
        when (t) {
            "students" -> StudentsTab(nav, pad)
            "fees" -> FeesTab(nav, pad)
            "notices" -> NoticesTab(nav, pad)
            "study" -> StudyTab(nav, pad)
            else -> TodayTab(nav, pad) { tab = it }
        }
    }
}

@Composable
private fun Fab(text: String, sym: Sym, onClick: () -> Unit) =
    MediumExtendedFloatingActionButton(onClick, containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Symbol(sym, size = 26.dp, fill = 1f); Spacer(Modifier.width(12.dp)); Text(text, style = MaterialTheme.typography.titleMedium)
    }

/** The time, kept fresh while a screen that shows it is open. */
@Composable
fun nowTicking(): LocalDateTime {
    val repo = LocalRepo.current
    var now by remember { mutableStateOf(repo.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = repo.now() } }
    return now
}

@Composable
private fun TodayTab(nav: Nav, pad: PaddingValues, onTab: (String) -> Unit) {
    val data = classData()
    val now = nowTicking()
    val today = now.toLocalDate()
    val month = YearMonth.from(today)
    val next = remember(data, now) { Classes.next(data, now) }
    val slots = remember(data, today) { Classes.on(data, today) }
    val summary = remember(data, today) { Ledger.month(data, month, today) }
    val slipping = remember(data) { Classes.slipping(data) }
    // Classes from the last week nobody marked: easy to forget, hard to reconstruct later.
    val missed = remember(data, today) {
        (1L..7L).flatMap { Classes.on(data, today.minusDays(it)) }
            .filter { !it.cancelled && !it.taken && data.inBatch(it.batch.id).any { s -> s.joined <= it.date } }
    }
    var cancelling by remember { mutableStateOf<Slot?>(null) }

    TabPage(pad, data.institute?.name.orEmpty(), longDay(today), { nav.go(Route.Settings) }) {
        item(key = "update") { UpdateNote(nav) }
        if (data.institute?.sample == true) item(key = "sample") { SampleNote(nav) }
        item(key = "next") {
            when {
                data.batches.isEmpty() -> EmptyNote(Sym.Groups2, stringResource(R.string.no_batches), stringResource(R.string.no_batches_body), action = stringResource(R.string.add_batch)) { nav.go(Route.EditBatch()) }
                next != null -> NextClass(nav, next, now) { cancelling = next }
            }
        }
        if (data.active.isEmpty() && data.batches.isNotEmpty()) item(key = "nobody") {
            EmptyNote(Sym.PersonAdd, stringResource(R.string.no_students), stringResource(R.string.no_students_body), action = stringResource(R.string.add_student)) { nav.go(Route.EditStudent()) }
        }
        val others = slots.filter { it.batch.id != next?.batch?.id || it.date != next.date }
        if (others.isNotEmpty()) {
            item(key = "also") { Heading(stringResource(R.string.also_today)) }
            others.forEachIndexed { i, s -> item(key = "slot-${s.batch.id}") { SlotRow(nav, s, i, others.size, data.inBatch(s.batch.id).size) } }
        }
        if (missed.isNotEmpty()) {
            item(key = "missed") { Heading(stringResource(R.string.not_marked)) }
            missed.take(4).forEachIndexed { i, s ->
                item(key = "missed-${s.batch.id}-${s.date}") {
                    GroupRow(i, minOf(missed.size, 4), s.batch.name, sub = LocalContext.current.dayLabel(s.date, today), leading = { SymTile(Sym.HowToReg) },
                        trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Roll(s.batch.id, s.date.toString())) })
                }
            }
        }
        if (data.active.isNotEmpty()) item(key = "fees") { FeesCard(nav, summary, data.claims.size) { onTab("fees") } }
        if (slipping.isNotEmpty()) {
            item(key = "slipping") { Heading(stringResource(R.string.worth_a_call)) }
            slipping.take(3).forEachIndexed { i, (s, n) ->
                item(key = "slip-${s.id}") {
                    GroupRow(i, minOf(slipping.size, 3), s.name, sub = pluralStringResource(R.plurals.missed_last, n, n), leading = { Avatar(s, 44.dp) },
                        trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.StudentPage(s.id)) })
                }
            }
        }
    }

    cancelling?.let { slot -> CancelDialog(slot, onClose = { cancelling = null }) }
}

@Composable
fun SampleNote(nav: Nav) = Strip(Sym.TouchApp, stringResource(R.string.sample_note), MaterialTheme.colorScheme.secondaryContainer) { nav.go(Route.Settings) }

/** Only there when a newer version has been found. */
@Composable
fun UpdateNote(nav: Nav) {
    val s by Updater.state.collectAsStateWithLifecycle()
    (s as? UpdateState.Available)?.let { Strip(Sym.SystemUpdate, stringResource(R.string.version_ready, it.release.versionName), MaterialTheme.colorScheme.tertiaryContainer) { nav.go(Route.Settings) } }
}

@Composable
private fun Strip(sym: Sym, text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = color, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(sym, fill = 1f)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NextClass(nav: Nav, slot: Slot, now: LocalDateTime, onCancel: () -> Unit) {
    val data = classData()
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val total = data.inBatch(slot.batch.id).size
    val on = now >= slot.startsAt
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.hero, contentColor = c.onHero, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp)) {
            Text(whenText(slot, now), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(slot.batch.name, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            val place = slot.batch.place.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
            Text(stringResource(R.string.class_line, clockTime(slot.batch.start), clockTime(slot.batch.end)) + place, style = MaterialTheme.typography.bodyLarge)
            Text(if (slot.taken) stringResource(R.string.n_of_m_here, slot.here, total) else pluralStringResource(R.plurals.students, total, total), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            val today = slot.date == now.toLocalDate()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (today) Button(
                    { nav.go(Route.Roll(slot.batch.id, slot.date.toString())) }, modifier = Modifier.height(54.dp), shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.tertiaryContainer, contentColor = c.onTertiaryContainer),
                ) { Symbol(Sym.HowToReg, size = 22.dp, fill = 1f); Spacer(Modifier.width(8.dp)); Text(stringResource(if (slot.taken) R.string.change_attendance else R.string.take_attendance)) }
                if (!on && !slot.taken) TextButton(onCancel, Modifier.height(54.dp), colors = ButtonDefaults.textButtonColors(contentColor = c.onPrimary)) { Text(stringResource(R.string.cancel_class)) }
            }
            if (!today) Text(ctx.getString(R.string.nothing_until, ctx.dayLabel(slot.date, now.toLocalDate())), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun whenText(slot: Slot, now: LocalDateTime): String {
    val ctx = LocalContext.current
    val mins = Duration.between(now, slot.startsAt).toMinutes().toInt()
    return when {
        now >= slot.startsAt -> stringResource(R.string.on_now)
        mins < 1 -> stringResource(R.string.starting_now)
        mins < 60 -> pluralStringResource(R.plurals.starts_in_min, mins, mins)
        slot.date == now.toLocalDate() -> stringResource(R.string.next_today)
        else -> stringResource(R.string.next_on, ctx.dayLabel(slot.date, now.toLocalDate()))
    }
}

@Composable
private fun SlotRow(nav: Nav, s: Slot, i: Int, n: Int, total: Int) {
    val st = LocalStatus.current
    GroupRow(
        i, n, s.batch.name, sub = stringResource(R.string.class_line, clockTime(s.batch.start), clockTime(s.batch.end)),
        leading = { SymTile(if (s.cancelled) Sym.EventBusy else Sym.Schedule) },
        trailing = {
            when {
                s.cancelled -> Pill(stringResource(R.string.cancelled), st.late, st.lateBg)
                s.taken -> Pill(stringResource(R.string.n_of_m_here, s.here, total), st.paid, st.paidBg, Sym.Check)
                else -> Pill(stringResource(R.string.mark), st.due, st.dueBg)
            }
        },
        onClick = { nav.go(Route.Roll(s.batch.id, s.date.toString())) },
    )
}

@Composable
private fun FeesCard(nav: Nav, m: app.avartan.data.MonthSummary, claims: Int, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 24.dp)) {
        SpringCard(onOpen, Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                FeeRing(m, Modifier.size(132.dp), backing = c.surfaceContainer) {
                    Text(stringResource(R.string.n_slash_m, m.settled.size, m.rows.size), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.month_fees, monthName(m.month)), style = MaterialTheme.typography.titleMedium)
                    Text(money(m.collected), style = MaterialTheme.typography.headlineMedium)
                    Text(if (m.toCome == 0) stringResource(R.string.all_in) else stringResource(R.string.to_come, money(m.toCome)), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
        }
        if (claims > 0) {
            Spacer(Modifier.height(8.dp))
            Surface(onClick = onOpen, shape = MaterialTheme.shapes.large, color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Symbol(Sym.HourglassTop, fill = 1f); Spacer(Modifier.width(12.dp))
                    Text(pluralStringResource(R.plurals.claims_waiting, claims, claims), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Symbol(Sym.ChevronRight)
                }
            }
        }
    }
}

/** One bead per student: solid once they've settled the month, hollow while they haven't. */
@Composable
fun FeeRing(m: app.avartan.data.MonthSummary, modifier: Modifier, backing: androidx.compose.ui.graphics.Color, onTap: ((Int) -> Unit)? = null, center: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val s = LocalStatus.current
    val rows = m.settled + m.open
    BeadRing(
        rows.map {
            when {
                it.due.state == DueState.Waived -> Bead(it.student.id, c.outline, 1f)
                it.due.state == DueState.Paid -> Bead(it.student.id, c.primary, 1f)
                it.due.state == DueState.Overdue -> Bead(it.student.id, s.late, if (it.due.partly) 0.5f else 0f)
                else -> Bead(it.student.id, s.due, if (it.due.partly) 0.5f else 0f)
            }
        },
        stringResource(R.string.n_of_m_paid, m.settled.size, m.rows.size), modifier, backing = backing, onTap = onTap,
    ) { Column(horizontalAlignment = Alignment.CenterHorizontally) { center() } }
}

@Composable
private fun CancelDialog(slot: Slot, onClose: () -> Unit) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val day = ctx.dayLabel(slot.date, repo.today())
    val title = stringResource(R.string.cancel_notice_title, slot.batch.name, day)
    val body = stringResource(R.string.cancel_notice_body, clockTime(slot.batch.start), data.institute?.teacher.orEmpty())
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Symbol(Sym.EventBusy, size = 30.dp, fill = 1f) },
        title = { Text(stringResource(R.string.cancel_q, slot.batch.name)) },
        text = { Text(stringResource(R.string.cancel_explain)) },
        confirmButton = {
            Button({
                repo.cancelClass(slot.batch.id, slot.date, Notice("", title, body, NoticeKind.Cancelled, setOf(slot.batch.id), 0))
                onClose()
                Send.share(ctx, "$title\n$body")
            }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel_and_tell)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.keep_class)) } },
    )
}
