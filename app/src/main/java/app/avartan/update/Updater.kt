package app.avartan.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.avartan.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import app.avartan.data.AppJson
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class Release(
    val versionCode: Int,
    val versionName: String,
    val sizeBytes: Long = 0,
    val notes: String = "",
    val changes: List<String> = emptyList(),
)

enum class UpdateProblem { Offline, NotPublished, Busy, Download, Rejected, Install }

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data object Installing : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class Failed(val problem: UpdateProblem, val release: Release? = null) : UpdateState
}

/**
 * Updates the app from its own GitHub repository, like the other apps in the family:
 * `dist/version.json` says what's newest and `dist/Avartan.apk` is the build.
 */
object Updater {
    const val REPO = "mohakindulkar/Kalakunj-Kathak-app"
    // raw.githubusercontent.com isn't counted against GitHub's hourly API limit, which phones
    // sharing a mobile carrier's address run into quickly.
    // HEAD follows whichever branch is the repository's default, so renaming it breaks nothing.
    private const val RAW = "https://raw.githubusercontent.com/$REPO/HEAD/dist"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    // Outlives the settings screen: a download carries on when the person wanders off.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** [quiet]: a check on app start that only speaks up when there is something new. */
    fun check(quiet: Boolean = false) { scope.launch { look(quiet) } }

    fun install(context: Context, release: Release) {
        if (_state.value !is UpdateState.Downloading) scope.launch { fetch(context.applicationContext, release) }
    }

    private suspend fun look(quiet: Boolean) {
        val now = _state.value
        if (now is UpdateState.Downloading || now is UpdateState.Installing) return
        if (!quiet) _state.value = UpdateState.Checking
        val result = withContext(Dispatchers.IO) {
            try {
                val conn = open("$RAW/version.json?t=${System.currentTimeMillis() / 60_000}")
                when (conn.responseCode) {
                    200 -> {
                        val r = AppJson.decodeFromString(Release.serializer(), conn.inputStream.bufferedReader().use { it.readText() })
                        if (r.versionCode > BuildConfig.VERSION_CODE) UpdateState.Available(r) else UpdateState.UpToDate
                    }
                    404 -> UpdateState.Failed(UpdateProblem.NotPublished)
                    else -> UpdateState.Failed(UpdateProblem.Busy)
                }
            } catch (_: IOException) {
                UpdateState.Failed(UpdateProblem.Offline)
            } catch (_: IllegalArgumentException) {
                UpdateState.Failed(UpdateProblem.Busy)
            }
        }
        if (!quiet || result is UpdateState.Available) _state.value = result
    }

    private suspend fun fetch(context: Context, release: Release) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(release)
            return
        }
        _state.value = UpdateState.Downloading(release, 0f)
        try {
            withContext(Dispatchers.IO) {
                val apk = download(context, release)
                if (!trusted(context, apk)) {
                    apk.delete()
                    _state.value = UpdateState.Failed(UpdateProblem.Rejected, release)
                    return@withContext
                }
                _state.value = UpdateState.Installing
                commit(context, apk)
            }
        } catch (_: IOException) {
            _state.value = UpdateState.Failed(UpdateProblem.Download, release)
        } catch (_: SecurityException) {
            _state.value = UpdateState.Failed(UpdateProblem.Install, release)
        }
    }

    fun openPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    internal fun report(state: UpdateState) { _state.value = state }

    private fun download(context: Context, release: Release): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "avartan-${release.versionCode}.apk")
        val conn = open("$RAW/Avartan.apk?v=${release.versionCode}")
        if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (total > 0) _state.value = UpdateState.Downloading(release, (done.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        return out
    }

    /** Only this app, only newer. Android itself refuses an APK signed with a different key. */
    private fun trusted(context: Context, apk: File): Boolean {
        val info = context.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_META_DATA) ?: return false
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        return info.packageName == context.packageName && code > BuildConfig.VERSION_CODE
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(context, id, Intent(context, InstallResultReceiver::class.java), flags)
            session.commit(callback.intentSender)
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Avartan-Updater")
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.report(UpdateState.UpToDate)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.report(UpdateState.Idle)
            else -> Updater.report(UpdateState.Failed(UpdateProblem.Install))
        }
    }
}
