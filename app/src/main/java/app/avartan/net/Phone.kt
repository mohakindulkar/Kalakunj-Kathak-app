package app.avartan.net

import android.app.Activity
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import app.avartan.AvartanApp
import app.avartan.MainActivity
import app.avartan.data.AppJson
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

// Where the syncing meets Android: when it runs while the app is closed, and what wakes it.

/** Null in previews and in tests of screens that have nothing to do with the server. */
val LocalOnline = staticCompositionLocalOf<Online?> { null }

/** Looks at the server now and then, for phones without Google's services and pushes that got lost. */
class SyncJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as AvartanApp
        running = app.scope.launch {
            val ok = app.online.sync()
            // The regular one comes round again by itself; the one after a change has to get through.
            jobFinished(params, !ok && params.jobId == SOON)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { running?.cancel(); return params.jobId == SOON }

    companion object {
        private const val REGULAR = 71
        private const val SOON = 72

        fun plan(context: Context, on: Boolean) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!on) { jobs.cancel(REGULAR); jobs.cancel(SOON); return }
            if (jobs.getPendingJob(REGULAR) == null) jobs.schedule(job(context, REGULAR).setPeriodic(15 * 60_000L).build())
        }

        /** In case the app is closed, or offline, before the change it has just made could leave. */
        fun soon(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (jobs.getPendingJob(SOON) == null) jobs.schedule(job(context, SOON).setMinimumLatency(20_000).build())
        }

        private fun job(context: Context, id: Int) = JobInfo.Builder(id, ComponentName(context, SyncJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
    }
}

/** Listens for "look now" from the server, on the topics it named for this phone. */
object Push {
    private fun prefs(context: Context) = context.getSharedPreferences("push", Context.MODE_PRIVATE)

    /** Has to happen on every start, before Android hands over a message that woke the app. */
    fun start(context: Context) {
        val saved = prefs(context).getString("config", null) ?: return
        begin(context, runCatching { AppJson.decodeFromString(PushConfig.serializer(), saved) }.getOrNull() ?: return)
    }

    private fun begin(context: Context, c: PushConfig) {
        try {
            if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(
                context, FirebaseOptions.Builder().setProjectId(c.project).setGcmSenderId(c.sender).setApplicationId(c.app).setApiKey(c.key).build(),
            )
        } catch (e: IllegalArgumentException) {
            Log.e("Avartan", "Push settings are not usable", e)
        }
    }

    /**
     * Follows exactly [topics]: a phone that leaves a class stops hearing from it. Called after every
     * sync, so whatever fails for want of a connection is tried again then.
     */
    fun follow(context: Context, config: PushConfig?, topics: Set<String>) {
        val p = prefs(context)
        val now = p.getStringSet("topics", emptySet()).orEmpty()
        val say = config?.let { AppJson.encodeToString(PushConfig.serializer(), it) }
        if (topics == now && (say == null || say == p.getString("config", null))) return
        if (say != null) p.edit().putString("config", say).apply()
        start(context)
        val app = FirebaseApp.getApps(context).firstOrNull() ?: return
        // The server moved to another Firebase project: begun afresh the next time the app starts.
        if (config != null && app.options.projectId != config.project) { p.edit().remove("topics").apply(); return }
        val fcm = FirebaseMessaging.getInstance()
        (now - topics).forEach { t -> fcm.unsubscribeFromTopic(t).addOnSuccessListener { change(context) { it - t } } }
        (topics - now).forEach { t -> fcm.subscribeToTopic(t).addOnSuccessListener { change(context) { it + t } } }
    }

    @Synchronized
    private fun change(context: Context, to: (Set<String>) -> Set<String>) {
        val p = prefs(context)
        p.edit().putStringSet("topics", to(p.getStringSet("topics", emptySet()).orEmpty().toSet())).apply()
    }

    /** Google gave this phone a new address, so it has to say again what it follows. */
    internal fun again(context: Context) {
        val topics = prefs(context).getStringSet("topics", emptySet()).orEmpty().toSet()
        topics.forEach { FirebaseMessaging.getInstance().subscribeToTopic(it) }
    }
}

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        // Android allows about twenty seconds here, and keeps the phone awake for them.
        runBlocking { (application as AvartanApp).online.syncWithin(18_000) }
    }

    override fun onNewToken(token: String) = Push.again(this)
}

/** The payment page's "Back to Avartan". Closes the page and brings back the screen it was opened from. */
class PaidActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

/** Opens Razorpay's page over the app rather than away from it, in browsers that can. False with no browser. */
fun openPage(context: Context, url: String, color: Int): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).putExtras(Bundle().apply {
        putBinder("android.support.customtabs.extra.SESSION", null)
        putInt("android.support.customtabs.extra.TOOLBAR_COLOR", color)
    }))
    true
} catch (_: ActivityNotFoundException) {
    false
}
