package app.avartan

import app.avartan.data.Book
import app.avartan.data.ClassData
import app.avartan.data.Mark
import app.avartan.data.Nudge
import app.avartan.data.PayStatus
import app.avartan.data.Prefs
import app.avartan.data.Reminders
import app.avartan.data.Role
import app.avartan.data.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val student = student(joined = "2026-12-01")
    private val prefs = Prefs(role = Role.Student, studentId = "s1", classReminders = false)
    private fun plan(d: ClassData, p: Prefs, from: String, to: String) = Reminders.plan(d, p, day(from).atStartOfDay(), day(to).atStartOfDay())

    @Test fun `an unpaid fee is mentioned every single day from the due date`() {
        val all = plan(classOf(student), prefs, "2026-12-01", "2026-12-20")
        val late = all.filterIsInstance<Nudge.FeeUnpaid>()
        assertEquals((5..19).toList(), late.map { it.at.dayOfMonth })
        assertEquals(0, late.first().lateBy)
        assertEquals(listOf(2, 3, 4), all.filterIsInstance<Nudge.FeeComing>().map { it.at.dayOfMonth })
        assertTrue(all.all { it.at.hour == 10 })
    }

    @Test fun `paying stops the reminders`() {
        val d = classOf(student, payments = listOf(paid(1000, "2026-12-07")))
        assertTrue(plan(d, prefs, "2026-12-07", "2026-12-31").isEmpty())
    }

    @Test fun `saying it is paid stops them too, until the teacher rejects it`() {
        val claim = paid(1000, "2026-12-07", status = PayStatus.Claimed)
        assertTrue(plan(classOf(student, payments = listOf(claim)), prefs, "2026-12-07", "2026-12-31").isEmpty())
        assertEquals(3, plan(classOf(student, payments = listOf(claim.copy(status = PayStatus.Rejected))), prefs, "2026-12-07", "2026-12-10").size)
    }

    @Test fun `the reminder starts again when the next month falls due`() {
        val d = classOf(student, payments = listOf(paid(1000, "2026-12-07")))
        val jan = plan(d, prefs, "2026-12-07", "2027-01-08").filterIsInstance<Nudge.FeeUnpaid>()
        assertEquals(listOf(5, 6, 7), jan.map { it.at.dayOfMonth })
        assertEquals(ym("2027-01"), jan.first().month)
    }

    @Test fun `each child on a shared phone is reminded about, by name`() {
        val sister = student("s2", joined = "2026-12-01").copy(name = "Isha Rao")
        val d = classOf(student, sister, payments = listOf(paid(1000, "2026-12-07")))
        val shared = prefs.copy(book = Book.Joined)
        val both = plan(classOf(student, sister), shared, "2026-12-08", "2026-12-09").filterIsInstance<Nudge.FeeUnpaid>()
        assertEquals(setOf("fee-s1", "fee-s2"), both.map { it.tag }.toSet())
        assertEquals("Isha", plan(d, shared, "2026-12-08", "2026-12-09").filterIsInstance<Nudge.FeeUnpaid>().single().whose?.first)
        assertEquals("one class, one reminder", 1, plan(d, shared.copy(classReminders = true, feeReminders = false), "2026-12-09", "2026-12-10").size)
    }

    @Test fun `switching fee reminders off is respected`() =
        assertTrue(plan(classOf(student), prefs.copy(feeReminders = false), "2026-12-01", "2026-12-20").isEmpty())

    @Test fun `students hear about class an hour before, but not a cancelled one`() {
        val p = prefs.copy(feeReminders = false, classReminders = true)
        val d = classOf(student).copy(sessions = listOf(Session("b", day("2026-12-09"), cancelled = true)))
        val soon = plan(d, p, "2026-12-07", "2026-12-13")
        assertEquals(listOf(7, 11), soon.map { it.at.dayOfMonth })
        assertEquals(17, soon.first().at.hour)
    }

    @Test fun `the teacher is asked at the start and the end until attendance is taken`() {
        val p = Prefs(role = Role.Teacher, feeReminders = false)
        val asks = plan(classOf(student), p, "2026-12-09", "2026-12-10").filterIsInstance<Nudge.TakeAttendance>()
        assertEquals(listOf(true, false), asks.map { it.started })
        val done = classOf(student).copy(sessions = listOf(Session("b", day("2026-12-09"), marks = mapOf("s1" to Mark.Present))))
        assertTrue(plan(done, p, "2026-12-09", "2026-12-10").isEmpty())
    }

    @Test fun `the teacher gets a weekly list, not a daily one`() {
        val p = Prefs(role = Role.Teacher, attendanceNudge = false)
        val digests = plan(classOf(student), p, "2026-12-01", "2026-12-31").filterIsInstance<Nudge.FeesDigest>()
        assertEquals(listOf(6, 13, 20, 27), digests.map { it.at.dayOfMonth })
    }
}
