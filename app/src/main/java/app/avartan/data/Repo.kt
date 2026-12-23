package app.avartan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Where the two files live. A test keeps them in memory; the phone keeps them on disk. */
interface Storage {
    fun loadData(): ClassData
    fun loadPrefs(): Prefs
    fun saveData(data: ClassData)
    fun savePrefs(prefs: Prefs)
}

/** The one place class data changes. Every screen reads [data]; every action goes through here. */
class Repo(private val storage: Storage, private val clock: Clock = Clock.systemDefaultZone()) {
    private val _data = MutableStateFlow(storage.loadData())
    private val _prefs = MutableStateFlow(storage.loadPrefs())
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
        storage.saveData(next)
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

    fun loadSample(role: Role) {
        edit { Sample.build(now()) }
        val first = _data.value.active.firstOrNull { it.id == Sample.STUDENT }
        setPrefs { it.copy(role = role, studentId = first?.id, remindedUntil = millis()) }
    }

    fun startClass(institute: Institute, batch: Batch?) {
        edit { ClassData(institute = institute.copy(sample = false), batches = listOfNotNull(batch?.copy(id = id()))) }
        setPrefs { it.copy(role = Role.Teacher, studentId = null, remindedUntil = millis()) }
    }

    /** Takes a pass from the teacher. Returns the student it belongs to. */
    fun accept(pass: ClassPass): Student {
        val s = pass.data.students.first()
        edit { Passes.merge(it, pass) }
        setPrefs { it.copy(role = Role.Student, studentId = s.id, remindedUntil = millis()) }
        return s
    }

    /** Sign out. A student's phone forgets the class; the teacher's register stays put. */
    fun leave() {
        if (_prefs.value.role == Role.Student && _data.value.institute?.sample != true) edit { ClassData() }
        if (_data.value.institute?.sample == true) edit { ClassData() }
        setPrefs { it.copy(role = null, studentId = null) }
    }

    fun switchTo(role: Role, studentId: String? = null) = setPrefs { it.copy(role = role, studentId = studentId ?: it.studentId, remindedUntil = millis()) }

    fun restore(data: ClassData) {
        edit { data }
        setPrefs { it.copy(role = Role.Teacher, studentId = null, remindedUntil = millis()) }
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
        val p = Payment(id(), studentId, amount, mode, date, PayStatus.Confirmed, _data.value.nextReceipt, reference.trim())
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
        val done = p.copy(status = PayStatus.Confirmed, receipt = _data.value.nextReceipt)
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
