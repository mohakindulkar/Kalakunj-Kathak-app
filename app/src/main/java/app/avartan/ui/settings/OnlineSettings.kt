package app.avartan.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Repo
import app.avartan.net.LocalOnline
import app.avartan.net.Online
import app.avartan.net.OnlineState
import app.avartan.net.Refused
import app.avartan.ui.LocalRepo
import app.avartan.ui.clockTime
import app.avartan.ui.dayLabel
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SwitchRow
import app.avartan.ui.parts.SymTile
import app.avartan.ui.theme.Sym
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/** The server, if there is one and this class uses it. */
@Composable
fun online(): Online? {
    val o = LocalOnline.current ?: return null
    // Read here so that whoever asks is told when the answer changes.
    val prefs by LocalRepo.current.prefs.collectAsState()
    val data by LocalRepo.current.data.collectAsState()
    return remember(o, prefs, data.institute) { o.takeIf { it.on() } }
}

/** "Today, 6:10 pm". */
@Composable
fun lastTalk(s: OnlineState, repo: Repo): String {
    val at = Instant.ofEpochMilli(s.okAt).atZone(ZoneId.systemDefault())
    return "${LocalContext.current.dayLabel(at.toLocalDate(), repo.today())}, ${clockTime(at.toLocalTime())}"
}

/** Whether families' phones hear by themselves, and when they last did. */
@Composable
fun OnlineSwitch(o: Online) {
    val repo = LocalRepo.current
    val prefs by repo.prefs.collectAsState()
    val state by o.state.collectAsState()
    val reach by o.reach.collectAsState()
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var stopping by remember { mutableStateOf(false) }
    val sub = when {
        !prefs.online -> stringResource(R.string.online_off)
        reach == Online.Reach.Away -> stringResource(R.string.online_away)
        state.okAt == 0L -> stringResource(R.string.online_on)
        else -> stringResource(R.string.online_last, lastTalk(state, repo))
    }
    SwitchRow(0, 1, Sym.Bolt, stringResource(R.string.online_title), sub, prefs.online) { on ->
        if (on) repo.setPrefs { it.copy(online = true) } else stopping = true
    }
    Text(stringResource(R.string.online_private), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val failed = stringResource(R.string.online_stop_failed)
    if (stopping) AlertDialog(
        onDismissRequest = { stopping = false },
        title = { Text(stringResource(R.string.online_stop)) },
        text = { Text(stringResource(R.string.online_stop_body)) },
        confirmButton = {
            Button({
                stopping = false
                scope.launch { try { o.leave() } catch (_: IOException) { snack.showSnackbar(failed) } }
            }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.online_stop_yes)) }
        },
        dismissButton = { TextButton({ stopping = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The teacher's own Razorpay account: what is needed, then two boxes, then nothing more to do. */
@Composable
fun Razorpay(o: Online) {
    val state by o.state.collectAsState()
    val scope = rememberCoroutineScope()
    var key by rememberSaveable { mutableStateOf("") }
    var secret by remember { mutableStateOf("") } // Never written down on this phone, not even for a moment.
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf<Int?>(null) }
    var removing by remember { mutableStateOf(false) }
    fun run(k: String?, s: String?) {
        busy = true; wrong = null
        scope.launch {
            try { o.connect(k, s); key = ""; secret = "" }
            catch (e: IOException) { wrong = if (e is Refused && e.code == "gateway-keys") R.string.rzp_wrong else R.string.rzp_away }
            finally { busy = false }
        }
    }
    val connected = state.gateway != "none"
    Heading(stringResource(R.string.rzp_title))
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SymTile(Sym.CreditCard)
                Spacer(Modifier.width(14.dp))
                Text("Razorpay", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                when (state.gateway) {
                    "live" -> Pill(stringResource(R.string.connected), MaterialTheme.colorScheme.onPrimary, MaterialTheme.colorScheme.primary, Sym.Check)
                    "test" -> Pill(stringResource(R.string.test_mode), MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
                    else -> Pill(stringResource(R.string.not_connected), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHighest)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(when (state.gateway) { "live" -> R.string.rzp_live; "test" -> R.string.rzp_test; else -> R.string.rzp_body }), style = MaterialTheme.typography.bodyMedium)
            if (connected) {
                Spacer(Modifier.height(14.dp))
                SoftButton(stringResource(R.string.rzp_remove), { removing = true }, enabled = !busy)
            }
        }
    }
    // Test keys are for trying it out, so the boxes stay for the real ones.
    if (state.gateway != "live") {
        Spacer(Modifier.height(10.dp))
        val steps = listOf(R.string.rzp_step1, R.string.rzp_step2, R.string.rzp_step3)
        steps.forEachIndexed { k, s ->
            GroupRow(k, steps.size, stringResource(s), leading = { Text("${k + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) })
        }
        Spacer(Modifier.height(16.dp))
        val good = Regex("rzp_(test|live)_[A-Za-z0-9]{8,40}").matches(key)
        Field(key, { key = it.trim() }, "Key ID", hint = "rzp_live_…", error = stringResource(R.string.rzp_key_wrong).takeIf { key.length > 8 && !good }, type = KeyboardType.Password, caps = KeyboardCapitalization.None)
        Spacer(Modifier.height(10.dp))
        Field(secret, { secret = it.trim() }, "Key secret", type = KeyboardType.Password, caps = KeyboardCapitalization.None)
        Spacer(Modifier.height(14.dp))
        MainButton(stringResource(R.string.rzp_connect), { run(key, secret) }, enabled = good && secret.length >= 8, busy = busy)
    }
    AnimatedContent(wrong, label = "wrong") { w ->
        if (w != null) Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(stringResource(w), Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text(stringResource(R.string.rzp_remove_q)) },
        text = { Text(stringResource(R.string.rzp_remove_body)) },
        confirmButton = { Button({ removing = false; run(null, null) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.rzp_remove)) } },
        dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}
