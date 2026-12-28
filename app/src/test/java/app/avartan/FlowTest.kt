package app.avartan

import android.content.ClipData
import android.content.ClipboardManager
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.avartan.data.Institute
import app.avartan.data.Passes
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Prefs
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.data.Sample
import app.avartan.ui.AppRoot
import app.avartan.ui.LocalRepo
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.theme.AvartanTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app, tapped through the way a person would. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h1200dp-xhdpi")
class FlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dest = MutableStateFlow<String?>(null)

    private fun open(repo: Repo) = compose.setContent {
        val prefs by repo.prefs.collectAsState()
        CompositionLocalProvider(LocalRepo provides repo, LocalStill provides true) { AvartanTheme(prefs.role) { AppRoot(dest) } }
    }
    private fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performClick()
    private fun type(label: String, text: String) = compose.onNodeWithText(label).performTextInput(text)
    /** Opens a keyboard that covers the lowest [height] dp, as Android would. */
    private fun keyboard(height: Int) {
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view.parent as View
        val px = (height * view.resources.displayMetrics.density).toInt()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).build()) }
        compose.waitForIdle()
    }
    private fun fresh() = Repo(MemoryStorage(prefs = Prefs(askedNotifications = true, tips = false)), TestClock(WEDNESDAY))

    @Test @Config(qualifiers = "w360dp-h720dp-xhdpi") fun `the keyboard never covers the box being typed in`() {
        open(fresh())
        tap("I teach"); tap("Set up my class")
        type("Class name", "Nupur Academy"); type("Teacher’s name", "Meera Rao"); tap("Next")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Monthly fee"))
        tap("Monthly fee")
        keyboard(300)
        val button = compose.onNodeWithText("Open my class").getUnclippedBoundsInRoot()
        assertTrue("the keyboard starts at 420 dp and the button ends at ${button.bottom}", button.bottom <= 420.dp)
        val box = compose.onNodeWithText("Monthly fee").getUnclippedBoundsInRoot()
        assertTrue("the button starts at ${button.top} and the box ends at ${box.bottom}", box.bottom <= button.top)
        type("Monthly fee", "1200")
        compose.onNodeWithText("1200").assertIsDisplayed()
    }

    @Test fun `a teacher sets up a class, adds a student and takes the first fee`() {
        val repo = fresh()
        open(repo)
        tap("I teach"); tap("Set up my class")
        type("Class name", "Nupur Academy")
        tap("Next")
        compose.onNodeWithText("This is needed").assertIsDisplayed()
        type("Teacher’s name", "Meera Rao")
        tap("Next")
        type("Batch name", "Evening")
        type("Monthly fee", "1200")
        type("Number of students (optional)", "8")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("When everyone pays"))
        compose.onNodeWithText("₹9,600 a month").assertExists()
        tap("Open my class")
        assertEquals(Role.Teacher, repo.prefs.value.role)

        tap("Add a student")
        type("Student’s name", "Asha Rao")
        compose.onAllNodesWithText("Add a student").let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        compose.onNodeWithText("Bring Asha in").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()

        tap("Fees"); tap("Record a payment"); tap("Asha Rao")
        tap("Save ₹1,200")
        compose.onNodeWithText("Share the receipt").assertIsDisplayed()
        assertEquals(1200, repo.data.value.payments.single().amount)
        assertEquals(1, repo.data.value.payments.single().receipt)
    }

    @Test fun `a student claims a payment and the teacher confirms it`() {
        val repo = sampleRepo(Role.Student)
        open(repo)
        tap("I have already paid"); tap("Tell Vishakha"); tap("Done")
        assertEquals(1, repo.data.value.claims.count { it.studentId == Sample.STUDENT })
        compose.onNodeWithText("₹1,500 sent").assertIsDisplayed()

        compose.runOnIdle { repo.switchTo(Role.Teacher) }
        tap("Fees")
        val before = repo.data.value.claims.size
        tap("Money came in")
        compose.waitForIdle()
        assertEquals(before - 1, repo.data.value.claims.size)
    }

    @Test fun `a year is paid in one go`() {
        val repo = sampleRepo(Role.Student)
        open(repo)
        tap("Pay now"); tap("Yearly")
        compose.onNodeWithText("₹18,000").assertIsDisplayed()
        compose.onNodeWithText("For Dec 2026 – Nov 2027").assertIsDisplayed()
        tap("Quarterly")
        compose.onNodeWithText("₹4,500").assertIsDisplayed()
    }

    @Test fun `the gateway rehearsal ends in a receipt marked as a test`() {
        val repo = sampleRepo(Role.Student)
        open(repo)
        tap("Pay now")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Credit or debit card"))
        tap("Credit or debit card")
        tap("Pay successfully")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Share the receipt").fetchSemanticsNodes().isNotEmpty() }
        val p = repo.data.value.payments.last { it.studentId == Sample.STUDENT }
        assertTrue(p.reference.startsWith("TEST-"))
        assertEquals(PayStatus.Confirmed, p.status)
    }

    @Test fun `a notification opens the right page, and leaving the sample starts over`() {
        val repo = sampleRepo(Role.Teacher)
        open(repo)
        dest.value = "roll/b2/${WEDNESDAY.toLocalDate()}"
        compose.onNodeWithText("9 of 9 here").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Start my real class")
        compose.waitForIdle()
        assertNull(repo.prefs.value.role)
        assertNull(repo.data.value.institute)
        compose.onNodeWithText("I teach").assertIsDisplayed()
    }

    @Test fun `a teacher who switches portal finds the class where it was`() {
        val repo = fresh()
        repo.startClass(Institute("Nupur Academy", "Meera Rao"), null)
        val register = repo.data.value
        open(repo)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("More"))
        tap("More")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Switch portal"))
        tap("Switch portal")
        compose.onAllNodesWithText("Switch portal").let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        compose.waitForIdle()
        tap("I learn"); tap("Look around a sample class first")
        compose.waitForIdle()
        assertTrue(repo.data.value.institute!!.sample)

        compose.runOnIdle { repo.leave() }
        compose.waitForIdle()
        compose.onNodeWithText("Open Nupur Academy").assertIsDisplayed()
        tap("I teach")
        compose.waitForIdle()
        assertEquals(Role.Teacher, repo.prefs.value.role)
        assertEquals(register, repo.data.value)
    }

    @Test fun `ten batches still fit on one line`() {
        val repo = sampleRepo(Role.Teacher)
        val one = repo.data.value.batches.first()
        repeat(8) { repo.saveBatch(one.copy(id = "", name = "Batch ${it + 1}")) }
        open(repo)
        tap("Students"); tap("All batches"); tap("Batch 8")
        compose.onNodeWithText("No students in this batch").assertIsDisplayed()
        tap("Batch 8"); tap(one.name)
        compose.onNodeWithText(repo.data.value.inBatch(one.id).first().name).assertIsDisplayed()
        compose.onAllNodesWithText(repo.data.value.active.first { it.batchId != one.id }.name).assertCountEquals(0)
    }

    @Test fun `the pages behind the corners open`() {
        open(sampleRepo(Role.Teacher))
        tap("Notices"); tap("Study")
        compose.onNodeWithText("Add something").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Students"); tap("Batches")
        compose.onNodeWithText("Add a batch").assertIsDisplayed()
    }

    @Test fun `a joined student pastes the teacher's update and their claim is settled`() {
        val teacher = sampleRepo(Role.Teacher)
        val phone = fresh()
        phone.accept(Passes.build(teacher.data.value, Sample.STUDENT, 1L, compact = false)!!)
        phone.claim(Sample.STUDENT, 1500, PayMode.Upi, "")
        teacher.recordPayment(Sample.STUDENT, 1500, PayMode.Upi, WEDNESDAY.toLocalDate(), "")
        val message = "Namaste Aarohi\n\n" + Passes.encode(Passes.build(teacher.data.value, Sample.STUDENT, 2L, compact = false)!!)
        val clips = compose.activity.getSystemService(ClipboardManager::class.java)

        open(phone)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Last update", substring = true))
        compose.onNodeWithText("Last update", substring = true).performClick()
        clips.setPrimaryClip(ClipData.newPlainText("", "Good morning"))
        tap("Paste the copied message")
        compose.onNodeWithText("That message has no code", substring = true).assertIsDisplayed()
        clips.setPrimaryClip(ClipData.newPlainText("", message))
        tap("Paste the copied message")
        compose.onNodeWithText("You’re up to date").assertIsDisplayed()
        tap("Done")
        compose.waitForIdle()
        assertTrue(phone.data.value.claims.isEmpty())
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Paid till", substring = true))
        compose.onNodeWithText("Paid till", substring = true).assertIsDisplayed()
    }
}
