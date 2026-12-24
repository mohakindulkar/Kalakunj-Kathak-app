package app.avartan.data

import app.avartan.net.OnlineState
import app.avartan.net.Seal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Where the files live. A test keeps them in memory; the phone keeps them on disk. */
interface Storage {
    fun loadData(book: Book): ClassData
    fun loadPrefs(): Prefs
    fun saveData(book: Book, data: ClassData)
    fun savePrefs(prefs: Prefs)
    fun loadOnline(book: Book): OnlineState = OnlineState()
    fun saveOnline(book: Book, state: OnlineState) {}
}

/** The one place class data changes. Every screen reads [data]; every action goes through here. */
class Repo(private val storage: Storage, private val clock: Clock = Clock.systemDefaultZone()) {
    private val _prefs = MutableStateFlow(storage.loadPrefs())
    private val _data = MutableStateFlow(storage.loadData(_prefs.value.book))
    val data: StateFlow<ClassData> = _data.asStateFlow()
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()

    /** Called after any change, so alarms can be laid out again. */
    var onChange: () -> Unit = {}

    fun today(): LocalDate = LocalDate.now(clock)
    fun now(): LocalDateTime = LocalDateTime.now(clock)
    fun millis(): Long = clock.millis()

    @Synchronized
    private fun edit(change: (ClassData) -> ClassData) {
        val next = change(_data.value)
        if (next == _data.value) return
        _data.value = next
        storage.saveData(_prefs.value.book, next)
        onChange()
    }

    @Synchronized
    fun setPrefs(change: (Prefs) -> Prefs) {
        val next = change(_prefs.value)
        if (next == _prefs.value) return
        _prefs.value = next
        storage.savePrefs(next)
        onChange()
    }

    private fun id(): String = buildString { repeat(8) { append(ID[random.nextInt(ID.length)]) } }
    private fun secret(): String = buildString { repeat(16) { append(ID[random.nextInt(ID.length)]) } }

    // ---- Getting started

    /** Turns to another book, changing it on the way if asked, and takes up a role in it. */
    @Synchronized
    private fun open(book: Book, role: Role?, studentId: String? = null, change: (ClassData) -> ClassData = { it }) {
        val was = if (book == _prefs.value.book) _data.value else storage.loadData(book)
        val next = change(was)
        if (next != was) storage.saveData(book, next)
        _data.value = next
        setPrefs { it.copy(book = book, role = role, studentId = studentId, remindedUntil = millis()) }
        onChange()
    }

    fun loadSample(role: Role) = open(Book.Sample, role, Sample.STUDENT) { Sample.build(now()) }

    /** A register that is already there is opened, never replaced. */
    fun startClass(institute: Institute, batch: Batch?) = open(Book.Mine, Role.Teacher) { mine ->
        if (mine.institute != null) mine
        else ClassData(institute = institute.copy(sample = false), batches = listOfNotNull(batch?.copy(id = id())))
    }

    /** Back to the teacher's own class after a look at the first screen. */
    fun resume() = open(Book.Mine, Role.Teacher)

    enum class Took { Joined, Updated, Older, OtherClass }

    /** Takes a pass from the teacher: the first one joins the class, later ones bring it up to date. */
    @Synchronized
    fun accept(pass: ClassPass): Took {
        val s = pass.data.students.first()
        val mine = if (_prefs.value.book == Book.Joined) _data.value else storage.loadData(Book.Joined)
        val first = mine.institute == null
        if (!first && !Passes.sameClass(mine, pass)) return Took.OtherClass
        // An old message found further up the chat must not undo what came after it.
        if (pass.sentAt < (mine.passes[s.id] ?: 0)) return Took.Older
        open(Book.Joined, Role.Student, s.id) { Passes.merge(it, pass) }
        return if (first) Took.Joined else Took.Updated
    }

    /** Back to the first screen. A joined class or the sample is forgotten; a teacher's own stays put. */
    fun leave() {
        if (_prefs.value.book != Book.Mine) edit { ClassData() }
        open(Book.Mine, null)
    }

    /** The other side of the class that is open now. Only the sample offers it. */
    fun switchTo(role: Role, studentId: String? = null) = setPrefs { it.copy(role = role, studentId = studentId ?: it.studentId, remindedUntil = millis()) }

    /** Which of the students on this phone to show, when brothers and sisters share it. */
    fun lookAt(studentId: String?) { if (_data.value.student(studentId) != null) setPrefs { it.copy(studentId = studentId) } }

    /** The one thing that does replace a teacher's register, after asking. */
    fun restore(data: ClassData) = open(Book.Mine, Role.Teacher) { data.copy(institute = data.institute?.copy(sample = false)) }

    // ---- What comes through the server

    /** The class's own token, made the first time it is wanted. Null when the open book is not a teacher's. */
    @Synchronized
    fun room(): String? {
        val d = _data.value
        if (_prefs.value.book != Book.Mine || d.institute == null) return null
        if (d.room.isEmpty()) edit { it.copy(room = Seal.newToken()) }
        return _data.value.room
    }

    /** Adds payments families made or told of, giving receipts to the ones that are certain. Returns what was new. */
    @Synchronized
    fun take(room: String, payments: List<Payment>): List<Payment> {
        // The teacher may have turned to another book while the answer was on its way.
        if (_prefs.value.book != Book.Mine || _data.value.room != room) return emptyList()
        val known = _data.value.payments.map { it.id }.toSet()
        var receipt = _data.value.nextReceipt
        var so = _data.value
        val new = payments.filter { it.id !in known }.distinctBy { it.id }.map { p ->
            val done = if (p.status == PayStatus.Confirmed) Ledger.lock(so, p.copy(receipt = receipt++), today()) else p
            so = so.copy(payments = so.payments + done)
            done
        }
        if (new.isNotEmpty()) edit { d -> d.copy(payments = d.payments + new, nextReceipt = receipt) }
        return new
    }

    /**
     * Brings one student on a family's phone up to date: a newer [pass] if there is one, and online
     * payments that went through [early], before the teacher's phone wrote them down. Returns the
     * register as it was, or null if this phone has left the class meanwhile.
     */
    @Synchronized
    fun refresh(studentId: String, pass: ClassPass?, early: List<Payment>): ClassData? {
        val before = _data.value
        if (_prefs.value.book != Book.Joined || before.student(studentId) == null) return null
        edit { d ->
            val next = if (pass != null && pass.sentAt > (d.passes[studentId] ?: 0)) Passes.merge(d, pass) else d
            val rest = next.payments.filterNot { it.studentId == studentId && it.mode == PayMode.Online && it.receipt == null }
            next.copy(payments = rest + early.filter { e -> rest.none { it.id == e.id } })
        }
        return before
    }

    // ---- Institute, batches, students

    fun saveInstitute(i: Institute) = edit { it.copy(institute = i) }

    fun saveBatch(b: Batch): String {
        val saved = if (b.id.isEmpty()) b.copy(id = id()) else b
        edit { d -> d.copy(batches = d.batches.filter { it.id != saved.id } + saved) }
        return saved.id
    }

    /** Only an empty batch can go; otherwise its students' history would lose its home. */
    fun deleteBatch(id: String): Boolean {
        if (_data.value.students.any { it.batchId == id }) return false
        edit { d -> d.copy(batches = d.batches.filter { it.id != id }, sessions = d.sessions.filter { it.batchId != id }) }
        return true
    }

    fun saveStudent(s: Student): String {
        val old = _data.value.student(s.id)
        val saved = when {
            old == null -> s.copy(id = id(), code = nextCode(), secret = secret())
            old.batchId != s.batchId -> s.copy(rates = freeze(old, s))
            else -> s
        }
        edit { d ->
            d.copy(
                students = d.students.filter { it.id != saved.id } + saved,
                nextCode = if (old == null) d.nextCode + 1 else d.nextCode,
            )
        }
        return saved.id
    }

    /** Moving batches changes the fee from this month on, never the months already behind them. */
    private fun freeze(old: Student, new: Student): List<Rate> {
        val d = _data.value
        val now = YearMonth.from(today())
        val was = d.batchOf(old)
        val before = generateSequence(old.feesFrom) { it.plusMonths(1) }.takeWhile { it < now }
            .map { Rate(it, Ledger.feeFor(old, was, it)) }.toList()
            .fold(emptyList<Rate>()) { acc, r -> if (acc.lastOrNull()?.amount == r.amount) acc else acc + r }
        val next = d.batch(new.batchId)?.let { Ledger.rateIn(it.rates, now) } ?: return new.rates
        return before + Rate(now, next)
    }

    private fun nextCode(): String {
        val d = _data.value
        val prefix = d.institute?.name.orEmpty().split(' ').filter { it.isNotBlank() && it.first().isLetter() }
            .take(3).joinToString("") { it.take(1).uppercase() }.ifEmpty { "S" }
        return "$prefix-${d.nextCode.toString().padStart(3, '0')}"
    }

    fun setActive(studentId: String, active: Boolean) = editStudent(studentId) { it.copy(active = active) }

    fun toggleWaive(studentId: String, month: YearMonth) =
        editStudent(studentId) { it.copy(waived = if (month in it.waived) it.waived - month else it.waived + month) }

    private fun editStudent(id: String, change: (Student) -> Student) =
        edit { d -> d.copy(students = d.students.map { if (it.id == id) change(it) else it }) }

    // ---- Attendance

    fun saveSession(batchId: String, date: LocalDate, marks: Map<String, Mark>, topic: String) = edit { d ->
        d.copy(sessions = d.sessions.filterNot { it.batchId == batchId && it.date == date } + Session(batchId, date, false, marks, topic.trim()))
    }

    fun cancelClass(batchId: String, date: LocalDate, notice: Notice?) = edit { d ->
        d.copy(
            sessions = d.sessions.filterNot { it.batchId == batchId && it.date == date } + Session(batchId, date, cancelled = true),
            notices = d.notices + listOfNotNull(notice?.copy(id = id(), postedAt = millis())),
        )
    }

    fun restoreClass(batchId: String, date: LocalDate) = edit { d ->
        d.copy(sessions = d.sessions.filterNot { it.batchId == batchId && it.date == date && it.cancelled })
    }

    // ---- Money

    fun recordPayment(studentId: String, amount: Int, mode: PayMode, date: LocalDate, reference: String): Payment {
        val p = Payment(id(), studentId, amount, mode, date, PayStatus.Confirmed, _data.value.nextReceipt, reference.trim()).let { Ledger.lock(_data.value, it, today()) }
        edit { d -> d.copy(payments = d.payments + p, nextReceipt = d.nextReceipt + 1) }
        return p
    }

    /** A student says they've paid. It counts once the teacher finds it in the bank account. */
    fun claim(studentId: String, amount: Int, mode: PayMode, reference: String): Payment {
        val p = Payment(id(), studentId, amount, mode, today(), PayStatus.Claimed, null, reference.trim())
        edit { d -> d.copy(payments = d.payments + p) }
        return p
    }

    fun confirm(paymentId: String): Payment? {
        val p = _data.value.payments.firstOrNull { it.id == paymentId && it.status == PayStatus.Claimed } ?: return null
        val done = Ledger.lock(_data.value, p.copy(status = PayStatus.Confirmed, receipt = _data.value.nextReceipt), today())
        edit { d -> d.copy(payments = d.payments.map { if (it.id == paymentId) done else it }, nextReceipt = d.nextReceipt + 1) }
        return done
    }

    fun reject(paymentId: String) = edit { d ->
        d.copy(payments = d.payments.map { if (it.id == paymentId && it.status == PayStatus.Claimed) it.copy(status = PayStatus.Rejected) else it })
    }

    fun deletePayment(paymentId: String) = edit { d -> d.copy(payments = d.payments.filter { it.id != paymentId }) }

    // ---- Notices, study shelf, exams

    fun post(title: String, body: String, kind: NoticeKind, batchIds: Set<String>, pinned: Boolean): Notice {
        val n = Notice(id(), title.trim(), body.trim(), kind, batchIds, millis(), pinned)
        edit { d -> d.copy(notices = d.notices + n) }
        return n
    }

    fun deleteNotice(id: String) = edit { d -> d.copy(notices = d.notices.filter { it.id != id }) }

    fun markRead(studentId: String, ids: Collection<String>) = edit { d ->
        d.copy(notices = d.notices.map { if (it.id in ids && studentId !in it.readBy) it.copy(readBy = it.readBy + studentId) else it })
    }

    fun addMaterial(m: Material) = edit { d -> d.copy(materials = d.materials + m.copy(id = id(), addedOn = today())) }
    fun deleteMaterial(id: String) = edit { d -> d.copy(materials = d.materials.filter { it.id != id }) }

    fun saveExam(e: Exam): String {
        val saved = if (e.id.isEmpty()) e.copy(id = id()) else e
        edit { d -> d.copy(exams = d.exams.filter { it.id != saved.id } + saved) }
        return saved.id
    }

    fun deleteExam(id: String) = edit { d -> d.copy(exams = d.exams.filter { it.id != id }) }

    companion object {
        private val random = SecureRandom()
        private const val ID = "abcdefghjkmnpqrstuvwxyz23456789"
        fun defaultStart(): LocalTime = LocalTime.of(17, 30)
    }
}
