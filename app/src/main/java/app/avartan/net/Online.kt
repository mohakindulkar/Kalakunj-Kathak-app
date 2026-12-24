package app.avartan.net

import app.avartan.data.AppJson
import app.avartan.data.Book
import app.avartan.data.ClassData
import app.avartan.data.ClassPass
import app.avartan.data.Notice
import app.avartan.data.Passes
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Payment
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Storage
import app.avartan.data.Student
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What this phone remembers about its talks with the server. One for each book. */
@Serializable
data class OnlineState(
    /** The teacher's token this belongs to; another one starts from nothing. */
    val room: String = "",
    /** Teacher: the last event taken in, and what each student was last sent (as fingerprints). */
    val since: Long = 0,
    val sent: Map<String, String> = emptyMap(),
    /** Teacher: when that last event happened. Student: up to when the teacher's copy knows of payments. */
    val heard: Long = 0,
    val heardFor: Map<String, Long> = emptyMap(),
    val lastAt: Long = 0,
    /** none, test or live. */
    val gateway: String = "none",
    val topics: List<String> = emptyList(),
    val push: PushConfig? = null,
    val okAt: Long = 0,
    /** Student: a payment page that was opened and has not answered yet. */
    val order: Waiting? = null,
)

@Serializable
data class Waiting(val order: String, val studentId: String, val amount: Int, val url: String, val at: Long)

/** Something another person did, worth a notification. */
sealed interface News {
    val student: Student
    /** To a teacher. */
    data class Claim(override val student: Student, val payment: Payment) : News
    data class Paid(override val student: Student, val payment: Payment, val test: Boolean) : News
    /** To a family. */
    data class Received(override val student: Student, val payment: Payment) : News
    data class NotFound(override val student: Student, val payment: Payment) : News
    data class Posted(override val student: Student, val notice: Notice) : News
}

/** What a claim of payment says, once unlocked on the teacher's phone. */
@Serializable
private data class ClaimBody(val amount: Int, val mode: PayMode = PayMode.Upi, val date: String = "", val reference: String = "")

/**
 * Keeps a teacher's phone and the families' phones saying the same thing, with nobody tapping
 * "send". With no [server] it does nothing at all and the app works by invites, as before.
 */
class Online(
    private val repo: Repo,
    private val storage: Storage,
    private val server: Server?,
    private val scope: CoroutineScope,
    private val tell: (News) -> Unit,
) {
    enum class Reach { Fine, Away }

    private var book = repo.prefs.value.book
    private val _state = MutableStateFlow(storage.loadOnline(book))
    private val _reach = MutableStateFlow(Reach.Fine)
    private val _busy = MutableStateFlow(false)
    val state: StateFlow<OnlineState> = _state.asStateFlow()
    val reach: StateFlow<Reach> = _reach.asStateFlow()
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val one = Mutex()
    private var waiting: Job? = null
    @Volatile private var wanted = false

    /** Whether there is a server at all. */
    val exists get() = server != null

    /** Whether this class, on this phone, talks to it. */
    fun on(): Boolean {
        val p = repo.prefs.value
        val i = repo.data.value.institute ?: return false
        return server != null && p.online && !i.sample && when (p.role) { Role.Teacher -> p.book == Book.Mine; Role.Student -> p.book == Book.Joined; null -> false }
    }

    /** Something changed here. Waits a moment, so that ten taps make one trip. */
    @Synchronized
    fun nudge() {
        if (!on()) return
        wanted = true
        if (waiting?.isActive == true) return
        waiting = scope.launch { while (wanted) { delay(PAUSE_MS); wanted = false; sync() } }
    }

    /** Syncs, but waits no longer than [ms]: a request that hangs is left to end by itself. */
    suspend fun syncWithin(ms: Long) { withTimeoutOrNull(ms) { scope.launch { sync() }.join() } }

    /** Sends what is new here and takes in what is new there. False when it could not. */
    suspend fun sync(): Boolean = one.withLock {
        if (!on()) return false
        turnTo(repo.prefs.value.book)
        _busy.value = true
        try {
            withContext(Dispatchers.IO) { if (repo.prefs.value.role == Role.Teacher) syncTeacher(server!!) else syncStudents(server!!) }
            save { it.copy(okAt = repo.millis()) }
            _reach.value = Reach.Fine
            true
        } catch (_: IOException) {
            _reach.value = Reach.Away
            false
        } finally {
            _busy.value = false
        }
    }

    @Synchronized
    private fun turnTo(now: Book) {
        if (now == book) return
        book = now
        _state.value = storage.loadOnline(now)
    }

    /** Screens save here too (a payment page that was opened), so never two at once. */
    @Synchronized
    private fun save(change: (OnlineState) -> OnlineState) {
        val next = change(_state.value)
        if (next == _state.value) return
        _state.value = next
        storage.saveOnline(book, next)
    }

    // ---- The teacher's phone

    private fun syncTeacher(server: Server) {
        val room = repo.room() ?: return
        if (_state.value.room != room) save { OnlineState(room = room) }
        while (true) {
            val d = repo.data.value
            val was = _state.value
            val here = d.active.filter { it.secret.isNotEmpty() }
            val changed = here.mapNotNull { s -> Passes.slice(d, s.id)?.let { Triple(s, it, print(it)) } }.filter { (s, _, print) -> was.sent[s.id] != print }
            val at = maxOf(repo.millis(), was.lastAt + 1)
            val put = buildList {
                var size = 0
                for ((s, slice, print) in changed) {
                    val sealed = Seal.close(s, PASS, AppJson.encodeToString(ClassPass.serializer(), ClassPass(sentAt = at, data = slice, heard = was.heard)))
                    size += sealed.length
                    if (isNotEmpty() && (size > 400_000 || this.size == 25)) break
                    add(Put(s.id, Seal.key(s), at, loud = was.sent[s.id]?.substringAfter('.') != print.substringAfter('.'), pass = sealed))
                }
            }
            val drop = (was.sent.keys - here.map { it.id }.toSet()).toList()
            val r = server.teacherSync(room, TeacherAsk(put, drop, was.since))

            val fresh = r.events.mapNotNull { e -> d.student(e.student)?.let { s -> payment(e, s) } }
            // Written down first, so that a phone switched off right here asks again rather than forgets.
            val added = repo.take(room, fresh)
            // Someone opened the sample class meanwhile, so nothing was written down: ask again next time.
            if (repo.prefs.value.book != Book.Mine || repo.data.value.room != room) return
            // Told before it is ticked off: if Android ends the app in between, the next look tells it again.
            // The same news replaces its own notification, so nobody sees it twice.
            val lately = r.events.filter { it.at > repo.millis() - DAY_MS }.map { it.id }.toSet()
            val asked = fresh.associateBy { it.id }
            repo.data.value.payments.filter { p -> asked[p.id]?.status == p.status && (p.id in lately || added.any { it.id == p.id }) }.forEach { p ->
                val s = d.student(p.studentId) ?: return@forEach
                tell(if (p.status == PayStatus.Claimed) News.Claim(s, p) else News.Paid(s, p, r.events.any { it.id == p.id && test(it) }))
            }
            save {
                it.copy(
                    sent = it.sent - drop.toSet() + put.associate { p -> p.id to changed.first { c -> c.first.id == p.id }.third },
                    since = r.events.lastOrNull()?.seq ?: it.since, heard = r.events.maxOfOrNull { e -> e.at }?.coerceAtLeast(it.heard) ?: it.heard,
                    lastAt = if (put.isEmpty()) it.lastAt else at, gateway = r.gateway, topics = r.topics, push = r.push,
                )
            }
            if (!r.more && put.size == changed.size && added.isEmpty()) return
        }
    }

    private fun payment(e: Event, s: Student): Payment? = try {
        val day = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).toLocalDate()
        if (e.kind == "paid") AppJson.decodeFromString(PaidBody.serializer(), e.body).let { Payment(e.id, s.id, it.amount, PayMode.Online, day, PayStatus.Confirmed, reference = it.reference) }
        else Seal.open(s, CLAIM, e.body)?.let { AppJson.decodeFromString(ClaimBody.serializer(), it) }?.takeIf { it.amount in 1..500_000 }?.let { c ->
            val said = runCatching { LocalDate.parse(c.date) }.getOrNull()?.takeIf { it in day.minusDays(60)..day.plusDays(1) } ?: day
            // Only the server can say that money came in online.
            Payment(e.id, s.id, c.amount, if (c.mode == PayMode.Online) PayMode.Upi else c.mode, said, PayStatus.Claimed, reference = c.reference.take(60))
        }
    } catch (_: SerializationException) {
        null
    }

    private fun test(e: Event) = e.kind == "paid" && AppJson.decodeFromString(PaidBody.serializer(), e.body).test

    /** Changes whenever the slice does; the part after the dot only when there is news to wake someone for. */
    private fun print(slice: ClassData): String {
        fun short(d: ClassData) = Seal.sha(AppJson.encodeToString(ClassData.serializer(), d)).take(16)
        return short(slice) + "." + short(ClassData(payments = slice.payments, notices = slice.notices))
    }

    /** Connects the teacher's own Razorpay account, or forgets it when [key] is null. */
    suspend fun connect(key: String?, secret: String?): Unit = one.withLock {
        val to = server ?: return
        turnTo(repo.prefs.value.book)
        val room = repo.room() ?: return
        val r = withContext(Dispatchers.IO) { to.gateway(room, Keys(key, secret)) }
        save { (if (it.room == room) it else OnlineState(room = room)).copy(gateway = r.gateway) }
    }

    /** Takes the class off the server. Fails rather than pretend, if the server can't be reached. */
    suspend fun leave(): Unit = one.withLock {
        turnTo(repo.prefs.value.book)
        val room = repo.data.value.room
        if (room.isNotEmpty()) withContext(Dispatchers.IO) {
            try { server?.leave(room) } catch (e: Refused) { if (e.status != 401) throw e } // 401: it was never there.
        }
        save { OnlineState() }
        repo.setPrefs { it.copy(online = false) }
    }

    // ---- A family's phone

    private fun syncStudents(server: Server) {
        var last: StudentReply? = null
        val topics = mutableListOf<String>()
        for (s in repo.data.value.students.filter { it.secret.isNotEmpty() }) {
            val d = repo.data.value
            val claims = d.payments.filter { it.studentId == s.id && it.status == PayStatus.Claimed }.takeLast(10).map {
                ClaimPut(it.id, Seal.close(s, CLAIM, AppJson.encodeToString(ClaimBody.serializer(), ClaimBody(it.amount, it.mode, it.date.toString(), it.reference))))
            }
            val r = try { server.studentSync(Seal.token(s), StudentAsk(d.passes[s.id] ?: 0, claims)) } catch (e: Refused) {
                if (e.status == 404) continue else throw e // The teacher's phone has not been online yet.
            }
            last = r
            topics += r.topics
            val pass = r.pass?.let { Seal.open(s, PASS, it) }?.let { runCatching { AppJson.decodeFromString(ClassPass.serializer(), it) }.getOrNull() }
                ?.takeIf { p -> p.data.students.singleOrNull()?.id == s.id && p.data.institute != null }
            // What Razorpay confirmed and the teacher's phone has not written into the register yet.
            val heard = pass?.heard ?: _state.value.heardFor[s.id] ?: 0
            val early = r.paid.filter { it.at > heard }.map {
                Payment(it.id, s.id, it.amount, PayMode.Online, Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate(), PayStatus.Confirmed, reference = it.payment.orEmpty())
            }
            val before = repo.refresh(s.id, pass, early) ?: return
            save { it.copy(heardFor = it.heardFor + (s.id to heard)) }
            news(s, before, repo.data.value)
        }
        val r = last
        // The money of a page that was opened is in the register now, so there is nothing left to wait for.
        save { it.copy(order = it.order?.takeIf { w -> repo.data.value.payments.none { p -> p.id == w.order } }) }
        save { if (r == null) it.copy(gateway = "none", topics = emptyList()) else it.copy(gateway = r.gateway, topics = topics.distinct(), push = r.push) }
    }

    private fun news(s: Student, before: ClassData, after: ClassData) {
        val had = before.payments.associateBy { it.id }
        val lately = repo.today().minusDays(14)
        after.payments.filter { it.studentId == s.id && it.date >= lately && had[it.id]?.status != it.status }.forEach { p ->
            when (p.status) {
                PayStatus.Confirmed -> tell(News.Received(s, p))
                PayStatus.Rejected -> if (had[p.id] != null) tell(News.NotFound(s, p))
                PayStatus.Claimed -> Unit
            }
        }
        // Whatever was posted before the last pass was made has been seen, or was never sent as news.
        val since = maxOf(before.passes[s.id] ?: 0, repo.millis() - 3 * DAY_MS)
        val known = before.notices.map { it.id }.toSet()
        after.noticesFor(s).filter { it.id !in known && it.postedAt > since && s.id !in it.readBy }.forEach { tell(News.Posted(s, it)) }
    }

    /** Opens a payment page for [amount]. The answer is a page to show, or that it was paid already. */
    suspend fun pay(s: Student, amount: Int, about: String): Waiting {
        val phone = s.phone.filter { it.isDigit() || it == '+' }
        val r = withContext(Dispatchers.IO) { (server ?: throw IOException()).pay(Seal.token(s), PayAsk(amount, about, s.name, phone)) }
        val w = Waiting(r.order, s.id, amount, r.url.orEmpty(), repo.millis())
        save { it.copy(order = w) }
        return w
    }

    /** Asks whether the page that was opened has been paid. When it has, the payment is already in the register. */
    suspend fun check(w: Waiting): Boolean {
        val s = repo.data.value.student(w.studentId) ?: return false
        val said = withContext(Dispatchers.IO) { (server ?: throw IOException()).check(Seal.token(s), w.order) }.status
        if (said == "open") return false
        if (said == "paid" && !sync()) throw IOException("paid, but the register did not come")
        forget(w)
        return said == "paid"
    }

    fun forget(w: Waiting) = save { if (it.order?.order == w.order) it.copy(order = null) else it }

    private companion object {
        const val PAUSE_MS = 1500L
        const val DAY_MS = 86_400_000L
        const val PASS = "pass"
        const val CLAIM = "claim"
    }
}
