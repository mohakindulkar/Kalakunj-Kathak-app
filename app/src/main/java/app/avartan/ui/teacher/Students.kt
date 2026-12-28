package app.avartan.ui.teacher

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Account
import app.avartan.data.Attendance
import app.avartan.data.ClassData
import app.avartan.data.Classes
import app.avartan.data.DueState
import app.avartan.data.Ledger
import app.avartan.data.MonthDue
import app.avartan.data.Passes
import app.avartan.data.PayStatus
import app.avartan.data.Rate
import app.avartan.data.Student
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.carried
import app.avartan.ui.classData
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.mediumDate
import app.avartan.ui.money
import app.avartan.ui.monthList
import app.avartan.ui.monthShort
import app.avartan.ui.monthYear
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.Bead
import app.avartan.ui.parts.BeadRing
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.CornerButton
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.FactRow
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.Fold
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.MoreDetails
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.QrImage
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.StatePill
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.parts.TabPage
import app.avartan.ui.parts.bigText
import app.avartan.ui.settings.online
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.blocks
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@Composable
fun StudentsTab(nav: Nav, pad: PaddingValues) {
    val data = classData()
    val today = LocalRepo.current.today()
    var query by rememberSaveable { mutableStateOf("") }
    var batch by rememberSaveable { mutableStateOf<String?>(null) }
    val accounts = remember(data, today) { data.active.associate { it.id to Ledger.account(data, it, today) } }
    val shown = remember(data, query, batch) { data.active.filter { (batch == null || it.batchId == batch) && (query.isBlank() || it.name.contains(query.trim(), true) || it.code.contains(query.trim(), true)) } }
    val past = remember(data) { data.students.filter { !it.active } }
    val b = blocks.people

    TabPage(
        pad, b, stringResource(R.string.tab_students), pluralStringResource(R.plurals.students, data.active.size, data.active.size),
        { CornerButton(Sym.CalendarMonth, stringResource(R.string.batches), b) { nav.go(Route.Batches) } }, extraBottom = true,
    ) {
        if (data.active.size > 5) item(key = "find") {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.find_student)) },
                leadingIcon = { Symbol(Sym.Search) }, singleLine = true, shape = MaterialTheme.shapes.large,
                trailingIcon = if (query.isEmpty()) null else ({ IconButton({ query = "" }) { Symbol(Sym.Close, label = stringResource(R.string.clear)) } }),
            )
        }
        if (data.batches.size > 1) item(key = "batch") { BatchPicker(data, batch) { batch = it } }
        item(key = "gap") { Spacer(Modifier.height(12.dp)) }
        if (shown.isEmpty()) item(key = "none") {
            if (query.isNotBlank()) EmptyNote(Sym.Search, stringResource(R.string.nobody_found, query.trim()), stringResource(R.string.nobody_found_body))
            else if (batch != null) EmptyNote(Sym.PersonAdd, stringResource(R.string.batch_empty), stringResource(R.string.batch_empty_body))
            else EmptyNote(Sym.PersonAdd, stringResource(R.string.no_students), stringResource(R.string.no_students_body))
        }
        shown.forEachIndexed { i, s ->
            item(key = s.id) {
                val a = accounts[s.id] ?: return@item
                GroupRow(
                    i, shown.size, s.name, if (i == 0) Modifier.animateItem().spot("first") else Modifier.animateItem(), sub = data.batchOf(s)?.name,
                    leading = if (bigText()) null else ({ Avatar(s, 46.dp, Modifier.carried("avatar-${s.id}")) }),
                    trailing = { Owing(a) },
                    onClick = { nav.go(Route.StudentPage(s.id)) },
                )
            }
        }
        if (past.isNotEmpty() && query.isBlank() && batch == null) {
            item(key = "past") { Heading(stringResource(R.string.past_students)) }
            past.forEachIndexed { i, s ->
                item(key = s.id) { GroupRow(i, past.size, s.name, sub = s.code, leading = { Avatar(s, 46.dp) }, onClick = { nav.go(Route.StudentPage(s.id)) }) }
            }
        }
    }
}

/** Only what is owed gets a label. Whoever has paid gets a tick, so the rest stand out. */
@Composable
fun Owing(a: Account) =
    if (a.outstanding > 0) StatePill(a.state, money(a.outstanding))
    else Symbol(Sym.CheckCircle, tint = LocalStatus.current.paid, fill = 1f, label = stringResource(R.string.state_paid))

/** One line, however many batches there are. */
@Composable
private fun BatchPicker(data: ClassData, picked: String?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Surface(onClick = { open = true }, shape = MaterialTheme.shapes.large, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.heightIn(min = 54.dp).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(Sym.Groups2, tint = c.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
                Text(picked?.let(data::batch)?.name ?: stringResource(R.string.all_batches), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Symbol(Sym.KeyboardArrowDown)
            }
        }
        DropdownMenu(open, { open = false }) {
            (listOf(null to stringResource(R.string.all_batches)) + data.batches.map { it.id to it.name }).forEach { (id, name) ->
                DropdownMenuItem(
                    { Text(name, style = MaterialTheme.typography.titleMedium) }, { onPick(id); open = false }, Modifier.heightIn(min = 52.dp),
                    trailingIcon = if (id == picked) ({ Symbol(Sym.Check) }) else null,
                )
            }
        }
    }
}

/** What they owe and the three things to do about it come first. The rest is one tap away. */
@Composable
fun StudentPage(nav: Nav, id: String) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val s = data.student(id) ?: return Gone(nav)
    val today = repo.today()
    val batch = data.batchOf(s)
    val a = remember(data, today, id) { Ledger.account(data, s, today) }
    val att = remember(data, id) { Classes.attendance(data, s) }
    val pays = remember(data, id) { data.payments.filter { it.studentId == id && it.status == PayStatus.Confirmed }.sortedByDescending { it.receipt ?: 0 } }
    val c = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf("") }
    var month by remember { mutableStateOf<MonthDue?>(null) }
    var leaving by remember { mutableStateOf(false) }

    Page("", nav::back, actions = {
        IconButton({ nav.go(Route.EditStudent(id)) }) { Symbol(Sym.Edit, label = stringResource(R.string.edit)) }
    }, bottom = { MainButton(stringResource(R.string.record_payment), { nav.go(Route.RecordPayment(id)) }, sym = Sym.CurrencyRupee, block = blocks.fees) }) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(s, 88.dp, Modifier.carried("avatar-$id"))
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(s.name, style = MaterialTheme.typography.headlineMedium)
                    Text(listOfNotNull(s.code, batch?.name).joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
            FeeSummary(a)
            Spacer(Modifier.height(14.dp))
            FlowRow(Modifier.spot("actions"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.phone.isNotBlank()) SoftButton(stringResource(R.string.call), { Send.call(ctx, s.phone) }, sym = Sym.Call)
                val reminder = feeMessage(s, a)
                if (reminder != null || s.phone.isNotBlank()) SoftButton(stringResource(if (reminder != null) R.string.remind else R.string.message), { Send.message(ctx, s.phone, reminder.orEmpty()) }, sym = Sym.Chat)
                SoftButton(stringResource(R.string.connect_app), { nav.go(Route.Invite(id)) }, sym = Sym.QrCode2)
            }
            Spacer(Modifier.height(24.dp))
        }
        val n = if (pays.isEmpty()) 3 else 4
        fun toggle(key: String) { open = if (open == key) "" else key }
        item(key = "months") {
            Fold(0, n, Sym.CalendarMonth, stringResource(R.string.month_by_month), a.paidThrough?.let { stringResource(R.string.paid_through, monthYear(it)) }, open == "months", { toggle("months") }, Modifier.spot("months")) {
                MonthGrid(a.months.takeLast(12)) { month = it }
                Text(stringResource(R.string.month_grid_hint), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        item(key = "attendance") {
            Fold(1, n, Sym.HowToReg, stringResource(R.string.attendance), stringResource(R.string.came_to, att.came, att.held), open == "attendance", { toggle("attendance") }) { AttendanceSummary(s, att) }
        }
        if (pays.isNotEmpty()) item(key = "payments") {
            Fold(2, n, Sym.ReceiptLong, stringResource(R.string.payments), "${money(pays.first().amount)}, ${mediumDate(pays.first().date)}", open == "payments", { toggle("payments") }) {
                pays.take(12).forEachIndexed { i, p ->
                    GroupRow(i, minOf(pays.size, 12), money(p.amount), sub = monthList(a.coverage[p.id].orEmpty()) + "\n" + mediumDate(p.date) + ", " + stringResource(p.mode.label),
                        trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Receipt(p.id)) })
                }
            }
        }
        item(key = "about") {
            Fold(n - 1, n, Sym.Person, stringResource(R.string.about_student), s.phone.ifBlank { null }, open == "about", { toggle("about") }) {
                val rows = listOfNotNull(
                    stringResource(R.string.joined) to mediumDate(s.joined),
                    s.guardian.takeIf { it.isNotBlank() }?.let { stringResource(R.string.guardian) to it },
                    s.phone.takeIf { it.isNotBlank() }?.let { stringResource(R.string.phone) to it },
                    s.notes.takeIf { it.isNotBlank() }?.let { stringResource(R.string.notes) to it },
                )
                rows.forEachIndexed { i, (k, v) -> FactRow(i, rows.size, k, v) }
                TextButton({ if (s.active) leaving = true else repo.setActive(id, true) }, Modifier.heightIn(min = 52.dp)) { Text(stringResource(if (s.active) R.string.left_class else R.string.back_in_class)) }
            }
        }
    }

    month?.let { m -> MonthDialog(s, m) { month = null } }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.left_q, s.first)) },
        text = { Text(stringResource(R.string.left_explain)) },
        confirmButton = { Button({ repo.setActive(id, false); leaving = false; nav.back() }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.left_class)) } },
        dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The reminder a teacher would type by hand, or null when nothing is owed. */
@Composable
fun feeMessage(s: Student, a: Account): String? {
    if (a.outstanding <= 0) return null
    val i = classData().institute ?: return null
    val base = stringResource(R.string.fee_message, s.first, monthList(a.open.map { it.month }), money(a.outstanding))
    val upi = if (i.upiId.isNotBlank()) "\n" + stringResource(R.string.fee_message_upi, i.upiId) else ""
    return "$base$upi\n${i.teacher}, ${i.name}"
}

@Composable
fun FeeSummary(a: Account) {
    val st = LocalStatus.current
    val (bg, fg) = when (a.state) { DueState.Overdue -> st.lateBg to st.late; DueState.Due -> st.dueBg to st.due; else -> st.paidBg to st.paid }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = bg, contentColor = fg, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Text(if (a.outstanding > 0) money(a.outstanding) else stringResource(R.string.all_paid), style = MaterialTheme.typography.headlineLarge)
            Text(
                when {
                    a.outstanding > 0 -> stringResource(R.string.owed_for, monthList(a.open.map { it.month }))
                    a.paidThrough != null -> stringResource(R.string.paid_through, monthYear(a.paidThrough))
                    else -> stringResource(R.string.nothing_due)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (a.claimed > 0) Text(stringResource(R.string.claimed_waiting, money(a.claimed)), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A year of months at a glance; each opens its own details. */
@Composable
fun MonthGrid(months: List<MonthDue>, onTap: ((MonthDue) -> Unit)?) {
    val st = LocalStatus.current
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        months.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m ->
                    val (bg, fg, sym) = when (m.state) {
                        DueState.Paid -> Triple(st.paidBg, st.paid, Sym.Check)
                        DueState.Due -> Triple(st.dueBg, st.due, Sym.Schedule)
                        DueState.Overdue -> Triple(st.lateBg, st.late, Sym.PriorityHigh)
                        DueState.Waived -> Triple(c.surfaceContainerHigh, c.onSurfaceVariant, Sym.PauseCircle)
                        DueState.Upcoming -> Triple(c.surfaceContainer, c.onSurfaceVariant, Sym.Schedule)
                    }
                    val label = monthYear(m.month) + ", " + stringResource(m.state.label)
                    val body: @Composable () -> Unit = {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(monthShort(m.month), style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Symbol(sym, size = 20.dp, fill = 1f)
                        }
                    }
                    val mod = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = label }
                    if (onTap != null) Surface({ onTap(m) }, mod, shape = MaterialTheme.shapes.medium, color = bg, contentColor = fg, content = body)
                    else Surface(mod, shape = MaterialTheme.shapes.medium, color = bg, contentColor = fg, content = body)
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MonthDialog(s: Student, m: MonthDue, onClose: () -> Unit) {
    val repo = LocalRepo.current
    val waived = m.state == DueState.Waived
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(monthYear(m.month)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatePill(m.state)
                if (!waived) Text(stringResource(R.string.month_detail, money(m.charge), money(m.paid), mediumDate(m.dueOn)))
                Text(stringResource(if (waived) R.string.unwaive_explain else R.string.waive_explain, s.first), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.done)) } },
        dismissButton = {
            if (waived || m.paid == 0) TextButton({ repo.toggleWaive(s.id, m.month); onClose() }) { Text(stringResource(if (waived) R.string.charge_month else R.string.waive_month)) }
        },
    )
}

@Composable
fun beatBeads(beats: List<Pair<LocalDate, Classes.Beat>>): List<Bead> {
    val c = MaterialTheme.colorScheme
    val st = LocalStatus.current
    return beats.map { (d, b) ->
        when (b) {
            Classes.Beat.Present -> Bead(d, c.primary, 1f)
            Classes.Beat.Late -> Bead(d, st.due, 1f)
            Classes.Beat.Absent -> Bead(d, st.late, 0f)
            Classes.Beat.Cancelled -> Bead(d, c.outlineVariant, 1f)
            Classes.Beat.Coming, Classes.Beat.Unmarked -> Bead(d, c.outline, 0f)
        }
    }
}

@Composable
fun AttendanceSummary(s: Student, att: Attendance) {
    val data = classData()
    val c = MaterialTheme.colorScheme
    val beats = remember(data, s.id) { Classes.recent(data, s) }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            BeadRing(beatBeads(beats), stringResource(R.string.attendance), Modifier.size(116.dp), backing = c.surfaceContainer) {
                Text(att.percent?.let { "$it%" } ?: "–", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(20.dp))
            Column {
                Text(stringResource(R.string.came_to, att.came, att.held), style = MaterialTheme.typography.titleMedium)
                if (att.late > 0) Text(pluralStringResource(R.plurals.late_times, att.late, att.late), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                Text(
                    if (att.missedInARow >= 2) pluralStringResource(R.plurals.missed_last, att.missedInARow, att.missedInARow) else pluralStringResource(R.plurals.streak, att.streak, att.streak),
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun EditStudentPage(nav: Nav, id: String?, batchId: String?) {
    val repo = LocalRepo.current
    val data = classData()
    val old = data.student(id)
    val today = repo.today()
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(old?.phone.orEmpty()) }
    var guardian by rememberSaveable { mutableStateOf(old?.guardian.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(old?.notes.orEmpty()) }
    var batch by rememberSaveable { mutableStateOf(old?.batchId ?: batchId ?: data.batches.singleOrNull()?.id ?: "") }
    var joined by rememberSaveable { mutableStateOf((old?.joined ?: today).toString()) }
    var paidUpTo by rememberSaveable { mutableStateOf(0) }
    var ownFee by rememberSaveable { mutableStateOf(old?.rates?.maxByOrNull { it.from }?.amount?.toString().orEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(old != null) }
    val need = stringResource(R.string.needed)
    val thisMonth = YearMonth.from(today)
    val badPhone = phone.isNotBlank() && phone.count { it.isDigit() } < 10

    Page(stringResource(if (old == null) R.string.add_student else R.string.edit_student), nav::back, bottom = {
        MainButton(stringResource(if (old == null) R.string.add_student else R.string.save), {
            tried = true
            if (name.isBlank() || batch.isEmpty() || badPhone) return@MainButton
            val on = LocalDate.parse(joined)
            val fee = ownFee.toIntOrNull()
            val current = old?.rates?.maxByOrNull { it.from }?.amount
            val rates = when {
                fee == null -> emptyList()
                fee == current -> old?.rates.orEmpty()
                old == null -> listOf(Rate(YearMonth.from(on), fee))
                else -> old.rates.filter { it.from < thisMonth } + Rate(thisMonth, fee)
            }
            val from = when {
                old != null -> old.feesFrom
                // Months before the app came along are taken as settled, except the ones still owed.
                YearMonth.from(on) < thisMonth -> maxOf(YearMonth.from(on), thisMonth.minusMonths(paidUpTo.toLong()))
                else -> YearMonth.from(on)
            }
            val saved = repo.saveStudent(
                (old ?: Student("", "", "", "", joined = on)).copy(
                    name = name.trim(), phone = phone.trim(), guardian = guardian.trim(), notes = notes.trim(),
                    batchId = batch, joined = on, feesFrom = from, rates = rates,
                )
            )
            if (old == null) nav.swap(Route.Invite(saved)) else nav.back()
        }, sym = Sym.Check)
    }) {
        item {
            Field(name, { name = it }, stringResource(R.string.student_name), error = need.takeIf { tried && name.isBlank() }, caps = KeyboardCapitalization.Words)
            Field(phone, { phone = it }, stringResource(R.string.whatsapp_number), hint = stringResource(R.string.whatsapp_number_hint), error = stringResource(R.string.phone_wrong).takeIf { tried && badPhone }, type = KeyboardType.Phone)
            FormLabel(stringResource(R.string.batch))
            if (data.batches.isEmpty()) SoftButton(stringResource(R.string.add_batch), { nav.go(Route.EditBatch()) }, sym = Sym.Add)
            else Chips(data.batches.map { it.id to it.name }, { it == batch }, { batch = it })
            if (tried && batch.isEmpty()) Text(stringResource(R.string.pick_batch), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(16.dp))
            MoreDetails(more, { more = true }) {
            Field(guardian, { guardian = it }, stringResource(R.string.guardian_optional), caps = KeyboardCapitalization.Words)
            DateField(stringResource(R.string.joined_on), LocalDate.parse(joined), latest = today) { joined = it.toString() }
            if (old == null && YearMonth.from(LocalDate.parse(joined)) < thisMonth) {
                FormLabel(stringResource(R.string.fees_so_far))
                val opts = (0..3).filter { thisMonth.minusMonths(it.toLong()) >= YearMonth.from(LocalDate.parse(joined)) }
                Chips(opts.map { n -> n to if (n == 0) stringResource(R.string.paid_till_last, monthShort(thisMonth.minusMonths(1))) else pluralStringResource(R.plurals.months_behind, n, n) }, { it == paidUpTo }, { paidUpTo = it })
                Spacer(Modifier.height(16.dp))
            }
            Spacer(Modifier.height(16.dp))
            val batchFee = data.batch(batch)?.let { Ledger.rateIn(it.rates, thisMonth) }
            Field(ownFee, { ownFee = it.filter(Char::isDigit).take(6) }, stringResource(R.string.own_fee), prefix = "₹", type = KeyboardType.Number,
                hint = if (batchFee != null) stringResource(R.string.own_fee_hint, money(batchFee)) else null)
            Field(notes, { notes = it }, stringResource(R.string.notes_optional), lines = 2)
            }
        }
    }
}

@Composable
fun DateField(label: String, date: LocalDate, latest: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    GroupRow(0, 1, mediumDate(date), sub = label, leading = { SymTile(Sym.CalendarMonth) }, trailing = { Symbol(Sym.Edit, size = 20.dp) }, onClick = { open = true })
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        onPick(if (latest != null && d > latest) latest else d)
                    }
                    open = false
                }) { Text(stringResource(R.string.done)) }
            },
            dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

/** Sends a student who has already joined everything that changed, as one WhatsApp message. */
@Composable
fun UpdateButton(s: Student) {
    if (online() != null) return // It has gone already.
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val hello = stringResource(R.string.update_message, s.first, data.institute?.name.orEmpty())
    SoftButton(stringResource(R.string.send_update, s.first), {
        val pass = Passes.build(data, s.id, repo.millis(), compact = false)?.let(Passes::encode).orEmpty()
        Send.message(ctx, s.phone, hello + "\n\n" + pass)
    }, Modifier.fillMaxWidth().height(54.dp), Sym.Refresh)
}

/** Hands a student their slice of the class: scan it here, or send it as a message. */
@Composable
fun InvitePage(nav: Nav, id: String) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val s = data.student(id) ?: return Gone(nav)
    val qr = remember(data, id) { Passes.build(data, id, repo.millis(), compact = true)?.let(Passes::encode).orEmpty() }
    val full = remember(data, id) { Passes.build(data, id, repo.millis(), compact = false)?.let(Passes::encode).orEmpty() }
    val message = stringResource(R.string.invite_message, s.first, data.institute?.name.orEmpty(), DOWNLOAD) + "\n\n" + full
    Page(stringResource(R.string.connect_app), nav::back, bottom = {
        MainButton(stringResource(R.string.send_invite), { Send.message(ctx, s.phone, message) }, sym = Sym.Send)
    }) {
        item {
            Text(stringResource(R.string.invite_title, s.first), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.invite_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrImage(qr, Modifier.spot("qr").size(320.dp).clip(MaterialTheme.shapes.large)) }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(if (online() != null) R.string.invite_online else R.string.invite_refresh), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            UpdateButton(s)
        }
    }
}

const val DOWNLOAD = "https://github.com/mohakindulkar/Kalakunj-Kathak-app/raw/HEAD/dist/Avartan.apk"
