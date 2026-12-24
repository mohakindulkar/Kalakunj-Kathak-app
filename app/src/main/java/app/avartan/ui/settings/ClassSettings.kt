package app.avartan.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.AppJson
import app.avartan.data.ClassData
import app.avartan.data.Register
import app.avartan.pay.Gateways
import app.avartan.pay.PaymentGateway
import app.avartan.pay.Upi
import app.avartan.pay.UpiRequest
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.classData
import app.avartan.ui.mediumDate
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.QrImage
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.theme.Sym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
fun EditInstitutePage(nav: Nav) {
    val repo = LocalRepo.current
    val old = classData().institute ?: return app.avartan.ui.Gone(nav)
    var name by rememberSaveable { mutableStateOf(old.name) }
    var teacher by rememberSaveable { mutableStateOf(old.teacher) }
    var credentials by rememberSaveable { mutableStateOf(old.credentials) }
    var subject by rememberSaveable { mutableStateOf(old.subject) }
    var phone by rememberSaveable { mutableStateOf(old.phone) }
    var address by rememberSaveable { mutableStateOf(old.address) }
    var maps by rememberSaveable { mutableStateOf(old.mapsLink) }
    var due by rememberSaveable { mutableStateOf(old.dueDay.toString()) }
    val badDue = (due.toIntOrNull() ?: 0) !in 1..28
    val badMap = maps.isNotBlank() && !maps.trim().startsWith("http")
    Page(stringResource(R.string.class_details), nav::back, bottom = {
        MainButton(stringResource(R.string.save), {
            repo.saveInstitute(old.copy(
                name = name.trim(), teacher = teacher.trim(), credentials = credentials.trim(), subject = subject.trim(),
                phone = phone.trim(), address = address.trim(), mapsLink = maps.trim(), dueDay = due.toInt(),
            ))
            nav.back()
        }, sym = Sym.Check, enabled = name.isNotBlank() && teacher.isNotBlank() && !badDue && !badMap)
    }) {
        item {
            Field(name, { name = it }, stringResource(R.string.class_name), caps = KeyboardCapitalization.Words)
            Field(teacher, { teacher = it }, stringResource(R.string.your_name), caps = KeyboardCapitalization.Words)
            Field(credentials, { credentials = it }, stringResource(R.string.credentials), hint = stringResource(R.string.credentials_hint))
            Field(subject, { subject = it }, stringResource(R.string.what_you_teach))
            Field(phone, { phone = it }, stringResource(R.string.class_phone), hint = stringResource(R.string.class_phone_hint), type = KeyboardType.Phone)
            Heading(stringResource(R.string.where_we_meet))
            Field(address, { address = it }, stringResource(R.string.address), lines = 2)
            Field(maps, { maps = it }, stringResource(R.string.maps_link), hint = stringResource(R.string.maps_link_hint), error = stringResource(R.string.maps_link_wrong).takeIf { badMap }, type = KeyboardType.Uri)
            Heading(stringResource(R.string.tab_fees))
            Field(due, { due = it.filter(Char::isDigit).take(2) }, stringResource(R.string.due_day), hint = stringResource(R.string.due_day_hint), error = stringResource(R.string.due_day_wrong).takeIf { badDue }, type = KeyboardType.Number)
        }
    }
}

@Composable
fun PaymentSetupPage(nav: Nav) {
    val repo = LocalRepo.current
    val i = classData().institute ?: return app.avartan.ui.Gone(nav)
    var upi by rememberSaveable { mutableStateOf(i.upiId) }
    val good = Upi.isValid(upi)
    val online = online()
    Page(stringResource(R.string.getting_paid), nav::back, bottom = {
        MainButton(stringResource(R.string.save), { repo.saveInstitute(i.copy(upiId = upi.trim())); nav.back() }, sym = Sym.Check, enabled = upi != i.upiId && (upi.isBlank() || good))
    }) {
        item(key = "upi") {
            Text(stringResource(R.string.paid_direct), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.paid_direct_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Field(upi, { upi = it.trim() }, stringResource(R.string.upi_id), hint = stringResource(R.string.upi_id_hint), error = stringResource(R.string.upi_id_wrong).takeIf { upi.isNotBlank() && !good }, type = KeyboardType.Email)
        }
        if (good) item(key = "check") {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                QrImage(UpiRequest(upi, i.teacher, 1, stringResource(R.string.upi_test_note), null).link(), Modifier.size(220.dp).clip(MaterialTheme.shapes.extraLarge))
            }
            Text(stringResource(R.string.upi_test), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (online != null) item(key = "razorpay") { Razorpay(online) }
        else item(key = "gate") {
            val on = Gateways.forInstitute(i).status
            Heading(stringResource(R.string.gateway_title))
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SymTile(Sym.CreditCard)
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.gateway_name), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Pill(
                            stringResource(when (on) { PaymentGateway.Status.NotConnected -> R.string.not_connected; PaymentGateway.Status.Test -> R.string.test_mode; PaymentGateway.Status.Live -> R.string.connected }),
                            MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.gateway_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(10.dp))
            val steps = listOf(R.string.gateway_step1, R.string.gateway_step2, R.string.gateway_step3)
            steps.forEachIndexed { k, s ->
                GroupRow(k, steps.size, stringResource(s), leading = {
                    Text("${k + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                })
            }
        }
    }
}

@Composable
fun BackupPage(nav: Nav) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    var found by remember { mutableStateOf<ClassData?>(null) }
    // A new phone has nothing to save yet, only something to bring back.
    val fresh = data.institute == null
    val saved = stringResource(R.string.saved)
    val couldnt = stringResource(R.string.couldnt_save)
    val unreadable = stringResource(R.string.not_a_backup)

    fun write(uri: Uri?, text: () -> String) {
        if (uri == null) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
                    out.use { it.write(text().toByteArray()) }
                    true
                } catch (_: IOException) { false } catch (_: SecurityException) { false }
            }
            snack.showSnackbar(if (ok) saved else couldnt)
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> write(uri) { AppJson.encodeToString(ClassData.serializer(), data) } }
    val sheet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> write(uri) { Register.csv(data, repo.today()) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { AppJson.decodeFromString(ClassData.serializer(), it.readBytes().decodeToString()) }
                } catch (_: IOException) { null } catch (_: IllegalArgumentException) { null } catch (_: SecurityException) { null }
            }
            if (d?.institute == null) snack.showSnackbar(unreadable) else if (fresh) repo.restore(d) else found = d
        }
    }
    val stem = data.institute?.name.orEmpty().filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '-').ifEmpty { "class" }

    Page(stringResource(R.string.backup), nav::back) {
        item {
            Text(stringResource(if (fresh) R.string.backup_find else R.string.backup_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            val find = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            if (fresh) {
                MainButton(stringResource(R.string.choose_backup), find, sym = Sym.Restore)
                return@item
            }
            GroupRow(0, 3, stringResource(R.string.save_backup), sub = stringResource(R.string.save_backup_sub), leading = { SymTile(Sym.Download) }, onClick = { save.launch("$stem-${repo.today()}.json") })
            GroupRow(1, 3, stringResource(R.string.open_backup), sub = stringResource(R.string.open_backup_sub), leading = { SymTile(Sym.Restore) }, onClick = find)
            GroupRow(2, 3, stringResource(R.string.fee_sheet), sub = stringResource(R.string.fee_sheet_sub), leading = { SymTile(Sym.Description) }, onClick = { sheet.launch("$stem-fees-${repo.today()}.csv") })
        }
    }
    found?.let { d ->
        val last = d.sessions.maxOfOrNull { it.date }
        AlertDialog(
            onDismissRequest = { found = null },
            icon = { Symbol(Sym.Restore, size = 30.dp) },
            title = { Text(stringResource(R.string.restore_q)) },
            text = {
                Text(stringResource(R.string.restore_body, d.institute?.name.orEmpty(), d.students.size, d.payments.size) +
                    (last?.let { "\n" + stringResource(R.string.restore_last, mediumDate(it)) }.orEmpty()))
            },
            confirmButton = { Button({ found = null; repo.restore(d); nav.back() }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.replace)) } },
            dismissButton = { TextButton({ found = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
