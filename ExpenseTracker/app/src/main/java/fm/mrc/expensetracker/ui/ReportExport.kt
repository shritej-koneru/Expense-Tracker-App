package fm.mrc.expensetracker.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import fm.mrc.expensetracker.domain.ReportStats
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.reportCsv
import fm.mrc.expensetracker.domain.reportText
import fm.mrc.expensetracker.domain.reportTitle
import java.io.File

// Reports are small, so they are drawn and written on the calling thread.

private fun reportFile(context: Context, name: String): File =
    File(context.cacheDir, "reports").apply { mkdirs() }.resolve(name)

private fun share(context: Context, file: File, mime: String, title: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share report"))
}

fun shareReportText(context: Context, stats: ReportStats, hideAmounts: Boolean) {
    val title = reportTitle(stats.kind, stats.start)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, reportText(stats, hideAmounts))
    context.startActivity(Intent.createChooser(send, "Share report"))
}

fun shareReportCsv(context: Context, stats: ReportStats) {
    val file = reportFile(context, "report-${stats.start}.csv")
    file.writeText(reportCsv(stats))
    share(context, file, "text/csv", reportTitle(stats.kind, stats.start))
}

/** A picture of the headline numbers. With [hideAmounts] it shows percentages and counts only. */
fun shareReportImage(context: Context, stats: ReportStats, hideAmounts: Boolean) {
    val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.parseColor("#0B6E4F"))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    fun text(value: String, x: Float, y: Float, size: Float, bold: Boolean = false, alpha: Int = 255) {
        paint.textSize = size
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.alpha = alpha
        canvas.drawText(value, x, y, paint)
    }

    text("YOUR MONEY  -  YOUR STORY", 72f, 130f, 34f, alpha = 200)
    text(reportTitle(stats.kind, stats.start), 72f, 240f, 96f, bold = true)
    val rate = stats.savingsRate
    text(
        when {
            rate == null -> "No income recorded"
            hideAmounts -> "I kept %.0f%% of my income".format(rate)
            else -> "I kept ${formatMoney(stats.retained)} of my income"
        },
        72f, 330f, 44f
    )
    val rows = buildList {
        if (!hideAmounts) {
            add("Total income" to formatMoney(stats.income))
            add("Total expenses" to formatMoney(stats.expenses))
        }
        rate?.let { add("Savings rate" to "%.1f%%".format(it)) }
        add("Transactions" to stats.transactionCount.toString())
        add("Days without recorded spending" to stats.noSpendDays.toString())
        stats.topCategories.firstOrNull()?.let { add("Top category" to "${it.category}  %.0f%%".format(it.percent)) }
        stats.expenseChangePercent?.let {
            add((if (it <= 0) "Spending down" else "Spending up") to "%.0f%%".format(kotlin.math.abs(it)))
        }
    }
    rows.take(6).forEachIndexed { index, (label, value) ->
        val y = 470f + index * 140f
        text(label, 72f, y, 34f, alpha = 200)
        text(value, 72f, y + 62f, 62f, bold = true)
    }
    text("Expense Tracker", 72f, 1290f, 32f, alpha = 160)

    val file = reportFile(context, "report-${stats.start}.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    share(context, file, "image/png", reportTitle(stats.kind, stats.start))
}

/** A plain A4 text report. */
fun shareReportPdf(context: Context, stats: ReportStats, hideAmounts: Boolean) {
    val document = PdfDocument()
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = Color.BLACK }
    val heading = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    var y = 60f
    reportText(stats, hideAmounts).lines().forEachIndexed { index, line ->
        if (y > 790f) {
            document.finishPage(page)
            page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
            y = 60f
        }
        if (index == 0) {
            page.canvas.drawText(line, 48f, y, heading)
            y += 12f
        } else {
            page.canvas.drawText(line, 48f, y, body)
        }
        y += 20f
    }
    document.finishPage(page)
    val file = reportFile(context, "report-${stats.start}.pdf")
    file.outputStream().use { document.writeTo(it) }
    document.close()
    share(context, file, "application/pdf", reportTitle(stats.kind, stats.start))
}
