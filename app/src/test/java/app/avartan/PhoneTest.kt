package app.avartan

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import androidx.test.core.app.ApplicationProvider
import app.avartan.data.AppJson
import app.avartan.data.Book
import app.avartan.data.FileStorage
import app.avartan.data.Ledger
import app.avartan.data.Mark
import app.avartan.data.Nudge
import app.avartan.data.PayMode
import app.avartan.data.PayStatus
import app.avartan.data.Payment
import app.avartan.data.Prefs
import app.avartan.data.Role
import app.avartan.data.Sample
import app.avartan.data.Slot
import app.avartan.net.News
import app.avartan.notify.ActionReceiver
import app.avartan.notify.Notifier
import app.avartan.update.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplayManager
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PhoneTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private fun allow() = shadowOf(ctx as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    private fun titles() = shadowOf(nm).allNotifications.map { it.extras.getCharSequence("android.title").toString() }

    @Test fun `every kind of nudge becomes a notification`() {
        allow()
        val repo = sampleRepo(Role.Student)
        val at = WEDNESDAY
        val date = at.toLocalDate()
        listOf(
            Nudge.FeeComing(at, 1500, ym("2026-12"), 1) to "₹1,500 is due tomorrow",
            Nudge.FeeComing(at, 1500, ym("2026-12"), 3) to "₹1,500 is due in 3 days",
            Nudge.FeeUnpaid(at, 1500, ym("2026-12"), 0, 1) to "₹1,500 is due today",
            Nudge.FeeUnpaid(at, 1500, ym("2026-12"), 4, 1) to "₹1,500 is still due",
            Nudge.ClassSoon(at, "b2", at) to "Praveshika at 6:30 pm",
            Nudge.TakeAttendance(at, "b2", date, true) to "Praveshika has started",
            Nudge.TakeAttendance(at, "b2", date, false) to "Praveshika: attendance not taken",
            Nudge.FeesDigest(at, 4, 7200) to "4 students are late with fees: ₹7,200",
        ).forEach { (nudge, title) ->
            nm.cancelAll()
            Notifier.show(ctx, repo, nudge)
            assertEquals(listOf(title), titles())
        }
    }

    @Test @Config(qualifiers = "mr") fun `Marathi notifications keep the same digits as the amounts`() {
        allow()
        Notifier.show(ctx, sampleRepo(Role.Student), Nudge.FeesDigest(WEDNESDAY, 4, 7200))
        assertEquals(listOf("4 विद्यार्थ्यांची फी राहिली: ₹7,200"), titles())
    }

    @Test fun `the class in progress shows as a live update`() {
        allow()
        val repo = sampleRepo(Role.Teacher)
        val date = WEDNESDAY.toLocalDate()
        val batch = repo.data.value.batch("b2")!!
        val all = repo.data.value.inBatch("b2")
        repo.saveSession("b2", date, all.associate { it.id to Mark.Present } + (all[0].id to Mark.Absent), "")
        Notifier.live(ctx, Slot(batch, date, repo.data.value.session("b2", date)), all.size, WEDNESDAY.plusMinutes(25))
        assertEquals(listOf("Praveshika"), titles())
        assertTrue(shadowOf(nm).allNotifications.single().extras.getCharSequence("android.text").toString().startsWith("${all.size - 1} of ${all.size} here"))
    }

    @Test fun `what comes through the server is told in one line`() {
        allow()
        val d = Sample.build(WEDNESDAY)
        val s = d.student(Sample.STUDENT)!!
        val p = Payment("x", s.id, 1500, PayMode.Upi, WEDNESDAY.toLocalDate(), PayStatus.Claimed, reference = "UTR 42")
        val done = p.copy(status = PayStatus.Confirmed, receipt = 91)
        listOf(
            News.Claim(s, p) to ("Aarohi Kulkarni says they paid ₹1,500" to "UPI. Check your bank, then confirm.\nRef UTR 42"),
            News.Paid(s, done.copy(mode = PayMode.Online), test = false) to ("Aarohi Kulkarni paid ₹1,500" to "Paid online, and marked for you. Receipt 91."),
            News.Paid(s, done.copy(mode = PayMode.Online), test = true) to ("Aarohi Kulkarni paid ₹1,500" to "A test payment. No real money moved."),
            News.Received(s, done) to ("₹1,500 received" to "Written down for Aarohi. Tap to see the receipt."),
            News.NotFound(s, p) to ("₹1,500 not found yet" to "Aarohi’s teacher could not find this payment. Check with them, then tell them again."),
        ).forEach { (news, said) ->
            nm.cancelAll()
            Notifier.news(ctx, news)
            assertEquals(listOf(said.first), titles())
            assertEquals(said.second, shadowOf(nm).allNotifications.single().extras.getCharSequence("android.text").toString())
        }
        nm.cancelAll()
        Notifier.news(ctx, News.Posted(s, d.notices.first()))
        assertEquals(listOf(d.notices.first().title), titles())
    }

    @Test fun `money came in can be answered from the notification`() {
        allow()
        val repo = (ctx as AvartanApp).repo
        repo.restore(classOf(student(), payments = listOf(paid(1000, "2026-12-09", receipt = 0, status = PayStatus.Claimed))))
        val p = repo.data.value.claims.single()
        Notifier.news(ctx, News.Claim(repo.data.value.students.single(), p))
        val button = shadowOf(nm).allNotifications.single().actions.first()
        assertEquals("Money came in", button.title.toString())
        assertTrue("only for someone who can unlock the phone", button.isAuthenticationRequired)
        ActionReceiver().onReceive(ctx, shadowOf(button.actionIntent).savedIntent)
        assertEquals(PayStatus.Confirmed, repo.data.value.payments.single().status)
        assertEquals(1, repo.data.value.payments.single().receipt)
        assertTrue(titles().isEmpty())
    }

    @Test fun `the payment page leads back to the app`() {
        Robolectric.buildActivity(app.avartan.net.PaidActivity::class.java).create().get().let { a ->
            assertEquals(MainActivity::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
            assertTrue(a.isFinishing)
        }
    }

    @Test fun `with no server nothing is scheduled`() {
        assertEquals("", BuildConfig.SERVER)
        assertEquals(emptyList<Any>(), ctx.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs)
        app.avartan.net.SyncJob.plan(ctx, true); app.avartan.net.SyncJob.soon(ctx); app.avartan.net.SyncJob.soon(ctx)
        assertEquals(2, ctx.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs.size)
        app.avartan.net.SyncJob.plan(ctx, false)
        assertEquals(0, ctx.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs.size)
    }

    @Test fun `leaving a class takes its notifications along`() {
        allow()
        val repo = (ctx as AvartanApp).repo
        repo.loadSample(Role.Student)
        Notifier.show(ctx, repo, Nudge.FeeUnpaid(WEDNESDAY, 1500, ym("2026-12"), 4, 1))
        assertEquals(1, titles().size)
        repo.leave()
        assertTrue(titles().isEmpty())
    }

    @Test fun `without permission nothing is shown and nothing breaks`() {
        Notifier.show(ctx, sampleRepo(Role.Student), Nudge.FeeUnpaid(WEDNESDAY, 1500, ym("2026-12"), 4, 1))
        assertTrue(titles().isEmpty())
    }

    @Test fun `everyone is here can be answered from the notification, once`() {
        allow()
        val repo = (ctx as AvartanApp).repo
        repo.loadSample(Role.Teacher)
        val date = repo.today().plusDays(1)
        val tap = Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ALL_HERE).putExtra(ActionReceiver.BATCH, "b2").putExtra(ActionReceiver.DATE, "$date")
        ActionReceiver().onReceive(ctx, tap)
        assertEquals(repo.data.value.inBatch("b2").map { it.id }.toSet(), repo.data.value.session("b2", date)!!.marks.filterValues { it == Mark.Present }.keys)

        val someone = repo.data.value.inBatch("b2").first().id
        repo.saveSession("b2", date, repo.data.value.session("b2", date)!!.marks + (someone to Mark.Absent), "")
        ActionReceiver().onReceive(ctx, tap)
        assertEquals("a late tap must not undo what was marked by hand", Mark.Absent, repo.data.value.session("b2", date)!!.marks[someone])
    }

    @Test fun `the register survives a restart, and a damaged file falls back to the spare`() {
        val dir = File(ctx.filesDir, "class").apply { deleteRecursively() }
        val data = Sample.build(WEDNESDAY)
        FileStorage(ctx).apply { saveData(Book.Mine, data); savePrefs(Prefs(role = Role.Teacher)) }.also { waitFor(File(dir, "prefs.json")) }
        assertEquals(data, FileStorage(ctx).loadData(Book.Mine))
        assertEquals(Role.Teacher, FileStorage(ctx).loadPrefs().role)

        File(dir, "class.json").copyTo(File(dir, "class.json.yesterday"), overwrite = true)
        File(dir, "class.json").writeText("{ broken")
        assertEquals(data, FileStorage(ctx).loadData(Book.Mine))
        assertEquals("{ broken", File(dir, "class.json.damaged").readText())
    }

    private fun waitFor(f: File) { val end = System.currentTimeMillis() + 5000; while (!f.exists() && System.currentTimeMillis() < end) Thread.sleep(20); Thread.sleep(100) }

    /** Robolectric can't write PDFs, so this checks the drawing; the walkthrough in ci/walk.py checks the file. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun `a receipt is drawn`() {
        val data = Sample.build(WEDNESDAY)
        val s = data.student(Sample.STUDENT)!!
        val p = data.payments.first { it.studentId == s.id && it.status == PayStatus.Confirmed }
        val sheet = android.graphics.Bitmap.createBitmap(840, 1190, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(sheet).apply { scale(2f, 2f) }
        app.avartan.pay.Receipts.draw(ctx, c, data.institute!!, s, p, Ledger.account(data, s, WEDNESDAY.toLocalDate()).coverage[p.id].orEmpty())
        File("build/outputs/roborazzi").mkdirs()
        File("build/outputs/roborazzi/receipt_pdf.png").outputStream().use { sheet.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(0xFF00574C.toInt(), sheet.getPixel(4, 4))
    }

    @Test fun `the published version file is one the updater can read`() {
        val f = File("../dist/version.json")
        if (!f.exists()) return
        val r = AppJson.decodeFromString(Release.serializer(), f.readText())
        assertTrue(r.versionCode >= 1)
        assertEquals("the APK beside it must be the one described", r.sizeBytes, File("../dist/Avartan.apk").length())
    }

    @Test fun `the app asks for the fastest rate the screen has at its own size`() {
        val now = ctx.getSystemService(DisplayManager::class.java).getDisplay(0).mode
        fun mode(id: Int, scale: Int, hz: Float) = ShadowDisplayManager.ModeBuilder.modeBuilder(id)
            .setWidth(now.physicalWidth * scale).setHeight(now.physicalHeight * scale).setRefreshRate(hz).build()
        ShadowDisplayManager.setSupportedModes(0, mode(1, 1, 60f), mode(2, 1, 120f), mode(3, 1, 90f), mode(4, 2, 144f))
        val window = Robolectric.buildActivity(MainActivity::class.java).create().get().window
        assertEquals(2, window.attributes.preferredDisplayModeId)
    }
}
