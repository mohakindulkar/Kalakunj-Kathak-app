package app.avartan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.avartan.data.ClassData
import app.avartan.data.Institute
import app.avartan.data.Passes
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Payment
import app.avartan.data.Prefs
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Sample
import app.avartan.data.ThemeMode
import app.avartan.net.LocalOnline
import app.avartan.net.Online
import app.avartan.net.OnlineState
import app.avartan.net.Waiting
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.settings.BackupPage
import app.avartan.ui.settings.EditInstitutePage
import app.avartan.ui.settings.MorePage
import app.avartan.ui.settings.PaymentSetupPage
import app.avartan.ui.settings.RemindersPage
import app.avartan.ui.settings.SettingsPage
import app.avartan.ui.student.MyAttendancePage
import app.avartan.ui.student.MyPassPage
import app.avartan.ui.student.PayPage
import app.avartan.ui.student.StudentHome
import app.avartan.ui.teacher.BatchesPage
import app.avartan.ui.teacher.EditBatchPage
import app.avartan.ui.teacher.EditStudentPage
import app.avartan.ui.teacher.ExamPage
import app.avartan.ui.teacher.InvitePage
import app.avartan.ui.teacher.NewMaterialPage
import app.avartan.ui.teacher.NewNoticePage
import app.avartan.ui.teacher.ReceiptPage
import app.avartan.ui.teacher.RecordPaymentPage
import app.avartan.ui.teacher.RollPage
import app.avartan.ui.teacher.ScanPage
import app.avartan.ui.teacher.StudentPage
import app.avartan.ui.teacher.StudyPage
import app.avartan.ui.teacher.TeacherHome
import app.avartan.ui.theme.AvartanTheme
import app.avartan.ui.welcome.JoinPage
import app.avartan.ui.welcome.SetUpClassPage
import app.avartan.ui.welcome.StudentTour
import app.avartan.ui.welcome.TeacherTour
import app.avartan.ui.welcome.WelcomePage
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w400dp-h860dp-xhdpi"
private const val TALL = "w400dp-h1700dp-xhdpi"

/** Every main screen, drawn with the sample class. The pictures land in docs/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
open class ScreensTest {
    protected open val night = false
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val stack = NavBackStack<NavKey>(Route.TeacherHome, Route.Settings)
    private val nav = Nav(stack)
    private val teacher = sampleRepo(Role.Teacher)
    private val student = sampleRepo(Role.Student)

    private fun shoot(name: String, repo: Repo = teacher, online: Online? = null, content: @Composable () -> Unit) {
        if (night) repo.setPrefs { it.copy(theme = ThemeMode.Dark) }
        compose.setContent {
            val prefs = repo.prefs.value
            CompositionLocalProvider(LocalRepo provides repo, LocalOnline provides online, LocalStill provides true) {
                AvartanTheme(prefs.role, prefs.theme) {
                    // The same bare background as AppRoot. A Surface here would lend its text colour to
                    // screens that forgot their own, and hide that they had.
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { content() }
                }
            }
        }
        snap(name)
    }

    private fun snap(name: String) {
        compose.waitForIdle()
        val file = "build/outputs/roborazzi/$name${if (night) "_dark" else ""}.png"
        compose.onRoot().captureRoboImage(file)
        compose.assertReadable(file)
    }

    private fun home(name: String, tab: String, repo: Repo = teacher) =
        shoot(name, repo) { if (repo.prefs.value.role == Role.Teacher) TeacherHome(nav, MutableStateFlow(tab)) else StudentHome(nav, MutableStateFlow(tab)) }


    @Test fun welcome() = shoot("welcome", Repo(MemoryStorage())) { WelcomePage(nav) }
    @Test fun teacherTour() = shoot("tour_teacher", Repo(MemoryStorage())) { TeacherTour(nav) }
    @Test fun studentTour() = shoot("tour_student", Repo(MemoryStorage())) { StudentTour(nav) }
    @Test fun setUp() {
        shoot("set_up", Repo(MemoryStorage())) { SetUpClassPage(nav) }
        compose.onNodeWithText("Class name").performTextInput("Test Class")
        compose.onNodeWithText("Teacher’s name").performTextInput("Meera Rao")
        compose.onNodeWithText("Next").performClick()
        snap("set_up_batch")
    }
    @Test fun welcomeBack() = shoot("welcome_back", Repo(MemoryStorage(ClassData(Institute("Test Class", "Meera Rao"))))) { WelcomePage(nav) }
    @Test fun backupFind() = shoot("backup_find", Repo(MemoryStorage())) { BackupPage(nav) }
    /** A parent's phone with two children from the class on it. */
    private fun family() = Repo(MemoryStorage(), TestClock(WEDNESDAY)).apply {
        val real = Sample.build(WEDNESDAY).let { it.copy(institute = it.institute!!.copy(sample = false)) }
        listOf(real.inBatch("b1").first().id, Sample.STUDENT).forEach { accept(Passes.build(real, it, millis(), compact = false)!!) }
    }
    @Test fun studentFamily() = home("student_family", "home", family())
    @Test fun studentUpdate() = shoot("student_update", family()) { JoinPage(nav) }
    @Test fun join() = shoot("join", Repo(MemoryStorage())) { JoinPage(nav) }

    @Test @Config(qualifiers = TALL) fun today() = home("teacher_today", "home")
    @Test @Config(qualifiers = "mr-$PHONE") fun todayMarathi() = home("teacher_today_mr", "home")
    @Test fun todayEmpty() = home("teacher_empty", "home", Repo(MemoryStorage(ClassData(Institute("Test Class", "Meera Rao"), listOf(evening)), Prefs(role = Role.Teacher)), TestClock(WEDNESDAY)))
    @Test fun students() = home("teacher_students", "students")
    @Test @Config(qualifiers = TALL) fun fees() = home("teacher_fees", "fees")
    @Test @Config(qualifiers = "mr-$PHONE") fun feesMarathi() = home("teacher_fees_mr", "fees")
    @Test fun notices() = home("teacher_notices", "notices")
    @Test fun study() = shoot("teacher_study") { StudyPage(nav) }
    @Test @Config(qualifiers = TALL) fun studentPage() {
        shoot("student_page") { StudentPage(nav, "s-8") }
        compose.onNodeWithText("Month by month").performClick()
        snap("student_page_months")
        compose.onNodeWithText("Attendance").performClick()
        snap("student_page_attendance")
    }
    @Test fun recordPayment() = shoot("record_payment") { RecordPaymentPage(nav, "s-8") }
    @Test fun receipt() = shoot("receipt") { ReceiptPage(nav, teacher.data.value.payments.first { it.receipt != null }.id) }
    @Test @Config(qualifiers = TALL) fun editStudent() = shoot("edit_student") { EditStudentPage(nav, "s-8", null) }
    @Test fun invite() = shoot("invite") { InvitePage(nav, "s-8") }
    @Test fun batches() = shoot("batches") { BatchesPage(nav) }
    @Test fun editBatch() = shoot("edit_batch") { EditBatchPage(nav, "b2") }
    @Test @Config(qualifiers = TALL) fun newNotice() = shoot("new_notice") { NewNoticePage(nav, "Event") }
    @Test fun newMaterial() = shoot("new_material") { NewMaterialPage(nav) }
    @Test fun exam() = shoot("exam") { ExamPage(nav, "e2") }
    @Test fun scan() = shoot("scan") { ScanPage(nav, "b2", WEDNESDAY.toLocalDate()) }

    @Test fun roll() {
        shoot("roll") { RollPage(nav, "b2", WEDNESDAY.toLocalDate()) }
        compose.onNodeWithText("Gauri").performClick()
        compose.onNodeWithText("Swara").performClick()
        snap("roll_two_away")
        compose.onNodeWithText("Save: 7 here, 2 away").performClick()
        snap("roll_saved")
        val marks = teacher.data.value.session("b2", WEDNESDAY.toLocalDate())!!.marks
        org.junit.Assert.assertEquals(2, marks.values.count { it == app.avartan.data.Mark.Absent })
    }

    @Test @Config(qualifiers = TALL) fun studentToday() = home("student_home", "home", student)
    @Test @Config(qualifiers = "mr-$PHONE") fun studentTodayMarathi() = home("student_home_mr", "home", student)
    @Test fun studentClasses() = home("student_classes", "classes", student)
    @Test @Config(qualifiers = TALL) fun studentFees() = home("student_fees", "fees", student)
    @Test fun studentNotices() = home("student_notices", "notices", student)
    @Test fun studentStudy() = shoot("student_study", student) { StudyPage(nav) }
    @Test fun pass() = shoot("student_pass", student) { MyPassPage(nav) }
    @Test fun attendance() = shoot("student_attendance", student) { MyAttendancePage(nav) }
    @Test @Config(qualifiers = TALL) fun pay() = shoot("student_pay", student) { PayPage(nav, false) }
    @Test @Config(qualifiers = TALL) fun payWithUpi() {
        student.saveInstitute(student.data.value.institute!!.copy(sample = false, upiId = "example@upi"))
        shoot("student_pay_upi", student) { PayPage(nav, false) }
        compose.onNodeWithText("Pay from another phone").performClick()
        snap("student_pay_upi_qr")
    }
    @Test fun claim() {
        shoot("student_claim", student) { PayPage(nav, true) }
        compose.onNodeWithText("Tell Vishakha").performClick()
        snap("student_told")
        org.junit.Assert.assertEquals(PayMode.Upi, student.data.value.claims.first { it.studentId == Sample.STUDENT }.mode)
    }

    @Test fun settingsTeacher() = shoot("settings_teacher") { SettingsPage(nav) }
    @Test fun settingsReminders() = shoot("settings_reminders") { RemindersPage(nav) }
    @Test fun settingsMore() = shoot("settings_more") { MorePage(nav) }
    @Test fun settingsStudent() = shoot("settings_student", student) { SettingsPage(nav) }
    @Test @Config(qualifiers = TALL) fun institute() = shoot("class_details") { EditInstitutePage(nav) }
    @Test fun payments() = shoot("getting_paid") { PaymentSetupPage(nav) }
    @Test fun backup() = shoot("backup") { BackupPage(nav) }

    // ---- With a server between the phones

    private val okAt = WEDNESDAY.minusMinutes(3).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun talk(gateway: String = "none", order: Waiting? = null) = OnlineState(okAt = okAt, topics = listOf("t"), gateway = gateway, order = order)

    @Test fun onlinePhones() { val (r, o) = phone(Role.Teacher, talk()); shoot("online_settings", r, o) { RemindersPage(nav) } }
    @Test fun onlineInvite() { val (r, o) = phone(Role.Teacher, talk()); shoot("online_invite", r, o) { InvitePage(nav, "s-8") } }
    @Test @Config(qualifiers = TALL) fun razorpayNone() { val (r, o) = phone(Role.Teacher, talk()); shoot("razorpay_none", r, o) { PaymentSetupPage(nav) } }
    @Test @Config(qualifiers = TALL) fun razorpayTest() { val (r, o) = phone(Role.Teacher, talk("test")); shoot("razorpay_test", r, o) { PaymentSetupPage(nav) } }
    @Test @Config(qualifiers = TALL) fun razorpayLive() { val (r, o) = phone(Role.Teacher, talk("live")); shoot("razorpay_live", r, o) { PaymentSetupPage(nav) } }
    @Test @Config(qualifiers = "mr-$TALL") fun razorpayMarathi() { val (r, o) = phone(Role.Teacher, talk()); shoot("razorpay_mr", r, o) { PaymentSetupPage(nav) } }
    @Test fun onlineStudent() { val (r, o) = phone(Role.Student, talk("live")); shoot("online_student", r, o) { StudentHome(nav, MutableStateFlow("home")) } }
    @Test @Config(qualifiers = TALL) fun payOnline() { val (r, o) = phone(Role.Student, talk("live")); shoot("pay_online", r, o) { PayPage(nav, false) } }
    @Test @Config(qualifiers = "mr-w320dp-h640dp-xhdpi", fontScale = 1.5f) fun payOnlineSmall() { val (r, o) = phone(Role.Student, talk("test")); shoot("pay_online_small", r, o) { PayPage(nav, false) } }
    @Test fun payingThenReceipt() {
        val w = Waiting("order-1", Sample.STUDENT, 1500, "https://example.com/i/x", okAt)
        val (r, o) = phone(Role.Student, talk("live", w))
        shoot("paying", r, o) { PayPage(nav, false) }
        r.refresh(Sample.STUDENT, null, listOf(Payment("order-1", Sample.STUDENT, 1500, PayMode.Online, WEDNESDAY.toLocalDate(), PayStatus.Confirmed)))
        compose.waitForIdle()
        org.junit.Assert.assertEquals(Route.Receipt("order-1"), stack.last())
        org.junit.Assert.assertNull(o.state.value.order)
    }
    @Test fun receiptWithoutNumber() {
        val (r, o) = phone(Role.Student, talk("live"))
        r.refresh(Sample.STUDENT, null, listOf(Payment("order-1", Sample.STUDENT, 1500, PayMode.Online, WEDNESDAY.toLocalDate(), PayStatus.Confirmed)))
        shoot("receipt_early", r, o) { ReceiptPage(nav, "order-1") }
    }
    @Test fun toldOnline() {
        val (r, o) = phone(Role.Student, talk())
        shoot("online_claim", r, o) { PayPage(nav, true) }
        compose.onNodeWithText("Tell Vishakha").performClick()
        snap("online_told")
    }

    /** Large text and a small phone: nothing should be cut off. */
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f) fun small() = home("teacher_today_small", "home")
    @Test @Config(qualifiers = "mr-w320dp-h640dp-xhdpi", fontScale = 1.5f) fun smallStudents() = home("teacher_students_small", "students")
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f) fun smallFees() = home("teacher_fees_small", "fees")
    @Test @Config(qualifiers = "mr-w320dp-h640dp-xhdpi", fontScale = 1.5f) fun smallMyFees() = home("student_fees_small", "fees", student)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f) fun smallStudent() = home("student_home_small", "home", student)
}

/** All of it again in the dark. */
class DarkScreensTest : ScreensTest() { override val night = true }
