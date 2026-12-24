package app.avartan.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.avartan.AvartanApp
import app.avartan.MainActivity
import app.avartan.R
import app.avartan.data.Classes
import app.avartan.data.Mark
import app.avartan.data.Notice
import app.avartan.data.NoticeKind
import app.avartan.data.Nudge
import app.avartan.data.Reminders
import app.avartan.data.Repo
import app.avartan.data.Slot
import app.avartan.data.feeTag
import app.avartan.net.News
import app.avartan.ui.clockTime
import app.avartan.ui.label
import app.avartan.ui.money
import app.avartan.ui.monthName
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** Channels, wording and buttons for everything the phone says outside the app. */
object Notifier {
    const val FEES = "fees"
    const val NOTICES = "notices"
    const val CLASSES = "classes"
    const val LIVE = "live"
    const val MONEY = "money"
    private const val LIVE_ID = 77

    fun channels(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        fun channel(id: String, importance: Int, name: Int, about: Int) = NotificationChannelCompat.Builder(id, importance)
            .setName(context.getString(name)).setDescription(context.getString(about)).build()
        nm.createNotificationChannelsCompat(
            listOf(
                channel(NOTICES, NotificationManagerCompat.IMPORTANCE_HIGH, R.string.channel_notices, R.string.channel_notices_about),
                channel(MONEY, NotificationManagerCompat.IMPORTANCE_HIGH, R.string.channel_money, R.string.channel_money_about),
                channel(FEES, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.channel_fees, R.string.channel_fees_about),
                channel(CLASSES, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.channel_classes, R.string.channel_classes_about),
                channel(LIVE, NotificationManagerCompat.IMPORTANCE_LOW, R.string.channel_live, R.string.channel_live_about),
            )
        )
    }

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun open(context: Context, dest: String, request: Int): PendingIntent = PendingIntent.getActivity(
        context, request,
        Intent(context, MainActivity::class.java).setAction("open.$dest").putExtra(MainActivity.DEST, dest)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun base(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_ring)
        .setColor(ContextCompat.getColor(context, R.color.brand))
        .setAutoCancel(true)

    private fun post(context: Context, tag: String, id: Int, n: NotificationCompat.Builder) {
        if (!allowed(context)) return
        try {
            NotificationManagerCompat.from(context).notify(tag, id, n.build())
        } catch (_: SecurityException) {
            // The permission was taken away between the check and the call.
        }
    }

    fun show(context: Context, repo: Repo, nudge: Nudge) {
        val data = repo.data.value
        val r = context.resources
        when (nudge) {
            is Nudge.FeeComing -> {
                val title = if (nudge.inDays == 1) context.getString(R.string.n_fee_tomorrow, money(nudge.amount))
                else r.getQuantityString(R.plurals.n_fee_in_days, nudge.inDays, money(nudge.amount), nudge.inDays)
                feeNotice(context, nudge, title, context.getString(R.string.n_fee_coming_body, monthName(nudge.month)))
            }
            is Nudge.FeeUnpaid -> {
                val title = if (nudge.lateBy == 0) context.getString(R.string.n_fee_today, money(nudge.amount))
                else context.getString(R.string.n_fee_late, money(nudge.amount))
                val body = when {
                    nudge.lateBy == 0 -> context.getString(R.string.n_fee_coming_body, monthName(nudge.month))
                    nudge.months > 1 -> r.getQuantityString(R.plurals.n_fee_late_months, nudge.months, nudge.months, monthName(nudge.month))
                    else -> r.getQuantityString(R.plurals.n_fee_late_days, nudge.lateBy, monthName(nudge.month), nudge.lateBy)
                }
                feeNotice(context, nudge, title, body)
            }
            is Nudge.ClassSoon -> {
                val b = data.batch(nudge.batchId) ?: return
                post(context, nudge.tag, 2, base(context, CLASSES)
                    .setContentTitle(context.getString(R.string.n_class_soon, b.name, clockTime(b.start)))
                    .setContentText(b.place.ifBlank { data.institute?.name.orEmpty() })
                    .setContentIntent(open(context, "home", 20))
                    .addAction(0, context.getString(R.string.show_pass), open(context, "pass", 21))
                    .setTimeoutAfter(2 * 3600_000L))
            }
            is Nudge.TakeAttendance -> {
                val b = data.batch(nudge.batchId) ?: return
                val title = if (nudge.started) R.string.n_attendance_start else R.string.n_attendance_missing
                val all = PendingIntent.getBroadcast(
                    context, 31,
                    Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.ALL_HERE)
                        .putExtra(ActionReceiver.BATCH, b.id).putExtra(ActionReceiver.DATE, nudge.date.toString()),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                post(context, nudge.tag, 3, base(context, CLASSES)
                    .setContentTitle(context.getString(title, b.name))
                    .setContentText(context.getString(R.string.n_attendance_body))
                    .setContentIntent(open(context, "roll/${b.id}/${nudge.date}", 30))
                    .addAction(0, context.getString(R.string.n_everyone_here), all)
                    .addAction(0, context.getString(R.string.take_attendance), open(context, "roll/${b.id}/${nudge.date}", 30)))
            }
            is Nudge.FeesDigest -> post(context, nudge.tag, 4, base(context, FEES)
                .setContentTitle(r.getQuantityString(R.plurals.n_digest, nudge.students, nudge.students, money(nudge.amount)))
                .setContentText(context.getString(R.string.n_digest_body))
                .setContentIntent(open(context, "fees", 40)))
        }
    }

    private fun feeNotice(context: Context, nudge: Nudge.FeeNudge, title: String, body: String) {
        val whose = nudge.whose?.let { "/${it.id}" }.orEmpty()
        val online = (context.applicationContext as? AvartanApp)?.online
        // Online payments mark themselves, so there is nothing for a parent to come back and say.
        val marksItself = online != null && online.on() && online.state.value.gateway == "live"
        val note = base(context, FEES)
            .setSubText(nudge.whose?.first)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open(context, "pay$whose", 10))
            .addAction(0, context.getString(R.string.pay_now), open(context, "pay$whose", 10))
        if (!marksItself) note.addAction(0, context.getString(R.string.already_paid), open(context, "claim$whose", 11))
        post(context, nudge.tag, 1, note)
    }

    /** What came through the server while nobody was looking at the app. */
    fun news(context: Context, news: News) {
        val s = news.student
        when (news) {
            is News.Claim -> {
                val p = news.payment
                val body = context.getString(R.string.n_claim_body, context.getString(p.mode.label)) + if (p.reference.isBlank()) "" else "\n" + context.getString(R.string.ref_x, p.reference)
                val yes = PendingIntent.getBroadcast(
                    context, p.id.hashCode(),
                    Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.CONFIRM).putExtra(ActionReceiver.PAYMENT, p.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                post(context, "money-${p.id}", 6, base(context, MONEY)
                    .setContentTitle(context.getString(R.string.n_claim, s.name, money(p.amount))).setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(open(context, "fees", 40))
                    // Money is written down only by someone who can unlock the phone.
                    .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.got_it), yes).setAuthenticationRequired(true).build())
                    .addAction(0, context.getString(R.string.n_claim_look), open(context, "fees", 40)))
            }
            is News.Paid -> post(context, "money-${news.payment.id}", 6, base(context, MONEY)
                .setContentTitle(context.getString(R.string.n_paid, s.name, money(news.payment.amount)))
                .setContentText(if (news.test) context.getString(R.string.n_paid_test) else context.getString(R.string.n_paid_body, news.payment.receipt ?: 0))
                .setContentIntent(open(context, "fees", 40)))
            is News.Received -> {
                feeSent(context, s.id)
                post(context, "money-${news.payment.id}", 6, base(context, FEES)
                    .setContentTitle(context.getString(R.string.n_received, money(news.payment.amount)))
                    .setContentText(context.getString(R.string.n_received_body, s.first))
                    .setContentIntent(open(context, "fees", 40)))
            }
            is News.NotFound -> {
                val body = context.getString(R.string.n_not_found_body, s.first)
                post(context, "money-${news.payment.id}", 6, base(context, FEES)
                    .setContentTitle(context.getString(R.string.n_not_found, money(news.payment.amount))).setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(open(context, "pay/${s.id}", 10)))
            }
            is News.Posted -> notice(context, news.notice)
        }
    }

    /** Money has been sent, so today's reminder can go. */
    fun feeSent(context: Context, studentId: String) = listOf(null, studentId).forEach { clear(context, feeTag(it), 1) }

    fun notice(context: Context, n: Notice) = post(
        context, "notice-${n.id}", 5, base(context, NOTICES)
            .setContentTitle(n.title).setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setCategory(if (n.kind == NoticeKind.Cancelled) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open(context, "notices", 50))
    )

    /**
     * A Live Update while a class is on: a countdown to the end, with one step filled for each
     * student marked here. On Android 16 and later it can sit in the status bar and on the lock screen.
     */
    fun live(context: Context, slot: Slot, total: Int, now: LocalDateTime) {
        val left = java.time.Duration.between(now, slot.endsAt).toMillis()
        if (total == 0 || left <= 0 || now < slot.startsAt.minusMinutes(30)) return
        val here = slot.session?.marks?.values?.count { it != Mark.Absent } ?: 0
        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(List(total.coerceAtMost(30)) { NotificationCompat.ProgressStyle.Segment(1).setColor(ContextCompat.getColor(context, R.color.brand)) })
            .setProgress(if (total <= 30) here else here * 30 / total)
            .setStyledByProgress(true)
        val end = slot.endsAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        post(context, "live", LIVE_ID, base(context, LIVE)
            .setContentTitle(slot.batch.name)
            .setContentText(context.getString(R.string.n_live_body, here, total, clockTime(slot.batch.end)))
            .setStyle(style)
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setSilent(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText("$here/$total")
            .setWhen(end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter(left)
            .setContentIntent(open(context, "roll/${slot.batch.id}/${slot.date}", 60)))
    }

    fun clear(context: Context, tag: String, id: Int) = NotificationManagerCompat.from(context).cancel(tag, id)
    fun clearAll(context: Context) = NotificationManagerCompat.from(context).cancelAll()
}

/** Lays out one alarm at a time: whatever should be said next. */
object Alarms {
    private const val DAYS_AHEAD = 8L

    fun schedule(context: Context, repo: Repo) {
        val now = repo.now()
        val next = Reminders.plan(repo.data.value, repo.prefs.value, now, now.plusDays(DAYS_AHEAD)).firstOrNull()
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (next == null) { am.cancel(pi); return }
        // Inexact on purpose: a fee reminder a few minutes late is fine, and it needs no special permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** Says everything that came due since last time, newest only for each kind. */
    fun catchUp(context: Context, repo: Repo) {
        val now = repo.now()
        val zone = ZoneId.systemDefault()
        val floor = now.minusHours(20)
        val last = java.time.Instant.ofEpochMilli(repo.prefs.value.remindedUntil).atZone(zone).toLocalDateTime()
        val from = if (last > now || last < floor) floor else last
        Reminders.plan(repo.data.value, repo.prefs.value, from, now)
            .groupBy { it.tag }.values.forEach { Notifier.show(context, repo, it.last()) }
        repo.setPrefs { it.copy(remindedUntil = repo.millis()) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as AvartanApp
        Notifier.channels(context)
        // Also after a restart, an update or a clock change: alarms are gone by then, and the one that
        // should have rung while the phone was off still gets said.
        fun say() {
            Alarms.catchUp(context, app.repo)
            Alarms.schedule(context, app.repo)
        }
        if (!app.online.on()) return say()
        // Nobody should be asked for a fee the teacher took this morning, so look first. Not for long.
        val done = goAsync()
        app.scope.launch {
            try { app.online.syncWithin(6_000); say() } finally { done.finish() }
        }
    }

    companion object { const val TICK = "app.avartan.TICK" }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = (context.applicationContext as AvartanApp).repo
        if (intent.action == CONFIRM) {
            val id = intent.getStringExtra(PAYMENT) ?: return
            repo.confirm(id)
            Notifier.clear(context, "money-$id", 6)
            val app = context.applicationContext as AvartanApp
            // The family is waiting for this, and Android may put the app back to sleep any moment.
            if (app.online.on()) goAsync().let { done -> app.scope.launch { try { app.online.syncWithin(8_000) } finally { done.finish() } } }
            return
        }
        if (intent.action != ALL_HERE) return
        val batch = intent.getStringExtra(BATCH) ?: return
        val date = intent.getStringExtra(DATE)?.let(java.time.LocalDate::parse) ?: return
        val d = repo.data.value
        if (d.session(batch, date)?.marks.isNullOrEmpty()) {
            repo.saveSession(batch, date, d.inBatch(batch).associate { it.id to Mark.Present }, d.session(batch, date)?.topic.orEmpty())
        }
        context.getSystemService(NotificationManager::class.java).cancel("attendance", 3)
        Classes.on(repo.data.value, date).firstOrNull { it.batch.id == batch }
            ?.let { Notifier.live(context, it, repo.data.value.inBatch(batch).size, repo.now()) }
    }

    companion object {
        const val ALL_HERE = "app.avartan.ALL_HERE"
        const val CONFIRM = "app.avartan.CONFIRM"
        const val PAYMENT = "payment"
        const val BATCH = "batch"
        const val DATE = "date"
    }
}
