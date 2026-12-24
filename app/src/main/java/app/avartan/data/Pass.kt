package app.avartan.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}

/**
 * One student's slice of the class, handed from the teacher's phone to the student's: as a QR code
 * or a pasted message, or locked in a letter through the server (see net/Online.kt).
 */
@Serializable
data class ClassPass(
    val v: Int = 1,
    val sentAt: Long,
    val data: ClassData,
    /** Online payments up to this moment (by the server's clock) are already in [data], or were taken out on purpose. */
    val heard: Long = 0,
)

object Passes {
    private const val PREFIX = "AVARTAN1."

    /** [compact] keeps only what fits a QR code that a phone camera can still read. */
    fun build(data: ClassData, studentId: String, now: Long, compact: Boolean): ClassPass? =
        slice(data, studentId, compact)?.let { ClassPass(sentAt = now, data = it) }

    fun slice(data: ClassData, studentId: String, compact: Boolean = false): ClassData? {
        val s = data.student(studentId) ?: return null
        val pays = data.payments.filter { it.studentId == s.id && it.status == PayStatus.Confirmed }
        // So their phone learns that a payment they told us about was not found.
        val not = data.payments.filter { it.studentId == s.id && it.status == PayStatus.Rejected }.takeLast(5)
        return ClassData(
            institute = data.institute?.let { if (compact) it.copy(about = "") else it },
            batches = listOfNotNull(data.batchOf(s)?.copy(size = 0)),
            students = listOf(s.copy(notes = "")),
            payments = if (compact) squash(pays) else pays + not,
            sessions = if (compact) emptyList() else data.sessions
                .filter { it.batchId == s.batchId && (it.cancelled || s.id in it.marks) }
                .sortedByDescending { it.date }.take(40)
                .map { it.copy(marks = it.marks.filterKeys { k -> k == s.id }) },
            notices = data.noticesFor(s).take(if (compact) 1 else 12).map { it.copy(readBy = emptySet()) },
            // Files live on the teacher's phone; only links can travel.
            materials = if (compact) emptyList() else data.materialsFor(s).filter { it.isLink }.take(20),
            exams = if (compact) emptyList() else data.examsFor(s).map {
                it.copy(marks = it.marks.filterKeys { k -> k == s.id }, remarks = it.remarks.filterKeys { k -> k == s.id })
            },
        )
    }

    /** Keeps the last three receipts whole and folds older money into one line, so totals still add up. */
    private fun squash(pays: List<Payment>): List<Payment> {
        val sorted = pays.sortedBy { it.date }
        if (sorted.size <= 4) return sorted
        val old = sorted.dropLast(3)
        return listOf(old.last().copy(amount = old.sumOf { it.amount }, reference = "")) + sorted.takeLast(3)
    }

    fun encode(pass: ClassPass): String {
        val raw = AppJson.encodeToString(ClassPass.serializer(), pass).toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true).apply { setInput(raw); finish() }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    /** Finds a pass anywhere in [text], so a whole WhatsApp message can be pasted as it is. */
    fun decode(text: String): ClassPass? {
        val at = text.indexOf(PREFIX)
        if (at < 0) return null
        val body = text.substring(at + PREFIX.length).takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
        return try {
            val inflater = Inflater(true).apply { setInput(Base64.getUrlDecoder().decode(body)) }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > 2_000_000) return null
            }
            inflater.end()
            AppJson.decodeFromString(ClassPass.serializer(), out.toString("UTF-8"))
                .takeIf { it.data.students.size == 1 && it.data.institute != null }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DataFormatException) {
            null
        }
    }

    /** Whether [pass] comes from the class this phone already follows, for this student or a sibling. */
    fun sameClass(mine: ClassData, pass: ClassPass): Boolean {
        val theirs = pass.data
        return mine.institute != null && (mine.students.any { it.id == theirs.students.first().id } ||
            mine.batches.any { b -> theirs.batches.any { it.id == b.id } } ||
            (mine.institute.name == theirs.institute?.name && mine.institute.teacher == theirs.institute?.teacher))
    }

    /**
     * Folds a newer pass into what the student's phone already has. The teacher's copy wins for
     * everything except what only this phone knows: payments still waiting for confirmation,
     * which notices were read, and brothers and sisters whose passes came separately.
     */
    fun merge(mine: ClassData, pass: ClassPass): ClassData {
        val incoming = pass.data
        val student = incoming.students.first()
        val passes = mine.passes + (student.id to pass.sentAt)
        if (!sameClass(mine, pass)) return incoming.copy(passes = mapOf(student.id to pass.sentAt))

        val others = mine.students.filter { it.id != student.id }
        val theirs = others.map { it.id }.toSet()
        val keep = mine.payments.filter { p ->
            p.studentId in theirs || (p.studentId == student.id && p.status == PayStatus.Claimed && incoming.payments.none { it.id == p.id || (it.status == PayStatus.Confirmed && it.amount == p.amount && it.date >= p.date) })
        }
        val read = mine.notices.associate { it.id to it.readBy }
        val sessions = mine.sessions.associateBy { it.batchId to it.date }
        val exams = mine.exams.associateBy { it.id }
        fun <T, K> union(new: List<T>, old: List<T>, key: (T) -> K) = (new + old).distinctBy(key)
        return incoming.copy(
            institute = incoming.institute?.let { i -> i.copy(about = i.about.ifBlank { mine.institute?.about.orEmpty() }) },
            batches = union(incoming.batches, mine.batches.filter { b -> others.any { it.batchId == b.id } }) { it.id },
            students = incoming.students + others,
            payments = incoming.payments + keep,
            sessions = union(incoming.sessions.map { n -> n.copy(marks = sessions[n.batchId to n.date]?.marks.orEmpty().filterKeys { it in theirs } + n.marks) }, mine.sessions) { it.batchId to it.date },
            notices = union(incoming.notices.map { it.copy(readBy = read[it.id].orEmpty()) }, mine.notices) { it.id },
            materials = union(incoming.materials, mine.materials) { it.id },
            exams = union(incoming.exams.map { n ->
                val old = exams[n.id]
                n.copy(marks = old?.marks.orEmpty().filterKeys { it in theirs } + n.marks, remarks = old?.remarks.orEmpty().filterKeys { it in theirs } + n.remarks)
            }, mine.exams) { it.id },
            passes = passes,
        )
    }
}

/**
 * The attendance pass on a student's phone. The code changes every 30 seconds and is worked out from
 * a secret only the two phones share, so it needs no internet and a forwarded screenshot goes stale.
 */
object Checkin {
    const val STEP_MS = 30_000L
    private const val PREFIX = "AVH1"
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun code(student: Student, now: Long): String = "$PREFIX:${student.id}:${sign(student, now / STEP_MS)}"

    sealed interface Result {
        data class Ok(val student: Student) : Result
        data class Stale(val student: Student) : Result
        data object Unknown : Result
    }

    /** Accepts two steps either side, because two phones' clocks rarely agree to the second. */
    fun verify(text: String, students: List<Student>, now: Long): Result {
        val parts = text.split(':')
        if (parts.size != 3 || parts[0] != PREFIX) return Result.Unknown
        val s = students.firstOrNull { it.id == parts[1] } ?: return Result.Unknown
        val step = now / STEP_MS
        return if ((-2L..2L).any { sign(s, step + it) == parts[2] }) Result.Ok(s) else Result.Stale(s)
    }

    private fun sign(s: Student, step: Long): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(s.secret.ifEmpty { s.id }.toByteArray(), "HmacSHA256")) }
        val h = mac.doFinal("${s.id}|$step".toByteArray())
        return buildString { for (i in 0 until 10) append(ALPHABET[(h[i].toInt() and 0xFF) % ALPHABET.length]) }
    }
}
