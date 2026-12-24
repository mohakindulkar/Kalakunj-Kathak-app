package app.avartan.ui.teacher

import app.avartan.ui.guide.spot
import app.avartan.ui.parts.FactRow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.DueState
import app.avartan.data.Ledger
import app.avartan.data.MonthRow
import app.avartan.data.PayMode
import app.avartan.data.Payment
import app.avartan.pay.Receipts
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.label
import app.avartan.ui.mediumDate
import app.avartan.ui.money
import app.avartan.ui.monthList
import app.avartan.ui.monthYear
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Segments
import app.avartan.ui.parts.ShapeBadge
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.StatePill
import app.avartan.ui.parts.Symbol
import app.avartan.ui.parts.TabPage
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun FeesTab(nav: Nav, pad: PaddingValues) {
    val data = classData()
    val today = LocalRepo.current.today()
    val now = YearMonth.from(today)
    var monthText by rememberSaveable { mutableStateOf(now.toString()) }
    val month = YearMonth.parse(monthText)
    var paidSide by rememberSaveable { mutableStateOf(false) }
    val m = remember(data, month, today) { Ledger.month(data, month, today) }
    val earliest = remember(data) { data.active.minOfOrNull { it.feesFrom } ?: now }
    var reminding by remember { mutableStateOf<List<MonthRow>?>(null) }
    val c = MaterialTheme.colorScheme
    val rows = if (paidSide) m.settled else m.open

    TabPage(pad, stringResource(R.string.tab_fees), onSettings = { nav.go(Route.Settings) }, extraBottom = true) {
        if (data.claims.isNotEmpty()) {
            item(key = "claims") { Heading(stringResource(R.string.to_confirm), Modifier.padding(top = 0.dp)) }
            data.claims.forEach { p -> item(key = "claim-${p.id}") { ClaimCard(p) } }
            item(key = "claims-gap") { Spacer(Modifier.height(20.dp)) }
        }
        item(key = "month") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({ monthText = month.minusMonths(1).toString() }, enabled = month > earliest) { Symbol(Sym.ChevronLeft, label = stringResource(R.string.month_before)) }
                AnimatedContent(month, label = "month") { Text(monthYear(it), style = MaterialTheme.typography.titleLarge) }
                IconButton({ monthText = month.plusMonths(1).toString() }, enabled = month < now.plusMonths(1)) { Symbol(Sym.ChevronRight, label = stringResource(R.string.month_after)) }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                val order = m.settled + m.open
                FeeRing(m, Modifier.spot("ring").size(272.dp), backing = c.surface, onTap = { i -> order.getOrNull(i)?.let { nav.go(Route.StudentPage(it.student.id)) } }) {
                    Text(money(m.collected), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.of_amount, money(m.expected)), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                    if (m.toCome > 0) Text(stringResource(R.string.to_come, money(m.toCome)), style = MaterialTheme.typography.titleSmall, color = LocalStatus.current.late)
                }
            }
            Text(stringResource(R.string.ring_hint), Modifier.fillMaxWidth().padding(bottom = 18.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Segments(listOf(false to stringResource(R.string.unpaid_n, m.open.size), true to stringResource(R.string.paid_n, m.settled.size)), paidSide, { paidSide = it }, Modifier.spot("unpaid"))
            Spacer(Modifier.height(14.dp))
            val chase = m.rows.filter { it.account.outstanding > 0 }
            if (!paidSide && month == now && chase.size > 1) {
                SoftButton(pluralStringResource(R.plurals.remind_all, chase.size, chase.size), { reminding = chase }, Modifier.fillMaxWidth(), Sym.Chat)
                Spacer(Modifier.height(14.dp))
            }
        }
        if (rows.isEmpty()) item(key = "none") {
            if (paidSide || m.rows.isEmpty()) EmptyNote(Sym.Payments, stringResource(R.string.nobody_paid), stringResource(R.string.nobody_paid_body))
            else EmptyNote(Sym.TaskAlt, stringResource(R.string.all_paid), stringResource(R.string.all_paid_body))
        }
        rows.forEachIndexed { i, r ->
            item(key = r.student.id) { FeeRow(nav, r, i, rows.size, paidSide) }
        }
    }
    reminding?.let { list -> RemindOneByOne(list) { reminding = null } }
}

@Composable
private fun FeeRow(nav: Nav, r: MonthRow, i: Int, n: Int, paid: Boolean) {
    val ctx = LocalContext.current
    val text = feeMessage(r.student, r.account)
    GroupRow(
        i, n, r.student.name, leading = { Avatar(r.student, 46.dp) },
        sub = when {
            paid -> r.account.paidThrough?.let { stringResource(R.string.paid_through, monthYear(it)) }
            r.account.open.size > 1 -> monthList(r.account.open.map { it.month })
            r.due.partly -> stringResource(R.string.part_paid, money(r.due.paid), money(r.due.charge))
            r.due.state == DueState.Overdue -> stringResource(R.string.was_due, mediumDate(r.due.dueOn))
            else -> stringResource(R.string.due_by, mediumDate(r.due.dueOn))
        },
        trailing = {
            if (paid) StatePill(r.due.state)
            else {
                StatePill(r.due.state, money(if (r.account.outstanding > 0) r.account.outstanding else r.due.left))
                if (text != null) IconButton({ Send.message(ctx, r.student.phone, text) }) { Symbol(Sym.Chat, label = stringResource(R.string.remind_x, r.student.first), tint = MaterialTheme.colorScheme.primary, fill = 1f) }
            }
        },
        onClick = { nav.go(Route.StudentPage(r.student.id)) },
    )
}

/** A student says money is on its way. The teacher checks her bank app, then ticks it off. */
@Composable
private fun ClaimCard(p: Payment) {
    val repo = LocalRepo.current
    val s = classData().student(p.studentId) ?: return
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.says_paid, s.name), style = MaterialTheme.typography.titleMedium)
                    Text(listOf(mediumDate(p.date), stringResource(p.mode.label)).joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    if (p.reference.isNotBlank()) Text(stringResource(R.string.ref_x, p.reference), style = MaterialTheme.typography.bodySmall)
                }
                Text(money(p.amount), style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ repo.confirm(p.id); haptic.performHapticFeedback(HapticFeedbackType.Confirm) }, modifier = Modifier.weight(1f).height(50.dp), shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = c.onTertiaryContainer, contentColor = c.tertiaryContainer)) {
                    Symbol(Sym.Check, size = 20.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.got_it))
                }
                TextButton({ repo.reject(p.id) }, Modifier.height(50.dp), colors = ButtonDefaults.textButtonColors(contentColor = c.onTertiaryContainer)) { Text(stringResource(R.string.not_received)) }
            }
        }
    }
}

/** WhatsApp only takes one person at a time, so walk through the list: send, come back, next. */
@Composable
private fun RemindOneByOne(rows: List<MonthRow>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var at by rememberSaveable { mutableIntStateOf(0) }
    val r = rows.getOrNull(at) ?: return LaunchedEffect(Unit) { onClose() }
    val text = feeMessage(r.student, r.account).orEmpty()
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Avatar(r.student, 60.dp) },
        title = { Text(r.student.name, textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(stringResource(R.string.n_of_m, at + 1, rows.size), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) { Text(text, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { Button({ Send.message(ctx, r.student.phone, text); at++ }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.send)) } },
        dismissButton = { TextButton({ at++ }) { Text(stringResource(R.string.skip)) } },
    )
}

@Composable
fun RecordPaymentPage(nav: Nav, studentId: String?) {
    val repo = LocalRepo.current
    val data = classData()
    val haptic = LocalHapticFeedback.current
    val today = repo.today()
    var picked by rememberSaveable { mutableStateOf(studentId) }
    val s = data.student(picked)
    if (s == null) {
        val rows = remember(data) { data.active.map { it to Ledger.account(data, it, today) }.sortedByDescending { it.second.outstanding } }
        Page(stringResource(R.string.who_paid), nav::back) {
            if (rows.isEmpty()) item { EmptyNote(Sym.PersonAdd, stringResource(R.string.no_students), stringResource(R.string.no_students_body), action = stringResource(R.string.add_student)) { nav.go(Route.EditStudent()) } }
            rows.forEachIndexed { i, (st, a) ->
                item(key = st.id) {
                    GroupRow(i, rows.size, st.name, sub = data.batchOf(st)?.name, leading = { Avatar(st, 46.dp) },
                        trailing = { if (a.outstanding > 0) StatePill(a.state, money(a.outstanding)) else StatePill(DueState.Paid) }, onClick = { picked = st.id })
                }
            }
        }
        return
    }
    val a = remember(data, s.id, today) { Ledger.account(data, s, today) }
    var count by rememberSaveable(s.id) { mutableIntStateOf(a.open.size.coerceAtLeast(1)) }
    var other by rememberSaveable(s.id) { mutableStateOf(false) }
    var amountText by rememberSaveable(s.id) { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(PayMode.Upi) }
    var ref by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    val (quote, months) = a.quote(count)
    val amount = if (other) amountText.toIntOrNull() ?: 0 else quote

    Page(stringResource(R.string.record_payment), nav::back, bottom = {
        MainButton(stringResource(R.string.save_amount, money(amount)), {
            val p = repo.recordPayment(s.id, amount, mode, LocalDate.parse(date), ref)
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            nav.swap(Route.Receipt(p.id))
        }, sym = Sym.Check, enabled = amount > 0)
    }) {
        item {
            GroupRow(0, 1, s.name, sub = if (a.outstanding > 0) stringResource(R.string.owes, money(a.outstanding), monthList(a.open.map { it.month })) else a.paidThrough?.let { stringResource(R.string.paid_through, monthYear(it)) },
                leading = { Avatar(s, 46.dp) }, trailing = { if (studentId == null) TextButton({ picked = null }) { Text(stringResource(R.string.change)) } })
            FormLabel(stringResource(R.string.how_much))
            val options = (1..maxOf(4, a.open.size + 1).coerceAtMost(6)).toList()
            Chips(options.map { it to pluralStringResource(R.plurals.n_months, it, it) } + (0 to stringResource(R.string.other_amount)), { if (it == 0) other else !other && it == count }, {
                if (it == 0) other = true else { other = false; count = it }
            }, Modifier.spot("amount"))
            Spacer(Modifier.height(14.dp))
            if (other) Field(amountText, { amountText = it.filter(Char::isDigit).take(7) }, stringResource(R.string.amount), prefix = "₹", type = KeyboardType.Number, hint = stringResource(R.string.other_amount_hint))
            else Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp)) {
                    AnimatedContent(quote, label = "quote") { Text(money(it), style = MaterialTheme.typography.displaySmall) }
                    Text(stringResource(R.string.covers, monthList(months)), style = MaterialTheme.typography.bodyLarge)
                }
            }
            FormLabel(stringResource(R.string.how_paid))
            Segments(listOf(PayMode.Upi, PayMode.Cash, PayMode.Bank).map { it to stringResource(it.label) }, mode, { mode = it })
            Spacer(Modifier.height(16.dp))
            if (mode != PayMode.Cash) Field(ref, { ref = it }, stringResource(R.string.reference_optional), hint = stringResource(R.string.reference_hint), caps = KeyboardCapitalization.Characters)
            DateField(stringResource(R.string.paid_on), LocalDate.parse(date), latest = today) { date = it.toString() }
        }
    }
}

@Composable
fun ReceiptPage(nav: Nav, paymentId: String) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val p = data.payments.firstOrNull { it.id == paymentId } ?: return Gone(nav)
    val s = data.student(p.studentId) ?: return Gone(nav)
    val i = data.institute ?: return Gone(nav)
    val a = remember(data, s.id) { Ledger.account(data, s, repo.today()) }
    val teacher = repo.prefs.value.role == app.avartan.data.Role.Teacher
    var removing by remember { mutableStateOf(false) }
    Page(stringResource(R.string.receipt), nav::back, actions = {
        if (teacher) IconButton({ removing = true }) { Symbol(Sym.Delete, label = stringResource(R.string.delete_payment)) }
    }, bottom = {
        MainButton(stringResource(R.string.receipt_share), { Receipts.share(ctx, i, s, p, a) }, sym = Sym.Share)
    }) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SettledMark()
                Spacer(Modifier.height(20.dp))
                Text(money(p.amount), style = MaterialTheme.typography.displayMedium)
                Text(stringResource(R.string.from_x, s.name), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            val rows = listOfNotNull(
                stringResource(R.string.receipt_for) to monthList(a.coverage[p.id].orEmpty()).ifEmpty { "–" },
                stringResource(R.string.receipt_no) to (p.receipt?.toString() ?: stringResource(R.string.receipt_soon)),
                stringResource(R.string.receipt_date) to mediumDate(p.date),
                stringResource(R.string.receipt_mode) to stringResource(p.mode.label),
                p.reference.takeIf { it.isNotBlank() }?.let { stringResource(R.string.receipt_ref) to it },
            )
            rows.forEachIndexed { k, (name, value) -> FactRow(k, rows.size, name, value) }
            Spacer(Modifier.height(12.dp))
            TextButton({ Receipts.view(ctx, i, s, p, a) }, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.open_pdf)) }
            if (teacher) { Spacer(Modifier.height(4.dp)); UpdateButton(s) }
        }
    }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text(stringResource(R.string.delete_payment_q)) },
        text = { Text(stringResource(R.string.delete_payment_body, money(p.amount), s.first)) },
        confirmButton = { TextButton({ removing = false; repo.deletePayment(p.id) }) { Text(stringResource(R.string.delete_payment)) } },
        dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The one flourish in the app: the mark spins up to size when money is settled. */
@Composable
fun SettledMark() {
    val still = LocalStill.current
    val t = remember { Animatable(if (still) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) { t.animateTo(1f, spec) }
    val st = LocalStatus.current
    ShapeBadge(MaterialShapes.SoftBurst, 120.dp, st.paid, Modifier.graphicsLayer { scaleX = t.value; scaleY = t.value; rotationZ = (1 - t.value) * -140f }) {
        Symbol(Sym.Check, size = 60.dp, tint = st.paidBg, modifier = Modifier.graphicsLayer { rotationZ = (1 - t.value) * 140f })
    }
}
