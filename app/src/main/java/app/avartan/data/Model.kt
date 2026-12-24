@file:UseSerializers(DateSerializer::class, TimeSerializer::class, MonthSerializer::class)

package app.avartan.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Everything one institute knows. On a student's phone it holds only that student's slice. */
@Serializable
data class ClassData(
    val institute: Institute? = null,
    val batches: List<Batch> = emptyList(),
    val students: List<Student> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val materials: List<Material> = emptyList(),
    val exams: List<Exam> = emptyList(),
    val nextReceipt: Int = 1,
    val nextCode: Int = 1,
    /** On a student's phone: when the teacher made the newest pass it has, for each student on it. */
    val passes: Map<String, Long> = emptyMap(),
    /** On the teacher's phone: what proves to the server that this class is theirs. Goes into backups, never into passes. */
    val room: String = "",
) {
    fun batch(id: String) = batches.firstOrNull { it.id == id }
    fun student(id: String?) = students.firstOrNull { it.id == id }
    fun batchOf(s: Student) = batch(s.batchId)
    val active get() = students.filter { it.active }.sortedBy { it.name }
    fun inBatch(id: String) = active.filter { it.batchId == id }
    fun session(batchId: String, date: LocalDate) = sessions.firstOrNull { it.batchId == batchId && it.date == date }
    fun noticesFor(s: Student) = notices.filter { it.batchIds.isEmpty() || s.batchId in it.batchIds }.sortedByDescending { it.postedAt }
    fun materialsFor(s: Student) = materials.filter { it.batchIds.isEmpty() || s.batchId in it.batchIds }.sortedByDescending { it.addedOn }
    fun examsFor(s: Student) = exams.filter { it.batchIds.isEmpty() || s.batchId in it.batchIds }.sortedByDescending { it.date }
    val claims get() = payments.filter { it.status == PayStatus.Claimed }
}

@Serializable
data class Institute(
    val name: String,
    val teacher: String,
    val credentials: String = "",
    val about: String = "",
    val subject: String = "",
    val phone: String = "",
    val address: String = "",
    val mapsLink: String = "",
    val upiId: String = "",
    val dueDay: Int = 5,
    /** The try-it-out class. Test payments only ever count here. */
    val sample: Boolean = false,
)

/** What a class costs from a given month on, so raising the fee never rewrites old months. */
@Serializable
data class Rate(val from: YearMonth, val amount: Int)

@Serializable
data class Batch(
    val id: String,
    val name: String,
    /** ISO weekdays, Monday = 1. */
    val days: Set<Int>,
    val start: LocalTime,
    val minutes: Int = 60,
    val rates: List<Rate> = emptyList(),
    val place: String = "",
    /** How many people the teacher expects, or 0 if they did not say. Only the teacher sees it. */
    val size: Int = 0,
) {
    val end: LocalTime get() = start.plusMinutes(minutes.toLong())
    fun meetsOn(d: LocalDate) = d.dayOfWeek.value in days
    fun weekdays() = days.sorted().map { DayOfWeek.of(it) }
}

@Serializable
data class Student(
    val id: String,
    val code: String,
    val name: String,
    val batchId: String,
    val phone: String = "",
    val guardian: String = "",
    val joined: LocalDate,
    /** First month whose fee this app tracks. Older months were settled before the app. */
    val feesFrom: YearMonth = YearMonth.from(joined),
    /** Personal fee, if it differs from the batch's. */
    val rates: List<Rate> = emptyList(),
    /** Months the teacher let go, such as a long illness or a holiday break. */
    val waived: Set<YearMonth> = emptySet(),
    /** Shared only with this student's phone; proves an attendance pass is really theirs. */
    val secret: String = "",
    val notes: String = "",
    val active: Boolean = true,
) {
    val first: String get() = name.trim().substringBefore(' ')
    val initials: String get() = name.trim().split(' ').filter { it.isNotEmpty() }.let { p ->
        (p.firstOrNull()?.take(1).orEmpty() + (if (p.size > 1) p.last().take(1) else "")).uppercase()
    }
}

enum class PayMode { Cash, Upi, Bank, Online }
enum class PayStatus { Confirmed, Claimed, Rejected }

@Serializable
data class Payment(
    val id: String,
    val studentId: String,
    val amount: Int,
    val mode: PayMode,
    val date: LocalDate,
    val status: PayStatus = PayStatus.Confirmed,
    val receipt: Int? = null,
    val reference: String = "",
    /** The fee of every month paid ahead, as it was on the day. Raising the fee later never reopens them. */
    val ahead: Map<YearMonth, Int> = emptyMap(),
)

enum class Mark { Present, Late, Absent }

@Serializable
data class Session(
    val batchId: String,
    val date: LocalDate,
    val cancelled: Boolean = false,
    val marks: Map<String, Mark> = emptyMap(),
    /** What was taught, so whoever missed the class can catch up. */
    val topic: String = "",
)

enum class NoticeKind { General, Cancelled, TimeChange, Fees, Event, Holiday }

@Serializable
data class Notice(
    val id: String,
    val title: String,
    val body: String,
    val kind: NoticeKind = NoticeKind.General,
    val batchIds: Set<String> = emptySet(),
    val postedAt: Long,
    val pinned: Boolean = false,
    val readBy: Set<String> = emptySet(),
)

enum class Shelf { Gallery, Lessons, Assignments, Books }
enum class MediaType { Photo, Video, Audio, Document, Link }

@Serializable
data class Material(
    val id: String,
    val title: String,
    val shelf: Shelf,
    val type: MediaType,
    /** A web link, or the name of a file kept in the app's own storage. */
    val source: String,
    val batchIds: Set<String> = emptySet(),
    val addedOn: LocalDate,
    val note: String = "",
) {
    val isLink get() = source.startsWith("https://") || source.startsWith("http://")
}

@Serializable
data class Exam(
    val id: String,
    val title: String,
    val date: LocalDate,
    val outOf: Int = 100,
    val batchIds: Set<String> = emptySet(),
    val marks: Map<String, Int> = emptyMap(),
    val remarks: Map<String, String> = emptyMap(),
)

enum class Role { Teacher, Student }
enum class ThemeMode { System, Light, Dark }

/**
 * Which class is open. Each has its own file, so trying the sample or joining somewhere as a
 * student can never touch a teacher's own register.
 */
enum class Book { Mine, Joined, Sample }

@Serializable
data class Prefs(
    val role: Role? = null,
    val studentId: String? = null,
    val book: Book = Book.Mine,
    val theme: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = false,
    /** "en", "mr", or empty to follow the phone. Android 13+ keeps this itself. */
    val language: String = "",
    val haptics: Boolean = true,
    val feeReminders: Boolean = true,
    val classReminders: Boolean = true,
    val attendanceNudge: Boolean = true,
    val reminderTime: LocalTime = LocalTime.of(10, 0),
    val lockTeacher: Boolean = false,
    /** Reminders up to this moment have been shown. */
    val remindedUntil: Long = 0,
    val askedNotifications: Boolean = false,
    /** Tips on or off, and the ones already seen. */
    val tips: Boolean = true,
    val toured: Set<String> = emptySet(),
    /** Keeps families' phones up to date through the server, when the app has one. */
    val online: Boolean = true,
)

object DateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object TimeSerializer : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("LocalTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}

object MonthSerializer : KSerializer<YearMonth> {
    override val descriptor = PrimitiveSerialDescriptor("YearMonth", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: YearMonth) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): YearMonth = YearMonth.parse(decoder.decodeString())
}
