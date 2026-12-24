package app.avartan.ui.student

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.avartan.R
import app.avartan.data.Institute
import app.avartan.data.Ledger
import app.avartan.data.PayMode
import app.avartan.data.Student
import app.avartan.net.Online
import app.avartan.notify.Notifier
import app.avartan.pay.GatewayResult
import app.avartan.pay.Gateways
import app.avartan.pay.Order
import app.avartan.pay.PaymentGateway
import app.avartan.pay.Upi
import app.avartan.pay.UpiRequest
import app.avartan.pay.UpiStatus
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.money
import app.avartan.ui.monthList
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.QrImage
import app.avartan.ui.parts.Segments
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.settings.online
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.hero
import app.avartan.ui.theme.onHero
import kotlinx.coroutines.launch

/**
 * Money goes straight from the family's UPI app to the teacher's bank account. No company sits in
 * between, so there's no fee, and also nobody to tell this app it arrived: the teacher confirms.
 */
@Composable
fun PayPage(nav: Nav, claim: Boolean) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val s = me() ?: return Gone(nav)
    val i = data.institute ?: return Gone(nav)
    val a = remember(data, s.id) { Ledger.account(data, s, repo.today()) }
    var count by rememberSaveable { mutableIntStateOf(a.open.size.coerceAtLeast(1)) }
    var claiming by rememberSaveable { mutableStateOf(claim) }
    var sent by rememberSaveable { mutableStateOf<String?>(null) }
    var showQr by rememberSaveable { mutableStateOf(false) }
    var others by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf<String?>(null) }
    val (amount, months) = a.quote(count)
    val teacher = i.teacher.substringBefore(' ')
    val note = "${s.code} ${monthList(months)}"
    val online = online()
    val talk = online?.state?.collectAsState()?.value
    fun tell(mode: PayMode, reference: String) {
        sent = repo.claim(s.id, amount, mode, reference).id
        Notifier.feeSent(ctx, s.id)
    }

    sent?.let { id ->
        val p = data.payments.firstOrNull { it.id == id }
        return Told(nav, i, s, p?.amount ?: amount, p?.reference.orEmpty())
    }
    // A payment page opened from here. It leads to its receipt whoever hears of it first: this page
    // asking, a notification, or the regular look at the server.
    val paying = talk?.order?.takeIf { it.studentId == s.id }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(paying?.order) { if (paying != null) opened = paying.order }
    val arrived = opened?.takeIf { id -> data.payments.any { it.id == id } }
    LaunchedEffect(arrived) {
        if (arrived == null) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        if (paying != null) online?.forget(paying)
        nav.swap(Route.Receipt(arrived))
    }
    if (arrived != null) return
    if (online != null && paying != null) return Paying(nav, online, paying)
    if (claiming) return ClaimForm(teacher, amount, monthList(months), count, a.open.size, { count = it }, { if (claim) nav.back() else claiming = false }) { mode, ref ->
        tell(mode, ref)
    }

    val failed = stringResource(R.string.upi_failed)
    val none = stringResource(R.string.upi_wouldnt_open)
    val upi = rememberLauncherForActivityResult(Upi.Contract) { r ->
        when (r.status) {
            UpiStatus.Success -> tell(PayMode.Upi, r.reference)
            UpiStatus.Failed -> scope.launch { snack.showSnackbar(failed) }
            else -> asking = true
        }
    }
    fun request(app: String?) = UpiRequest(i.upiId, i.teacher, amount, note, app)
    val ready = Upi.isValid(i.upiId)

    Page(stringResource(R.string.pay_fees), nav::back) {
        item(key = "amount") {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.hero, contentColor = MaterialTheme.colorScheme.onHero, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp)) {
                    AnimatedContent(amount, label = "amount") { Text(money(it), style = MaterialTheme.typography.displayMedium) }
                    Text(stringResource(R.string.covers, monthList(months)), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.to_teacher, i.teacher), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.spot("count")) { MonthChips(count, a.open.size) { count = it } }
        }
        val gateway = online != null && talk?.gateway != "none"
        if (gateway) item(key = "online") { Column(Modifier.fillMaxWidth().spot("online")) { PayOnline(online!!, s, amount, note) } }
        // Real online payments mark themselves, so the ways that need someone to check step aside.
        val more = talk?.gateway != "live" || online == null || others
        if (!more) item(key = "others") {
            TextButton({ others = true }, Modifier.fillMaxWidth().padding(top = 20.dp).height(48.dp)) { Text(stringResource(R.string.pay_others)) }
        }
        if (more) item(key = "upi") {
            Heading(stringResource(if (gateway) R.string.pay_upi_direct else R.string.pay_upi))
            Column(Modifier.fillMaxWidth().spot("upi")) {
            if (!ready) {
                GroupRow(0, 1, stringResource(R.string.upi_missing), sub = stringResource(if (i.sample) R.string.upi_missing_sample else R.string.upi_missing_body, teacher), leading = { SymTile(Sym.AccountBalance) })
            } else {
                val apps = remember { Upi.apps(ctx) }
                val rows = apps.size.coerceAtLeast(1) + 1
                if (apps.isEmpty()) GroupRow(0, rows, stringResource(R.string.any_upi_app), leading = { SymTile(Sym.AccountBalanceWallet) }, onClick = {
                    runCatching { upi.launch(request(null)) }.onFailure { scope.launch { snack.showSnackbar(none) } }
                })
                apps.forEachIndexed { k, app ->
                    GroupRow(
                        k, rows, app.label,
                        leading = {
                            val icon = remember(app.packageName) { app.icon?.toBitmap(96, 96)?.asImageBitmap() }
                            if (icon != null) Image(icon, null, Modifier.size(42.dp).clip(MaterialTheme.shapes.medium)) else SymTile(Sym.AccountBalanceWallet)
                        },
                        trailing = { Symbol(Sym.ChevronRight) },
                        onClick = { runCatching { upi.launch(request(app.packageName)) }.onFailure { scope.launch { snack.showSnackbar(none) } } },
                    )
                }
                GroupRow(rows - 1, rows, stringResource(R.string.scan_or_copy), sub = stringResource(R.string.scan_or_copy_body), leading = { SymTile(Sym.QrCode2) },
                    trailing = { Symbol(if (showQr) Sym.KeyboardArrowUp else Sym.KeyboardArrowDown) }, onClick = { showQr = !showQr })
                AnimatedVisibility(showQr) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        QrImage(request(null).link(), Modifier.size(260.dp).clip(MaterialTheme.shapes.extraLarge))
                        Spacer(Modifier.height(12.dp))
                        Text(i.upiId, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        SoftButton(stringResource(R.string.copy_upi), { ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("UPI", i.upiId)) }, sym = Sym.ContentCopy)
                    }
                }
                Text(stringResource(R.string.upi_free), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
        if (!gateway) item(key = "gateway") {
            Heading(stringResource(R.string.other_ways))
            val gate = remember(i) { Gateways.forInstitute(i) }
            val ways = listOf(R.string.way_card to Sym.CreditCard, R.string.way_bank to Sym.AccountBalance, R.string.way_wallet to Sym.AccountBalanceWallet)
            val on = gate.status != PaymentGateway.Status.NotConnected
            ways.forEachIndexed { k, (name, sym) ->
                val text = stringResource(name)
                GroupRow(k, ways.size, text, leading = { SymTile(sym) }, trailing = {
                    when (gate.status) {
                        PaymentGateway.Status.NotConnected -> Pill(stringResource(R.string.coming_later), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHighest)
                        PaymentGateway.Status.Test -> Pill(stringResource(R.string.test_mode), MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
                        PaymentGateway.Status.Live -> Symbol(Sym.ChevronRight)
                    }
                }, onClick = if (on) ({ testing = text }) else null)
            }
        }
        if (more) item(key = "done") {
            Spacer(Modifier.height(24.dp))
            SoftButton(stringResource(R.string.already_paid), { claiming = true }, Modifier.fillMaxWidth().height(54.dp).spot("told"), Sym.TaskAlt)
        }
    }

    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.did_it_go)) },
        text = { Text(stringResource(R.string.did_it_go_body, teacher)) },
        confirmButton = { Button({ asking = false; claiming = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.yes_paid)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.not_yet)) } },
    )
    testing?.let { way ->
        TestSheet(i, Order(s.id, s.name, amount, note), way, onClose = { testing = null }) { ref ->
            testing = null
            val p = repo.recordPayment(s.id, amount, PayMode.Online, repo.today(), ref)
            nav.swap(Route.Receipt(p.id))
        }
    }
}

@Composable
private fun MonthChips(count: Int, open: Int, onPick: (Int) -> Unit) {
    Chips(plans(open), { it == count }, onPick)
}

/** How long to pay for. Someone who owes, say, two months also gets exactly those. */
@Composable
fun plans(open: Int): List<Pair<Int, String>> {
    val names = mapOf(1 to R.string.plan_month, 3 to R.string.plan_quarter, 6 to R.string.plan_half, 12 to R.string.plan_year)
    val owed = if (open > 1 && open !in names) listOf(open to stringResource(R.string.plan_owed, pluralStringResource(R.plurals.n_months, open, open))) else emptyList()
    return owed + Ledger.PLANS.map { it to stringResource(names.getValue(it)) }
}

@Composable
private fun ClaimForm(teacher: String, amount: Int, months: String, count: Int, open: Int, onCount: (Int) -> Unit, onBack: () -> Unit, onSend: (PayMode, String) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(PayMode.Upi) }
    var ref by rememberSaveable { mutableStateOf("") }
    Page(stringResource(R.string.already_paid), onBack, bottom = {
        MainButton(stringResource(R.string.tell_teacher, teacher), { onSend(mode, ref) }, sym = Sym.Send)
    }) {
        item {
            Text(stringResource(R.string.claim_body, teacher), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FormLabel(stringResource(R.string.how_much))
            MonthChips(count, open, onCount)
            Spacer(Modifier.height(12.dp))
            Text(money(amount), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.covers, months), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FormLabel(stringResource(R.string.how_paid))
            Segments(listOf(PayMode.Upi, PayMode.Cash, PayMode.Bank).map { it to stringResource(it.label) }, mode, { mode = it })
            Spacer(Modifier.height(16.dp))
            if (mode != PayMode.Cash) Field(ref, { ref = it }, stringResource(R.string.reference_optional), hint = stringResource(R.string.reference_hint), caps = KeyboardCapitalization.Characters)
        }
    }
}

/** The claim is on this phone. The server takes it to the teacher, or else a WhatsApp message does. */
@Composable
private fun Told(nav: Nav, i: Institute, s: Student, amount: Int, ref: String) {
    val ctx = LocalContext.current
    val teacher = i.teacher.substringBefore(' ')
    val message = stringResource(R.string.claim_message, money(amount), s.name) + if (ref.isNotBlank()) "\n" + stringResource(R.string.ref_x, ref) else ""
    val online = online()
    val sent = online?.state?.collectAsState()?.value?.topics?.isNotEmpty() == true
    val away = online?.reach?.collectAsState()?.value == Online.Reach.Away
    Page("", nav::back, bottom = {
        if (sent) MainButton(stringResource(R.string.done), nav::back, sym = Sym.Check)
        else {
            MainButton(stringResource(R.string.send_whatsapp), { Send.message(ctx, i.phone, message) }, sym = Sym.Chat)
            TextButton(nav::back, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.done)) }
        }
    }) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                app.avartan.ui.teacher.SettledMark()
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.told_title, money(amount)), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(if (!sent) R.string.told_body else if (away) R.string.told_later else R.string.told_sent, teacher), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

/** What a gateway's checkout will feel like, with the outcome chosen by hand. */
@Composable
private fun TestSheet(i: Institute, order: Order, way: String, onClose: () -> Unit, onPaid: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun run(ok: Boolean) {
        busy = true; failed = false
        scope.launch {
            when (val r = Gateways.forInstitute(i).pay(order, ok)) {
                is GatewayResult.Paid -> onPaid(r.reference)
                else -> { busy = false; failed = true }
            }
        }
    }
    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(way, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(order.amount), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.test_sheet_body), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            if (busy) Box(Modifier.fillMaxWidth().height(124.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failed) Row(verticalAlignment = Alignment.CenterVertically) {
                    Symbol(Sym.Error, tint = MaterialTheme.colorScheme.error, fill = 1f); Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.test_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                MainButton(stringResource(R.string.test_succeed), { run(true) })
                SoftButton(stringResource(R.string.test_fail), { run(false) }, Modifier.fillMaxWidth().height(52.dp))
            }
        }
    }
}
