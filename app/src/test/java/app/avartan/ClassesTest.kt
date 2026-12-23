package app.avartan

import app.avartan.data.Classes
import app.avartan.data.Mark
import app.avartan.data.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassesTest {
    private fun taught(vararg marks: Pair<String, Mark>) = classOf(student()).copy(sessions = marks.map { (d, m) -> Session("b", day(d), marks = mapOf("s1" to m)) })
    private val s = student()

    @Test fun `late counts as coming, and streaks run back from the last class`() {
        val d = taught("2026-12-02" to Mark.Absent, "2026-12-04" to Mark.Late, "2026-12-07" to Mark.Present)
        val a = Classes.attendance(d, s)
        assertEquals(listOf(2, 3, 1, 2, 0), listOf(a.came, a.held, a.late, a.streak, a.missedInARow))
        assertEquals(67, a.percent)
        assertEquals(listOf(Classes.Beat.Absent, Classes.Beat.Late, Classes.Beat.Present), Classes.recent(d, s).map { it.second })
    }

    @Test fun `three misses in a row are worth a call, two are not`() {
        val two = taught("2026-12-02" to Mark.Present, "2026-12-04" to Mark.Absent, "2026-12-07" to Mark.Absent)
        assertTrue(Classes.slipping(two).isEmpty())
        val three = two.copy(sessions = two.sessions + Session("b", day("2026-12-09"), marks = mapOf("s1" to Mark.Absent)))
        assertEquals(3, Classes.slipping(three).single().second)
    }

    @Test fun `a cancelled class counts for nobody`() {
        val d = taught("2026-12-02" to Mark.Present).let { it.copy(sessions = it.sessions + Session("b", day("2026-12-04"), cancelled = true, marks = mapOf("s1" to Mark.Absent))) }
        assertEquals(100, Classes.attendance(d, s).percent)
    }

    @Test fun `the next class skips a cancelled one`() {
        val now = day("2026-12-09").atTime(12, 0)
        val d = classOf(student())
        assertEquals(day("2026-12-09"), Classes.next(d, now)!!.date)
        assertEquals(day("2026-12-11"), Classes.next(d.copy(sessions = listOf(Session("b", day("2026-12-09"), cancelled = true))), now)!!.date)
        assertEquals("a class under way is still the current one", day("2026-12-09"), Classes.next(d, day("2026-12-09").atTime(19, 0))!!.date)
        assertEquals(day("2026-12-11"), Classes.next(d, day("2026-12-09").atTime(19, 30))!!.date)
    }
}
