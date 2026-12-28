package app.avartan.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Batch
import app.avartan.data.Institute
import app.avartan.data.Passes
import app.avartan.data.Rate
import app.avartan.data.Repo
import app.avartan.data.Role
import app.avartan.pay.Upi
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.classData
import app.avartan.ui.parts.BackButton
import app.avartan.ui.parts.Bead
import app.avartan.ui.parts.BeadRing
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.MoreDetails
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.PageBeads
import app.avartan.ui.parts.QrReader
import app.avartan.ui.parts.ShapeBadge
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SpringCard
import app.avartan.ui.parts.Symbol
import app.avartan.ui.teacher.DaysAndTime
import app.avartan.ui.teacher.FeeAndPeople
import app.avartan.ui.teacher.SettledMark
import app.avartan.ui.theme.AvartanTheme
import app.avartan.ui.theme.Block
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.blocks
import java.time.YearMonth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Which side of the class are you on? Everything after this looks and behaves differently. */
@Composable
fun WelcomePage(nav: Nav) {
    val c = MaterialTheme.colorScheme
    val repo = LocalRepo.current
    val mine = classData().institute
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp), contentAlignment = Alignment.Center) { CycleRing(Modifier.size(212.dp)) }
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
            Spacer(Modifier.height(28.dp))
            // Someone who already has a class goes straight back to it.
            PortalCard(stringResource(R.string.i_teach), mine?.let { stringResource(R.string.open_x, it.name) } ?: stringResource(R.string.i_teach_body), Sym.School, blocks.classes) {
                if (mine != null) repo.resume() else nav.go(Route.TeacherTour)
            }
            Spacer(Modifier.height(12.dp))
            PortalCard(stringResource(R.string.i_learn), stringResource(R.string.i_learn_body), Sym.MusicNote, blocks.fees) { nav.go(Route.StudentTour) }
        }
    }
}

@Composable
private fun PortalCard(title: String, body: String, sym: Sym, block: Block, onClick: () -> Unit) {
    val fg = block.on
    SpringCard(onClick, Modifier.fillMaxWidth(), color = block.bg, on = fg) {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = fg)
                Spacer(Modifier.height(3.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = fg)
            }
            Spacer(Modifier.width(16.dp))
            ShapeBadge(MaterialShapes.Cookie9Sided, 62.dp, fg.copy(alpha = 0.18f)) { Symbol(sym, size = 30.dp, tint = fg, fill = 1f) }
        }
    }
}

/** Sixteen beats going round and round: an avartan, the cycle the app is named after. */
@Composable
private fun CycleRing(modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val still = LocalStill.current
    var beat by remember { mutableIntStateOf(if (still) 11 else 0) }
    LaunchedEffect(still) { if (!still) while (true) { delay(340); beat = (beat + 1) % 20 } }
    val b = blocks
    // The deep night colours would sink into the background, so their buttons lend theirs.
    val colours = if (c.surface.luminance() > 0.5f) listOf(b.classes.bg, b.fees.bg, b.people.bg, b.news.bg) else listOf(c.primary, b.fees.act, b.people.act, b.news.act)
    fun ringColour(i: Int) = colours[i / 4]
    val beads = List(16) { i ->
        Bead(i, ringColour(i), if (i <= beat) 1f else 0f)
    }
    BeadRing(beads, stringResource(R.string.app_name), modifier) {
        Text("आवर्तन", style = MaterialTheme.typography.headlineSmall, color = c.primary)
    }
}

// ---- Tours

private data class TourStep(val title: Int, val body: Int, val scene: @Composable () -> Unit)

/** Three small scenes to swipe through, or not: both ways on are always there. */
@Composable
private fun Tour(steps: List<TourStep>, last: String, nav: Nav, onDone: () -> Unit, sample: String, onSample: () -> Unit) {
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else nav.back() }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                val s = steps[i]
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center) {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().height(320.dp)) {
                        // The scene is a demonstration, not a control: the text below says what it shows.
                        Box(Modifier.fillMaxSize().padding(20.dp).semantics(mergeDescendants = true) { }, contentAlignment = Alignment.Center) {
                            if (pager.settledPage == i || LocalStill.current) s.scene()
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(stringResource(s.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(s.body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                }
            }
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                PageBeads(steps.size, pager.currentPage + pager.currentPageOffsetFraction, stringResource(R.string.n_of_m, pager.currentPage + 1, steps.size), Modifier.fillMaxWidth(), Arrangement.Center)
                Spacer(Modifier.height(16.dp))
                MainButton(last, onDone)
                TextButton(onClick = onSample, Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp)) { Text(sample) }
            }
        }
    }
}

@Composable
fun TeacherTour(nav: Nav) {
    val repo = LocalRepo.current
    Tour(
        listOf(
            TourStep(R.string.tour_t1, R.string.tour_t1_body) { RollScene() },
            TourStep(R.string.tour_t2, R.string.tour_t2_body) { FeesScene() },
            TourStep(R.string.tour_t3, R.string.tour_t3_body) { ReminderScene() },
        ),
        last = stringResource(R.string.set_up_my_class), nav = nav, onDone = { nav.go(Route.SetUpClass) },
        sample = stringResource(R.string.look_around_first), onSample = { repo.loadSample(Role.Teacher) },
    )
}

@Composable
fun StudentTour(nav: Nav) {
    val repo = LocalRepo.current
    val prefs = repo.prefs.value
    AvartanTheme(Role.Student, prefs.theme) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Tour(
                listOf(
                    TourStep(R.string.tour_s1, R.string.tour_s1_body) { PayScene() },
                    TourStep(R.string.tour_s2, R.string.tour_s2_body) { PassScene() },
                    TourStep(R.string.tour_s3, R.string.tour_s3_body) { NoticeScene() },
                ),
                last = stringResource(R.string.join_my_class), nav = nav, onDone = { nav.go(Route.Join) },
                sample = stringResource(R.string.look_around_first), onSample = { repo.loadSample(Role.Student) },
            )
        }
    }
}

/** Counts 0, 1, 2… while a scene is on screen, then starts over. Stays on [rest] when still. */
@Composable
internal fun ticks(count: Int, every: Long, rest: Int): Int {
    val still = LocalStill.current
    var t by remember { mutableIntStateOf(if (still) rest else 0) }
    LaunchedEffect(still) { if (!still) while (true) { delay(every); t = (t + 1) % count } }
    return t
}

// ---- Setting up a class

/** Two short pages: who you are, then your first batch. Everything else can wait. */
@Composable
fun SetUpClassPage(nav: Nav) {
    val repo = LocalRepo.current
    var name by rememberSaveable { mutableStateOf("") }
    var teacher by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var upi by rememberSaveable { mutableStateOf("") }
    var batch by rememberSaveable { mutableStateOf("") }
    var fee by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf(setOf(1, 3, 5).toList()) }
    var start by rememberSaveable { mutableStateOf(Repo.defaultStart().toString()) }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    var second by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable(second) { mutableStateOf(false) }

    val need = stringResource(R.string.needed)
    val badUpi = upi.isNotBlank() && !Upi.isValid(upi)
    fun back() { if (second) second = false else nav.back() }
    BackHandler(second) { second = false }

    if (!second) return Page(stringResource(R.string.your_class), ::back, bottom = {
        MainButton(stringResource(R.string.next), { tried = true; if (name.isNotBlank() && teacher.isNotBlank() && !badUpi) second = true })
    }) {
        item {
            PageBeads(2, 0f, stringResource(R.string.n_of_m, 1, 2), Modifier.padding(bottom = 18.dp))
            Field(name, { name = it }, stringResource(R.string.class_name), hint = stringResource(R.string.class_name_hint), error = need.takeIf { tried && name.isBlank() }, caps = KeyboardCapitalization.Words)
            Field(teacher, { teacher = it }, stringResource(R.string.your_name), error = need.takeIf { tried && teacher.isBlank() }, caps = KeyboardCapitalization.Words)
            MoreDetails(more, { more = true }) {
                Field(subject, { subject = it }, stringResource(R.string.what_you_teach), hint = stringResource(R.string.what_you_teach_hint))
                Field(upi, { upi = it.trim() }, stringResource(R.string.upi_id_optional), hint = stringResource(R.string.upi_id_hint), error = stringResource(R.string.upi_id_wrong).takeIf { badUpi }, type = KeyboardType.Email)
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.had_a_class), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ nav.go(Route.Backup) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.open_backup)) }
        }
    }
    // A key of its own, so that it opens at the top.
    key("batch") {
        Page(stringResource(R.string.first_batch), ::back, bottom = {
            MainButton(stringResource(R.string.open_my_class), {
                tried = true
                if (batch.isNotBlank() && (fee.toIntOrNull() ?: 0) > 0 && days.isNotEmpty()) repo.startClass(
                    Institute(name.trim(), teacher.trim(), subject = subject.trim(), upiId = upi.trim()),
                    Batch("", batch.trim(), days.toSet(), java.time.LocalTime.parse(start), minutes, listOf(Rate(YearMonth.from(repo.today()), fee.toInt())), size = size.toIntOrNull() ?: 0),
                )
            })
        }) {
            item {
                PageBeads(2, 1f, stringResource(R.string.n_of_m, 2, 2), Modifier.padding(bottom = 18.dp))
                Field(batch, { batch = it }, stringResource(R.string.batch_name), hint = stringResource(R.string.batch_name_hint), error = need.takeIf { tried && batch.isBlank() })
                FeeAndPeople(fee, { fee = it }, size, { size = it }, need.takeIf { tried && (fee.toIntOrNull() ?: 0) == 0 })
                DaysAndTime(days.toSet(), { days = it.toList() }, java.time.LocalTime.parse(start), { start = it.toString() }, minutes, { minutes = it }, daysMissing = tried && days.isEmpty())
            }
        }
    }
}

// ---- Joining as a student

/** The first message from the teacher joins the class; every one after that brings it up to date. */
@Composable
fun JoinPage(nav: Nav) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = repo.prefs.value
    val again = remember { prefs.role == Role.Student }
    var wrong by rememberSaveable { mutableStateOf<Int?>(null) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    fun take(text: String) {
        val pass = Passes.decode(text)
        wrong = if (pass == null) R.string.join_wrong else when (repo.accept(pass)) {
            Repo.Took.Joined -> null
            Repo.Took.Updated -> { done = true; null }
            Repo.Took.Older -> R.string.join_older
            Repo.Took.OtherClass -> R.string.join_other
        }
        haptic.performHapticFeedback(if (wrong == null) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        if (wrong != null) scanning = false
    }
    AvartanTheme(Role.Student, prefs.theme) {
        Page(stringResource(if (again) R.string.get_latest else R.string.join_my_class), nav::back, bottom = if (done) ({ MainButton(stringResource(R.string.done), nav::back, sym = Sym.Check) }) else null) {
            if (done) item {
                Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    SettledMark()
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.up_to_date_now), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.up_to_date_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            } else item {
                Text(stringResource(if (again) R.string.get_latest_body else R.string.join_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                if (scanning) QrReader(Modifier.fillMaxWidth().height(340.dp)) { if (scanning && !done) take(it) }
                else MainButton(stringResource(if (again) R.string.scan_teacher else R.string.scan_invite), { wrong = null; scanning = true }, sym = Sym.QrCodeScanner)
                Spacer(Modifier.height(10.dp))
                SoftButton(stringResource(R.string.paste_invite), {
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                    take(clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty())
                }, Modifier.fillMaxWidth().height(56.dp), Sym.ContentCopy)
                wrong?.let {
                    Spacer(Modifier.height(16.dp))
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
                        Text(stringResource(it), Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(stringResource(if (again) R.string.get_latest_how else R.string.join_how), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
