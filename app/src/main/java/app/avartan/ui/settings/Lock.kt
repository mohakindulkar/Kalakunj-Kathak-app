package app.avartan.ui.settings

import android.app.Activity
import android.app.KeyguardManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.avartan.R
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.theme.Sym

private const val GRACE_MS = 60_000L

/**
 * Asks for the phone's own fingerprint, face or PIN before showing the register. Leaving for under a
 * minute, say to send a WhatsApp message, doesn't lock it again.
 */
@Composable
fun Locked(on: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val guard = remember { ctx.getSystemService(KeyguardManager::class.java) }
    // Turning the switch on mid-session shouldn't throw the teacher out of her own app.
    var open by remember { mutableStateOf(!on) }
    var left by remember { mutableLongStateOf(0L) }
    val title = stringResource(R.string.lock_title)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) open = true }
    @Suppress("DEPRECATION") // The one call that offers fingerprint, face and PIN on every Android since 8.
    fun unlock() {
        val i = if (guard.isDeviceSecure) guard.createConfirmDeviceCredentialIntent(title, null) else null
        if (i == null) open = true else ask.launch(i)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { left = SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (on && left > 0 && SystemClock.elapsedRealtime() - left > GRACE_MS) open = false }
    if (!on || open) content()
    else {
        LaunchedEffect(Unit) { unlock() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyNote(Sym.Lock, title, stringResource(R.string.lock_body), action = stringResource(R.string.unlock), onAction = ::unlock)
        }
    }
}
