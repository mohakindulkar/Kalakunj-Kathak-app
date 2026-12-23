package app.avartan.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Something the phone should say at a moment. Wording happens later, in the person's language. */
sealed interface Nudge {
    val at: LocalDateTime
    /** Nudges with the same tag replace each other in the notification shade. */
    val tag: String

    sealed interface FeeNudge : Nudge {
        /** Whose fee it is, when brothers and sisters share this phone. */
        val whose: Student?
        override val tag get() = feeTag(whose?.id)
    }

    data class FeeComing(override val at: LocalDateTime, val amount: Int, val month: YearMonth, val inDays: Int, override val whose: Student? = null) : FeeNudge
    data class FeeUnpaid(override val at: LocalDateTime, val amount: Int, val month: YearMonth, val lateBy: Int, val months: Int, override val whose: Student? = null) : FeeNudge
    data class ClassSoon(override val at: LocalDateTime, val batchId: String, val startsAt: LocalDateTime) : Nudge { override val tag = "class" }
    data class TakeAttendance(override val at: LocalDateTime, val batchId: String, val date: LocalDate, val started: Boolean) : Nudge { override val tag = "attendance" }
    data class FeesDigest(override val at: LocalDateTime, val students: Int, val amount: Int) : Nudge { override val tag = "digest" }
}

fun feeTag(studentId: String?) = if (studentId == null) "fee" else "fee-$studentId"

object Reminders {
    private const val COMING_FROM = 3L

    /** Every nudge after [from] and up to [until], in order, for whoever is signed in on this phone. */
    fun plan(data: ClassData, prefs: Prefs, from: LocalDateTime, until: LocalDateTime): List<Nudge> {
        val days = generateSequence(from.toLocalDate()) { it.plusDays(1) }.takeWhile { it <= until.toLocalDate() }
        val all = when (prefs.role) {
            Role.Student -> {
                // A teacher trying the student side sees one student; a parent's phone may have two.
                val here = if (prefs.book == Book.Joined) data.students else listOfNotNull(data.student(prefs.studentId))
                days.flatMap { day -> here.flatMap { s -> forStudent(data, prefs, s, s.takeIf { here.size > 1 }, day) }.distinct() }
            }
            Role.Teacher -> days.flatMap { forTeacher(data, prefs, it) }
            null -> emptySequence()
        }
        return all.filter { it.at > from && it.at <= until }.sortedBy { it.at }.toList()
    }

    private fun forStudent(data: ClassData, prefs: Prefs, s: Student, whose: Student?, day: LocalDate): List<Nudge> = buildList {
        if (prefs.feeReminders) {
            val a = Ledger.account(data, s, day)
            val at = day.atTime(prefs.reminderTime)
            val oldest = a.oldestOpen
            // Once they've sent money and are waiting for the teacher, stop asking for it.
            val covered = a.claimed >= a.outstanding && a.claimed > 0
            if (oldest != null && !covered) {
                val lateBy = (day.toEpochDay() - oldest.dueOn.toEpochDay()).toInt()
                when {
                    // From the due date on: every single day until it's paid.
                    lateBy >= 0 -> add(Nudge.FeeUnpaid(at, a.outstanding - a.claimed, oldest.month, lateBy, a.open.size, whose))
                    -lateBy <= COMING_FROM -> add(Nudge.FeeComing(at, a.outstanding - a.claimed, oldest.month, -lateBy, whose))
                }
            }
        }
        if (prefs.classReminders) {
            Classes.on(data, day).filter { it.batch.id == s.batchId && !it.cancelled }
                .forEach { add(Nudge.ClassSoon(it.startsAt.minusHours(1), it.batch.id, it.startsAt)) }
        }
    }

    private fun forTeacher(data: ClassData, prefs: Prefs, day: LocalDate): List<Nudge> = buildList {
        if (prefs.attendanceNudge) {
            Classes.on(data, day).filter { !it.cancelled && !it.taken && data.inBatch(it.batch.id).isNotEmpty() }.forEach {
                add(Nudge.TakeAttendance(it.startsAt, it.batch.id, day, started = true))
                add(Nudge.TakeAttendance(it.endsAt, it.batch.id, day, started = false))
            }
        }
        if (prefs.feeReminders) {
            val dueDay = data.institute?.dueDay ?: 5
            // Once a week is plenty for the teacher; students get the daily one.
            val since = day.dayOfMonth - dueDay
            if (since >= 1 && (since - 1) % 7 == 0) {
                val late = data.active.map { Ledger.account(data, it, day) }.filter { it.overdue > 0 }
                if (late.isNotEmpty()) add(Nudge.FeesDigest(day.atTime(prefs.reminderTime), late.size, late.sumOf { it.overdue }))
            }
        }
    }
}
