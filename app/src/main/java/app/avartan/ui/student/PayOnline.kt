package app.avartan.ui.student

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.avartan.R
import app.avartan.data.Student
import app.avartan.net.Online
import app.avartan.net.Refused
import app.avartan.net.Waiting
import app.avartan.net.openPage
import app.avartan.ui.Nav
import app.avartan.ui.money
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.Pill
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.Symbol
import app.avartan.ui.theme.Sym
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

/** The way of paying that needs nobody to confirm it, once the teacher has connected one. */
@Composable
fun PayOnline(o: Online, s: Student, amount: Int, about: String) {
    val state by o.state.collectAsState()
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val color = MaterialTheme.colorScheme.surface.toArgb()
    val away = stringResource(R.string.pay_online_away)
    val broken = stringResource(R.string.pay_online_broken)
    val browser = stringResource(R.string.pay_online_browser)
    var busy by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Heading(stringResource(R.string.pay_online), Modifier.weight(1f))
        if (state.gateway == "test") Pill(stringResource(R.string.test_mode), MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
    }
    MainButton(stringResource(R.string.pay_x, money(amount)), {
        busy = true
        scope.launch {
            try {
                val w = o.pay(s, amount, about)
                if (w.url.isNotEmpty() && !openPage(ctx, w.url, color)) { o.forget(w); snack.showSnackbar(browser) }
            } catch (e: IOException) {
                snack.showSnackbar(if (e is Refused && e.code != "gateway-away" && e.status < 500) broken else away)
            } finally {
                busy = false
            }
        }
    }, sym = Sym.Bolt, busy = busy)
    Text(
        stringResource(if (state.gateway == "test") R.string.pay_online_test else R.string.pay_online_body), Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Between opening the payment page and hearing that it went through. */
@Composable
fun Paying(nav: Nav, o: Online, w: Waiting) {
    val ctx = LocalContext.current
    val color = MaterialTheme.colorScheme.surface.toArgb()
    // Asks whenever the person is back in the app, quickly at first.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(w.order) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var pause = 2_000L
            while (true) {
                try { o.check(w) } catch (_: IOException) { }
                delay(pause)
                pause = (pause * 5 / 4).coerceAtMost(15_000)
            }
        }
    }
    Page("", nav::back, bottom = {
        if (w.url.isNotEmpty()) SoftButton(stringResource(R.string.paying_open), { openPage(ctx, w.url, color) }, Modifier.fillMaxWidth().height(54.dp))
        TextButton({ o.forget(w) }, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.paying_stop)) }
    }) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (LocalStill.current) Symbol(Sym.HourglassTop, size = 72.dp, tint = MaterialTheme.colorScheme.primary, fill = 1f)
                else LoadingIndicator(Modifier.size(112.dp))
                Spacer(Modifier.height(24.dp))
                Text(money(w.amount), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.paying_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.paying_body), Modifier.width(320.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}
