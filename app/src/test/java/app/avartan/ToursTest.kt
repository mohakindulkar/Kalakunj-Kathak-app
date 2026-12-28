package app.avartan

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.ThemeMode
import app.avartan.ui.AppRoot
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.guide.Guide
import app.avartan.ui.guide.GuideEnd
import app.avartan.ui.guide.GuideOverlay
import app.avartan.ui.guide.LocalGuide
import app.avartan.ui.guide.Tour
import app.avartan.ui.guide.Tours
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.settings.SettingsPage
import app.avartan.ui.student.PayPage
import app.avartan.ui.teacher.BatchesPage
import app.avartan.ui.teacher.ExamPage
import app.avartan.ui.teacher.InvitePage
import app.avartan.ui.teacher.NewNoticePage
import app.avartan.ui.teacher.ReceiptPage
import app.avartan.ui.teacher.RecordPaymentPage
import app.avartan.ui.teacher.RollPage
import app.avartan.ui.teacher.StudentPage
import app.avartan.ui.theme.AvartanTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The guided tour: that it lights the thing it talks about, fits every phone, and is over in two minutes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ToursTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context get() = compose.activity
    private fun new(role: Role) = sampleRepo(role).apply { setPrefs { it.copy(tips = true) } }

    private fun open(repo: Repo) {
        compose.setContent {
            val prefs by repo.prefs.collectAsState()
            CompositionLocalProvider(LocalRepo provides repo, LocalStill provides true) { AvartanTheme(prefs.role, prefs.theme) { AppRoot(MutableStateFlow(null)) } }
        }
        settle()
    }
    private fun settle() { compose.mainClock.advanceTimeBy(3000); compose.waitForIdle() }
    private fun press(id: Int) { compose.onNodeWithText(ctx.getString(id)).performClick(); settle() }

    /** Reads every tip in order and presses the button that moves on. */
    private fun follow(tour: Tour, picture: String?) = tour.steps.forEachIndexed { i, step ->
        // While a tip is up everything behind it is hidden from screen readers, so each text is found once.
        compose.onNodeWithText(ctx.getString(step.title)).assertIsDisplayed()
        compose.onNodeWithText(ctx.getString(step.body)).assertIsDisplayed()
        if (picture != null) {
            val file = "build/outputs/roborazzi/guide_${picture}_%02d.png".format(java.util.Locale.ROOT, i + 1)
            compose.onRoot().captureRoboImage(file)
            compose.assertReadable(file, merged = true)
        }
        press(if (i == tour.steps.lastIndex) R.string.done else step.next ?: R.string.next)
    }

    private fun whole(role: Role, tour: Tour, picture: String?, dark: Boolean = false) {
        val repo = new(role).apply { if (dark) setPrefs { it.copy(theme = ThemeMode.Dark) } }
        open(repo)
        follow(tour, picture)
        assertTrue(tour.id in repo.prefs.value.toured)
        assertTrue("finishing it keeps the smaller tips", repo.prefs.value.tips)
        compose.onNodeWithContentDescription(ctx.getString(R.string.settings)).assertIsDisplayed()
    }

    @Test fun teacher() = whole(Role.Teacher, Tours.teacher, "teacher")
    @Test fun student() = whole(Role.Student, Tours.student, "student", dark = true)
    @Test @Config(qualifiers = "mr-w320dp-h640dp-xhdpi", fontScale = 1.5f) fun teacherSmallPhoneLargeMarathi() = whole(Role.Teacher, Tours.teacher, "teacher_small")
    @Test @Config(qualifiers = "mr-w320dp-h640dp-xhdpi", fontScale = 1.5f) fun studentSmallPhoneLargeMarathi() = whole(Role.Student, Tours.student, null)
    @Test @Config(qualifiers = "w1100dp-h800dp-mdpi") fun tablet() = whole(Role.Teacher, Tours.teacher, null)

    @Test fun `skipping it leaves someone alone, and Settings brings it back`() {
        val repo = new(Role.Teacher)
        open(repo)
        press(R.string.skip)
        assertFalse(repo.prefs.value.tips)
        compose.onNodeWithContentDescription("Settings").performClick(); settle()
        compose.onNodeWithText("Start here").assertDoesNotExist()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("More"))
        compose.onNodeWithText("More").performClick(); settle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Show me around"))
        compose.onNodeWithText("Show me around").performClick(); settle()
        compose.onNodeWithText("A quick look around").assertIsDisplayed()
    }

    @Test fun `going back returns to the tip before`() {
        open(new(Role.Student))
        press(R.string.g_show); press(R.string.next)
        compose.onNodeWithText("Your next class").assertIsDisplayed()
        press(R.string.back)
        compose.onNodeWithText("Your fees").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle()
        compose.onNodeWithText("A quick look around").assertIsDisplayed()
    }

    /** Reading at an unhurried 130 words a minute, and two seconds to find and press the button. */
    private fun seconds(tour: Tour) = tour.steps.sumOf { s ->
        (ctx.getString(s.title) + " " + ctx.getString(s.body)).split(' ').size * 60.0 / 130 + 2
    }
    @Test fun `each walk is over in two minutes`() = listOf(Tours.teacher, Tours.student).forEach { assertTrue("${it.id}: ${seconds(it)} s", seconds(it) <= 120) }
    @Test @Config(qualifiers = "mr") fun `in Marathi too`() = listOf(Tours.teacher, Tours.student).forEach { assertTrue("${it.id}: ${seconds(it)} s", seconds(it) <= 120) }

    // ---- The pointers on the pages behind

    private val nav = Nav(NavBackStack<NavKey>(Route.TeacherHome, Route.Settings))
    private fun page(route: Route, repo: Repo, content: @Composable () -> Unit) {
        val tour = Tours.of(route, repo.prefs.value.role)!!
        val guide = Guide()
        val ends = mutableListOf<GuideEnd>()
        compose.setContent {
            CompositionLocalProvider(LocalRepo provides repo, LocalStill provides true, LocalGuide provides guide) {
                AvartanTheme(repo.prefs.value.role) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                        // Out of reach behind a tip, as in AppRoot.
                        Box(Modifier.clearAndSetSemantics { }) { content() }
                        if (ends.isEmpty()) GuideOverlay(guide, tour, {}) { ends += it }
                    }
                }
            }
        }
        settle()
        tour.steps.forEachIndexed { i, step ->
            assertTrue("${tour.id} has no '${step.spot}'", step.spot in guide.spots)
            val file = "build/outputs/roborazzi/guide_${tour.id}_${i + 1}.png"
            compose.onRoot().captureRoboImage(file)
            compose.onNodeWithText(ctx.getString(step.body)).assertIsDisplayed()
            compose.onNodeWithText(ctx.getString(if (i == tour.steps.lastIndex) R.string.done else R.string.next)).performClick()
            settle()
        }
        assertEquals(listOf(GuideEnd.Done), ends)
    }
    private val day = WEDNESDAY.toLocalDate()
    @Test fun roll() = page(Route.Roll("b2", "$day"), sampleRepo(Role.Teacher)) { RollPage(nav, "b2", day) }
    @Test fun studentPage() = page(Route.StudentPage("s-8"), sampleRepo(Role.Teacher)) { StudentPage(nav, "s-8") }
    @Test fun record() = page(Route.RecordPayment("s-8"), sampleRepo(Role.Teacher)) { RecordPaymentPage(nav, "s-8") }
    @Test fun receipt() = sampleRepo(Role.Teacher).let { r ->
        val id = r.data.value.payments.first { it.receipt != null }.id
        page(Route.Receipt(id), r) { ReceiptPage(nav, id) }
    }
    @Test fun invite() = page(Route.Invite("s-8"), sampleRepo(Role.Teacher)) { InvitePage(nav, "s-8") }
    @Test fun batches() = page(Route.Batches, sampleRepo(Role.Teacher)) { BatchesPage(nav) }
    @Test fun notice() = page(Route.NewNotice(), sampleRepo(Role.Teacher)) { NewNoticePage(nav, "General") }
    @Test fun exam() = page(Route.ExamPage("e2"), sampleRepo(Role.Teacher)) { ExamPage(nav, "e2") }
    @Test fun settingsTeacher() = page(Route.Settings, sampleRepo(Role.Teacher)) { SettingsPage(nav) }
    @Test fun settingsStudent() = page(Route.Settings, sampleRepo(Role.Student)) { SettingsPage(nav) }
    @Test fun pay() = sampleRepo(Role.Student).let { r ->
        r.saveInstitute(r.data.value.institute!!.copy(sample = false, upiId = "example@upi"))
        page(Route.Pay(), r) { PayPage(nav, false) }
    }

    @Test fun `a page with nothing to point at says nothing and can try again`() {
        val repo = Repo(MemoryStorage(app.avartan.data.ClassData(app.avartan.data.Institute("Test Class", "Meera Rao")), app.avartan.data.Prefs(role = Role.Teacher, toured = setOf("teacher"), askedNotifications = true)), TestClock(WEDNESDAY))
        open(repo)
        compose.onNodeWithText("Students").performClick(); settle()
        compose.onNodeWithText("Batches").performClick(); settle(); settle()
        compose.onNodeWithText("Your batches").assertDoesNotExist()
        assertFalse("batches" in repo.prefs.value.toured)
    }
}
