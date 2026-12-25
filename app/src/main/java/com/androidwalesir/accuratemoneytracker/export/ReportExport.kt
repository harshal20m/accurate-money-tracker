package com.androidwalesir.accuratemoneytracker.export

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What a report shows; built by the Reports screen, written here as CSV or PDF. */
/** "Spending is up 12% on the previous period", or on its same days while the period isn't over. Takes the percentage without its sign. */
fun InsightsCalculator.Change.sentence(): Int {
    val up = (percent ?: 0) >= 0
    return if (soFar) { if (up) R.string.ai_summary_days_up else R.string.ai_summary_days_down } else if (up) R.string.ai_summary_up else R.string.ai_summary_down
}

data class ReportData(
    val title: String,
    val range: DateRange,
    val base: CurrencyCode,
    val expenseMinor: Long,
    val incomeMinor: Long,
    val change: InsightsCalculator.Change?,
    val unconverted: Int,
    /** Display label → amount in base. */
    val topCategories: List<Pair<String, Long>>,
    val topMerchants: List<Pair<String, Long>>,
    val rows: List<TransactionRow>,
    val tags: Map<Long, String>,
    /** Display name for a row's category (localised default names). */
    val categoryLabel: Map<Long, String>,
)

object ReportExport {

    /** One row per transaction, machine-friendly: ISO dates and plain decimal amounts. */
    suspend fun writeCsv(context: Context, uri: Uri, r: ReportData) = withContext(Dispatchers.IO) {
        val res = context.resources
        val header = listOf(
            R.string.csv_date, R.string.csv_type, R.string.csv_amount, R.string.csv_currency, R.string.csv_base_amount,
            R.string.csv_account, R.string.csv_to_account, R.string.csv_category, R.string.csv_merchant, R.string.csv_note,
            R.string.csv_payment_mode, R.string.csv_tags,
        ).map(res::getString)
        val rows = r.rows.asSequence().map { row ->
            val t = row.tx
            listOf(
                DayKey.toDate(t.localDate).toString(),
                t.type.name,
                Money(t.amountMinor, CurrencyCode(t.currency)).toMajor().toPlainString(),
                t.currency,
                t.baseAmountMinor?.let { Money(it, r.base).toMajor().toPlainString() },
                row.accountName,
                row.toAccountName,
                t.categoryId?.let { r.categoryLabel[it] ?: row.categoryName },
                t.merchant,
                t.note,
                t.paymentMode,
                r.tags[t.id],
            )
        }
        val out = context.contentResolver.openOutputStream(uri) ?: error("Cannot open $uri")
        OutputStreamWriter(out, Charsets.UTF_8).use { Csv.write(it, header, rows) }
    }

    /** A4 summary page(s) followed by the transaction list. Drawn with [PdfDocument], no library. */
    suspend fun writePdf(context: Context, uri: Uri, r: ReportData, locale: Locale) = withContext(Dispatchers.IO) {
        val res = context.resources
        val f = MoneyFormatter(locale)
        val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        val doc = PdfDocument()
        val w = 595
        val h = 842
        val margin = 40f
        // Without subpixel and linear text the width of every letter is rounded to whole points, and words stick together.
        fun font(size: Float, face: Typeface = Typeface.DEFAULT) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size; typeface = face; hinting = Paint.HINTING_OFF
        }
        val title = font(20f, Typeface.DEFAULT_BOLD)
        val head = font(13f, Typeface.DEFAULT_BOLD)
        val body = font(10.5f)
        val muted = Paint(body).apply { color = 0xFF666666.toInt() }
        val rule = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 0.8f }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let(doc::finishPage)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
            y = margin
            page!!.canvas.drawText("$pageNo", w - margin, h - 20f, muted.apply { textAlign = Paint.Align.RIGHT })
            muted.textAlign = Paint.Align.LEFT
        }
        fun ensure(space: Float) { if (y + space > h - margin) newPage() }
        fun text(s: String, x: Float, p: Paint, right: Boolean = false) {
            p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            page!!.canvas.drawText(s, x, y, p)
            p.textAlign = Paint.Align.LEFT
        }
        fun clip(s: String, p: Paint, width: Float): String {
            if (p.measureText(s) <= width) return s
            var end = s.length
            while (end > 0 && p.measureText(s, 0, end) + p.measureText("…") > width) end--
            return s.substring(0, end) + "…"
        }
        fun money(m: Long) = f.format(Money(m, r.base))

        newPage()
        y += 10f
        text(r.title, margin, title); y += 20f
        text(df.format(r.range.start) + " – " + df.format(r.range.endInclusive), margin, muted); y += 28f

        listOf(
            res.getString(R.string.cal_spent) to money(r.expenseMinor),
            res.getString(R.string.cal_income) to money(r.incomeMinor),
            res.getString(R.string.cal_net) to money(r.incomeMinor - r.expenseMinor),
        ).forEach { (label, v) -> text(label, margin, body); text(v, w - margin, body, right = true); y += 16f }
        r.change?.percent?.let { text(res.getString(r.change.sentence(), kotlin.math.abs(it)), margin, muted); y += 16f }
        if (r.unconverted > 0) {
            text(res.getQuantityString(R.plurals.cal_unconverted_note_plural, r.unconverted, r.unconverted), margin, muted); y += 16f
        }

        fun ranking(heading: String, items: List<Pair<String, Long>>) {
            if (items.isEmpty()) return
            y += 14f; ensure(40f)
            text(heading, margin, head); y += 18f
            items.forEach { (label, v) ->
                ensure(16f)
                val pct = if (r.expenseMinor > 0) " (${InsightsCalculator.share(v, r.expenseMinor)})" else ""
                text(clip(label, body, 330f), margin, body)
                text(money(v) + pct, w - margin, body, right = true)
                y += 15f
            }
        }
        ranking(res.getString(R.string.insights_by_category), r.topCategories)
        ranking(res.getString(R.string.insights_top_merchants), r.topMerchants)

        // Transaction list.
        y += 14f; ensure(60f)
        text(res.getString(R.string.report_transactions), margin, head); y += 18f
        val cols = floatArrayOf(margin, margin + 70f, margin + 250f, margin + 360f)
        fun tableHeader() {
            text(res.getString(R.string.csv_date), cols[0], muted)
            text(res.getString(R.string.csv_category), cols[1], muted)
            text(res.getString(R.string.csv_account), cols[2], muted)
            text(res.getString(R.string.csv_amount), w - margin, muted, right = true)
            y += 6f; page!!.canvas.drawLine(margin, y, w - margin, y, rule); y += 12f
        }
        tableHeader()
        val shortDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
        for (row in r.rows) {
            if (y + 14f > h - margin) { newPage(); tableHeader() }
            val t = row.tx
            val what = when (t.type) {
                TransactionType.TRANSFER -> "→ ${row.toAccountName.orEmpty()}"
                else -> listOfNotNull(t.categoryId?.let { r.categoryLabel[it] ?: row.categoryName }, t.merchant ?: t.note).joinToString(" · ")
            }
            val sign = when (t.type) { TransactionType.EXPENSE -> "−"; TransactionType.INCOME -> "+"; else -> "" }
            text(shortDate.format(DayKey.toDate(t.localDate)), cols[0], body)
            text(clip(what, body, 175f), cols[1], body)
            text(clip(row.accountName, body, 105f), cols[2], body)
            text(sign + f.format(Money(t.amountMinor, CurrencyCode(t.currency))), w - margin, body, right = true)
            y += 14f
        }
        if (r.rows.isEmpty()) { text(res.getString(R.string.insights_no_data), margin, muted); y += 14f }

        page?.let(doc::finishPage)
        try {
            val out = context.contentResolver.openOutputStream(uri) ?: error("Cannot open $uri")
            out.use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }
}
