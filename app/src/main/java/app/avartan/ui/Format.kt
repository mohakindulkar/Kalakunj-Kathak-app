package app.avartan.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import app.avartan.R
import app.avartan.data.DueState
import app.avartan.data.NoticeKind
import app.avartan.data.PayMode
import app.avartan.data.Shelf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** ₹1,23,456: lakh grouping, because that's how fees are read here. */
fun money(amount: Int): String {
    val digits = kotlin.math.abs(amount).toString()
    val grouped = if (digits.length <= 3) digits else {
        val head = digits.dropLast(3)
        head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    }
    return (if (amount < 0) "−₹" else "₹") + grouped
}

private fun fmt(pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())

fun clockTime(t: LocalTime): String = t.format(fmt("h:mm a")).replace("AM", "am").replace("PM", "pm")
fun mediumDate(d: LocalDate): String = d.format(fmt("d MMM yyyy"))
fun shortDate(d: LocalDate): String = d.format(fmt("d MMM"))
fun longDay(d: LocalDate): String = d.format(fmt("EEEE, d MMMM"))
fun monthName(m: YearMonth): String = m.format(fmt("LLLL"))
fun monthYear(m: YearMonth): String = m.format(fmt("LLLL yyyy"))
fun monthShort(m: YearMonth): String = m.format(fmt("LLL"))
fun dayFull(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
fun dayShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())
fun dayNarrow(d: DayOfWeek): String = d.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())
fun daysList(days: List<DayOfWeek>): String = days.joinToString(", ") { dayShort(it) }

/** "Nov, Dec", or "Nov to Jan 2027" once a run gets long. */
fun monthList(months: List<YearMonth>): String {
    if (months.isEmpty()) return ""
    val sorted = months.sorted()
    val unbroken = sorted.zipWithNext().all { (a, b) -> a.plusMonths(1) == b }
    val year = sorted.last().year
    return when {
        sorted.size == 1 -> monthYear(sorted[0])
        unbroken && sorted.size > 2 && sorted.first().year != year -> "${monthShort(sorted.first())} ${sorted.first().year} – ${monthShort(sorted.last())} $year"
        unbroken && sorted.size > 2 -> "${monthShort(sorted.first())} – ${monthShort(sorted.last())} $year"
        else -> sorted.joinToString(", ") { monthShort(it) } + " $year"
    }
}

fun Context.dayLabel(d: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, d)) {
    0L -> getString(R.string.today)
    1L -> getString(R.string.tomorrow)
    -1L -> getString(R.string.yesterday)
    in 2L..6L -> dayFull(d.dayOfWeek)
    else -> if (d.year == today.year) shortDate(d) else mediumDate(d)
}

val PayMode.label: Int @StringRes get() = when (this) {
    PayMode.Cash -> R.string.mode_cash
    PayMode.Upi -> R.string.mode_upi
    PayMode.Bank -> R.string.mode_bank
    PayMode.Online -> R.string.mode_online
}

val DueState.label: Int @StringRes get() = when (this) {
    DueState.Paid -> R.string.state_paid
    DueState.Waived -> R.string.state_waived
    DueState.Upcoming -> R.string.state_upcoming
    DueState.Due -> R.string.state_due
    DueState.Overdue -> R.string.state_overdue
}

val NoticeKind.label: Int @StringRes get() = when (this) {
    NoticeKind.General -> R.string.kind_general
    NoticeKind.Cancelled -> R.string.kind_cancelled
    NoticeKind.TimeChange -> R.string.kind_time
    NoticeKind.Fees -> R.string.kind_fees
    NoticeKind.Event -> R.string.kind_event
    NoticeKind.Holiday -> R.string.kind_holiday
}

val Shelf.label: Int @StringRes get() = when (this) {
    Shelf.Gallery -> R.string.shelf_gallery
    Shelf.Lessons -> R.string.shelf_lessons
    Shelf.Assignments -> R.string.shelf_assignments
    Shelf.Books -> R.string.shelf_books
}

object Send {
    /** Opens WhatsApp on this person with the message typed in, or the share sheet if there's no number. */
    fun message(context: Context, phone: String, text: String) {
        val digits = phone.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
        if (digits.length < 11) return share(context, text)
        val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.onFailure { share(context, text) }
    }

    fun share(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
    }

    fun call(context: Context, phone: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}"))) }
    }

    fun open(context: Context, url: String): Boolean =
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.isSuccess

    fun map(context: Context, address: String, link: String) {
        if (link.startsWith("http") && open(context, link)) return
        open(context, "geo:0,0?q=${Uri.encode(address)}")
    }
}
