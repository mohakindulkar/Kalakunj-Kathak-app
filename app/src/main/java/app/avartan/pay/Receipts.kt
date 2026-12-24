package app.avartan.pay

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.avartan.R
import app.avartan.data.Account
import app.avartan.data.Institute
import app.avartan.data.Payment
import app.avartan.data.Student
import app.avartan.ui.label
import app.avartan.ui.money
import app.avartan.ui.monthList
import app.avartan.ui.mediumDate
import java.io.File
import java.time.YearMonth
import kotlin.math.cos
import kotlin.math.sin

/** Draws one receipt as an A5 page: what was paid, by whom, for which months. */
object Receipts {
    private const val W = 420
    private const val H = 595

    fun share(context: Context, institute: Institute, student: Student, payment: Payment, account: Account) {
        val file = write(context, institute, student, payment, account.coverage[payment.id].orEmpty())
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.receipt_share_text, money(payment.amount), institute.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.receipt_share)))
    }

    fun view(context: Context, institute: Institute, student: Student, payment: Payment, account: Account): Boolean {
        val file = write(context, institute, student, payment, account.coverage[payment.id].orEmpty())
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { context.startActivity(view) }.isSuccess
    }

    fun write(context: Context, institute: Institute, student: Student, payment: Payment, months: List<YearMonth>): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
        draw(context, page.canvas, institute, student, payment, months)
        doc.finishPage(page)
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val name = student.name.filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '-').ifEmpty { "student" }
        val file = File(dir, "Receipt-${payment.receipt ?: 0}-$name.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun draw(context: Context, c: Canvas, institute: Institute, student: Student, payment: Payment, months: List<YearMonth>) {
        val face = ResourcesCompat.getFont(context, R.font.anek) ?: Typeface.DEFAULT
        fun ink(size: Float, color: Int, weight: Int = 500) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = size
            this.color = color
            fontVariationSettings = "'wght' $weight, 'wdth' 100"
        }
        val peacock = 0xFF00574C.toInt()
        val dark = 0xFF17211F.toInt()
        val grey = 0xFF56635F.toInt()
        val left = 36f
        val right = W - 36f

        c.drawColor(0xFFFFFFFF.toInt())
        c.drawRect(0f, 0f, W.toFloat(), 132f, Paint().apply { color = peacock })
        // Sixteen beads, one full cycle, filled as far as the year this payment belongs to has run.
        val bead = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 16) {
            val a = Math.toRadians(i * 22.5 - 90)
            bead.color = if (i < (months.lastOrNull()?.monthValue ?: 12) * 16 / 12) 0xFFFFB94F.toInt() else 0x55FFFFFF
            c.drawCircle(right - 34 + 30 * cos(a).toFloat(), 66 + 30 * sin(a).toFloat(), 3.6f, bead)
        }
        fit(c, institute.name, left, 58f, right - left - 90, ink(22f, 0xFFFFFFFF.toInt(), 700))
        fit(c, institute.teacher, left, 80f, right - left - 90, ink(12f, 0xFFD8F2EC.toInt()))
        if (institute.phone.isNotBlank()) c.drawText(institute.phone, left, 97f, ink(12f, 0xFFD8F2EC.toInt()))

        c.drawText(context.getString(R.string.receipt_title), left, 172f, ink(13f, grey))
        c.drawText(money(payment.amount), left, 214f, ink(40f, dark, 750))

        var y = 254f
        fun row(name: String, value: String) {
            c.drawText(name, left, y, ink(12f, grey))
            fit(c, value, 156f, y, right - 156f, ink(13f, dark, 600))
            y += 12f
            c.drawLine(left, y, right, y, Paint().apply { color = 0xFFDDE5E2.toInt(); strokeWidth = 0.8f })
            y += 21f
        }
        row(context.getString(R.string.receipt_no), payment.receipt?.toString() ?: context.getString(R.string.receipt_soon))
        row(context.getString(R.string.receipt_date), mediumDate(payment.date))
        row(context.getString(R.string.receipt_from), "${student.name} (${student.code})")
        row(context.getString(R.string.receipt_for), monthList(months).ifEmpty { "–" })
        row(context.getString(R.string.receipt_mode), context.getString(payment.mode.label))
        if (payment.reference.isNotBlank()) row(context.getString(R.string.receipt_ref), payment.reference)
        if (payment.reference.startsWith("TEST")) {
            c.drawText(context.getString(R.string.receipt_test), left, y + 10, ink(12f, 0xFFBA1A1A.toInt(), 700))
        }
        c.drawText(context.getString(R.string.receipt_footer), left, H - 36f, ink(10f, grey))
    }

    /** Shrinks long names instead of letting them run off the page. */
    private fun fit(c: Canvas, text: String, x: Float, y: Float, width: Float, paint: Paint) {
        val w = paint.measureText(text)
        if (w > width) paint.textSize *= (width / w)
        c.drawText(text, x, y, paint)
    }
}
