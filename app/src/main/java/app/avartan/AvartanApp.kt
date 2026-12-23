package app.avartan

import android.app.Application
import app.avartan.data.FileStorage
import app.avartan.data.Repo
import app.avartan.notify.Alarms
import app.avartan.notify.Notifier
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class AvartanApp : Application() {
    lateinit var repo: Repo
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repo(FileStorage(this))
        Notifier.channels(this)
        val alarms = Executors.newSingleThreadExecutor()
        repo.onChange = {
            // Nobody should be reminded of a class they have left, least of all the made-up one.
            if (repo.prefs.value.role == null) Notifier.clearAll(this)
            try { alarms.execute { Alarms.schedule(this, repo) } } catch (_: RejectedExecutionException) { }
        }
        repo.onChange()
    }
}
