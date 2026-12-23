package app.avartan.data

import java.time.LocalDate
import java.time.YearMonth

/** The fee register as a spreadsheet: one row per student, one column per month. */
object Register {
    fun csv(data: ClassData, today: LocalDate): String {
        val accounts = data.active.map { it to Ledger.account(data, it, today) }
        val now = YearMonth.from(today)
        val first = accounts.minOfOrNull { it.first.feesFrom } ?: now
        val last = maxOf(now, accounts.flatMap { it.second.months }.maxOfOrNull { it.month } ?: now)
        val months = generateSequence(first) { it.plusMonths(1) }.takeWhile { it <= last }.toList().takeLast(24)
        val head = listOf("Code", "Name", "Batch", "Monthly fee") + months.map { it.toString() } + "Owed now"
        val rows = accounts.map { (s, a) ->
            listOf(s.code, s.name, data.batchOf(s)?.name.orEmpty(), "${a.monthlyFee}") +
                months.map { m -> a.months.firstOrNull { it.month == m }?.let { if (it.state == DueState.Waived) "waived" else "${it.paid}" }.orEmpty() } +
                "${a.outstanding}"
        }
        // The marker at the start tells Excel the file is UTF-8, so Marathi names open correctly.
        return "\uFEFF" + (listOf(head) + rows).joinToString("\r\n") { r -> r.joinToString(",", transform = ::cell) } + "\r\n"
    }

    private fun cell(raw: String): String {
        // A cell that starts like a formula would be run as one by a spreadsheet.
        val v = if (raw.isNotEmpty() && raw[0] in "=+-@") "'$raw" else raw
        return if (v.any { it in ",\"\r\n" }) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }
}
