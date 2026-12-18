package com.androidwalesir.accuratemoneytracker.export

import java.io.Writer

/** RFC 4180 CSV: fields with commas, quotes or line breaks are quoted, quotes are doubled. */
object Csv {
    fun escape(field: String?): String {
        val f = field.orEmpty()
        // A leading = + - @ would make spreadsheets treat the cell as a formula; prefix with a quote.
        val safe = if (f.isNotEmpty() && f[0] in "=+-@" && f.toBigDecimalOrNull() == null) "'$f" else f
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun line(fields: List<String?>): String = fields.joinToString(",") { escape(it) }

    fun write(out: Writer, header: List<String>, rows: Sequence<List<String?>>) {
        // BOM so Excel opens UTF-8 (e.g. ₹, €) correctly.
        out.write("\uFEFF")
        out.write(line(header)); out.write("\r\n")
        rows.forEach { out.write(line(it)); out.write("\r\n") }
        out.flush()
    }
}
