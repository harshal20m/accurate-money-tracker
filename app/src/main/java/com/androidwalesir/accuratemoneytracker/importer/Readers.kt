package com.androidwalesir.accuratemoneytracker.importer

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** RFC 4180 CSV with the delimiter detected (comma, semicolon, tab or pipe) and a BOM skipped. */
object CsvReader {
    fun read(text: String): RawTable {
        val t = text.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(t)
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < t.length) {
            val c = t[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < t.length && t[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else cell.append(c)
            } else when (c) {
                '"' -> if (cell.isBlank()) { cell.clear(); quoted = true } else cell.append(c)
                delimiter -> { row += cell.toString(); cell.clear() }
                '\r' -> {}
                '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return RawTable(rows.map { r -> r.map { it.trim() } })
    }

    /** The candidate that splits the first lines most consistently into more than one column. */
    private fun detectDelimiter(text: String): Char {
        val lines = text.lineSequence().filter { it.isNotBlank() }.take(30).toList()
        return listOf(',', ';', '\t', '|').maxByOrNull { d ->
            val counts = lines.map { l -> l.count { it == d } }
            val common = counts.groupingBy { it }.eachCount().maxByOrNull { it.value }
            if (common == null || common.key == 0) 0 else common.key * 10 + common.value
        } ?: ','
    }
}

/**
 * XLSX without Apache POI: it's a zip of XML. Reads the first worksheet with shared and inline strings.
 * Dates stay as Excel serial numbers; [DateParsing] reads those.
 */
object XlsxReader {
    private const val MAX_ENTRY = 30 * 1024 * 1024

    fun read(input: InputStream): RawTable {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val n = e.name
                if (n == "xl/sharedStrings.xml" || n == "xl/workbook.xml" || n == "xl/_rels/workbook.xml.rels" || n.startsWith("xl/worksheets/sheet")) {
                    entries[n] = readCapped(zip)
                }
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let(::sharedStrings).orEmpty()
        val sheet = firstSheetPath(entries) ?: throw IllegalArgumentException("No worksheet")
        return sheet(entries[sheet] ?: throw IllegalArgumentException("No worksheet"), shared)
    }

    private fun readCapped(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= MAX_ENTRY) { "Sheet too large" }
        }
        return out.toByteArray()
    }

    private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(ByteArrayInputStream(bytes), null)
    }

    private fun sharedStrings(bytes: ByteArray): List<String> {
        val p = parser(bytes)
        val out = mutableListOf<String>()
        var current: StringBuilder? = null
        var inT = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "si" -> current = StringBuilder()
                    "t" -> inT = true
                }
                XmlPullParser.TEXT -> if (inT) current?.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "t" -> inT = false
                    "si" -> { out += current?.toString().orEmpty(); current = null }
                }
            }
        }
        return out
    }

    /** The first sheet in workbook order, through the relationships file; else sheet1.xml. */
    private fun firstSheetPath(entries: Map<String, ByteArray>): String? {
        runCatching {
            val wb = parser(entries.getValue("xl/workbook.xml"))
            var rid: String? = null
            while (wb.next() != XmlPullParser.END_DOCUMENT && rid == null) {
                if (wb.eventType == XmlPullParser.START_TAG && wb.name == "sheet") {
                    rid = (0 until wb.attributeCount).firstOrNull { wb.getAttributeName(it).endsWith("id") && wb.getAttributeName(it).contains(':') }?.let(wb::getAttributeValue)
                }
            }
            val rels = parser(entries.getValue("xl/_rels/workbook.xml.rels"))
            while (rels.next() != XmlPullParser.END_DOCUMENT) {
                if (rels.eventType == XmlPullParser.START_TAG && rels.name == "Relationship" && rels.getAttributeValue(null, "Id") == rid) {
                    val target = rels.getAttributeValue(null, "Target").removePrefix("/xl/").removePrefix("/")
                    val path = if (target.startsWith("xl/")) target else "xl/$target"
                    if (path in entries) return path
                }
            }
        }
        return entries.keys.filter { it.startsWith("xl/worksheets/sheet") }.minByOrNull { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }

    private fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (!ch.isLetter()) break; n = n * 26 + (ch.uppercaseChar() - 'A' + 1) }
        return n - 1
    }

    private fun sheet(bytes: ByteArray, shared: List<String>): RawTable {
        val p = parser(bytes)
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        var rowIndex = -1
        var col = 0
        var type: String? = null
        var value = StringBuilder()
        var inValue = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> rowIndex = p.getAttributeValue(null, "r")?.toIntOrNull()?.minus(1) ?: (rowIndex + 1)
                    "c" -> {
                        col = p.getAttributeValue(null, "r")?.let(::columnIndex) ?: (rows[rowIndex]?.keys?.maxOrNull()?.plus(1) ?: 0)
                        type = p.getAttributeValue(null, "t")
                        value = StringBuilder()
                    }
                    "v", "t" -> inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) value.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = value.toString()
                        val text = when (type) {
                            "s" -> raw.trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                            "b" -> if (raw == "1") "TRUE" else "FALSE"
                            else -> raw
                        }
                        if (text.isNotEmpty()) rows.getOrPut(rowIndex) { mutableMapOf() }[col] = numberText(text, type)
                    }
                }
            }
        }
        val width = rows.values.maxOfOrNull { (it.keys.maxOrNull() ?: -1) + 1 } ?: 0
        val last = rows.keys.maxOrNull() ?: -1
        return RawTable((0..last).map { r -> val m = rows[r]; (0 until width).map { m?.get(it).orEmpty().trim() } })
    }

    /** Numbers come back as "1234.5" or "1.2345E3": write them plainly. */
    private fun numberText(text: String, type: String?): String {
        if (type != null && type != "n") return text
        val d = text.toBigDecimalOrNull() ?: return text
        return d.stripTrailingZeros().toPlainString()
    }
}
