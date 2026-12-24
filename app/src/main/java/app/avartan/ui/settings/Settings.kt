package app.avartan.ui.settings

import android.app.KeyguardManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.avartan.BuildConfig
import app.avartan.MainActivity
import app.avartan.R
import app.avartan.data.Role
import app.avartan.data.ThemeMode
import app.avartan.net.LocalOnline
import app.avartan.notify.Notifier
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.guide.spot
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Segments
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SwitchRow
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.teacher.DOWNLOAD
import app.avartan.ui.theme.Sym
import app.avartan.update.UpdateProblem
import app.avartan.update.UpdateState
import app.avartan.update.Updater
import java.time.LocalTime

@Composable
fun SettingsPage(nav: Nav) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity
    val snack = LocalSnack.current
    val data = classData()
    val prefs by repo.prefs.collectAsStateWithLifecycle()
    val teacher = prefs.role == Role.Teacher
    val sample = data.institute?.sample == true
    var leaving by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Notifier.allowed(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Notifier.allowed(ctx) }

    Page(stringResource(R.string.settings), nav::back) {
        if (sample) item(key = "sample") {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp)) {
                    Text(stringResource(R.string.in_sample), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.in_sample_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    Button({ repo.leave() }, modifier = Modifier.height(52.dp), shapes = ButtonDefaults.shapes()) { Text(stringResource(if (teacher) R.string.start_real_class else R.string.join_my_class)) }
                    TextButton({ repo.switchTo(if (teacher) Role.Student else Role.Teacher, app.avartan.data.Sample.STUDENT) }, Modifier.height(48.dp)) {
                        Text(stringResource(if (teacher) R.string.see_student_side else R.string.see_teacher_side))
                    }
                }
            }
        }
        item(key = "update") {
            Heading(stringResource(R.string.app_updates))
            UpdateCard()
        }
        if (teacher) item(key = "class") {
            Heading(stringResource(R.string.your_class))
            GroupRow(0, 4, data.institute?.name.orEmpty(), sub = stringResource(R.string.class_details_sub), leading = { SymTile(Sym.School) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.EditInstitute) })
            GroupRow(1, 4, stringResource(R.string.batches), sub = data.batches.joinToString(", ") { it.name }, leading = { SymTile(Sym.Groups) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Batches) })
            GroupRow(2, 4, stringResource(R.string.getting_paid), Modifier.spot("upi"), sub = data.institute?.upiId?.ifBlank { null } ?: stringResource(R.string.no_upi_yet), leading = { SymTile(Sym.AccountBalance) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.PaymentSetup) })
            GroupRow(3, 4, stringResource(R.string.backup), Modifier.spot("backup"), sub = stringResource(R.string.backup_sub), leading = { SymTile(Sym.Backup) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Backup) })
        }
        val online = LocalOnline.current?.takeIf { it.exists && !sample }
        if (teacher && online != null) item(key = "online") {
            Heading(stringResource(R.string.online_heading))
            OnlineSwitch(online)
        }
        if (!teacher && !sample) item(key = "family") {
            Spacer(Modifier.height(12.dp))
            GroupRow(0, 1, stringResource(R.string.add_child), sub = stringResource(R.string.add_child_sub), leading = { SymTile(Sym.PersonAdd) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.Join) })
        }
        item(key = "remind") {
            Heading(stringResource(R.string.reminders))
            if (!allowed) Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(Modifier.padding(18.dp)) {
                    Text(stringResource(R.string.notifications_off), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    SoftButton(stringResource(R.string.turn_on), {
                        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                    }, sym = Sym.NotificationsActive)
                }
            }
            SwitchRow(0, 3, Sym.Payments, stringResource(R.string.fee_reminders), stringResource(if (teacher) R.string.fee_reminders_teacher else R.string.fee_reminders_student), prefs.feeReminders) { on -> repo.setPrefs { it.copy(feeReminders = on) } }
            if (teacher) SwitchRow(1, 3, Sym.HowToReg, stringResource(R.string.attendance_nudge), stringResource(R.string.attendance_nudge_sub), prefs.attendanceNudge) { on -> repo.setPrefs { it.copy(attendanceNudge = on) } }
            else SwitchRow(1, 3, Sym.Schedule, stringResource(R.string.class_reminders), stringResource(R.string.class_reminders_sub), prefs.classReminders) { on -> repo.setPrefs { it.copy(classReminders = on) } }
            GroupRow(2, 3, stringResource(R.string.reminder_time), Modifier.spot("time"), sub = clockTime(prefs.reminderTime), leading = { SymTile(Sym.Notifications) }, trailing = { Symbol(Sym.Edit, size = 20.dp) }, onClick = { timing = true })
        }
        item(key = "look") {
            Heading(stringResource(R.string.look_language))
            Segments(listOf(ThemeMode.System to stringResource(R.string.theme_system), ThemeMode.Light to stringResource(R.string.theme_light), ThemeMode.Dark to stringResource(R.string.theme_dark)), prefs.theme, { t -> repo.setPrefs { it.copy(theme = t) } })
            Spacer(Modifier.height(10.dp))
            // Each language is written in itself, so whoever needs it can find it.
            val lang = LocalConfiguration.current.language()
            Segments(listOf("en" to "English", "mr" to "मराठी"), if (lang == "mr") "mr" else "en", { l -> if (activity != null) MainActivity.speak(activity, repo, l) }, Modifier.spot("language"))
            if (Build.VERSION.SDK_INT >= 31) {
                Spacer(Modifier.height(12.dp))
                SwitchRow(0, 1, Sym.Palette, stringResource(R.string.wallpaper_colours), stringResource(R.string.wallpaper_colours_sub), prefs.dynamicColor) { on -> repo.setPrefs { it.copy(dynamicColor = on) } }
            }
        }
        item(key = "more") {
            Heading(stringResource(R.string.more))
            val canLock = teacher && ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure
            val n = if (canLock) 5 else 4
            GroupRow(0, n, stringResource(R.string.see_tips), sub = stringResource(R.string.see_tips_sub), leading = { SymTile(Sym.TouchApp) }, trailing = { Symbol(Sym.ChevronRight) }, onClick = {
                nav.home()
                repo.setPrefs { it.copy(tips = true, toured = emptySet()) }
            })
            if (canLock) SwitchRow(1, n, Sym.Lock, stringResource(R.string.lock_app), stringResource(R.string.lock_app_sub), prefs.lockTeacher) { on -> repo.setPrefs { it.copy(lockTeacher = on) } }
            val invite = stringResource(R.string.share_app_text, DOWNLOAD)
            val about = stringResource(R.string.feedback_text, BuildConfig.VERSION_NAME)
            GroupRow(n - 3, n, stringResource(R.string.share_app), leading = { SymTile(Sym.Share) }, onClick = { Send.share(ctx, invite) })
            GroupRow(n - 2, n, stringResource(R.string.feedback), sub = stringResource(if (teacher) R.string.feedback_sub else R.string.feedback_sub_student), leading = { SymTile(Sym.Feedback) }, onClick = {
                // A student's thoughts go to the teacher; a teacher picks whoever looks after the app.
                if (teacher) Send.share(ctx, about) else Send.message(ctx, data.institute?.phone.orEmpty(), about)
            })
            GroupRow(n - 1, n, stringResource(if (teacher) R.string.switch_portal else R.string.leave_class), sub = stringResource(if (teacher) R.string.switch_portal_sub else R.string.leave_class_sub), leading = { SymTile(if (teacher) Sym.SwapHoriz else Sym.Logout) }, onClick = { leaving = true })
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.about_line, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(if (teacher) R.string.switch_portal else R.string.leave_class)) },
        text = { Text(stringResource(if (sample) R.string.leave_sample_explain else if (teacher) R.string.switch_explain else R.string.leave_explain)) },
        confirmButton = { Button({ leaving = false; repo.leave() }, shapes = ButtonDefaults.shapes()) { Text(stringResource(if (teacher) R.string.switch_portal else R.string.leave_class)) } },
        dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (timing) {
        val state = rememberTimePickerState(prefs.reminderTime.hour, prefs.reminderTime.minute, false)
        AlertDialog(
            onDismissRequest = { timing = false },
            title = { Text(stringResource(R.string.reminder_time)) },
            text = { TimePicker(state) },
            confirmButton = { TextButton({ timing = false; repo.setPrefs { it.copy(reminderTime = LocalTime.of(state.hour, state.minute)) } }) { Text(stringResource(R.string.done)) } },
            dismissButton = { TextButton({ timing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun Configuration.language(): String = locales[0].language

/** Checks GitHub for a newer build, downloads it, and hands it to Android to install. */
@Composable
fun UpdateCard() {
    val ctx = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    // Coming back from the "install unknown apps" screen: carry on where they left off.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val s = Updater.state.value
        if (s is UpdateState.NeedsPermission && ctx.packageManager.canRequestPackageInstalls()) Updater.install(ctx, s.release)
    }
    val c = MaterialTheme.colorScheme
    val loud = state is UpdateState.Available || state is UpdateState.Downloading || state is UpdateState.Installing || state is UpdateState.NeedsPermission
    Surface(shape = MaterialTheme.shapes.extraLarge, color = if (loud) c.tertiaryContainer else c.surfaceContainer, contentColor = if (loud) c.onTertiaryContainer else c.onSurface, modifier = Modifier.fillMaxWidth()) {
        AnimatedContent(state, contentKey = { it::class }, label = "update") { s ->
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                when (s) {
                    is UpdateState.Idle, is UpdateState.UpToDate -> UpdateLine(
                        if (s is UpdateState.UpToDate) Sym.Verified else Sym.SystemUpdate,
                        stringResource(if (s is UpdateState.UpToDate) R.string.up_to_date else R.string.version_x, BuildConfig.VERSION_NAME),
                        stringResource(if (s is UpdateState.UpToDate) R.string.up_to_date_sub else R.string.update_sub),
                    )
                    is UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                        LoadingIndicator(Modifier.size(42.dp)); Spacer(Modifier.width(14.dp)); Text(stringResource(R.string.checking), style = MaterialTheme.typography.titleMedium)
                    }
                    is UpdateState.Available -> {
                        UpdateLine(Sym.Download, stringResource(R.string.version_ready, s.release.versionName), if (s.release.sizeBytes > 0) Formatter.formatShortFileSize(ctx, s.release.sizeBytes) else null)
                        if (s.release.notes.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(s.release.notes, style = MaterialTheme.typography.bodyMedium) }
                        s.release.changes.forEach { Text("• $it", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium) }
                    }
                    is UpdateState.Downloading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularWavyProgressIndicator(progress = { s.progress }, color = c.onTertiaryContainer, trackColor = c.onTertiaryContainer.copy(alpha = 0.2f))
                        Spacer(Modifier.width(16.dp))
                        Text(stringResource(R.string.downloading, (s.progress * 100).toInt()), style = MaterialTheme.typography.titleMedium)
                    }
                    is UpdateState.Installing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        LoadingIndicator(Modifier.size(42.dp), color = c.onTertiaryContainer); Spacer(Modifier.width(14.dp)); Text(stringResource(R.string.installing), style = MaterialTheme.typography.titleMedium)
                    }
                    is UpdateState.NeedsPermission -> UpdateLine(Sym.Lock, stringResource(R.string.allow_installs), stringResource(R.string.allow_installs_sub))
                    is UpdateState.Failed -> UpdateLine(Sym.CloudOff, stringResource(R.string.update_failed), stringResource(when (s.problem) {
                        UpdateProblem.Offline -> R.string.problem_offline
                        UpdateProblem.NotPublished -> R.string.problem_not_published
                        UpdateProblem.Busy -> R.string.problem_busy
                        UpdateProblem.Download -> R.string.problem_download
                        UpdateProblem.Rejected -> R.string.problem_rejected
                        UpdateProblem.Install -> R.string.problem_install
                    }))
                }
                val onAccent = ButtonDefaults.buttonColors(containerColor = c.onTertiaryContainer, contentColor = c.tertiaryContainer)
                when (s) {
                    is UpdateState.Available -> { Spacer(Modifier.height(16.dp)); Button({ Updater.install(ctx, s.release) }, modifier = Modifier.height(52.dp), shapes = ButtonDefaults.shapes(), colors = onAccent) { Text(stringResource(R.string.update_now)) } }
                    is UpdateState.NeedsPermission -> { Spacer(Modifier.height(16.dp)); Button({ Updater.openPermission(ctx) }, modifier = Modifier.height(52.dp), shapes = ButtonDefaults.shapes(), colors = onAccent) { Text(stringResource(R.string.open_settings)) } }
                    is UpdateState.Idle, is UpdateState.UpToDate, is UpdateState.Failed -> { Spacer(Modifier.height(16.dp)); SoftButton(stringResource(R.string.check_updates), { Updater.check() }, sym = Sym.Refresh) }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun UpdateLine(sym: Sym, title: String, sub: String?) = Row(verticalAlignment = Alignment.CenterVertically) {
    Symbol(sym, size = 30.dp, fill = 1f)
    Spacer(Modifier.width(16.dp))
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium)
    }
}
