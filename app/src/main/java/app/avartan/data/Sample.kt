package app.avartan.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random

/**
 * A class to look around in before typing anything. The institute is Kalakunj; every student is
 * made up, and none has a phone number, so nothing here can message a real person.
 */
object Sample {
    const val STUDENT = "s-aarohi"

    private val roster = listOf(
        "Aarohi Kulkarni" to "b2", "Ananya Deshpande" to "b2", "Saanvi Joshi" to "b1", "Ira Patil" to "b1",
        "Mrunmayee Sawant" to "b3", "Tanvi Gokhale" to "b3", "Riya Shetty" to "b2", "Gauri Bhosale" to "b2",
        "Diya Nair" to "b1", "Kavya Iyer" to "b2", "Sharvari Pawar" to "b3", "Anvi Chavan" to "b1",
        "Manasi Rane" to "b3", "Swara Phadke" to "b2", "Isha Kamat" to "b1", "Nidhi Gupta" to "b2",
        "Juhi Mehta" to "b3", "Avani Shah" to "b1", "Rucha Naik" to "b2", "Meera Jadhav" to "b3",
        "Pihu Sharma" to "b1", "Vedika More" to "b2",
    )

    fun build(now: LocalDateTime): ClassData {
        val today = now.toLocalDate()
        val month = YearMonth.from(today)
        val start = month.minusMonths(5)
        val r = Random(16)
        val batches = listOf(
            Batch("b1", "Little Feet", setOf(2, 4), LocalTime.of(17, 0), 60, listOf(Rate(start, 1200)), "Hall 1"),
            Batch("b2", "Praveshika", setOf(1, 3, 5), LocalTime.of(18, 30), 75, listOf(Rate(start, 1500)), "Hall 1", size = 10),
            Batch("b3", "Madhyama", setOf(6, 7), LocalTime.of(8, 0), 90, listOf(Rate(start, 1800)), "Main hall"),
        )
        val students = roster.mapIndexed { i, (name, batch) ->
            val id = if (i == 0) STUDENT else "s-${i + 1}"
            Student(
                id = id, code = "KKK-${(i + 1).toString().padStart(3, '0')}", name = name, batchId = batch,
                joined = start.atDay(1 + (i * 3) % 9).minusMonths(if (i % 3 == 0) 8L else 0L),
                feesFrom = start, secret = "sample-secret-$id",
                waived = if (i == 13) setOf(month.minusMonths(1)) else emptySet(),
            )
        }
        val dueDay = 5
        val payments = ArrayList<Payment>()
        // How many months behind (or ahead, if negative) each student is right now.
        val behind = listOf(1, 0, 0, 1, -1, 0, 0, 2, 0, 0, 0, 0, 1, 0, 0, 0, -2, 0, 0, 3, 0, 1)
        students.forEachIndexed { i, s ->
            val fee = batches.first { it.id == s.batchId }.rates.first().amount
            val upTo = month.minusMonths(behind[i].toLong())
            var m = start
            while (m <= upTo) {
                val together = if (i % 5 == 4 && m.plusMonths(1) <= upTo) 2 else 1
                val day = minOf(m.atDay(1 + r.nextInt(8)), today)
                payments += Payment(
                    "p-${s.id}-$m", s.id, fee * together,
                    listOf(PayMode.Upi, PayMode.Upi, PayMode.Cash, PayMode.Bank)[r.nextInt(4)], maxOf(day, start.atDay(1)),
                )
                m = m.plusMonths(together.toLong())
            }
        }
        val numbered = payments.sortedBy { it.date }.mapIndexed { i, p -> p.copy(receipt = i + 1) }.toMutableList()
        // One payment waiting for a tick.
        numbered += Payment("p-claim", "s-4", 1200, PayMode.Upi, today, PayStatus.Claimed, null, "435812907756")

        val sessions = ArrayList<Session>()
        val topics = listOf("Tatkar in dugun", "Teentaal tukda 3 and 4", "Hastak revision", "Chakradhar, first half", "Vandana with bhav", "Ladi in ati-drut", "Gat nikas")
        var d = start.atDay(1)
        while (d < today) {
            batches.filter { it.meetsOn(d) }.forEach { b ->
                val marks = students.filter { it.batchId == b.id && it.joined <= d }.associate { s ->
                    val roll = r.nextInt(100)
                    // Gauri has quietly stopped coming: the app should notice.
                    val gone = s.id == "s-8" && d > today.minusDays(9)
                    s.id to if (gone || roll < 9) Mark.Absent else if (roll < 15) Mark.Late else Mark.Present
                }
                if (marks.isNotEmpty()) sessions += Session(b.id, d, marks = marks, topic = topics[r.nextInt(topics.size)])
            }
            d = d.plusDays(1)
        }
        val zone = ZoneId.systemDefault()
        fun ago(days: Long, hour: Int) = minOf(today.minusDays(days).atTime(hour, 10), now.minusMinutes(12)).atZone(zone).toInstant().toEpochMilli()
        val notices = listOf(
            Notice("n1", "Costume trial on Sunday", "Please bring your ghungroo and a plain white churidar. Parents can wait in Hall 1.", NoticeKind.Event, emptySet(), ago(0, 11), pinned = true),
            Notice("n2", "Praveshika starts 15 minutes late on Friday", "Class will run from 6:45 to 8:00 pm this Friday only.", NoticeKind.TimeChange, setOf("b2"), ago(2, 16)),
            Notice("n3", "Exam forms are open", "Praveshika Pratham forms are with me. Bring two passport photos by the end of the month.", NoticeKind.General, setOf("b2", "b3"), ago(6, 9), readBy = setOf(STUDENT)),
        )
        val materials = listOf(
            Material("m1", "Teentaal theka, slow practice", Shelf.Lessons, MediaType.Link, "https://www.youtube.com/results?search_query=teentaal+theka+slow", emptySet(), today.minusDays(3), "Clap along for five minutes a day."),
            Material("m2", "Write the bols of tukda 3", Shelf.Assignments, MediaType.Link, "https://www.youtube.com/results?search_query=kathak+tukda+teentaal", setOf("b2"), today.minusDays(5), "In your notebook, with taal signs."),
            Material("m3", "Annual day rehearsal", Shelf.Gallery, MediaType.Link, "https://www.youtube.com/results?search_query=kathak+group+performance", emptySet(), today.minusDays(12)),
        )
        val exams = listOf(
            Exam("e1", "Praveshika Pratham: practical", today.plusDays(24), 75, setOf("b2")),
            Exam("e2", "Term test: layakari", today.minusDays(38), 50, setOf("b2"),
                marks = students.filter { it.batchId == "b2" }.associate { it.id to 31 + r.nextInt(18) },
                remarks = mapOf(STUDENT to "Lovely footwork. Work on holding the sam.")),
        )
        return ClassData(
            institute = Institute(
                name = "Kalakunj Kathak Kendra", teacher = "Vishakha Indulkar",
                credentials = "Nritya Visharad in Kathak, preparing for Alankar",
                about = "More than 11 years of dance, teaching for over 2.",
                subject = "Kathak", dueDay = dueDay, sample = true,
            ),
            batches = batches, students = students, payments = numbered, sessions = sessions, notices = notices,
            materials = materials, exams = exams, nextReceipt = numbered.size, nextCode = students.size + 1,
        )
    }
}
