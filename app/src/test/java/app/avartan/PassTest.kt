package app.avartan

import app.avartan.data.AppJson
import app.avartan.data.Checkin
import app.avartan.data.ClassData
import app.avartan.data.Mark
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Passes
import app.avartan.data.Prefs
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Sample
import app.avartan.pay.Upi
import app.avartan.pay.UpiRequest
import app.avartan.pay.UpiStatus
import app.avartan.ui.parts.Qr
import app.avartan.ui.teacher.Scan
import app.avartan.ui.teacher.Scanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class PassTest {
    private val sample = Sample.build(WEDNESDAY)

    /** Draws a code the way a phone screen shows it, then reads it back like the camera does. */
    private fun throughCamera(text: String, cell: Int = 4): String? {
        val m = Qr.encode(text)
        val margin = 6 * cell
        val side = m.width * cell + 2 * margin
        val luma = ByteArray(side * side) { 0xF0.toByte() }
        for (y in 0 until m.height * cell) for (x in 0 until m.width * cell) if (m.get(x / cell, y / cell)) luma[(y + margin) * side + x + margin] = 0x20
        return Qr.decode(luma, side, side, side)
    }

    @Test fun `every sample student's invite survives the trip through a QR code`() {
        for (s in sample.active) {
            val text = Passes.encode(Passes.build(sample, s.id, 1L, compact = true)!!)
            assertTrue("${s.name}: ${text.length} letters is too dense to scan", text.length < 1400)
            val back = Passes.decode(throughCamera(text)!!)!!
            assertEquals(s.id, back.data.students.single().id)
        }
    }

    @Test fun `an invite carries only that student`() {
        val pass = Passes.build(sample, Sample.STUDENT, 1L, compact = false)!!
        val json = AppJson.encodeToString(ClassData.serializer(), pass.data)
        for (other in sample.students.filter { it.id != Sample.STUDENT }) {
            assertFalse(json.contains("\"${other.id}\""))
            assertFalse(json.contains(other.name))
            assertFalse(json.contains(other.secret + "\""))
        }
        assertEquals(1, pass.data.students.size)
    }

    @Test fun `fees owed come out the same on both phones`() {
        for (s in sample.active) for (compact in listOf(true, false)) {
            val there = Passes.build(sample, s.id, 1L, compact)!!.data
            val today = WEDNESDAY.toLocalDate()
            assertEquals(
                app.avartan.data.Ledger.account(sample, s, today).outstanding,
                app.avartan.data.Ledger.account(there, there.students.single(), today).outstanding,
            )
        }
    }

    @Test fun `an invite is found inside a whole WhatsApp message, and rubbish is refused`() {
        val code = Passes.encode(Passes.build(sample, Sample.STUDENT, 1L, compact = false)!!)
        assertNotNull(Passes.decode("Namaste Aarohi,\n1. Install it\n\n$code\nSent from my phone"))
        assertNull(Passes.decode("hello"))
        assertNull(Passes.decode("AVARTAN1.!!!"))
        assertNull(Passes.decode(code.take(code.length / 2)))
    }

    @Test fun `a newer pass updates fees but keeps a claim still waiting`() {
        val phone = Repo(MemoryStorage(), TestClock(WEDNESDAY))
        phone.accept(Passes.build(sample, Sample.STUDENT, 1L, compact = false)!!)
        assertEquals(Role.Student, phone.prefs.value.role)
        phone.claim(Sample.STUDENT, 1500, PayMode.Upi, "123")
        phone.accept(Passes.build(sample, Sample.STUDENT, 2L, compact = false)!!)
        assertEquals(1, phone.data.value.claims.size)

        val teacher = Repo(MemoryStorage(sample, Prefs(role = Role.Teacher)), TestClock(WEDNESDAY))
        teacher.recordPayment(Sample.STUDENT, 1500, PayMode.Upi, WEDNESDAY.toLocalDate(), "123")
        phone.accept(Passes.build(teacher.data.value, Sample.STUDENT, 3L, compact = false)!!)
        assertTrue(phone.data.value.claims.isEmpty())
        val me = phone.data.value.students.single()
        assertEquals(0, app.avartan.data.Ledger.account(phone.data.value, me, WEDNESDAY.toLocalDate()).outstanding)
    }

    @Test fun `an old message cannot undo a newer one, nor another class sneak in`() {
        val phone = Repo(MemoryStorage(), TestClock(WEDNESDAY))
        assertEquals(Repo.Took.Joined, phone.accept(Passes.build(sample, Sample.STUDENT, 5L, compact = false)!!))
        val now = phone.data.value
        assertEquals(Repo.Took.Older, phone.accept(Passes.build(sample.copy(payments = emptyList()), Sample.STUDENT, 4L, compact = false)!!))
        assertEquals(Repo.Took.OtherClass, phone.accept(Passes.build(classOf(student("zz")), "zz", 9L, compact = false)!!))
        assertEquals(now, phone.data.value)
        assertEquals(Repo.Took.Updated, phone.accept(Passes.build(sample, Sample.STUDENT, 6L, compact = true)!!))
    }

    @Test fun `brothers and sisters can share a phone`() {
        val phone = Repo(MemoryStorage(), TestClock(WEDNESDAY))
        val (one, two) = sample.inBatch("b2")
        val three = sample.inBatch("b1").first()
        val today = WEDNESDAY.toLocalDate()
        listOf(one, two, three).forEach { phone.accept(Passes.build(sample, it.id, 1L, compact = false)!!) }
        phone.claim(two.id, 700, PayMode.Cash, "")
        phone.accept(Passes.build(sample, one.id, 2L, compact = false)!!)

        val d = phone.data.value
        assertEquals(one.id, phone.prefs.value.studentId)
        assertEquals(setOf(one.id, two.id, three.id), d.students.map { it.id }.toSet())
        assertEquals("a claim for one child survives news about the other", two.id, d.claims.single().studentId)
        for (s in listOf(one, two, three)) {
            val here = d.student(s.id)!!
            assertEquals(app.avartan.data.Ledger.account(sample, s, today).outstanding, app.avartan.data.Ledger.account(d, here, today).outstanding)
            assertEquals(
                Passes.build(sample, s.id, 1L, compact = false)!!.data.sessions.filter { s.id in it.marks }.associate { it.date to it.marks[s.id] },
                d.sessions.filter { s.id in it.marks }.associate { it.date to it.marks[s.id] },
            )
        }
        phone.lookAt(two.id)
        assertEquals(two.id, phone.prefs.value.studentId)
        phone.lookAt("nobody")
        assertEquals(two.id, phone.prefs.value.studentId)
    }

    @Test fun `an attendance pass works now, forgives slow clocks, and goes stale`() {
        val s = sample.active.first()
        val now = 1_800_000_000_000L
        val code = Checkin.code(s, now)
        assertTrue(Checkin.verify(code, sample.active, now) is Checkin.Result.Ok)
        assertTrue(Checkin.verify(code, sample.active, now + 55_000) is Checkin.Result.Ok)
        assertTrue(Checkin.verify(code, sample.active, now - 55_000) is Checkin.Result.Ok)
        assertTrue(Checkin.verify(code, sample.active, now + 5 * 60_000) is Checkin.Result.Stale)
        assertEquals(Checkin.Result.Unknown, Checkin.verify("https://example.com", sample.active, now))
        val other = sample.active[1]
        val forged = code.replace(s.id, other.id)
        assertTrue(Checkin.verify(forged, sample.active, now) is Checkin.Result.Stale)
        assertEquals(code, throughCamera(code))
    }

    @Test fun `scanning at the door marks here, late after ten minutes, and the rest away`() {
        val clock = TestClock(WEDNESDAY)
        val repo = Repo(MemoryStorage(sample, Prefs(role = Role.Teacher)), clock)
        val today: LocalDate = WEDNESDAY.toLocalDate()
        var beeps = 0
        val scanner = Scanner(repo, "b2", today) { beeps++ }
        val (first, second) = sample.inBatch("b2")
        val stranger = sample.inBatch("b1").first()

        assertEquals(Scan.Welcome(first, late = false), scanner.take(Checkin.code(first, repo.millis())))
        assertNull("the camera sees the same code many times a second", scanner.take(Checkin.code(first, repo.millis())))
        assertEquals(Scan.OtherBatch(stranger), scanner.take(Checkin.code(stranger, repo.millis())))
        clock.at = WEDNESDAY.withHour(18).withMinute(41)
        assertEquals(Scan.Welcome(second, late = true), scanner.take(Checkin.code(second, repo.millis())))
        assertEquals(Scan.Already(first), scanner.take(Checkin.code(first, repo.millis())))
        assertEquals(2, beeps)

        val marks = repo.data.value.session("b2", today)!!.marks
        assertEquals(Mark.Present, marks[first.id])
        assertEquals(Mark.Late, marks[second.id])
        assertEquals(sample.inBatch("b2").size - 2, marks.values.count { it == Mark.Absent })
    }

    @Test fun `nothing on the first screen can touch a teacher's register`() {
        val store = MemoryStorage(classOf(student()), Prefs(role = Role.Teacher))
        val repo = Repo(store, TestClock(WEDNESDAY))
        repo.recordPayment("s1", 1000, PayMode.Cash, day("2026-12-01"), "")
        val register = repo.data.value

        repo.leave()
        assertNull(repo.prefs.value.role)
        repo.loadSample(Role.Teacher)
        repo.recordPayment(Sample.STUDENT, 500, PayMode.Cash, day("2026-12-01"), "")
        repo.leave()
        repo.accept(Passes.build(sample, Sample.STUDENT, 1L, compact = false)!!)
        assertEquals(Sample.STUDENT, repo.data.value.students.single().id)
        repo.leave()
        repo.startClass(app.avartan.data.Institute("Another", "Someone"), null)
        assertEquals("setting up again opens the class that is there", register, repo.data.value)
        repo.leave()
        repo.resume()
        assertEquals(register, repo.data.value)
        assertEquals("and it is what a restart would find", register, Repo(store, TestClock(WEDNESDAY)).data.value)
        assertTrue("a class that was left is gone from the phone", store.books[app.avartan.data.Book.Joined]!!.students.isEmpty())
    }

    @Test fun `UPI links and replies`() {
        assertTrue(Upi.isValid("someone@okaxis"))
        assertFalse(Upi.isValid("someone"))
        assertFalse(Upi.isValid("some one@okaxis"))
        val link = UpiRequest("a.b@okaxis", "Meera Rao", 1500, "A-1 Dec & Jan", null).link()
        assertEquals("upi://pay?pa=a.b@okaxis&pn=Meera%20Rao&am=1500.00&cu=INR&tn=A-1%20Dec%20%26%20Jan", link)
        assertEquals(UpiStatus.Success, Upi.parse("txnId=AXI1&responseCode=00&Status=SUCCESS&txnRef=9").status)
        assertEquals("4358", Upi.parse("txnId=AXI1&ApprovalRefNo=4358&Status=SUCCESS").reference)
        assertEquals(UpiStatus.Failed, Upi.parse("Status=FAILURE&txnId=undefined").status)
        assertEquals(UpiStatus.Unknown, Upi.parse(null).status)
    }

    @Test fun `a claim is confirmed with the next receipt number`() {
        val repo = Repo(MemoryStorage(classOf(student())), TestClock(WEDNESDAY))
        val a = repo.recordPayment("s1", 1000, PayMode.Cash, day("2026-10-02"), "")
        val c = repo.claim("s1", 1000, PayMode.Upi, "77")
        assertNull(c.receipt)
        val done = repo.confirm(c.id)!!
        assertEquals(a.receipt!! + 1, done.receipt)
        assertEquals(PayStatus.Confirmed, done.status)
        assertNull("can't be confirmed twice", repo.confirm(c.id))
    }

    @Test fun `moving to a dearer batch does not change what was already charged`() {
        val dear = evening.copy(id = "c", name = "Senior", rates = listOf(app.avartan.data.Rate(ym("2026-01"), 2000)))
        val s = student()
        val repo = Repo(MemoryStorage(classOf(s).let { it.copy(batches = it.batches + dear) }), TestClock(WEDNESDAY))
        repo.saveStudent(s.copy(batchId = "c"))
        val moved = repo.data.value.student("s1")!!
        assertEquals(listOf(1000, 1000, 2000), app.avartan.data.Ledger.account(repo.data.value, moved, WEDNESDAY.toLocalDate()).months.map { it.charge })
    }

    @Test fun `the sample class is made of invented people and works on any day`() {
        var d = WEDNESDAY
        repeat(120) {
            val data = Sample.build(d)
            assertTrue(data.students.all { it.phone.isEmpty() })
            assertTrue("no UPI ID, so nobody can be paid by accident", data.institute!!.upiId.isEmpty())
            data.payments.forEach { p -> assertTrue(p.date <= d.toLocalDate()) }
            assertEquals(data.payments.mapNotNull { it.receipt }.size, data.payments.mapNotNull { it.receipt }.toSet().size)
            assertTrue(data.nextReceipt > data.payments.mapNotNull { it.receipt }.max())
            data.active.forEach { app.avartan.data.Ledger.account(data, it, d.toLocalDate()) }
            d = d.plusDays(3)
        }
    }
}
