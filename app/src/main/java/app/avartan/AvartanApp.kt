package app.avartan

import android.app.Application
import app.avartan.data.FileStorage
import app.avartan.data.Repo
import app.avartan.net.Online
import app.avartan.net.Push
import app.avartan.net.Server
import app.avartan.net.SyncJob
import app.avartan.notify.Alarms
import app.avartan.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class AvartanApp : Application() {
    lateinit var repo: Repo
        private set

    lateinit var online: Online
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val storage = FileStorage(this)
        repo = Repo(storage)
        val server = BuildConfig.SERVER.takeIf { it.isNotEmpty() }?.let { Server(it, "Avartan/${BuildConfig.VERSION_NAME}") }
        online = Online(repo, storage, server, scope) { Notifier.news(this, it) }
        if (server != null) {
            Push.start(this)
            scope.launch { online.state.collect { Push.follow(this@AvartanApp, it.push, if (online.on()) it.topics.toSet() else emptySet()) } }
        }
        Notifier.channels(this)
        val alarms = Executors.newSingleThreadExecutor()
        repo.onChange = {
            // Nobody should be reminded of a class they have left, least of all the made-up one.
            if (repo.prefs.value.role == null) Notifier.clearAll(this)
            try {
                alarms.execute {
                    Alarms.schedule(this, repo)
                    if (server != null) {
                        val on = online.on()
                        SyncJob.plan(this, on)
                        if (on) SyncJob.soon(this) else Push.follow(this, null, emptySet())
                    }
                }
            } catch (_: RejectedExecutionException) { }
            online.nudge()
        }
        repo.onChange()
    }
}
