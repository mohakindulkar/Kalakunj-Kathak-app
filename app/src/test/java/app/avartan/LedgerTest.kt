package app.avartan

import app.avartan.data.DueState
import app.avartan.data.Ledger
import app.avartan.data.PayStatus
import app.avartan.data.Rate
import app.avartan.data.Register
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    private val today = day("2026-12-09")
    private fun account(s: app.avartan.data.Student = student(), vararg p: app.avartan.data.Payment) = Ledger.account(classOf(s, payments = p.toList()), s, today)

    @Test fun `nothing paid means every month since joining is owed`() {
        val a = account()
        assertEquals(3000, a.outstanding)
        assertEquals(listOf(DueState.Overdue, DueState.Overdue, DueState.Overdue), a.months.map { it.state })
        assertNull(a.paidThrough)
    }

    @Test fun `money settles the oldest month first`() {
        val a = account(p = arrayOf(paid(1500, "2026-10-04")))
        assertEquals(ym("2026-10"), a.paidThrough)
        assertEquals(500, a.months[1].paid)
        assertTrue(a.months[1].partly)
        assertEquals(1500, a.outstanding)
        assertEquals(listOf(ym("2026-10"), ym("2026-11")), a.coverage.values.single())
    }

    @Test fun `paying ahead fills future months and leaves nothing due`() {
        val a = account(p = arrayOf(paid(5000, "2026-10-04")))
        assertEquals(ym("2027-02"), a.paidThrough)
        assertEquals(0, a.outstanding)
        assertEquals(DueState.Paid, a.state)
    }

    @Test fun `this month is due, not late, until the due day passes`() {
        val s = student(joined = "2026-12-01")
        assertEquals(DueState.Due, Ledger.account(classOf(s), s, day("2026-12-05")).state)
        assertEquals(DueState.Overdue, Ledger.account(classOf(s), s, day("2026-12-06")).state)
    }

    @Test fun `someone who joins after the due day is not late on arrival`() {
        val s = student(joined = "2026-12-09")
        assertEquals(DueState.Due, Ledger.account(classOf(s), s, today).state)
    }

    @Test fun `raising the fee leaves old months alone`() {
        val s = student()
        val d = classOf(s).let { it.copy(batches = listOf(evening.copy(rates = evening.rates + Rate(ym("2026-12"), 1300)))) }
        assertEquals(listOf(1000, 1000, 1300), Ledger.account(d, s, today).months.map { it.charge })
    }

    @Test fun `a personal fee beats the batch fee`() {
        assertEquals(2400, account(student().copy(rates = listOf(Rate(ym("2026-10"), 800)))).outstanding)
    }

    @Test fun `a waived month costs nothing and money skips over it`() {
        val a = account(student().copy(waived = setOf(ym("2026-11"))), paid(2000, "2026-12-01"))
        assertEquals(0, a.outstanding)
        assertEquals(DueState.Waived, a.months[1].state)
        assertEquals(ym("2026-12"), a.paidThrough)
    }

    @Test fun `a claim counts for nothing until it is confirmed`() {
        val a = account(p = arrayOf(paid(3000, "2026-12-08", status = PayStatus.Claimed)))
        assertEquals(3000, a.outstanding)
        assertEquals(3000, a.claimed)
        assertEquals(0, account(p = arrayOf(paid(3000, "2026-12-08", status = PayStatus.Rejected))).claimed)
    }

    @Test fun `a quote starts with what is owed and then runs ahead`() {
        val a = account(p = arrayOf(paid(1500, "2026-10-04")))
        assertEquals(500 to listOf(ym("2026-11")), a.quote(1))
        assertEquals(2500 to listOf(ym("2026-11"), ym("2026-12"), ym("2027-01")), a.quote(3))
    }

    @Test fun `a yearly payment stays paid when the fee goes up`() {
        val s = student(joined = "2026-12-01")
        val before = classOf(s)
        val (amount, months) = Ledger.account(before, s, today).quote(12)
        assertEquals(12000, amount)
        assertEquals(ym("2027-11"), months.last())
        val p = Ledger.lock(before, paid(amount, "2026-12-09"), today)
        val raised = before.copy(payments = listOf(p), batches = listOf(evening.copy(rates = evening.rates + Rate(ym("2027-03"), 1500))))
        for (d in listOf("2027-03-20", "2027-11-20")) assertEquals(0, Ledger.account(raised, s, day(d)).outstanding)
        val after = Ledger.account(raised, s, day("2027-12-20"))
        assertEquals(1500, after.outstanding)
        assertEquals(ym("2027-11"), after.paidThrough)
    }

    @Test fun `every plan costs exactly what it settles`() {
        val s = student().copy(waived = setOf(ym("2027-02")))
        val d = classOf(s).copy(batches = listOf(evening.copy(rates = evening.rates + Rate(ym("2027-01"), 1300))))
        for (n in Ledger.PLANS) {
            val (amount, months) = Ledger.account(d, s, today).quote(n)
            assertEquals(n, months.size)
            val p = Ledger.lock(d, paid(amount, "2026-12-09"), today)
            assertEquals(months, Ledger.account(d.copy(payments = listOf(p)), s, today).coverage[p.id])
        }
        assertEquals(3 * 1000 + 3 * 1300, Ledger.account(d, s, today).quote(6).first)
    }

    @Test fun `a full batch counts those still to come at the batch's fee`() {
        val d = classOf(student("s1"), student("s2").copy(rates = listOf(Rate(ym("2026-10"), 800)))).let { it.copy(batches = listOf(evening.copy(size = 5))) }
        assertEquals(app.avartan.data.Full(2, 5, 1000 + 800 + 3 * 1000), Ledger.full(d, d.batches.single(), ym("2026-12")))
        assertEquals("more came than expected", 1800, Ledger.full(d, evening.copy(size = 1), ym("2026-12")).amount)
        assertEquals("families don't see it", 0, app.avartan.data.Passes.slice(d, "s1")!!.batches.single().size)
    }

    @Test fun `the month view adds up`() {
        val d = classOf(student("s1"), student("s2"), student("s3", joined = "2027-01-01"), payments = listOf(paid(3000, "2026-12-01", "s1")))
        val m = Ledger.month(d, ym("2026-12"), today)
        assertEquals(2, m.rows.size)
        assertEquals(1000, m.collected)
        assertEquals(1000, m.toCome)
        assertEquals(2000, m.expected)
    }

    @Test fun `the register opens safely in a spreadsheet`() {
        val s = student().copy(name = "Rao, \"Asha\"")
        val csv = Register.csv(classOf(s, student("s2").copy(name = "=SUM(A1)")), today)
        assertTrue(csv.contains("\"Rao, \"\"Asha\"\"\""))
        assertTrue(csv.contains("'=SUM(A1)"))
        assertTrue(csv.lines().first().endsWith("2026-10,2026-11,2026-12,Owed now"))
    }
}
