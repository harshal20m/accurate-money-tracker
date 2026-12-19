package com.androidwalesir.accuratemoneytracker.importer

import com.androidwalesir.accuratemoneytracker.data.db.entity.ReconciliationResult
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/*
 * Statement import, the pure part (no Android): read a table, find its header, map columns, turn rows
 * into signed amounts with dates, and check the balances. Unit-tested with the fixtures in
 * src/test/resources/statements.
 */

/** A sheet of text cells, as read from CSV/XLSX (or built from PDF lines). */
data class RawTable(val rows: List<List<String>>) {
    fun cell(r: Int, c: Int?): String = if (c == null) "" else rows.getOrNull(r)?.getOrNull(c)?.trim().orEmpty()
}

/** What a column holds. */
enum class ColumnRole { DATE, DESCRIPTION, DEBIT, CREDIT, AMOUNT, BALANCE, TYPE, IGNORE }

/** How amounts in a single AMOUNT column are signed. */
enum class AmountSign {
    /** Negative = money out (most banks). */
    NEGATIVE_IS_DEBIT,
    /** Positive = money out (card statements such as Amex). */
    POSITIVE_IS_DEBIT,
}

/** Columns resolved to indices for one file. */
@Serializable
data class ColumnMapping(
    val headerRow: Int,
    val date: Int,
    val description: Int,
    val debit: Int? = null,
    val credit: Int? = null,
    val amount: Int? = null,
    val balance: Int? = null,
    /** A DR/CR (debit/credit) indicator column that gives the sign of [amount]. */
    val type: Int? = null,
    val sign: AmountSign = AmountSign.NEGATIVE_IS_DEBIT,
    /** A java.time pattern, or [DateParsing.EXCEL] for spreadsheet serial numbers. Null = detect. */
    val dateFormat: String? = null,
    val decimalComma: Boolean = false,
) {
    /** Enough to read rows: a date, a description, and either debit/credit or an amount. */
    val isUsable: Boolean get() = date >= 0 && description >= 0 && (amount != null || debit != null || credit != null)

    fun roleOf(col: Int): ColumnRole = when (col) {
        date -> ColumnRole.DATE
        description -> ColumnRole.DESCRIPTION
        debit -> ColumnRole.DEBIT
        credit -> ColumnRole.CREDIT
        amount -> ColumnRole.AMOUNT
        balance -> ColumnRole.BALANCE
        type -> ColumnRole.TYPE
        else -> ColumnRole.IGNORE
    }

    fun withRole(col: Int, role: ColumnRole): ColumnMapping {
        // A column has one role, and each role one column.
        var m = copy(
            debit = debit.takeIf { it != col }, credit = credit.takeIf { it != col }, amount = amount.takeIf { it != col },
            balance = balance.takeIf { it != col }, type = type.takeIf { it != col },
            date = if (date == col) -1 else date, description = if (description == col) -1 else description,
        )
        m = when (role) {
            ColumnRole.DATE -> m.copy(date = col, dateFormat = null)
            ColumnRole.DESCRIPTION -> m.copy(description = col)
            ColumnRole.DEBIT -> m.copy(debit = col, amount = null)
            ColumnRole.CREDIT -> m.copy(credit = col, amount = null)
            ColumnRole.AMOUNT -> m.copy(amount = col, debit = null, credit = null)
            ColumnRole.BALANCE -> m.copy(balance = col)
            ColumnRole.TYPE -> m.copy(type = col)
            ColumnRole.IGNORE -> m
        }
        return m
    }
}

/**
 * A known statement layout. Built-in ones are asset JSON (assets/templates); the user's saved mappings
 * use the same shape, so adding a bank is a data change. Columns are named by header text, so a
 * template keeps working when the bank adds or reorders columns.
 */
@Serializable
data class StatementTemplate(
    val id: String,
    val name: String,
    val bank: String? = null,
    val country: String? = null,
    /** Header cells that must all be present (normalised, see [Headers.norm]). */
    val headerKeywords: List<String>,
    val date: List<String>,
    val description: List<String>,
    val debit: List<String> = emptyList(),
    val credit: List<String> = emptyList(),
    val amount: List<String> = emptyList(),
    val balance: List<String> = emptyList(),
    val type: List<String> = emptyList(),
    val sign: AmountSign = AmountSign.NEGATIVE_IS_DEBIT,
    val dateFormats: List<String> = emptyList(),
    val decimalComma: Boolean = false,
) {
    /** The mapping for [table], or null when its header isn't this layout. */
    fun resolve(table: RawTable): ColumnMapping? {
        val headerRow = Headers.findRow(table) { cells -> headerKeywords.all { k -> cells.any { it == Headers.norm(k) } } } ?: return null
        val cells = table.rows[headerRow].map(Headers::norm)
        fun col(names: List<String>): Int? = names.firstNotNullOfOrNull { n -> cells.indexOf(Headers.norm(n)).takeIf { it >= 0 } }
        val date = col(date) ?: return null
        val description = col(description) ?: return null
        val firstValues = (headerRow + 1 until minOf(table.rows.size, headerRow + 40)).map { table.cell(it, date) }
        // The template's own formats only, so its day/month order wins over the region's.
        val format = DateParsing.detectAmong(firstValues, dateFormats)
        return ColumnMapping(
            headerRow = headerRow, date = date, description = description,
            debit = col(debit), credit = col(credit), amount = col(amount), balance = col(balance), type = col(type),
            sign = sign, dateFormat = format, decimalComma = decimalComma,
        ).takeIf { it.isUsable }
    }

    companion object {
        /** A saved mapping as a template, named by the header cells of [table]. */
        fun fromMapping(id: String, name: String, table: RawTable, m: ColumnMapping): StatementTemplate {
            val header = table.rows[m.headerRow]
            fun names(i: Int?) = listOfNotNull(i?.let { header.getOrNull(it) }?.takeIf { it.isNotBlank() })
            return StatementTemplate(
                id = id, name = name,
                headerKeywords = listOfNotNull(m.date, m.description, m.debit, m.credit, m.amount, m.balance).mapNotNull { header.getOrNull(it)?.takeIf(String::isNotBlank) },
                date = names(m.date), description = names(m.description), debit = names(m.debit), credit = names(m.credit),
                amount = names(m.amount), balance = names(m.balance), type = names(m.type), sign = m.sign,
                dateFormats = listOfNotNull(m.dateFormat), decimalComma = m.decimalComma,
            )
        }
    }
}

/** Header detection and the rules-based column guess (the AI engine can improve on it). */
object Headers {
    fun norm(s: String): String = s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private val synonyms: Map<ColumnRole, List<String>> = mapOf(
        ColumnRole.DATE to listOf(
            "date", "txn date", "transaction date", "tran date", "posting date", "post date", "booking date", "trans date",
            "completed date", "started date", "value date", "value dt", "buchungstag", "datum", "fecha", "data", "date operation",
        ),
        ColumnRole.DESCRIPTION to listOf(
            "description", "narration", "particulars", "transaction remarks", "remarks", "details", "transaction details",
            "name", "payee", "merchant", "memo", "reference", "verwendungszweck", "buchungstext", "concepto", "descripcion",
            "descrição", "descricao", "libelle", "libellé", "transaction description",
        ),
        ColumnRole.DEBIT to listOf(
            "debit", "debits", "withdrawal", "withdrawals", "withdrawal amt", "withdrawal amount", "withdrawal amount inr",
            "debit amount", "money out", "paid out", "dr", "debit amt", "out", "spent", "soll", "cargo", "débito", "debito",
        ),
        ColumnRole.CREDIT to listOf(
            "credit", "credits", "deposit", "deposits", "deposit amt", "deposit amount", "deposit amount inr", "credit amount",
            "money in", "paid in", "cr", "credit amt", "in", "received", "haben", "abono", "crédito", "credito",
        ),
        ColumnRole.AMOUNT to listOf(
            "amount", "transaction amount", "value", "betrag", "importe", "valor", "montant", "amount inr", "amount usd", "amt",
        ),
        ColumnRole.BALANCE to listOf(
            "balance", "closing balance", "running balance", "available balance", "balance inr", "saldo", "solde", "kontostand",
        ),
        ColumnRole.TYPE to listOf("dr cr", "cr dr", "debit credit", "dr/cr", "transaction type", "type"),
    )

    /** The role a header cell names, if any. */
    fun roleOf(header: String): ColumnRole? {
        val h = norm(header)
        if (h.isEmpty()) return null
        // Exact names first, then a cell that starts with one ("withdrawal amt (inr)").
        synonyms.entries.firstOrNull { (_, names) -> h in names.map(::norm) }?.let { return it.key }
        return synonyms.entries.firstOrNull { (_, names) -> names.any { n -> norm(n).length >= 5 && h.startsWith(norm(n)) } }?.key
    }

    /** The first row (of the first 60) for which [isHeader] holds. */
    fun findRow(table: RawTable, isHeader: (List<String>) -> Boolean): Int? =
        table.rows.take(60).indexOfFirst { row -> isHeader(row.map(::norm)) }.takeIf { it >= 0 }

    /** A row that names a date column and at least one money column. */
    fun findHeaderRow(table: RawTable): Int? = findRow(table) { cells ->
        val roles = cells.mapNotNull { roleOf(it) }.toSet()
        ColumnRole.DATE in roles && roles.any { it == ColumnRole.AMOUNT || it == ColumnRole.DEBIT || it == ColumnRole.CREDIT }
    }

    /** The rules engine's guess: header names, checked against the values below them. */
    fun guess(table: RawTable, preferDayFirst: Boolean): ColumnMapping? {
        val headerRow = findHeaderRow(table) ?: return null
        val header = table.rows[headerRow]
        var m = ColumnMapping(headerRow = headerRow, date = -1, description = -1)
        val dataRows = (headerRow + 1 until table.rows.size).take(30)
        header.forEachIndexed { i, h ->
            val role = roleOf(h) ?: return@forEachIndexed
            val already = when (role) {
                ColumnRole.DATE -> m.date >= 0
                ColumnRole.DESCRIPTION -> m.description >= 0
                ColumnRole.DEBIT -> m.debit != null
                ColumnRole.CREDIT -> m.credit != null
                ColumnRole.AMOUNT -> m.amount != null || m.debit != null
                ColumnRole.BALANCE -> m.balance != null
                ColumnRole.TYPE -> m.type != null
                ColumnRole.IGNORE -> true
            }
            if (already) return@forEachIndexed
            // A "Type"/"Details" column counts as a DR/CR indicator only if its values say so.
            if (role == ColumnRole.TYPE && dataRows.none { Amounts.directionWord(table.cell(it, i)) != null }) return@forEachIndexed
            m = m.withRole(i, role)
        }
        if (m.description < 0) {
            // The widest text column that isn't already used.
            val used = setOf(m.date, m.debit, m.credit, m.amount, m.balance, m.type)
            m = m.copy(description = header.indices.filter { it !in used }.maxByOrNull { c -> dataRows.sumOf { table.cell(it, c).length } } ?: -1)
        }
        if (m.amount != null && m.type == null) {
            // A DR/CR column next to the amount, unnamed.
            header.indices.firstOrNull { c -> c != m.date && dataRows.count { Amounts.directionWord(table.cell(it, c)) != null } >= dataRows.size / 2 && dataRows.isNotEmpty() }
                ?.let { m = m.copy(type = it) }
        }
        if (m.date < 0) return null
        val values = dataRows.map { table.cell(it, m.date) }
        m = m.copy(dateFormat = DateParsing.detect(values, preferDayFirst), decimalComma = Amounts.looksDecimalComma(dataRows.flatMap { r -> listOfNotNull(m.amount, m.debit, m.credit, m.balance).map { table.cell(r, it) } }))
        return m.takeIf { it.isUsable }
    }
}

object Amounts {
    /** "DR"/"CR" style markers, true = money out. */
    fun directionWord(s: String): Boolean? = when (s.trim().lowercase(Locale.ROOT).trimEnd('.')) {
        "dr", "debit", "d", "withdrawal", "db", "out" -> true
        "cr", "credit", "c", "deposit", "in" -> false
        else -> null
    }

    /** True when most amounts use a decimal comma (1.234,56). */
    fun looksDecimalComma(values: List<String>): Boolean {
        var comma = 0
        var dot = 0
        for (v in values) {
            val t = v.trim()
            when {
                Regex("""\d,\d{2}(\D*)$""").containsMatchIn(t) && !Regex("""\.\d{2}(\D*)$""").containsMatchIn(t) -> comma++
                Regex("""\.\d{1,2}(\D*)$""").containsMatchIn(t) -> dot++
            }
        }
        return comma > dot
    }

    /**
     * A money cell to a signed decimal: "1,234.56", "1.234,56", "(45.00)", "45.00-", "-45", "1,000.00 Dr",
     * "₹ 1,00,000", "$12.50 CR". Null when it holds no number (blank, "-", text).
     */
    fun parse(raw: String, decimalComma: Boolean = false): BigDecimal? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        var negative = false
        if (s.startsWith("(") && s.endsWith(")")) { negative = true; s = s.substring(1, s.length - 1) }
        Regex("""(?i)\s*\b(dr|cr)\.?$""").find(s)?.let { m ->
            if (m.groupValues[1].equals("dr", true)) negative = !negative
            s = s.substring(0, m.range.first)
        }
        s = s.replace(Regex("""[^\d.,+\-]"""), "")
        if (s.endsWith("-")) { negative = !negative; s = s.dropLast(1) }
        if (s.startsWith("-")) { negative = !negative; s = s.drop(1) } else if (s.startsWith("+")) s = s.drop(1)
        if (s.isEmpty() || s.none { it.isDigit() }) return null
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            lastComma >= 0 -> {
                val decimals = s.length - lastComma - 1
                if (decimalComma || (decimals in 1..2 && s.count { it == ',' } == 1)) s.replace(',', '.') else s.replace(",", "")
            }
            lastDot >= 0 && decimalComma -> s.replace(".", "")
            lastDot >= 0 && s.count { it == '.' } > 1 -> s.replace(".", "")
            else -> s
        }
        val value = normalized.toBigDecimalOrNull() ?: return null
        return if (negative) value.negate() else value
    }

    fun toMinor(v: BigDecimal, minorUnits: Int): Long = v.setScale(minorUnits, RoundingMode.HALF_EVEN).movePointRight(minorUnits).longValueExact()
}

object DateParsing {
    const val EXCEL = "excel"

    /** Candidate formats, most common first. Day-first and month-first variants are both listed. */
    private val dayFirst = listOf(
        "dd/MM/yyyy", "dd/MM/yy", "dd-MM-yyyy", "dd-MM-yy", "dd.MM.yyyy", "dd.MM.yy", "d/M/yyyy", "d/M/yy",
        "dd-MMM-yyyy", "dd-MMM-yy", "dd MMM yyyy", "d MMM yyyy", "dd MMM yy", "dd/MMM/yyyy", "dd MMMM yyyy", "d MMMM yyyy",
    )
    private val monthFirst = listOf("MM/dd/yyyy", "MM/dd/yy", "M/d/yyyy", "M/d/yy", "MM-dd-yyyy", "MMM dd, yyyy", "MMM d, yyyy", "MMMM d, yyyy")
    private val iso = listOf("yyyy-MM-dd", "yyyy/MM/dd", "yyyyMMdd", "yyyy.MM.dd")

    private val cache = HashMap<String, DateTimeFormatter?>()

    fun formatter(pattern: String): DateTimeFormatter? = if (pattern == EXCEL) null else synchronized(cache) {
        cache.getOrPut(pattern) {
            runCatching {
                // STRICT resolving needs "u" (proleptic year) instead of "y" (year of era).
                DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern.replace("yyyy", "uuuu").replace("yy", "uu"))
                    .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
            }.getOrNull()
        }
    }

    /** Drops a trailing time ("2026-12-01 10:15:30", "12/01/2026 10:15 AM"). */
    private fun dateOnly(v: String): String = v.trim().replace(Regex("""[T\s]+\d{1,2}:\d{2}(:\d{2}(\.\d+)?)?(\s?[AaPp][Mm])?(Z|[+-]\d{2}:?\d{2})?$"""), "").trim()

    fun parse(v: String, pattern: String?, fmt: DateTimeFormatter? = pattern?.let(::formatter)): LocalDate? {
        val s = dateOnly(v)
        if (s.isEmpty()) return null
        if (pattern == EXCEL) {
            val n = s.toDoubleOrNull() ?: return null
            if (n < 20_000 || n > 80_000) return null
            return LocalDate.of(1899, 12, 30).plusDays(n.toLong())
        }
        if (fmt == null) return null
        // "Sept" is not a java.time short month.
        val fixed = s.replace(Regex("(?i)\\bsept\\b"), "Sep")
        return runCatching { LocalDate.parse(fixed, fmt) }.getOrNull()?.takeIf { it.year in 1990..2100 }
    }

    /**
     * The format that reads every non-empty value in [values]. When both day-first and month-first fit
     * (all days ≤ 12), [preferDayFirst] decides (from the user's region).
     */
    fun detect(values: List<String>, preferDayFirst: Boolean): String? =
        detectAmong(values, iso + (if (preferDayFirst) dayFirst + monthFirst else monthFirst + dayFirst), excel = true)

    /** The first of [order] that reads the most values (at least 80%, so footer rows don't spoil it). */
    fun detectAmong(values: List<String>, order: List<String>, excel: Boolean = false): String? {
        val vs = values.map { it.trim() }.filter { it.isNotEmpty() && it.any(Char::isDigit) }.take(40)
        if (vs.isEmpty()) return null
        // Allow a few non-date rows (totals, footers) mixed in.
        val need = maxOf(1, (vs.size * 0.8).toInt())
        // The format that reads the most values; on a tie, the earlier (preferred) one.
        val best = order.map { p -> val f = formatter(p); p to vs.count { parse(it, p, f) != null } }.maxByOrNull { it.second }
        // (maxByOrNull keeps the first of equal counts, so ties go to the preferred order.)
        if (best != null && best.second >= need) return best.first
        if (excel && vs.count { parse(it, EXCEL) != null } >= need) return EXCEL
        return null
    }
}

/** One transaction line read from a statement. [amount] is signed: negative = money out. */
data class StatementRow(
    val index: Int,
    val date: LocalDate,
    val description: String,
    val amount: BigDecimal,
    val balance: BigDecimal? = null,
)

data class ParsedStatement(
    val rows: List<StatementRow>,
    /** Lines that looked like data but couldn't be read (bad date or amount). */
    val skipped: Int,
    /** "Opening balance"/"Closing balance" printed on the statement, when found. */
    val statedOpening: BigDecimal? = null,
    val statedClosing: BigDecimal? = null,
)

object StatementParser {
    fun parse(table: RawTable, m: ColumnMapping, preferDayFirst: Boolean): ParsedStatement {
        val format = m.dateFormat ?: DateParsing.detect((m.headerRow + 1 until table.rows.size).map { table.cell(it, m.date) }, preferDayFirst)
        val fmt = format?.let(DateParsing::formatter)
        val rows = mutableListOf<StatementRow>()
        var skipped = 0
        for (r in m.headerRow + 1 until table.rows.size) {
            val row = table.rows[r]
            if (row.all { it.isBlank() }) continue
            val dateText = table.cell(r, m.date)
            val description = table.cell(r, m.description).replace(Regex("\\s+"), " ")
            val date = DateParsing.parse(dateText, format, fmt)
            if (date == null) {
                // A wrapped description line belongs to the row above.
                if (dateText.isBlank() && description.isNotBlank() && rows.isNotEmpty() && amountOf(table, r, m) == null) {
                    val last = rows.removeAt(rows.lastIndex)
                    rows += last.copy(description = "${last.description} $description".trim())
                } else if (row.count { it.isNotBlank() } >= 2 && !isSummary(row)) skipped++
                continue
            }
            val amount = amountOf(table, r, m)
            if (amount == null || amount.signum() == 0) {
                if (!isSummary(row) && !description.contains("opening balance", true)) skipped++
                continue
            }
            rows += StatementRow(r, date, description, amount, m.balance?.let { Amounts.parse(table.cell(r, it), m.decimalComma) })
        }
        val (opening, closing) = statedBalances(table, m.decimalComma)
        return ParsedStatement(rows, skipped, opening, closing)
    }

    private fun amountOf(table: RawTable, r: Int, m: ColumnMapping): BigDecimal? {
        if (m.amount != null) {
            val v = Amounts.parse(table.cell(r, m.amount), m.decimalComma) ?: return null
            m.type?.let { t -> Amounts.directionWord(table.cell(r, t))?.let { out -> return if (out) v.abs().negate() else v.abs() } }
            return if (m.sign == AmountSign.POSITIVE_IS_DEBIT) v.negate() else v
        }
        val debit = m.debit?.let { Amounts.parse(table.cell(r, it), m.decimalComma) }?.abs()
        val credit = m.credit?.let { Amounts.parse(table.cell(r, it), m.decimalComma) }?.abs()
        return when {
            debit != null && debit.signum() != 0 -> debit.negate().let { if (credit != null) it + credit else it }
            credit != null -> credit
            else -> null
        }
    }

    private fun isSummary(row: List<String>): Boolean = row.any { c ->
        val n = Headers.norm(c)
        n.startsWith("total") || n.contains("opening balance") || n.contains("closing balance") || n.contains("statement summary") || n.startsWith("page ")
    }

    private val openingWords = Regex("""(?i)\b(opening|brought forward|b/f|previous|beginning|start(ing)?)\s+balance\b|\bbalance\s+(b/f|brought forward)\b|\bopening\s+bal\b""")
    private val closingWords = Regex("""(?i)\b(closing|ending|carried forward|c/f|new|final)\s+balance\b|\bbalance\s+(c/f|carried forward)\b|\bclosing\s+bal\b""")

    /** "Opening balance: 12,345.00" / "Closing Balance | 9,876.00" anywhere in the sheet. */
    fun statedBalances(table: RawTable, decimalComma: Boolean): Pair<BigDecimal?, BigDecimal?> {
        fun find(words: Regex): BigDecimal? {
            for (row in table.rows) for ((i, c) in row.withIndex()) {
                val hit = words.find(c) ?: continue
                // The number after the words in the same cell, else the next non-empty cell.
                val inCell = Amounts.parse(c.substring(hit.range.last + 1).trim(' ', ':', '-'), decimalComma)
                if (inCell != null) return inCell
                row.drop(i + 1).firstOrNull { it.isNotBlank() }?.let { Amounts.parse(it, decimalComma) }?.let { return it }
            }
            return null
        }
        return find(openingWords) to find(closingWords)
    }
}

/**
 * Lines of PDF text to rows: a line that starts with a date and ends with one to three amounts.
 * With a running balance, the change in balance gives each row's direction; otherwise "Dr"/"Cr" or a
 * minus sign does. Wrapped description lines are joined to the row above.
 */
object PdfLineParser {
    private val number = """\(?[-+]?[₹$€£¥]?\s?\d{1,3}(?:[,.\s]\d{2,3})*(?:[.,]\d{1,2})?\)?(?:\s?(?:[Cc][Rr]|[Dd][Rr])\.?)?-?"""
    private val tail = Regex("""((?:\s+$number){1,3})\s*$""")
    private val numberToken = Regex(number)
    private val leadingDate = Regex("""^\s*(\d{1,2}[/\-. ](?:\d{1,2}|[A-Za-z]{3,9})[/\-. ,]+\d{2,4}|\d{4}-\d{2}-\d{2}|[A-Za-z]{3}\s\d{1,2},?\s\d{4})\b""")

    fun parse(text: String, preferDayFirst: Boolean): ParsedStatement {
        val lines = text.lines().map { it.replace('\u00A0', ' ').trimEnd() }.filter { it.isNotBlank() }
        val dates = lines.mapNotNull { leadingDate.find(it)?.groupValues?.get(1) }
        val format = DateParsing.detect(dates, preferDayFirst) ?: return ParsedStatement(emptyList(), 0)
        val fmt = DateParsing.formatter(format)
        val decimalComma = Amounts.looksDecimalComma(lines.mapNotNull { tail.find(it)?.value })

        data class Raw(val date: LocalDate, var desc: String, val amounts: List<BigDecimal>, val markers: List<Boolean?>)
        val raws = mutableListOf<Raw>()
        var skipped = 0
        for (line in lines) {
            val d = leadingDate.find(line)
            val date = d?.let { DateParsing.parse(it.groupValues[1], format, fmt) }
            if (date == null) {
                // Continuation of the previous row's description (no numbers on it).
                if (raws.isNotEmpty() && tail.find(line) == null && line.length < 80) raws.last().desc += " " + line.trim()
                continue
            }
            val rest = line.substring(d.range.last + 1)
            val t = tail.find(rest)
            if (t == null) { skipped++; continue }
            val tokens = numberToken.findAll(t.value).map { it.value.trim() }.filter { tok -> tok.any(Char::isDigit) }.toList()
            // Value dates and reference numbers don't have decimals; amounts on statements do.
            val amounts = tokens.filter { Regex("""[.,]\d{2}\b""").containsMatchIn(it) }
            if (amounts.isEmpty()) { skipped++; continue }
            val desc = rest.substring(0, t.range.first).trim().replace(Regex("""^\d{1,2}[/\-. ]\w{2,9}[/\-. ]\d{2,4}\s+"""), "")
            raws += Raw(
                date, desc.replace(Regex("\\s+"), " "),
                amounts.mapNotNull { Amounts.parse(it, decimalComma) },
                amounts.map { a -> Regex("""(?i)(dr|cr)\.?-?$""").find(a)?.groupValues?.get(1)?.let { it.equals("dr", true) } ?: if (a.startsWith("-") || a.startsWith("(") || a.endsWith("-")) true else null },
            )
        }
        val hasBalance = raws.count { it.amounts.size >= 2 } >= raws.size / 2 && raws.isNotEmpty()
        val (stated, closing) = StatementParser.statedBalances(RawTable(lines.map { listOf(it) }), decimalComma)
        val rows = mutableListOf<StatementRow>()
        // Statements may list newest first: balance changes are computed in date order.
        val ordered = if (raws.size >= 2 && raws.first().date > raws.last().date) raws.reversed() else raws
        var prevBalance: BigDecimal? = stated
        for ((i, r) in ordered.withIndex()) {
            val balance = if (hasBalance && r.amounts.size >= 2) r.amounts.last() else null
            val value = r.amounts.first().abs()
            val out: Boolean? = when {
                r.markers.first() != null -> r.markers.first()
                balance != null && prevBalance != null -> balance < prevBalance
                r.amounts.size == 3 -> null
                else -> Regex("""(?i)\b(credit|deposit|salary|refund|interest|received|neft cr|imps cr|upi cr|by transfer)\b""").containsMatchIn(r.desc).let { !it }
            }
            if (out == null) { skipped++; prevBalance = balance ?: prevBalance; continue }
            rows += StatementRow(i, r.date, r.desc, if (out) value.negate() else value, balance)
            prevBalance = balance ?: prevBalance
        }
        return ParsedStatement(rows, skipped, stated, closing)
    }
}

data class Reconciliation(
    val result: ReconciliationResult,
    val opening: BigDecimal? = null,
    val closing: BigDecimal? = null,
    /** opening + credits − debits. */
    val computed: BigDecimal? = null,
)

/** Opening balance + credits − debits must equal the closing balance. */
object Reconciler {
    fun check(s: ParsedStatement): Reconciliation {
        if (s.rows.isEmpty()) return Reconciliation(ReconciliationResult.UNKNOWN)
        val rows = if (s.rows.size >= 2 && s.rows.first().date > s.rows.last().date) s.rows.reversed() else s.rows
        val sum = rows.fold(BigDecimal.ZERO) { a, r -> a + r.amount }
        val withBalance = rows.filter { it.balance != null }
        val opening = s.statedOpening ?: withBalance.firstOrNull()?.takeIf { it === rows.first() }?.let { it.balance!! - it.amount }
        val closing = s.statedClosing ?: withBalance.lastOrNull()?.takeIf { it === rows.last() }?.balance
        if (opening == null || closing == null) return Reconciliation(ReconciliationResult.UNKNOWN, opening, closing)
        val computed = opening + sum
        val ok = computed.compareTo(closing) == 0
        return Reconciliation(if (ok) ReconciliationResult.OK else ReconciliationResult.MISMATCH, opening, closing, computed)
    }
}

/**
 * Rules-based merchant clean-up for statement descriptions: strips payment-rail prefixes, reference
 * numbers and card noise ("UPI/DR/634512345678/SWIGGY/YESB/swiggy@ybl" → "Swiggy").
 */
object MerchantCleaner {
    private val rail = Regex("""(?i)\b(upi|imps|neft|rtgs|ach|nach|mmt|bil)[/\- ]""")
    private val noise = Regex(
        """(?i)\b(upi|imps|neft|rtgs|pos|ecom|ach|debit card|card no\.?|card|purchase|payment to|payment from|paid to|transfer to|transfer from|trf|txn|ref(erence)?|no\.?|dr|cr|vps|visa|mastercard|rupay|online|inr|usd|eur|gbp)\b"""
    )

    fun clean(description: String): String {
        var s = description.trim()
        // UPI strings: "UPI/DR/123456789012/NAME/BANK/handle" or "UPI-NAME-handle@bank-..." → the name part.
        val r = rail.find(s)
        if (r != null && s.substring(r.range.first).let { t -> t.count { it == '/' } >= 2 || t.count { it == '-' } >= 2 }) {
            val parts = s.substring(r.range.first).split('/', '-').map { it.trim() }.filter { p ->
                p.isNotEmpty() && !p.contains('@') && p.count(Char::isDigit) < 4 && p.length > 2 &&
                    !Regex("""(?i)^((upi|imps|neft|rtgs|mmt|bil|onl|ach|nach)(\s+(cr|dr))?|dr|cr|p2a|p2m|pay|payment|sent|received|refund|[a-z]{4}0[a-z0-9]{6})$""").matches(p)
            }
            parts.firstOrNull()?.let { s = it }
        }
        s = s.replace(Regex("""\S+@\S+"""), " ")
            .replace(Regex("""\b[A-Z]{4}0[A-Z0-9]{6}\b"""), " ") // IFSC
            .replace(Regex("""[#*xX]{2,}\d{2,}"""), " ")
            .replace(Regex("""\b\d{5,}\b"""), " ")
            .replace(Regex("""\b\d{1,2}[/\-.]\d{1,2}([/\-.]\d{2,4})?\b"""), " ")
            .replace(noise, " ")
            .replace(Regex("""[/_|:;]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '.', ',')
        if (s.length < 2) return description.trim().take(40)
        // "SWIGGY BANGALORE" → "Swiggy Bangalore"; keep mixed case as written.
        return if (s == s.uppercase(Locale.ROOT)) s.lowercase(Locale.ROOT).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } } else s
    }
}

/** Rows that are probably already in the app: same direction and amount within a day. Each match is used once. */
object ImportDedupe {
    data class Existing(val date: LocalDate, val minor: Long, val incoming: Boolean)

    /** How far a statement's posting date may be from the entry's day. */
    const val MAX_DAYS = 2L

    /** Indices of [rows] (date, signed minor amount) that match an [existing] entry. */
    fun duplicates(rows: List<Pair<LocalDate, Long>>, existing: List<Existing>): Set<Int> {
        val pool = existing.toMutableList()
        val out = HashSet<Int>()
        // Same-day matches first, so a neighbouring day's row can't take an exact match's entry.
        // Banks often post a card payment a day or two after it was made.
        for (window in 0L..MAX_DAYS) rows.forEachIndexed { i, (date, signed) ->
            if (i in out) return@forEachIndexed
            val incoming = signed > 0
            val minor = kotlin.math.abs(signed)
            val match = pool.firstOrNull { it.incoming == incoming && it.minor == minor && kotlin.math.abs(it.date.toEpochDay() - date.toEpochDay()) <= window }
            if (match != null) { pool.remove(match); out += i }
        }
        return out
    }
}
