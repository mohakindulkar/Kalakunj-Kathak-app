package app.avartan

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.avartan.data.Repo
import app.avartan.data.ThemeMode
import app.avartan.net.LocalOnline
import app.avartan.net.Online
import app.avartan.ui.AppRoot
import app.avartan.ui.LocalRepo
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.parts.TopBar
import app.avartan.ui.theme.AvartanTheme
import app.avartan.update.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val dest = MutableStateFlow<String?>(null)
    private val repo: Repo get() = (application as AvartanApp).repo
    private val online: Online get() = (application as AvartanApp).online

    override fun attachBaseContext(base: Context) {
        val lang = (base.applicationContext as? AvartanApp)?.repo?.prefs?.value?.language.orEmpty()
        super.attachBaseContext(if (Build.VERSION.SDK_INT < 33 && lang.isNotEmpty()) base.speaking(lang) else base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        runAtFullSpeed()
        var bars = {}
        splash.setOnExitAnimationListener { leaving ->
            leaving.view.animate().alpha(0f).setDuration(260).withEndAction {
                leaving.remove()
                bars() // Removing it puts the bar icons back to the splash's own colour.
            }
        }
        if (savedInstanceState == null) dest.value = intent.getStringExtra(DEST)
        setContent {
            val prefs by repo.prefs.collectAsStateWithLifecycle()
            val dark = when (prefs.theme) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Light -> false; ThemeMode.Dark -> true }
            LaunchedEffect(dark, TopBar.deep) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                // A deep blue page top needs white icons over it, whatever the rest of the page is.
                bars = { enableEdgeToEdge(if (TopBar.deep) SystemBarStyle.dark(clear) else style, style) }
                bars()
            }
            LaunchedEffect(Unit) { Updater.check(quiet = true) }
            // While somebody is looking, look too. It costs nothing when there is no server.
            LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (online.exists) { online.sync(); delay(60_000) } } }
            val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            CompositionLocalProvider(LocalRepo provides repo, LocalOnline provides online, LocalStill provides still) {
                AvartanTheme(prefs.role, prefs.theme) { AppRoot(dest) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dest.value = intent.getStringExtra(DEST)
    }

    /**
     * Phones with a 90 or 120 Hz screen often leave an app they don't know at 60. This asks for the
     * fastest rate the screen has at the size it is already using. Battery saver still wins.
     */
    private fun runAtFullSpeed() {
        val screen = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val now = screen.mode
        val fastest = screen.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = fastest.modeId }
        // Android 15 and later may slow animations down to save power; ask it not to.
        if (Build.VERSION.SDK_INT >= 35) window.isFrameRatePowerSavingsBalanced = false
    }

    companion object {
        const val DEST = "dest"

        /** Switches the app's language. Android 13+ remembers it and shows it in system settings too. */
        fun speak(activity: ComponentActivity, repo: Repo, lang: String) {
            repo.setPrefs { it.copy(language = lang) }
            if (Build.VERSION.SDK_INT >= 33) {
                activity.getSystemService(LocaleManager::class.java).applicationLocales =
                    if (lang.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(lang)
            } else activity.recreate()
        }

        private fun Context.speaking(lang: String): Context {
            val locale = Locale.forLanguageTag(lang)
            Locale.setDefault(locale)
            return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
        }
    }
}
