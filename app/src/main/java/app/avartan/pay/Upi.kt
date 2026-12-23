package app.avartan.pay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import java.util.Locale

data class UpiApp(val packageName: String, val label: String, val icon: Drawable?)

data class UpiRequest(val vpa: String, val payee: String, val amount: Int, val note: String, val app: String?) {
    /** The standard UPI link every payments app in India opens, already filled in. */
    fun uri(): Uri = Uri.parse(link())

    fun link(): String = buildString {
        append("upi://pay?pa=").append(Uri.encode(vpa, "@."))
        append("&pn=").append(Uri.encode(payee))
        append("&am=").append(String.format(Locale.ROOT, "%d.00", amount))
        append("&cu=INR&tn=").append(Uri.encode(note.take(50)))
    }
}

enum class UpiStatus { Success, Pending, Failed, Unknown }
data class UpiResult(val status: UpiStatus, val reference: String)

object Upi {
    private val VPA = Regex("^[a-zA-Z0-9.\\-_]{2,256}@[a-zA-Z][a-zA-Z0-9]{1,64}$")
    fun isValid(vpa: String) = VPA.matches(vpa.trim())

    fun apps(context: Context): List<UpiApp> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")), PackageManager.MATCH_DEFAULT_ONLY)
            .distinctBy { it.activityInfo.packageName }
            .map { UpiApp(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * UPI apps hand back a line like `txnId=…&Status=SUCCESS&ApprovalRefNo=…`. It is a hint, not
     * proof: some apps return nothing at all. That's why the teacher still confirms.
     */
    fun parse(response: String?): UpiResult {
        if (response.isNullOrBlank()) return UpiResult(UpiStatus.Unknown, "")
        val map = response.split('&').mapNotNull {
            val (k, v) = it.split('=', limit = 2).takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            k.trim().lowercase() to v.trim()
        }.toMap()
        val ref = listOf("approvalrefno", "txnid", "txnref").firstNotNullOfOrNull { k ->
            map[k]?.takeIf { it.isNotEmpty() && !it.equals("null", true) && !it.equals("undefined", true) }
        }.orEmpty()
        val status = when (map["status"]?.lowercase()) {
            "success" -> UpiStatus.Success
            "submitted", "pending" -> UpiStatus.Pending
            "failure", "failed" -> UpiStatus.Failed
            else -> UpiStatus.Unknown
        }
        return UpiResult(status, ref)
    }

    object Contract : ActivityResultContract<UpiRequest, UpiResult>() {
        override fun createIntent(context: Context, input: UpiRequest): Intent =
            Intent(Intent.ACTION_VIEW, input.uri()).apply { input.app?.let(::setPackage) }

        override fun parseResult(resultCode: Int, intent: Intent?): UpiResult =
            if (resultCode == Activity.RESULT_CANCELED && intent == null) UpiResult(UpiStatus.Unknown, "")
            else parse(intent?.getStringExtra("response"))
    }
}
