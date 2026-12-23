package app.avartan.data

import java.time.LocalDate
import java.time.YearMonth

enum class DueState { Paid, Waived, Upcoming, Due, Overdue }

data class MonthDue(
    val month: YearMonth,
    val charge: Int,
    val paid: Int,
    val dueOn: LocalDate,
    val state: DueState,
) {
    val left get() = (charge - paid).coerceAtLeast(0)
    val partly get() = paid in 1 until charge
}

/** One student's fee account, worked out fresh from their payments every time. */
data class Account(
    val months: List<MonthDue>,
    /** Owed now: this month and anything older. */
    val outstanding: Int,
    val overdue: Int,
    /** Last month in an unbroken run of settled months, or null if the first one is still open. */
    val paidThrough: YearMonth?,
    /** Money sent by the student that the teacher hasn't confirmed yet. */
    val claimed: Int,
    /** Which months each confirmed payment went towards. */
    val coverage: Map<String, List<YearMonth>>,
    val monthlyFee: Int,
) {
    val open get() = months.filter { it.state == DueState.Due || it.state == DueState.Overdue }
    val oldestOpen get() = open.firstOrNull()
    val state: DueState get() = when {
        overdue > 0 -> DueState.Overdue
        outstanding > 0 -> DueState.Due
        else -> DueState.Paid
    }

    /** What paying the next [count] unsettled months costs, starting from the oldest. */
    fun quote(count: Int): Pair<Int, List<YearMonth>> {
        val unsettled = months.filter { it.left > 0 }.toMutableList()
        var next = (months.lastOrNull()?.month ?: YearMonth.now()).plusMonths(1)
        while (unsettled.size < count) {
            unsettled += MonthDue(next, monthlyFee, 0, next.atDay(1), DueState.Upcoming)
            next = next.plusMonths(1)
        }
        val picked = unsettled.take(count)
        return picked.sumOf { it.left } to picked.map { it.month }
    }
}

object Ledger {
    fun rateIn(rates: List<Rate>, month: YearMonth): Int? =
        (rates.filter { it.from <= month }.maxByOrNull { it.from } ?: rates.minByOrNull { it.from })?.amount

    fun feeFor(student: Student, batch: Batch?, month: YearMonth): Int {
        val own = student.rates.filter { it.from <= month }.maxByOrNull { it.from }
        return own?.amount ?: batch?.let { rateIn(it.rates, month) } ?: 0
    }

    fun dueDate(student: Student, month: YearMonth, dueDay: Int): LocalDate {
        val normal = month.atDay(dueDay.coerceIn(1, month.lengthOfMonth()))
        // Someone who joins mid-month can't already be late on their first day.
        return if (YearMonth.from(student.joined) == month && student.joined > normal) student.joined else normal
    }

    /**
     * Money always settles the oldest month first, the way a paper ledger would. That one rule
     * covers part payments, clearing arrears, and paying months ahead.
     */
    fun account(student: Student, batch: Batch?, payments: List<Payment>, dueDay: Int, today: LocalDate): Account {
        val now = YearMonth.from(today)
        val mine = payments.filter { it.studentId == student.id }
        val confirmed = mine.filter { it.status == PayStatus.Confirmed }
            .sortedWith(compareBy<Payment> { it.date }.thenBy { it.receipt ?: Int.MAX_VALUE })

        val paidIn = LinkedHashMap<YearMonth, Int>()
        val charges = LinkedHashMap<YearMonth, Int>()
        fun chargeOf(m: YearMonth) = charges.getOrPut(m) { if (m in student.waived) 0 else feeFor(student, batch, m) }

        val start = student.feesFrom
        val coverage = HashMap<String, List<YearMonth>>()
        var cursor = start
        val horizon = maxOf(now, start).plusMonths(36)
        for (p in confirmed) {
            var left = p.amount
            val covered = ArrayList<YearMonth>()
            while (left > 0 && cursor <= horizon) {
                val need = chargeOf(cursor) - (paidIn[cursor] ?: 0)
                if (need <= 0) { cursor = cursor.plusMonths(1); continue }
                val put = minOf(need, left)
                paidIn[cursor] = (paidIn[cursor] ?: 0) + put
                covered += cursor
                left -= put
            }
            coverage[p.id] = covered
        }

        val last = maxOf(now, start, paidIn.keys.maxOrNull() ?: start)
        val months = generateSequence(start) { it.plusMonths(1) }.takeWhile { it <= last }.map { m ->
            val charge = chargeOf(m)
            val paid = paidIn[m] ?: 0
            val dueOn = dueDate(student, m, dueDay)
            val state = when {
                m in student.waived -> DueState.Waived
                paid >= charge -> DueState.Paid
                m > now -> DueState.Upcoming
                today > dueOn -> DueState.Overdue
                else -> DueState.Due
            }
            MonthDue(m, charge, paid, dueOn, state)
        }.toList()

        return Account(
            months = months,
            outstanding = months.filter { it.state == DueState.Due || it.state == DueState.Overdue }.sumOf { it.left },
            overdue = months.filter { it.state == DueState.Overdue }.sumOf { it.left },
            paidThrough = months.takeWhile { it.state == DueState.Paid || it.state == DueState.Waived }.lastOrNull()?.month,
            claimed = mine.filter { it.status == PayStatus.Claimed }.sumOf { it.amount },
            coverage = coverage,
            monthlyFee = feeFor(student, batch, now),
        )
    }

    fun account(data: ClassData, student: Student, today: LocalDate) =
        account(student, data.batchOf(student), data.payments, data.institute?.dueDay ?: 5, today)

    /** The whole class for one month: who has settled it, and the money in and still to come. */
    fun month(data: ClassData, month: YearMonth, today: LocalDate): MonthSummary {
        val rows = data.active.mapNotNull { s ->
            val a = account(data, s, today)
            val m = a.months.firstOrNull { it.month == month }
                ?: if (month > YearMonth.from(today) && month >= s.feesFrom)
                    MonthDue(month, feeFor(s, data.batchOf(s), month), 0, dueDate(s, month, data.institute?.dueDay ?: 5), DueState.Upcoming)
                else return@mapNotNull null
            MonthRow(s, a, m)
        }
        return MonthSummary(month, rows)
    }
}

data class MonthRow(val student: Student, val account: Account, val due: MonthDue)

data class MonthSummary(val month: YearMonth, val rows: List<MonthRow>) {
    val settled = rows.filter { it.due.state == DueState.Paid || it.due.state == DueState.Waived }
    val open = rows - settled.toSet()
    val collected = rows.sumOf { it.due.paid }
    val expected = rows.sumOf { if (it.due.state == DueState.Waived) 0 else it.due.charge }
    val toCome = rows.sumOf { if (it.due.state == DueState.Waived) 0 else it.due.left }
}
