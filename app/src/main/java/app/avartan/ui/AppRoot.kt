package app.avartan.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import app.avartan.data.ClassData
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.notify.Shortcuts
import app.avartan.ui.guide.Guide
import app.avartan.ui.guide.GuideEnd
import app.avartan.ui.guide.GuideOverlay
import app.avartan.ui.guide.LocalGuide
import app.avartan.ui.guide.Tours
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.settings.BackupPage
import app.avartan.ui.settings.EditInstitutePage
import app.avartan.ui.settings.Locked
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
import app.avartan.ui.teacher.EditExamPage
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
import app.avartan.ui.welcome.JoinPage
import app.avartan.ui.welcome.SetUpClassPage
import app.avartan.ui.welcome.StudentTour
import app.avartan.ui.welcome.TeacherTour
import app.avartan.ui.welcome.WelcomePage
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

val LocalRepo = staticCompositionLocalOf<Repo> { error("No Repo") }
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalScreen = compositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable
fun classData(): ClassData = LocalRepo.current.data.collectAsState().value

/** Where screens go next. */
class Nav(private val stack: NavBackStack<NavKey>) {
    fun go(r: Route) { if (stack.lastOrNull() != r) stack.add(r) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Leaves the current screen behind, for "saved, now look at it". */
    fun swap(r: Route) { val i = stack.lastIndex; stack.add(r); if (i > 0) stack.removeAt(i) }
}

@Composable
fun AppRoot(dest: MutableStateFlow<String?>) {
    val repo = LocalRepo.current
    val prefs by repo.prefs.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    CompositionLocalProvider(LocalSnack provides snack) {
        AnimatedContent(
            prefs.role, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith (fadeOut() + scaleOut(targetScale = 1.06f)) },
            label = "portal",
        ) { role ->
            Locked(role == Role.Teacher && prefs.lockTeacher) { Portal(role, dest) }
        }
    }
}

@Composable
private fun Portal(role: Role?, dest: MutableStateFlow<String?>) {
    val home = when (role) { null -> Route.Welcome; Role.Teacher -> Route.TeacherHome; Role.Student -> Route.StudentHome }
    val stack = rememberNavBackStack(home)
    val nav = remember(stack) { Nav(stack) }
    val tab = remember { MutableStateFlow<String?>(null) }

    if (role != null) {
        val repo = LocalRepo.current
        AskToNotify(role)
        val ctx = LocalContext.current
        LaunchedEffect(role) {
            Shortcuts.set(ctx, role)
            dest.collect { d ->
                if (d == null) return@collect
                dest.value = null
                val parts = d.split('/')
                when (parts[0]) {
                    "roll" -> if (role == Role.Teacher && parts.size == 3) nav.go(Route.Roll(parts[1], parts[2]))
                    "pay" -> if (role == Role.Student) { repo.lookAt(parts.getOrNull(1)); nav.go(Route.Pay()) }
                    "claim" -> if (role == Role.Student) { repo.lookAt(parts.getOrNull(1)); nav.go(Route.Pay(claim = true)) }
                    "pass" -> if (role == Role.Student) nav.go(Route.MyPass)
                    "record" -> if (role == Role.Teacher) nav.go(Route.RecordPayment())
                    else -> tab.value = parts[0]
                }
            }
        }
    }

    val motion = MaterialTheme.motionScheme
    val guide = remember { Guide() }
    // While a tip is up, a screen reader should find the tip and not what it covers.
    var tip by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalGuide provides guide) { Box(Modifier.fillMaxSize()) {
    SharedTransitionLayout(if (tip) Modifier.clearAndSetSemantics { } else Modifier) {
        CompositionLocalProvider(LocalShared provides this) {
            NavDisplay(
                backStack = stack,
                onBack = { nav.back() },
                transitionSpec = {
                    (slideInHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 8 } + fadeOut(motion.fastEffectsSpec()))
                },
                popTransitionSpec = {
                    (slideInHorizontally(motion.defaultSpatialSpec()) { -it / 8 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeOut(motion.fastEffectsSpec()))
                },
                // Android's predictive back: the page shrinks under the finger and shows what's behind it.
                predictivePopTransitionSpec = { _ ->
                    fadeIn(motion.defaultEffectsSpec()) togetherWith (scaleOut(targetScale = 0.86f) + fadeOut(motion.slowEffectsSpec()))
                },
                entryProvider = entryProvider {
                    entry<Route.Welcome> { WelcomePage(nav) }
                    entry<Route.TeacherTour> { TeacherTour(nav) }
                    entry<Route.SetUpClass> { SetUpClassPage(nav) }
                    entry<Route.StudentTour> { StudentTour(nav) }
                    entry<Route.Join> { JoinPage(nav) }

                    entry<Route.TeacherHome> { InScreen { TeacherHome(nav, tab) } }
                    entry<Route.Roll> { RollPage(nav, it.batchId, LocalDate.parse(it.date)) }
                    entry<Route.ScanPasses> { ScanPage(nav, it.batchId, LocalDate.parse(it.date)) }
                    entry<Route.StudentPage> { r -> InScreen { StudentPage(nav, r.id) } }
                    entry<Route.EditStudent> { EditStudentPage(nav, it.id, it.batchId) }
                    entry<Route.Invite> { InvitePage(nav, it.id) }
                    entry<Route.Batches> { BatchesPage(nav) }
                    entry<Route.EditBatch> { EditBatchPage(nav, it.id) }
                    entry<Route.RecordPayment> { RecordPaymentPage(nav, it.studentId) }
                    entry<Route.Receipt> { ReceiptPage(nav, it.paymentId) }
                    entry<Route.NewNotice> { NewNoticePage(nav, it.kind) }
                    entry<Route.Study> { StudyPage(nav) }
                    entry<Route.NewMaterial> { NewMaterialPage(nav) }
                    entry<Route.EditExam> { EditExamPage(nav, it.id) }
                    entry<Route.ExamPage> { ExamPage(nav, it.id) }

                    entry<Route.StudentHome> { StudentHome(nav, tab) }
                    entry<Route.Pay> { PayPage(nav, it.claim) }
                    entry<Route.MyPass> { MyPassPage(nav) }
                    entry<Route.MyAttendance> { MyAttendancePage(nav) }

                    entry<Route.Settings> { SettingsPage(nav) }
                    entry<Route.Reminders> { RemindersPage(nav) }
                    entry<Route.More> { MorePage(nav) }
                    entry<Route.EditInstitute> { EditInstitutePage(nav) }
                    entry<Route.PaymentSetup> { PaymentSetupPage(nav) }
                    entry<Route.Backup> { BackupPage(nav) }
                },
            )
        }
    }
    Tips(role, guide, stack.lastOrNull(), { tab.value = it }) { tip = it }
    } }
}

/** The tips for whichever page is open, if they haven't been seen yet. */
@Composable
private fun Tips(role: Role?, guide: Guide, page: NavKey?, onTab: (String) -> Unit, onShow: (Boolean) -> Unit) {
    val repo = LocalRepo.current
    val prefs by repo.prefs.collectAsStateWithLifecycle()
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    val tour = Tours.of(page, role)?.takeIf { prefs.role == role && prefs.tips && it.id !in prefs.toured }
    var ready by remember(tour, page) { mutableStateOf(false) }
    // Let the page arrive first.
    LaunchedEffect(tour, page) { if (tour != null) { delay(if (still) 100 else 700); ready = true } }
    LaunchedEffect(ready) { onShow(ready) }
    if (tour != null && ready) key(tour.id) {
        GuideOverlay(guide, tour, onTab) { end ->
            ready = false
            if (end != GuideEnd.Nothing) repo.setPrefs { it.copy(toured = it.toured + tour.id, tips = it.tips && (end == GuideEnd.Done || tour != Tours.main(role))) }
            if (tour == Tours.main(role)) onTab("home")
            // Leave the page the way they found it.
            scope.launch { guide.top() }
        }
    }
}

@Composable
private fun InScreen(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalScreen provides LocalNavAnimatedContentScope.current, content = content)

/** Carries an element from one screen to the next, so a tapped student visibly becomes their page. */
@Composable
fun Modifier.carried(key: String): Modifier {
    val shared = LocalShared.current ?: return this
    val screen = LocalScreen.current ?: return this
    return with(shared) { this@carried.sharedElement(rememberSharedContentState(key), screen) }
}

/** Reminders are the point of the app, so ask once, as soon as someone has settled into a portal. */
@Composable
private fun AskToNotify(role: Role) {
    val repo = LocalRepo.current
    if (Build.VERSION.SDK_INT < 33) return
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val prefs by repo.prefs.collectAsStateWithLifecycle()
    // One thing at a time: the tips come first.
    val free = !prefs.tips || Tours.main(role)?.id in prefs.toured
    LaunchedEffect(free) {
        if (free && !repo.prefs.value.askedNotifications) {
            repo.setPrefs { it.copy(askedNotifications = true) }
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** For a page whose subject was deleted while it was open. */
@Composable
fun Gone(nav: Nav) = LaunchedEffect(Unit) { nav.back() }
