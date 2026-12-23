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
            try { alarms.execute { Alarms.schedule(this, repo) } } catch (_: RejectedExecutionException) { }
        }
        repo.onChange()
    }
}
