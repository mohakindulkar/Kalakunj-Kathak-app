package app.avartan.ui.teacher

import app.avartan.ui.guide.spot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Batch
import app.avartan.data.Ledger
import app.avartan.data.Rate
import app.avartan.data.Repo
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.dayNarrow
import app.avartan.ui.daysList
import app.avartan.ui.money
import app.avartan.ui.monthName
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Segments
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.theme.Sym
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun BatchesPage(nav: Nav) {
    val data = classData()
    val month = YearMonth.from(LocalRepo.current.today())
    val list = data.batches.sortedWith(compareBy({ it.days.minOrNull() ?: 8 }, { it.start }))
    Page(stringResource(R.string.batches), nav::back, bottom = { MainButton(stringResource(R.string.add_batch), { nav.go(Route.EditBatch()) }, sym = Sym.Add) }) {
        if (list.isEmpty()) item { EmptyNote(Sym.Groups2, stringResource(R.string.no_batches), stringResource(R.string.no_batches_body)) }
        list.forEachIndexed { i, b ->
            item(key = b.id) {
                val n = data.inBatch(b.id).size
                GroupRow(
                    i, list.size, b.name, if (i == 0) Modifier.spot("first") else Modifier,
                    sub = "${daysList(b.weekdays())}\n${stringResource(R.string.class_line, clockTime(b.start), clockTime(b.end))}\n${pluralStringResource(R.plurals.students, n, n)}",
                    leading = { SymTile(Sym.Groups2) },
                    trailing = { Text(stringResource(R.string.per_month, money(Ledger.rateIn(b.rates, month) ?: 0)), style = MaterialTheme.typography.labelLarge) },
                    onClick = { nav.go(Route.EditBatch(b.id)) },
                )
            }
        }
    }
}

@Composable
fun EditBatchPage(nav: Nav, id: String?) {
    val repo = LocalRepo.current
    val data = classData()
    val old = id?.let(data::batch)
    val month = YearMonth.from(repo.today())
    val oldFee = old?.let { Ledger.rateIn(it.rates, month) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var place by rememberSaveable { mutableStateOf(old?.place.orEmpty()) }
    var fee by rememberSaveable { mutableStateOf(oldFee?.toString().orEmpty()) }
    var fromNext by rememberSaveable { mutableStateOf(true) }
    var days by rememberSaveable { mutableStateOf((old?.days ?: setOf(1, 3, 5)).toList()) }
    var start by rememberSaveable { mutableStateOf((old?.start ?: Repo.defaultStart()).toString()) }
    var minutes by rememberSaveable { mutableIntStateOf(old?.minutes ?: 60) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val need = stringResource(R.string.needed)
    val amount = fee.toIntOrNull() ?: 0
    val feeChanged = old != null && amount > 0 && amount != oldFee

    Page(stringResource(if (old == null) R.string.add_batch else R.string.edit_batch), nav::back, bottom = {
        MainButton(stringResource(if (old == null) R.string.add_batch else R.string.save), {
            tried = true
            if (name.isBlank() || amount <= 0 || days.isEmpty()) return@MainButton
            val rates = when {
                old == null -> listOf(Rate(month, amount))
                !feeChanged -> old.rates
                else -> (if (fromNext) month.plusMonths(1) else month).let { from -> old.rates.filter { it.from < from } + Rate(from, amount) }
            }
            repo.saveBatch(Batch(old?.id.orEmpty(), name.trim(), days.toSet(), LocalTime.parse(start), minutes, rates, place.trim()))
            nav.back()
        }, sym = Sym.Check)
        if (old != null && data.students.none { it.batchId == old.id }) TextButton({ if (repo.deleteBatch(old.id)) nav.back() }, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.delete_batch)) }
    }) {
        item {
            Field(name, { name = it }, stringResource(R.string.batch_name), hint = stringResource(R.string.batch_name_hint), error = need.takeIf { tried && name.isBlank() })
            Field(fee, { fee = it.filter(Char::isDigit).take(6) }, stringResource(R.string.monthly_fee), prefix = "₹", type = KeyboardType.Number, error = need.takeIf { tried && amount == 0 })
            if (feeChanged) {
                Text(stringResource(R.string.new_fee_from), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
                Segments(listOf(false to monthName(month), true to monthName(month.plusMonths(1))), fromNext, { fromNext = it })
                Spacer(Modifier.height(16.dp))
            }
            Field(place, { place = it }, stringResource(R.string.room_optional))
            DaysAndTime(days.toSet(), { days = it.toList() }, LocalTime.parse(start), { start = it.toString() }, minutes, { minutes = it }, tried && days.isEmpty())
        }
    }
}

@Composable
fun DaysAndTime(
    days: Set<Int>, onDays: (Set<Int>) -> Unit, start: LocalTime, onStart: (LocalTime) -> Unit,
    minutes: Int, onMinutes: (Int) -> Unit, daysMissing: Boolean,
) {
    val c = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    Column {
        FormLabel(stringResource(R.string.class_days))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DayOfWeek.entries.forEach { d ->
                val on = d.value in days
                val full = d.getDisplayName(TextStyle.FULL, Locale.getDefault())
                Surface(
                    selected = on, onClick = { onDays(if (on) days - d.value else days + d.value) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = full },
                    shape = if (on) MaterialTheme.shapes.large else MaterialTheme.shapes.small,
                    color = if (on) c.primary else c.surfaceContainerHigh, contentColor = if (on) c.onPrimary else c.onSurface,
                ) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Text(dayNarrow(d), style = MaterialTheme.typography.titleMedium) } }
            }
        }
        if (daysMissing) Text(stringResource(R.string.pick_days), Modifier.padding(top = 6.dp), color = c.error, style = MaterialTheme.typography.bodySmall)
        FormLabel(stringResource(R.string.class_time))
        GroupRow(0, 1, clockTime(start), sub = stringResource(R.string.starts_at), leading = { SymTile(Sym.Schedule) }, trailing = { Symbol(Sym.Edit) }, onClick = { picking = true })
        Spacer(Modifier.height(12.dp))
        Chips(listOf(45, 60, 75, 90, 120).map { it to stringResource(R.string.n_min, it) }, { it == minutes }, onMinutes)
    }
    if (picking) {
        val state = rememberTimePickerState(start.hour, start.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.starts_at)) },
            text = { TimePicker(state) },
            confirmButton = { TextButton({ onStart(LocalTime.of(state.hour, state.minute)); picking = false }) { Text(stringResource(R.string.done)) } },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
