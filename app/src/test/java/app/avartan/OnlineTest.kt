package app.avartan

import app.avartan.data.AppJson
import app.avartan.data.Book
import app.avartan.data.ClassData
import app.avartan.data.Institute
import app.avartan.data.Ledger
import app.avartan.data.NoticeKind
import app.avartan.data.Passes
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Prefs
import app.avartan.data.Reminders
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Storage
import app.avartan.data.Student
import app.avartan.net.News
import app.avartan.net.Online
import app.avartan.net.OnlineState
import app.avartan.net.Refused
import app.avartan.net.Seal
import app.avartan.net.Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.URL
import java.time.LocalDateTime

/** A phone's memory, with the online part too. */
private class Pocket : Storage {
    val books = mutableMapOf<Book, ClassData>()
    val online = mutableMapOf<Book, OnlineState>()
    var mine = Prefs()
    override fun loadData(book: Book) = books[book] ?: ClassData()
    override fun loadPrefs() = mine
    override fun saveData(book: Book, data: ClassData) { books[book] = data }
    override fun savePrefs(prefs: Prefs) { mine = prefs }
    override fun loadOnline(book: Book) = online[book] ?: OnlineState()
    override fun saveOnline(book: Book, state: OnlineState) { online[book] = state }
}

private class Phone(base: String?, val pocket: Pocket = Pocket(), at: LocalDateTime = LocalDateTime.now()) {
    val clock = TestClock(at)
    val repo = Repo(pocket, clock)
    val news = mutableListOf<News>()
    val online = Online(repo, pocket, base?.let { Server(it, "test") }, CoroutineScope(Dispatchers.Default)) { synchronized(news) { news += it } }
    val data get() = repo.data.value
    fun sync() = runBlocking { online.sync() }.also { tick() }
    /** Real clocks move between one tap and the next. */
    fun tick() { clock.at = clock.at.plusSeconds(1) }
    fun news() = synchronized(news) { news.toList().also { news.clear() } }
    fun due(s: String) = Ledger.account(data, data.student(s)!!, repo.today()).let { it.outstanding - it.claimed }
}

/**
 * Two phones and the real server (server/test/local.js), with a pretend Razorpay behind it: the
 * whole way from a family paying to the teacher's list, and back.
 */
class OnlineTest {
    private val base: String? = System.getenv("AVARTAN_SERVER")
    private val control = "http://127.0.0.1:8789"

    private fun teacher(vararg names: String): Phone {
        assumeTrue("needs the server: see server/test/local.js", base != null)
        val t = Phone(base)
        t.repo.startClass(Institute("Test Class", "Meera Rao", upiId = "meera@upi"), evening.copy(rates = listOf(app.avartan.data.Rate(java.time.YearMonth.from(t.repo.today()), 1500))))
        val b = t.data.batches.single().id
        names.forEach { t.repo.saveStudent(Student("", "", it, b, phone = "90000 90000", joined = t.repo.today(), notes = "private note")) }
        return t
    }
    private fun Phone.id(name: String) = data.students.first { it.name == name }.id
    /** The invite is still what connects a family: scanned once, never again. */
    private fun Phone.invite(name: String, to: Phone = Phone(base)): Phone {
        to.repo.accept(Passes.decode(Passes.encode(Passes.build(data, id(name), repo.millis(), compact = true)!!))!!)
        return to.also { it.tick() }
    }

    @Test fun `telling the teacher, being confirmed, and only then a receipt`() {
        val t = teacher("Asha Rao", "Bela Shah"); val asha = t.id("Asha Rao")
        val f = t.invite("Asha Rao")
        assertTrue(t.sync()); assertTrue(f.sync())
        assertEquals(1500, f.due(asha))
        assertTrue("a reminder every day", Reminders.plan(f.data, f.repo.prefs.value.copy(reminderTime = java.time.LocalTime.of(23, 59)), f.repo.now().plusDays(10), f.repo.now().plusDays(13)).size >= 3)

        val claim = f.repo.claim(asha, 1500, PayMode.Upi, "UTR 42")
        assertTrue(f.sync()); assertTrue(f.sync()); assertTrue(t.sync())
        val told = t.news().single() as News.Claim
        assertEquals("Asha Rao", told.student.name); assertEquals("UTR 42", told.payment.reference); assertEquals(claim.id, told.payment.id)
        assertEquals("nothing counts until the teacher says so", 1, t.data.claims.size)
        assertTrue(t.sync()); assertTrue("said once", t.news().isEmpty())

        val receipt = t.repo.confirm(claim.id)!!.receipt
        assertTrue(t.sync()); assertTrue(f.sync())
        assertEquals(receipt, (f.news().single() as News.Received).payment.receipt)
        assertEquals(PayStatus.Confirmed, f.data.payments.single().status); assertEquals(0, f.due(asha))
        assertTrue(Reminders.plan(f.data, f.repo.prefs.value, f.repo.now(), f.repo.now().plusDays(3)).none { it is app.avartan.data.Nudge.FeeNudge })
        assertTrue(f.sync()); assertTrue(f.news().isEmpty())
        assertEquals("Bela is still to pay", 1500, t.due(t.id("Bela Shah")))
    }

    @Test fun `a phone that dies before it could say so says it next time`() {
        val t = teacher("Asha Rao"); val asha = t.id("Asha Rao"); val f = t.invite("Asha Rao")
        t.sync(); f.sync()
        val claim = f.repo.claim(asha, 1500, PayMode.Upi, "UTR 7"); f.sync()
        val dying = Online(t.repo, t.pocket, Server(base!!, "test"), CoroutineScope(Dispatchers.Default)) { throw IllegalStateException("switched off") }
        try { runBlocking { dying.sync() }; fail() } catch (e: IllegalStateException) { assertEquals("switched off", e.message) }
        assertEquals("already written down", 1, t.data.claims.size)

        val again = Phone(base, t.pocket)
        assertTrue(again.sync())
        assertEquals(claim.id, (again.news().single() as News.Claim).payment.id)
        assertEquals("and written down once", 1, again.data.payments.size)
        assertTrue(again.sync()); assertTrue(again.news().isEmpty())
    }

    @Test fun `a payment the teacher cannot find goes back to being due`() {
        val t = teacher("Asha Rao"); val asha = t.id("Asha Rao"); val f = t.invite("Asha Rao")
        t.sync(); f.sync()
        val claim = f.repo.claim(asha, 1500, PayMode.Bank, "")
        f.sync(); t.sync(); t.repo.reject(claim.id); t.sync(); f.sync()
        assertEquals(claim.id, (f.news().single() as News.NotFound).payment.id)
        assertEquals(1500, f.due(asha))
        f.sync(); t.sync(); assertTrue("it is not told again", t.data.claims.isEmpty())
    }

    @Test fun `paying online marks itself on both phones`() = runBlocking {
        val t = teacher("Asha Rao"); val asha = t.id("Asha Rao"); val f = t.invite("Asha Rao")
        try { t.online.connect("rzp_test_goodkey123", "wrongsecret"); fail() } catch (e: Refused) { assertEquals("gateway-keys", e.code) }
        assertEquals("none", t.online.state.value.gateway)
        t.online.connect("rzp_test_goodkey123", "goodsecret123")
        assertEquals("test", t.online.state.value.gateway)
        t.sync(); f.sync()
        assertEquals("test", f.online.state.value.gateway)

        val w = f.online.pay(f.data.student(asha)!!, 1500, "A-1, this month")
        assertEquals(w, f.online.state.value.order); assertFalse(f.online.check(w))
        assertEquals(1500, f.due(asha))
        pay(w.url)
        assertTrue(f.online.check(w))
        assertNull(f.online.state.value.order)
        val early = f.data.payments.single()
        assertEquals(PayStatus.Confirmed, early.status); assertEquals(PayMode.Online, early.mode); assertEquals("the teacher gives the number", null, early.receipt)
        assertEquals(0, f.due(asha)); assertTrue(f.news().single() is News.Received)

        t.sync()
        val told = t.news().single() as News.Paid
        assertTrue(told.test); assertEquals(1500, told.payment.amount); assertEquals(0, t.due(asha))
        assertEquals("never twice", 1, t.data.payments.size)
        f.sync()
        assertEquals(told.payment, f.data.payments.single()); assertTrue(f.news().isEmpty())

        // Taken out again, such as after a trial payment: it stays out on both phones.
        t.repo.deletePayment(told.payment.id); t.sync(); f.sync(); f.sync(); t.sync()
        assertEquals(emptyList<Any>(), f.data.payments); assertEquals(emptyList<Any>(), t.data.payments); assertEquals(1500, f.due(asha))
    }

    @Test fun `a payment is found even if the family never comes back to the app`() = runBlocking {
        val t = teacher("Asha Rao"); val f = t.invite("Asha Rao")
        t.online.connect("rzp_live_goodkey123", "livesecret123"); t.sync(); f.sync()
        pay(f.online.pay(f.data.students.single(), 1500, "x").url, comeBack = false)
        t.sync(); assertTrue(t.news().isEmpty())
        URL("$control/tick").readText()
        t.sync(); assertFalse((t.news().single() as News.Paid).test)
        f.sync(); assertEquals(0, f.due(f.data.students.single().id))
    }

    @Test fun `notices, classes and fees arrive by themselves, and wake only for news`() {
        val t = teacher("Asha Rao", "Bela Shah"); val f = t.invite("Asha Rao")
        t.sync(); f.sync(); assertTrue("joining is not news", f.news().isEmpty())
        t.tick(); t.repo.post("No class today", "", NoticeKind.Cancelled, emptySet(), false); t.sync()
        f.sync(); assertEquals("No class today", (f.news().single() as News.Posted).notice.title)
        t.repo.saveInstitute(t.data.institute!!.copy(upiId = "new@upi")); t.sync()
        f.sync(); assertEquals("new@upi", f.data.institute!!.upiId); assertTrue(f.news().isEmpty())
        f.repo.markRead(f.data.students.single().id, f.data.notices.map { it.id })
        t.repo.post("Practice", "", NoticeKind.General, emptySet(), false); t.sync(); f.sync()
        assertEquals("what was read stays read", 1, f.data.notices.count { it.readBy.isEmpty() })
    }

    @Test fun `brother and sister on one phone`() {
        val t = teacher("Asha Rao", "Arun Rao"); val f = t.invite("Arun Rao", t.invite("Asha Rao"))
        t.sync(); f.sync()
        t.tick(); t.repo.post("Show on Sunday", "", NoticeKind.Event, emptySet(), false)
        t.repo.recordPayment(t.id("Arun Rao"), 1500, PayMode.Cash, t.repo.today(), ""); t.sync(); f.sync()
        val news = f.news()
        assertEquals("one notice for the two of them", 1, news.count { it is News.Posted })
        assertEquals("Arun Rao", news.filterIsInstance<News.Received>().single().student.name)
        assertEquals(1500, f.due(t.id("Asha Rao"))); assertEquals(0, f.due(t.id("Arun Rao")))
    }

    @Test fun `nothing private leaves the phone, and nothing at all when it is off`() {
        val t = teacher("Asha Rao"); val f = t.invite("Asha Rao")
        assertFalse("private note" in AppJson.encodeToString(ClassData.serializer(), Passes.slice(t.data, t.id("Asha Rao"))!!))
        assertFalse(t.repo.room()!! in AppJson.encodeToString(ClassData.serializer(), Passes.slice(t.data, t.id("Asha Rao"))!!))
        t.sync(); f.sync()
        runBlocking { t.online.leave() }
        assertFalse(t.repo.prefs.value.online); assertFalse(t.online.on()); assertFalse(t.sync())
        assertTrue("the family's phone is not broken by it", f.sync()); assertEquals(1, f.data.students.size)
        val sample = Phone(base); sample.repo.loadSample(Role.Teacher); assertFalse(sample.online.on())
        assertFalse(Phone(null).online.exists)
    }

    @Test fun `a lost connection changes nothing and is made up for later`() {
        val t = teacher("Asha Rao"); val f = t.invite("Asha Rao"); val asha = t.id("Asha Rao")
        t.sync()
        val lost = Phone("http://127.0.0.1:9", f.pocket)
        lost.repo.claim(asha, 1500, PayMode.Cash, "")
        assertFalse(lost.sync()); assertEquals(Online.Reach.Away, lost.online.reach.value)
        val again = Phone(base, f.pocket)
        assertTrue(again.sync()); t.sync(); assertEquals(1, t.news().size)
    }

    @Test fun `a new phone with the backup carries on`() {
        val t = teacher("Asha Rao"); val f = t.invite("Asha Rao")
        t.sync(); f.sync(); f.repo.claim(t.id("Asha Rao"), 1500, PayMode.Upi, ""); f.sync(); t.sync(); t.repo.confirm(t.data.claims.single().id); t.sync()
        val n = Phone(base); n.repo.restore(t.data); n.tick()
        assertTrue(n.sync()); assertTrue("what was dealt with is not asked again", n.news().isEmpty()); assertEquals(1, n.data.payments.size)
        n.tick(); n.repo.post("From the new phone", "", NoticeKind.General, emptySet(), false); n.sync(); f.sync()
        assertEquals("From the new phone", f.data.notices.single().title)
    }

    @Test fun `it goes on its own a moment after a change`() {
        val t = teacher("Asha Rao"); val f = t.invite("Asha Rao"); t.sync(); f.sync()
        t.repo.onChange = { t.online.nudge() }
        t.tick(); t.repo.post("Hello", "", NoticeKind.General, emptySet(), false)
        val sent = t.pocket.online[Book.Mine]!!.sent
        runBlocking { for (i in 1..60) { if (t.pocket.online[Book.Mine]!!.sent != sent) break; delay(100) } }
        f.sync(); assertEquals(1, f.news().size)
    }

    @Test fun `sixty students go in a few letters`() {
        val t = teacher(*Array(60) { "Student $it" })
        assertTrue(t.sync()); assertEquals(60, t.online.state.value.sent.size)
        t.repo.setActive(t.id("Student 7"), false); t.sync(); assertEquals(59, t.online.state.value.sent.size)
    }

    @Test fun `the locks match the server's own tests`() {
        val v = AppJson.parseToJsonElement(File("../server/test/vectors.json").readText()).jsonObject.mapValues { it.value.jsonPrimitive.content }
        val s = student().copy(id = v["id"]!!, secret = v["secret"]!!)
        assertEquals(v["token"], Seal.token(s)); assertEquals(v["key"], Seal.key(s))
        assertEquals(v["plain"], Seal.open(s, "claim", v["sealed"]!!))
        assertNull(Seal.open(s, "pass", v["sealed"]!!)); assertNull(Seal.open(s.copy(secret = "other"), "claim", v["sealed"]!!)); assertNull(Seal.open(s, "claim", "rubbish"))
        assertNotNull(Seal.open(s, "claim", Seal.close(s, "claim", "x")))
    }

    /** Presses Pay on the pretend payment page. A browser would then follow it back to our server. */
    private fun pay(url: String, comeBack: Boolean = true) {
        val c = URL("$url?pay").openConnection() as java.net.HttpURLConnection
        c.instanceFollowRedirects = false
        assertEquals(302, c.responseCode)
        if (comeBack) assertTrue("₹1,500 paid" in URL(c.getHeaderField("Location")).readText())
    }
}
