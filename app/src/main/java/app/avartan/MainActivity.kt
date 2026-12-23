package app.avartan

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.avartan.data.Repo
import app.avartan.data.ThemeMode
import app.avartan.ui.AppRoot
import app.avartan.ui.LocalRepo
import app.avartan.ui.parts.LocalStill
import app.avartan.ui.theme.AvartanTheme
import app.avartan.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val dest = MutableStateFlow<String?>(null)
    private val repo: Repo get() = (application as AvartanApp).repo

    override fun attachBaseContext(base: Context) {
        val lang = (base.applicationContext as? AvartanApp)?.repo?.prefs?.value?.language.orEmpty()
        super.attachBaseContext(if (Build.VERSION.SDK_INT < 33 && lang.isNotEmpty()) base.speaking(lang) else base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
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
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                bars = { enableEdgeToEdge(style, style) }
                bars()
            }
            LaunchedEffect(Unit) { Updater.check(quiet = true) }
            val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            CompositionLocalProvider(LocalRepo provides repo, LocalStill provides still) {
                AvartanTheme(prefs.role, prefs.theme, prefs.dynamicColor) { AppRoot(dest) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dest.value = intent.getStringExtra(DEST)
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
