package com.androidwalesir.accuratemoneytracker.importer

import com.androidwalesir.accuratemoneytracker.data.db.entity.ReconciliationResult
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Robolectric only for XmlPullParser (XLSX); everything else is plain JVM logic. */
@RunWith(RobolectricTestRunner::class)
class StatementImportTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("statements/$name")!!.readText()

    private val templates: List<StatementTemplate> by lazy {
        // The same asset files the app ships.
        val dir = listOf(File("src/main/assets/templates"), File("app/src/main/assets/templates")).first { it.isDirectory }
        dir.listFiles()!!.filter { it.extension == "json" }.map { json.decodeFromString(StatementTemplate.serializer(), it.readText()) }
    }

    private fun match(table: RawTable) = templates.firstNotNullOfOrNull { t -> t.resolve(table)?.let { t to it } }

    private fun read(name: String, dayFirst: Boolean = true): Triple<String?, ParsedStatement, Reconciliation> {
        val table = CsvReader.read(fixture(name))
        val (t, m) = match(table) ?: (null to Headers.guess(table, dayFirst)!!)
        val parsed = StatementParser.parse(table, m, dayFirst)
        return Triple(t?.id, parsed, Reconciler.check(parsed))
    }

    private fun bd(s: String) = BigDecimal(s)

    @Test fun amounts() {
        assertEquals(bd("1234.56"), Amounts.parse("1,234.56"))
        assertEquals(bd("1234.56"), Amounts.parse("1.234,56"))
        assertEquals(bd("100000"), Amounts.parse("₹ 1,00,000"))
        assertEquals(bd("-45.00"), Amounts.parse("(45.00)"))
        assertEquals(bd("-45.00"), Amounts.parse("45.00-"))
        assertEquals(bd("-1000.00"), Amounts.parse("1,000.00 Dr"))
        assertEquals(bd("12.50"), Amounts.parse("$12.50 CR"))
        assertEquals(bd("-23.45"), Amounts.parse("-23,45"))
        assertEquals(bd("2150.00"), Amounts.parse("2.150,00", decimalComma = true))
        assertEquals(bd("1234"), Amounts.parse("1,234"))
        assertNull(Amounts.parse("-"))
        assertNull(Amounts.parse(""))
        assertNull(Amounts.parse("n/a"))
        assertEquals(1234_56L, Amounts.toMinor(bd("1234.56"), 2))
        assertEquals(12_345L, Amounts.toMinor(bd("12.345"), 3))
        assertEquals(500L, Amounts.toMinor(bd("500"), 0))
    }

    @Test fun dates() {
        assertEquals("dd/MM/yyyy", DateParsing.detect(listOf("01/12/2026", "13/12/2026"), preferDayFirst = false))
        assertEquals("MM/dd/yyyy", DateParsing.detect(listOf("12/01/2026", "12/13/2026"), preferDayFirst = true))
        // Ambiguous: the region decides.
        assertEquals("dd/MM/yyyy", DateParsing.detect(listOf("01/02/2026"), preferDayFirst = true))
        assertEquals("MM/dd/yyyy", DateParsing.detect(listOf("01/02/2026"), preferDayFirst = false))
        assertEquals("yyyy-MM-dd", DateParsing.detect(listOf("2026-12-02 09:01:02"), true))
        assertEquals("dd-MMM-yyyy", DateParsing.detect(listOf("01-Dec-2026", "15-DEC-2026"), true))
        assertEquals(LocalDate.of(2026, 12, 1), DateParsing.parse("01.12.26", "dd.MM.yy"))
        assertEquals(DateParsing.EXCEL, DateParsing.detect(listOf("46357", "46358"), true))
        assertEquals(LocalDate.of(2026, 12, 1), DateParsing.parse("46357", DateParsing.EXCEL))
    }

    @Test fun hdfcWithPreambleWrappedLineAndStatedBalances() {
        // Month-first region on purpose: the template's day-first format must still win.
        val (id, s, rec) = read("hdfc.csv", dayFirst = false)
        assertEquals("hdfc", id)
        assertEquals(4, s.rows.size)
        assertEquals(bd("-450.00"), s.rows[0].amount)
        assertEquals(LocalDate.of(2026, 12, 1), s.rows[0].date)
        assertEquals(bd("85000.00"), s.rows[1].amount)
        assertTrue(s.rows[2].description.endsWith("CONTINUED BANGALORE"))
        assertEquals(bd("50000.00"), s.statedOpening)
        assertEquals(ReconciliationResult.OK, rec.result)
    }

    @Test fun eachBuiltInTemplateReadsItsFixture() {
        data class Case(val file: String, val id: String, val rows: Int, val first: String, val rec: ReconciliationResult, val dayFirst: Boolean = true)
        listOf(
            Case("icici.csv", "icici", 3, "-320.00", ReconciliationResult.OK),
            Case("sbi.csv", "sbi", 3, "1500.00", ReconciliationResult.OK),
            Case("chase.csv", "chase_checking", 3, "-6.75", ReconciliationResult.OK, dayFirst = false),
            Case("amex.csv", "amex", 3, "-23.50", ReconciliationResult.UNKNOWN, dayFirst = false),
            Case("monzo.csv", "monzo", 3, "-4.50", ReconciliationResult.UNKNOWN),
            Case("revolut.csv", "revolut", 3, "-12.40", ReconciliationResult.OK),
            Case("sparkasse.csv", "sparkasse", 3, "-23.45", ReconciliationResult.UNKNOWN),
        ).forEach { c ->
            assertEquals("${c.file}: the template decides the date order", read(c.file, c.dayFirst).second.rows.map { it.date }, read(c.file, !c.dayFirst).second.rows.map { it.date })
            val (id, s, rec) = read(c.file, c.dayFirst)
            assertEquals(c.file, c.id, id)
            assertEquals(c.file, c.rows, s.rows.size)
            assertEquals(c.file, bd(c.first), s.rows.first().amount)
            assertEquals(c.file, c.rec, rec.result)
        }
        // Amex: a payment to the card is money in.
        assertEquals(bd("500.00"), read("amex.csv", false).second.rows[2].amount)
        // Sparkasse: decimal comma, payee as the description.
        val spk = read("sparkasse.csv").second
        assertEquals(bd("2150.00"), spk.rows[1].amount)
        assertEquals("REWE Markt GmbH", spk.rows[0].description)
    }

    @Test fun unknownLayoutIsGuessedFromHeaders() {
        val table = CsvReader.read(fixture("unknown_bank.csv"))
        assertNull(match(table))
        val m = Headers.guess(table, preferDayFirst = false)!!
        assertEquals(1, m.headerRow)
        assertEquals(0, m.date)
        assertEquals(1, m.description)
        assertEquals(2, m.debit)
        assertEquals(3, m.credit)
        assertEquals(4, m.balance)
        val s = StatementParser.parse(table, m, false)
        assertEquals(listOf(bd("-85.20"), bd("1500.00"), bd("-40.00")), s.rows.map { it.amount })
        assertEquals(ReconciliationResult.OK, Reconciler.check(s).result)
    }

    @Test fun mismatchIsFlagged() {
        val bad = fixture("hdfc.csv").replace("\"1,34,550.00\"", "\"1,34,500.00\"")
        val table = CsvReader.read(bad)
        val m = match(table)!!.second
        val s = StatementParser.parse(table, m, true)
        // Stated opening/closing still agree with the rows: the sum is what's checked.
        assertEquals(ReconciliationResult.OK, Reconciler.check(s).result)
        val noStated = CsvReader.read(bad.lines().filterNot { it.startsWith("Opening") || it.startsWith("Closing") }.joinToString("\n"))
        val s2 = StatementParser.parse(noStated, match(noStated)!!.second, true)
        assertEquals(ReconciliationResult.OK, Reconciler.check(s2).result)
        val wrongClosing = CsvReader.read(bad.replace("Closing Balance,\"1,27,239.50\"", "Closing Balance,\"1,27,000.00\""))
        val s3 = StatementParser.parse(wrongClosing, match(wrongClosing)!!.second, true)
        val rec = Reconciler.check(s3)
        assertEquals(ReconciliationResult.MISMATCH, rec.result)
        assertEquals(bd("127239.50"), rec.computed)
    }

    @Test fun savedMappingBecomesATemplate() {
        val table = CsvReader.read(fixture("unknown_bank.csv"))
        val m = Headers.guess(table, false)!!
        val t = StatementTemplate.fromMapping("user:1", "My CU", table, m)
        val again = Json.decodeFromString(StatementTemplate.serializer(), Json.encodeToString(StatementTemplate.serializer(), t))
        assertEquals(m.copy(dateFormat = again.resolve(table)!!.dateFormat), again.resolve(table))
    }

    @Test fun csvQuotingAndDelimiters() {
        val t = CsvReader.read("\uFEFFa;\"b;c\";\"say \"\"hi\"\"\"\r\n1;2;3\n")
        assertEquals(listOf("a", "b;c", "say \"hi\""), t.rows[0])
        assertEquals(listOf("1", "2", "3"), t.rows[1])
        val multi = CsvReader.read("x,\"line1\nline2\",y\n")
        assertEquals("line1\nline2", multi.rows[0][1])
    }

    @Test fun xlsxSharedStringsAndSerialDates() {
        val shared = """<sst><si><t>Date</t></si><si><t>Narration</t></si><si><t>Withdrawal Amt.</t></si><si><t>Deposit Amt.</t></si><si><t>Closing Balance</t></si><si><t>SWIGGY</t></si><si><r><t>SAL</t></r><r><t>ARY</t></r></si></sst>"""
        val sheet = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="inlineStr"><is><t>Statement</t></is></c></row>
            <row r="3"><c r="A3" t="s"><v>0</v></c><c r="B3" t="s"><v>1</v></c><c r="C3" t="s"><v>2</v></c><c r="D3" t="s"><v>3</v></c><c r="E3" t="s"><v>4</v></c></row>
            <row r="4"><c r="A4"><v>46357</v></c><c r="B4" t="s"><v>5</v></c><c r="C4"><v>450</v></c><c r="E4"><v>9550</v></c></row>
            <row r="5"><c r="A5"><v>46358</v></c><c r="B5" t="s"><v>6</v></c><c r="D5"><v>1.2E3</v></c><c r="E5"><v>10750</v></c></row>
        </sheetData></worksheet>"""
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml")); z.write(sheet.toByteArray())
                z.putNextEntry(ZipEntry("xl/sharedStrings.xml")); z.write(shared.toByteArray())
            }
        }.toByteArray()
        val table = XlsxReader.read(ByteArrayInputStream(bytes))
        assertEquals("Statement", table.rows[0][0])
        assertEquals("SALARY", table.rows[4][1])
        assertEquals("1200", table.rows[4][3])
        val (t, m) = match(table)!!
        assertEquals("hdfc", t.id)
        val s = StatementParser.parse(table, m, true)
        assertEquals(LocalDate.of(2026, 12, 1), s.rows[0].date)
        assertEquals(bd("-450"), s.rows[0].amount)
        assertEquals(ReconciliationResult.OK, Reconciler.check(s).result)
    }

    @Test fun pdfTextLines() {
        val s = PdfLineParser.parse(fixture("statement_pdf.txt"), preferDayFirst = true)
        assertEquals(3, s.rows.size)
        assertEquals(bd("-450.00"), s.rows[0].amount)
        assertTrue(s.rows[0].description, s.rows[0].description.endsWith("BANGALORE"))
        assertEquals(bd("50000.00"), s.rows[1].amount)
        assertEquals(bd("-2310.50"), s.rows[2].amount)
        assertEquals(bd("10000.00"), s.statedOpening)
        assertEquals(ReconciliationResult.OK, Reconciler.check(s).result)
    }

    @Test fun merchantCleanup() {
        assertEquals("Swiggy", MerchantCleaner.clean("UPI-SWIGGY-swiggy@ybl-YESB0YBLUPI-634512345678-PAYMENT"))
        assertEquals("Zomato", MerchantCleaner.clean("UPI/634500000001/ZOMATO/zomato@hdfcbank/Pay"))
        assertEquals("Amazon Pay", MerchantCleaner.clean("TO TRANSFER-UPI/DR/634511113333/AMAZON PAY/YESB/amazon@apl"))
        assertEquals("Starbucks Store 1234 Seattle Wa", MerchantCleaner.clean("STARBUCKS STORE 1234 SEATTLE WA"))
        assertEquals("Pret A Manger", MerchantCleaner.clean("Pret A Manger"))
        assertEquals("Bigbasket", MerchantCleaner.clean("POS 416021XXXXXX1234 BIGBASKET"))
    }
}
