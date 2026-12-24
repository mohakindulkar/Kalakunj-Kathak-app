package app.avartan.ui.guide

import app.avartan.R
import app.avartan.data.Role
import app.avartan.ui.Route
import androidx.navigation3.runtime.NavKey

/**
 * One tip: which [spot] to light, and two short lines about it. [tab] is opened first. When the spot
 * isn't there, a new class without students for example, the light falls on [or] instead.
 */
class Step(val spot: String?, val title: Int, val body: Int, val tab: String? = null, val or: String? = tab?.let { "tab-$it" }, val next: Int? = null)

class Tour(val id: String, val steps: List<Step>)

/** The walk through each portal the first time it opens, and a pointer or two on the pages behind it. */
object Tours {
    val teacher = Tour("teacher", listOf(
        Step(null, R.string.g_hi, R.string.g_hi_body, "home", next = R.string.g_show),
        Step("next", R.string.g_next, R.string.g_next_body, "home"),
        Step("fees", R.string.g_fees, R.string.g_fees_body, "home", or = "tab-fees"),
        Step("first", R.string.g_students, R.string.g_students_body, "students"),
        Step("fab", R.string.add_student, R.string.g_add_body, "students"),
        Step("ring", R.string.g_ring, R.string.g_ring_body, "fees"),
        Step("unpaid", R.string.g_unpaid, R.string.g_unpaid_body, "fees"),
        Step("fab", R.string.record_payment, R.string.g_record_body, "fees"),
        Step("fab", R.string.g_notice, R.string.g_notice_body, "notices"),
        Step("shelves", R.string.g_study, R.string.g_study_body, "study"),
        Step("settings", R.string.settings, R.string.g_settings_body, "home"),
    ))

    val student = Tour("student", listOf(
        Step(null, R.string.g_hi, R.string.g_hi_body, "home", next = R.string.g_show),
        Step("fee", R.string.g_fee_mine, R.string.g_fee_mine_body, "home", or = "tab-fees"),
        Step("next", R.string.g_next, R.string.g_next_mine_body, "home", or = "tab-classes"),
        Step("pass", R.string.g_pass, R.string.g_pass_body, "classes"),
        Step("coming", R.string.g_coming, R.string.g_coming_body, "classes"),
        Step("months", R.string.month_by_month, R.string.g_months_body, "fees"),
        Step("receipts", R.string.g_receipts, R.string.g_receipts_body, "fees"),
        // Opening the tab would mark every notice as read, so only point at it.
        Step("tab-notices", R.string.tab_notices, R.string.g_notices_body, "fees"),
        Step("shelves", R.string.g_shelf, R.string.g_shelf_body, "study"),
        Step("settings", R.string.settings, R.string.g_settings_mine_body, "home"),
    ))

    private val roll = Tour("roll", listOf(
        Step("tiles", R.string.g_roll, R.string.g_roll_body),
        Step("scan", R.string.g_scan, R.string.g_scan_body),
        Step("bottom", R.string.g_save_roll, R.string.g_save_roll_body),
    ))
    private val studentPage = Tour("student-page", listOf(
        Step("actions", R.string.g_connect, R.string.g_connect_body),
        Step("months", R.string.g_month_tap, R.string.g_month_tap_body),
    ))
    private val record = Tour("record", listOf(Step("amount", R.string.g_amount, R.string.g_amount_body)))
    private val receipt = Tour("receipt", listOf(Step("bottom", R.string.receipt_share, R.string.g_receipt_body)))
    private val invite = Tour("invite", listOf(
        Step("qr", R.string.g_invite_qr, R.string.g_invite_qr_body),
        Step("bottom", R.string.g_invite_send, R.string.g_invite_send_body),
    ))
    private val batches = Tour("batches", listOf(Step("first", R.string.g_batches, R.string.g_batches_body)))
    private val notice = Tour("notice", listOf(Step("whatsapp", R.string.g_whatsapp, R.string.g_whatsapp_body)))
    private val exam = Tour("exam", listOf(Step("first", R.string.g_marks, R.string.g_marks_body)))
    private val pay = Tour("pay", listOf(
        Step("count", R.string.g_pay_count, R.string.g_pay_count_body),
        Step("upi", R.string.g_pay_upi, R.string.g_pay_upi_body, or = "online"),
        Step("told", R.string.g_pay_told, R.string.g_pay_told_body),
    ))
    private val teacherSettings = Tour("settings-teacher", listOf(
        Step("upi", R.string.g_upi, R.string.g_upi_body),
        Step("backup", R.string.g_backup, R.string.g_backup_body),
        Step("language", R.string.g_language, R.string.g_language_body),
    ))
    private val studentSettings = Tour("settings-student", listOf(
        Step("time", R.string.g_time, R.string.g_time_body),
        Step("language", R.string.g_language, R.string.g_language_body),
    ))

    /** The first look at each portal. Skipping it turns the smaller ones off too. */
    fun main(role: Role?) = when (role) { Role.Teacher -> teacher; Role.Student -> student; null -> null }

    fun of(page: NavKey?, role: Role?): Tour? = when (page) {
        Route.TeacherHome -> teacher
        Route.StudentHome -> student
        is Route.Roll -> roll
        is Route.StudentPage -> studentPage
        is Route.RecordPayment -> record.takeIf { page.studentId != null }
        is Route.Receipt -> receipt
        is Route.Invite -> invite
        Route.Batches -> batches
        is Route.NewNotice -> notice
        is Route.ExamPage -> exam
        is Route.Pay -> pay.takeIf { !page.claim }
        Route.Settings -> if (role == Role.Teacher) teacherSettings else studentSettings
        else -> null
    }

    val all get() = listOf(teacher, student, roll, studentPage, record, receipt, invite, batches, notice, exam, pay, teacherSettings, studentSettings)
}
