package app.avartan.notify

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.avartan.MainActivity
import app.avartan.R
import app.avartan.data.Role

/** Press and hold the app icon: record a payment for a teacher, show the pass for a student. */
object Shortcuts {
    fun set(context: Context, role: Role) {
        val (dest, label) = when (role) {
            Role.Teacher -> "record" to R.string.record_payment
            Role.Student -> "pass" to R.string.show_pass
        }
        val s = ShortcutInfoCompat.Builder(context, dest)
            .setShortLabel(context.getString(label))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(Intent(context, MainActivity::class.java).setAction("open.$dest").putExtra(MainActivity.DEST, dest))
            .build()
        // The launcher may refuse when it's asked too often; the shortcut from last time is still fine.
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, listOf(s)) }
    }
}
