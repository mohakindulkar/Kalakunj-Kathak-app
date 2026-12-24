package app.avartan.ui.student

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Account
import app.avartan.data.Book
import app.avartan.data.ClassData
import app.avartan.data.Classes
import app.avartan.data.DueState
import app.avartan.data.Institute
import app.avartan.data.Ledger
import app.avartan.data.PayStatus
import app.avartan.data.Role
import app.avartan.data.Shelf
import app.avartan.data.Slot
import app.avartan.data.Student
import app.avartan.net.Online
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.dayFull
import app.avartan.ui.dayLabel
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.mediumDate
import app.avartan.ui.money
import app.avartan.ui.monthList
import app.avartan.ui.monthYear
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.DeleteButton
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.parts.TabPage
import app.avartan.ui.parts.TabShell
import app.avartan.ui.parts.TabSpec
import app.avartan.ui.settings.lastTalk
import app.avartan.ui.settings.online
import app.avartan.ui.teacher.AttendanceSummary
import app.avartan.ui.teacher.FeeSummary
import app.avartan.ui.teacher.MonthGrid
import app.avartan.ui.teacher.NoticeCard
import app.avartan.ui.teacher.SampleNote
import app.avartan.ui.teacher.Strip
import app.avartan.ui.teacher.UpdateNote
import app.avartan.ui.teacher.nowTicking
import app.avartan.ui.teacher.shelf
import app.avartan.ui.teacher.whenText
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.hero
import app.avartan.ui.theme.onHero
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Whoever this phone belongs to. */
@Composable
fun me(): Student? = classData().student(LocalRepo.current.prefs.collectAsState().value.studentId)

@Composable
fun StudentHome(nav: Nav, jump: MutableStateFlow<String?>) {
    val data = classData()
    val repo = LocalRepo.current
    val s = me()
    if (s == null) {
        // The class on this phone was cleared underneath us; go back to choosing.
        LaunchedEffect(Unit) { if (repo.prefs.value.role == Role.Student) repo.leave() }
        return
    }
    val today = repo.today()
    val a = remember(data, s.id, today) { Ledger.account(data, s, today) }
    val unread = data.noticesFor(s).count { s.id !in it.readBy }
    var tab by rememberSaveable { mutableStateOf("home") }
    TabShell(
        listOf(
            TabSpec("home", stringResource(R.string.tab_home), Sym.Home),
            TabSpec("classes", stringResource(R.string.tab_classes), Sym.CalendarMonth),
            TabSpec("fees", stringResource(R.string.tab_fees), Sym.Payments, a.open.size),
            TabSpec("notices", stringResource(R.string.tab_notices), Sym.Campaign, unread),
            TabSpec("study", stringResource(R.string.tab_study), Sym.MenuBook),
        ),
        tab, { tab = it }, jump,
    ) { t, pad ->
        when (t) {
            "classes" -> ClassesTab(nav, pad, data, s)
            "fees" -> MyFeesTab(nav, pad, data, s, a)
            "notices" -> MyNoticesTab(nav, pad, data, s)
            "study" -> MyStudyTab(nav, pad, data, s)
            else -> HomeTab(nav, pad, data, s, a) { tab = it }
        }
    }
}

@Composable
private fun HomeTab(nav: Nav, pad: PaddingValues, data: ClassData, s: Student, a: Account, onTab: (String) -> Unit) {
    val repo = LocalRepo.current
    val now = nowTicking()
    val today = now.toLocalDate()
    val i = data.institute ?: return
    val next = remember(data, now) { Classes.next(data, now, s.batchId) }
    val fresh = data.noticesFor(s).filter { it.pinned || s.id !in it.readBy }.take(2)
    TabPage(pad, stringResource(R.string.hello_x, s.first), i.name, { nav.go(Route.Settings) }) {
        item(key = "update") { UpdateNote(nav) }
        if (i.sample) item(key = "sample") { SampleNote(nav) }
        if (repo.prefs.value.book == Book.Joined) {
            if (data.students.size > 1) item(key = "who") {
                Chips(data.students.sortedBy { it.name }.map { it.id to it.first }, { it == s.id }, repo::lookAt)
                Spacer(Modifier.height(14.dp))
            }
            item(key = "sync") { SyncNote(nav, data, s, today) }
        }
        item(key = "fee") { Box(Modifier.spot("fee")) { FeeCard(nav, a, i) } }
        if (next != null) item(key = "next") { Spacer(Modifier.height(12.dp)); Box(Modifier.spot("next")) { NextClassCard(nav, next, now) } }
        if (fresh.isNotEmpty()) {
            item(key = "news") { Heading(stringResource(R.string.latest), action = stringResource(R.string.see_all), onAction = { onTab("notices") }) }
            fresh.forEach { n -> item(key = n.id) { NoticeCard(n, today, unread = s.id !in n.readBy) } }
        }
        item(key = "att") {
            Heading(stringResource(R.string.my_attendance), action = stringResource(R.string.see_all), onAction = { nav.go(Route.MyAttendance) })
            AttendanceSummary(s, remember(data, s.id) { Classes.attendance(data, s) })
        }
        item(key = "where") { ClassInfo(i) }
    }
}

/** This phone knows what the teacher last sent it, so it says when that was and how to get more. */
@Composable
private fun SyncNote(nav: Nav, data: ClassData, s: Student, today: LocalDate) {
    val at = Instant.ofEpochMilli(data.passes[s.id] ?: 0).atZone(ZoneId.systemDefault())
    val said = "${LocalContext.current.dayLabel(at.toLocalDate(), today)}, ${clockTime(at.toLocalTime())}"
    val online = online()
    val talk = online?.state?.collectAsState()?.value
    // The teacher's phone writes to this one by itself, so there is nothing to ask for.
    if (online != null && talk != null && talk.topics.isNotEmpty()) {
        val away = online.reach.collectAsState().value == Online.Reach.Away
        val scope = rememberCoroutineScope()
        val then = lastTalk(talk, LocalRepo.current)
        return Strip(if (away) Sym.CloudOff else Sym.CheckCircle, stringResource(if (away) R.string.sync_away else R.string.sync_fine, then), MaterialTheme.colorScheme.surfaceContainer) { scope.launch { online.sync() } }
    }
    Strip(Sym.Refresh, stringResource(R.string.last_update, said), MaterialTheme.colorScheme.surfaceContainer) { nav.go(Route.Join) }
}

@Composable
private fun FeeCard(nav: Nav, a: Account, i: Institute) {
    val c = MaterialTheme.colorScheme
    val st = LocalStatus.current
    val teacher = i.teacher.substringBefore(' ')
    val waiting = a.claimed > 0 && a.claimed >= a.outstanding
    when {
        waiting -> Surface(shape = MaterialTheme.shapes.extraLarge, color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(Sym.HourglassTop, size = 28.dp, fill = 1f)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(stringResource(R.string.waiting_title, money(a.claimed)), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.waiting_body, teacher), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        a.outstanding > 0 -> Surface(shape = MaterialTheme.shapes.extraLarge, color = c.hero, contentColor = c.onHero, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.fees_for, monthList(a.open.map { it.month })), style = MaterialTheme.typography.titleMedium)
                Text(money(a.outstanding), style = MaterialTheme.typography.displayMedium)
                val oldest = a.oldestOpen
                if (oldest != null) Text(
                    stringResource(if (oldest.state == DueState.Overdue) R.string.was_due else R.string.due_by, mediumDate(oldest.dueOn)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(18.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button({ nav.go(Route.Pay()) }, modifier = Modifier.height(54.dp), shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = c.tertiaryContainer, contentColor = c.onTertiaryContainer)) {
                        Symbol(Sym.CurrencyRupee, size = 22.dp, fill = 1f); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.pay_now))
                    }
                    // An online payment marks itself: a second button would only make people wonder.
                    if (online()?.state?.collectAsState()?.value?.gateway != "live") TextButton({ nav.go(Route.Pay(claim = true)) }, Modifier.height(54.dp), colors = ButtonDefaults.textButtonColors(contentColor = c.onHero)) { Text(stringResource(R.string.already_paid)) }
                }
            }
        }
        else -> Surface(shape = MaterialTheme.shapes.extraLarge, color = st.paidBg, contentColor = st.paid, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(Sym.CheckCircle, size = 28.dp, fill = 1f)
                Spacer(Modifier.width(16.dp))
                Text(a.paidThrough?.let { stringResource(R.string.paid_through, monthYear(it)) } ?: stringResource(R.string.nothing_due), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun NextClassCard(nav: Nav, slot: Slot, now: LocalDateTime) {
    val c = MaterialTheme.colorScheme
    val today = slot.date == now.toLocalDate()
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Text(whenText(slot, now), style = MaterialTheme.typography.titleSmall, color = c.primary)
            Text(slot.batch.name, style = MaterialTheme.typography.headlineSmall)
            val place = slot.batch.place.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
            Text(stringResource(R.string.class_line, clockTime(slot.batch.start), clockTime(slot.batch.end)) + place, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
            if (today) {
                Spacer(Modifier.height(16.dp))
                SoftButton(stringResource(R.string.show_pass), { nav.go(Route.MyPass) }, Modifier.heightIn(min = 52.dp), Sym.QrCode2)
            }
        }
    }
}

@Composable
private fun ClassInfo(i: Institute) {
    val ctx = LocalContext.current
    Heading(stringResource(R.string.about_class))
    val soon = i.address.isBlank() && i.mapsLink.isBlank()
    val n = if (i.phone.isNotBlank()) 3 else 2
    GroupRow(0, n, i.teacher, sub = i.credentials.ifBlank { i.subject }, leading = { SymTile(Sym.School) })
    GroupRow(
        1, n, if (soon) stringResource(R.string.location_soon) else i.address.ifBlank { stringResource(R.string.open_map) },
        sub = stringResource(R.string.where_we_meet), leading = { SymTile(Sym.LocationOn) },
        trailing = if (soon) null else ({ Symbol(Sym.Map, tint = MaterialTheme.colorScheme.primary, fill = 1f) }),
        onClick = if (soon) null else ({ Send.map(ctx, "${i.name}, ${i.address}", i.mapsLink) }),
    )
    if (i.phone.isNotBlank()) GroupRow(2, n, i.phone, sub = stringResource(R.string.call_teacher), leading = { SymTile(Sym.Call) }, onClick = { Send.call(ctx, i.phone) })
}

// ---- Classes: what's coming, and what was missed

@Composable
private fun ClassesTab(nav: Nav, pad: PaddingValues, data: ClassData, s: Student) {
    val ctx = LocalContext.current
    val today = LocalRepo.current.today()
    val st = LocalStatus.current
    val coming = remember(data, today) { (0L..13L).flatMap { d -> Classes.on(data, today.plusDays(d)).filter { it.batch.id == s.batchId } } }
    val exams = data.examsFor(s)
    TabPage(pad, stringResource(R.string.tab_classes), data.batchOf(s)?.name, { nav.go(Route.Settings) }) {
        item(key = "pass") { MainButton(stringResource(R.string.show_pass), { nav.go(Route.MyPass) }, Modifier.spot("pass"), sym = Sym.QrCode2) }
        item(key = "coming") { Heading(stringResource(R.string.next_two_weeks)) }
        if (coming.isEmpty()) item(key = "none") { EmptyNote(Sym.CalendarMonth, stringResource(R.string.no_classes), stringResource(R.string.no_classes_body)) }
        coming.forEachIndexed { i, slot ->
            item(key = "c-${slot.date}") {
                GroupRow(
                    i, coming.size, if (slot.date <= today.plusDays(1)) ctx.dayLabel(slot.date, today) else dayFull(slot.date.dayOfWeek), if (i == 0) Modifier.spot("coming") else Modifier, sub = stringResource(R.string.class_line, clockTime(slot.batch.start), clockTime(slot.batch.end)),
                    leading = { DateTile(slot.date, slot.cancelled) },
                    trailing = { if (slot.cancelled) Pill(stringResource(R.string.cancelled), st.late, st.lateBg) },
                )
            }
        }
        if (exams.isNotEmpty()) {
            item(key = "exams") { Heading(stringResource(R.string.exams)) }
            exams.forEachIndexed { i, e ->
                item(key = e.id) {
                    val got = e.marks[s.id]
                    GroupRow(
                        i, exams.size, e.title, sub = listOfNotNull(ctx.dayLabel(e.date, today), e.remarks[s.id]).joinToString("\n"), leading = { DateTile(e.date, false) },
                        trailing = { if (got != null) Text(stringResource(R.string.n_slash_m, got, e.outOf), style = MaterialTheme.typography.titleLarge) },
                    )
                }
            }
        }
        val missed = Classes.history(data, s).filter { it.second == app.avartan.data.Mark.Absent && it.first.topic.isNotBlank() }.takeLast(3).asReversed()
        if (missed.isNotEmpty()) {
            item(key = "catch") { Heading(stringResource(R.string.catch_up)) }
            missed.forEachIndexed { i, (sess, _) ->
                item(key = "m-${sess.date}") { GroupRow(i, missed.size, sess.topic, sub = stringResource(R.string.taught_on, ctx.dayLabel(sess.date, today)), leading = { SymTile(Sym.MusicNote) }) }
            }
        }
    }
}

@Composable
private fun DateTile(d: LocalDate, off: Boolean) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = if (off) c.surfaceContainerHighest else c.primaryContainer, contentColor = if (off) c.onSurfaceVariant else c.onPrimaryContainer, modifier = Modifier.size(50.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleMedium)
            Text(app.avartan.ui.dayShort(d.dayOfWeek), style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ---- Fees

@Composable
private fun MyFeesTab(nav: Nav, pad: PaddingValues, data: ClassData, s: Student, a: Account) {
    val repo = LocalRepo.current
    val pays = data.payments.filter { it.studentId == s.id && it.status == PayStatus.Confirmed }.sortedByDescending { it.receipt ?: 0 }
    val waiting = data.payments.filter { it.studentId == s.id && it.status == PayStatus.Claimed }
    TabPage(pad, stringResource(R.string.tab_fees), stringResource(R.string.fee_a_month, money(a.monthlyFee)), { nav.go(Route.Settings) }) {
        item(key = "sum") {
            FeeSummary(a)
            Spacer(Modifier.height(12.dp))
            MainButton(stringResource(if (a.outstanding > 0) R.string.pay_now else R.string.pay_ahead), { nav.go(Route.Pay()) }, sym = Sym.CurrencyRupee)
        }
        if (waiting.isNotEmpty()) {
            item(key = "wait") { Heading(stringResource(R.string.waiting_for_ok)) }
            waiting.forEachIndexed { i, p ->
                item(key = p.id) { GroupRow(i, waiting.size, money(p.amount), sub = "${mediumDate(p.date)}, ${stringResource(p.mode.label)}", leading = { SymTile(Sym.HourglassTop) }, trailing = { DeleteButton(money(p.amount)) { repo.deletePayment(p.id) } }) }
            }
        }
        item(key = "year") {
            Heading(stringResource(R.string.month_by_month))
            Box(Modifier.spot("months")) { MonthGrid(a.months.takeLast(12), null) }
        }
        item(key = "receipts") { Heading(stringResource(R.string.receipts)) }
        if (pays.isEmpty()) item(key = "no-pays") { EmptyNote(Sym.ReceiptLong, stringResource(R.string.no_receipts), stringResource(R.string.no_receipts_body)) }
        pays.forEachIndexed { i, p ->
            item(key = p.id) {
                GroupRow(
                    i, pays.size, money(p.amount), if (i == 0) Modifier.spot("receipts") else Modifier, sub = monthList(a.coverage[p.id].orEmpty()) + "\n" + mediumDate(p.date) + ", " + stringResource(p.mode.label),
                    leading = { SymTile(Sym.ReceiptLong) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Receipt(p.id)) },
                )
            }
        }
    }
}

// ---- Notices and study

@Composable
private fun MyNoticesTab(nav: Nav, pad: PaddingValues, data: ClassData, s: Student) {
    val repo = LocalRepo.current
    val list = data.noticesFor(s).sortedWith(compareByDescending<app.avartan.data.Notice> { it.pinned }.thenByDescending { it.postedAt })
    // Keep what was new highlighted while the page is open, even though opening it marks it read.
    val fresh = remember { list.filter { s.id !in it.readBy }.map { it.id }.toSet() }
    LaunchedEffect(list.size) { repo.markRead(s.id, list.map { it.id }) }
    TabPage(pad, stringResource(R.string.tab_notices), onSettings = { nav.go(Route.Settings) }) {
        if (list.isEmpty()) item { EmptyNote(Sym.Campaign, stringResource(R.string.no_notices), stringResource(R.string.no_notices_student)) }
        list.forEach { n -> item(key = n.id) { NoticeCard(n, repo.today(), unread = n.id in fresh) } }
    }
}

@Composable
private fun MyStudyTab(nav: Nav, pad: PaddingValues, data: ClassData, s: Student) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.Lessons) }
    val today = LocalRepo.current.today()
    TabPage(pad, stringResource(R.string.tab_study), onSettings = { nav.go(Route.Settings) }) {
        item(key = "shelves") {
            Chips(Shelf.entries.map { it to stringResource(it.label) }, { it == shelf }, { shelf = it }, Modifier.spot("shelves"))
            Spacer(Modifier.height(16.dp))
        }
        shelf(data, data.materialsFor(s), shelf, today, false) { }
    }
}
