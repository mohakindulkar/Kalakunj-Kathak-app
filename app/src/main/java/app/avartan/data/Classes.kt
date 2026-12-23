package app.avartan.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** One meeting of a batch on a date, whether or not attendance has been taken. */
data class Slot(val batch: Batch, val date: LocalDate, val session: Session?) {
    val startsAt: LocalDateTime get() = date.atTime(batch.start)
    val endsAt: LocalDateTime get() = startsAt.plusMinutes(batch.minutes.toLong())
    val cancelled get() = session?.cancelled == true
    val taken get() = session != null && !session.cancelled && session.marks.isNotEmpty()
    val here get() = session?.marks?.values?.count { it != Mark.Absent } ?: 0
}

data class Attendance(val present: Int, val late: Int, val absent: Int, val streak: Int, val missedInARow: Int) {
    val held get() = present + late + absent
    val came get() = present + late
    val percent get() = if (held == 0) null else (came * 100 + held / 2) / held
}

object Classes {
    fun on(data: ClassData, date: LocalDate): List<Slot> = data.batches
        .mapNotNull { b ->
            val s = data.session(b.id, date)
            // A class held on an extra day shows up because attendance was taken for it.
            if (b.meetsOn(date) || s != null) Slot(b, date, s) else null
        }
        .sortedBy { it.batch.start }

    /** The class happening now, or the next one within [days] days. */
    fun next(data: ClassData, now: LocalDateTime, batchId: String? = null, days: Int = 14): Slot? =
        (0..days).asSequence()
            .flatMap { on(data, now.toLocalDate().plusDays(it.toLong())) }
            .firstOrNull { !it.cancelled && it.endsAt > now && (batchId == null || it.batch.id == batchId) }

    fun history(data: ClassData, student: Student): List<Pair<Session, Mark>> = data.sessions
        .filter { !it.cancelled }
        .mapNotNull { s -> s.marks[student.id]?.let { s to it } }
        .sortedBy { it.first.date }

    fun attendance(data: ClassData, student: Student, month: YearMonth? = null): Attendance {
        val all = history(data, student).filter { month == null || YearMonth.from(it.first.date) == month }
        return Attendance(
            present = all.count { it.second == Mark.Present },
            late = all.count { it.second == Mark.Late },
            absent = all.count { it.second == Mark.Absent },
            streak = all.asReversed().takeWhile { it.second != Mark.Absent }.size,
            missedInARow = all.asReversed().takeWhile { it.second == Mark.Absent }.size,
        )
    }

    enum class Beat { Present, Late, Absent, Cancelled, Coming, Unmarked }

    /** Every class day of a month for one student, in order: the beads of their ring. */
    fun beats(data: ClassData, student: Student, month: YearMonth, today: LocalDate): List<Pair<LocalDate, Beat>> {
        val batch = data.batchOf(student) ?: return emptyList()
        return (1..month.lengthOfMonth()).map { month.atDay(it) }.mapNotNull { d ->
            val s = data.session(batch.id, d)
            val mark = s?.marks?.get(student.id)
            when {
                s?.cancelled == true -> d to Beat.Cancelled
                mark == Mark.Present -> d to Beat.Present
                mark == Mark.Late -> d to Beat.Late
                mark == Mark.Absent -> d to Beat.Absent
                !batch.meetsOn(d) || d < student.joined -> null
                d >= today -> d to Beat.Coming
                else -> d to Beat.Unmarked
            }
        }
    }

    /** The last [n] classes with this student's name in the register, oldest first. */
    fun recent(data: ClassData, student: Student, n: Int = 12): List<Pair<LocalDate, Beat>> = history(data, student).takeLast(n).map { (s, m) ->
        s.date to when (m) { Mark.Present -> Beat.Present; Mark.Late -> Beat.Late; Mark.Absent -> Beat.Absent }
    }

    /** Students who have missed their last [n] classes or more: worth a phone call. */
    fun slipping(data: ClassData, n: Int = 3): List<Pair<Student, Int>> = data.active
        .map { it to attendance(data, it).missedInARow }
        .filter { it.second >= n }
        .sortedByDescending { it.second }
}
