package app.avartan

import app.avartan.data.Batch
import app.avartan.data.Book
import app.avartan.data.ClassData
import app.avartan.data.Institute
import app.avartan.data.Passes
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Payment
import app.avartan.data.Prefs
import app.avartan.data.Rate
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Sample
import app.avartan.data.Storage
import app.avartan.data.Student
import app.avartan.net.Online
import app.avartan.net.OnlineState
import app.avartan.net.Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

class MemoryStorage(data: ClassData = ClassData(), var prefs: Prefs = Prefs()) : Storage {
    val books = mutableMapOf(prefs.book to data)
    override fun loadData(book: Book) = books[book] ?: ClassData()
    override fun loadPrefs() = prefs
    override fun saveData(book: Book, data: ClassData) { books[book] = data }
    override fun savePrefs(prefs: Prefs) { this.prefs = prefs }
}

class TestClock(var at: LocalDateTime) : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = at.atZone(zone).toInstant()
}

/** Wednesday 9 December 2026, twenty minutes before the evening batch. */
val WEDNESDAY: LocalDateTime = LocalDateTime.of(2026, 12, 9, 18, 10)

fun ym(t: String): YearMonth = YearMonth.parse(t)
fun day(t: String): LocalDate = LocalDate.parse(t)

val evening = Batch("b", "Evening", setOf(1, 3, 5), LocalTime.of(18, 30), 60, listOf(Rate(ym("2026-01"), 1000)))
fun student(id: String = "s1", joined: String = "2026-10-01", from: String = joined.take(7)) =
    Student(id, "A-1", "Asha Rao", "b", joined = day(joined), feesFrom = ym(from), secret = "k-$id")
fun paid(amount: Int, on: String, student: String = "s1", receipt: Int = 1, status: PayStatus = PayStatus.Confirmed) =
    Payment("p-$on-$receipt", student, amount, PayMode.Upi, day(on), status, receipt)
fun classOf(vararg s: Student, payments: List<Payment> = emptyList()) =
    ClassData(Institute("Test Class", "Meera Rao", dueDay = 5), listOf(evening), s.toList(), payments)

fun sampleRepo(role: Role, at: LocalDateTime = WEDNESDAY) =
    Repo(MemoryStorage(Sample.build(at), Prefs(role = role, studentId = Sample.STUDENT, book = Book.Sample, askedNotifications = true, tips = false)), TestClock(at))

/** The sample class as if it were somebody's own, on a phone whose last talk with the server left [state]. The server itself is out of reach. */
fun phone(role: Role, state: OnlineState, at: LocalDateTime = WEDNESDAY): Pair<Repo, Online> {
    val book = if (role == Role.Teacher) Book.Mine else Book.Joined
    val sample = Sample.build(at).let { it.copy(institute = it.institute!!.copy(sample = false, upiId = "example@upi")) }
        .let { if (role == Role.Teacher) it else Passes.slice(it, Sample.STUDENT)!! }
    val storage = object : Storage by MemoryStorage(sample, Prefs(role = role, studentId = Sample.STUDENT, book = book, askedNotifications = true, tips = false)) {
        override fun loadOnline(book: Book) = state
        override fun saveOnline(book: Book, state: OnlineState) {}
    }
    val repo = Repo(storage, TestClock(at))
    return repo to Online(repo, storage, Server("http://127.0.0.1:9", "test"), CoroutineScope(Dispatchers.Default)) { }
}
