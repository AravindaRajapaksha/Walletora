package com.example.myapplication.walletora.export

import com.example.myapplication.walletora.data.local.dao.TransactionWithPostings
import com.example.myapplication.walletora.data.local.entity.AccountEntity
import com.example.myapplication.walletora.data.local.entity.CategoryEntity
import com.example.myapplication.walletora.domain.calculator.DateRangeMillis
import com.example.myapplication.walletora.domain.calculator.FinancialSummaryMetrics
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.domain.model.SystemAccountIds
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportReportPayload(
    val reportTitle: String,
    val dateRange: DateRangeMillis,
    val generatedAtMillis: Long = System.currentTimeMillis(),
    val currency: String = Money.DEFAULT_CURRENCY,
    val summary: FinancialSummaryMetrics,
    val transactions: List<TransactionWithPostings>,
    val accountsById: Map<String, AccountEntity>,
    val categoriesById: Map<String, CategoryEntity>,
    val isPracticeMode: Boolean = false,
)

data class ExportRow(
    val date: String,
    val time: String,
    val description: String,
    val category: String,
    val paymentMethod: String,
    val sourceAccount: String,
    val destinationAccount: String,
    val amountFormatted: String,
    val amountDecimal: String,
    val type: String,
)

object ReportRowMapper {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun mapRows(payload: ExportReportPayload, zoneId: ZoneId = ZoneId.systemDefault()): List<ExportRow> {
        return payload.transactions.map { tx ->
            val h = tx.header
            val zdt = Instant.ofEpochMilli(h.occurredAtMillis).atZone(zoneId)
            val userPostings = tx.postings.filter { p ->
                val acc = payload.accountsById[p.accountId]
                acc != null && !acc.isSystem
            }
            val src = userPostings.firstOrNull { it.amountMinor < 0L }?.let { payload.accountsById[it.accountId]?.nickname }
                ?: userPostings.firstOrNull()?.let { payload.accountsById[it.accountId]?.nickname }
                ?: "—"
            val dst = userPostings.firstOrNull { it.amountMinor > 0L && payload.accountsById[it.accountId]?.nickname != src }
                ?.let { payload.accountsById[it.accountId]?.nickname }
                ?: h.receiverBankName
                ?: "—"

            val categoryName = h.categoryId?.let { payload.categoriesById[it]?.name } ?: h.purpose.displayName
            val desc = h.merchantOrRecipient?.takeIf { it.isNotBlank() }
                ?: h.notes?.takeIf { it.isNotBlank() }
                ?: h.transactionType.displayName

            val signMultiplier = when {
                tx.postings.any { it.accountId == SystemAccountIds.INCOME } -> 1L
                tx.postings.any { it.accountId == SystemAccountIds.EXPENSE } -> -1L
                else -> 1L
            }
            val signedMinor = h.displayAmountMinor * signMultiplier

            val explicitTime = com.example.myapplication.walletora.ui.components.WalletoraDateHelper
                .extractExplicitTimeOrNull(h.occurredAtMillis, zoneId)
            ExportRow(
                date = zdt.format(dateFormatter),
                time = explicitTime?.format(timeFormatter) ?: "",
                description = desc,
                category = categoryName,
                paymentMethod = h.paymentMethod.displayName,
                sourceAccount = src,
                destinationAccount = dst,
                amountFormatted = Money.format(h.displayAmountMinor, h.currency),
                amountDecimal = Money.formatInputValue(signedMinor),
                type = h.transactionType.displayName,
            )
        }
    }
}

/**
 * Generates RFC 4180 compliant CSV exports with summary section and complete transaction table.
 */
object CsvReportExporter {
    fun generate(payload: ExportReportPayload): ByteArray {
        val sb = StringBuilder()
        val effectiveTitle = if (payload.isPracticeMode && !payload.reportTitle.startsWith("[PRACTICE MODE]")) {
            "[PRACTICE MODE] ${payload.reportTitle}"
        } else {
            payload.reportTitle
        }
        sb.appendLine("Walletora Financial Report,${escape(effectiveTitle)}")
        if (payload.isPracticeMode) {
            sb.appendLine("Workspace,PRACTICE MODE (Sample / Test Environment — Not Personal Financial Records)")
        }
        sb.appendLine("Date Range,${payload.dateRange.startDate} to ${payload.dateRange.endDateInclusive}")
        sb.appendLine("Currency,${payload.currency}")
        sb.appendLine("Note,Balances and figures reflect manually recorded entries in Walletora.")
        sb.appendLine()
        sb.appendLine("Summary Metric,Amount (${payload.currency})")
        val s = payload.summary
        sb.appendLine("Opening Liquid Balance,${Money.formatInputValue(s.openingLiquidBalanceMinor)}")
        sb.appendLine("Closing Liquid Balance,${Money.formatInputValue(s.closingLiquidBalanceMinor)}")
        sb.appendLine("Total Earned Income,${Money.formatInputValue(s.earnedIncomeMinor)}")
        sb.appendLine("Total Recognized Expenses,${Money.formatInputValue(s.netRecognizedExpensesMinor)}")
        sb.appendLine("External Cash Inflows,${Money.formatInputValue(s.externalCashInflowsMinor)}")
        sb.appendLine("External Cash Outflows,${Money.formatInputValue(s.externalCashOutflowsMinor)}")
        sb.appendLine("Net Cash Flow,${Money.formatInputValue(s.netCashFlowMinor)}")
        sb.appendLine("Internal Transfers,${Money.formatInputValue(s.internalTransfersTotalMinor)}")
        sb.appendLine("Refunds,${Money.formatInputValue(s.refundsMinor)}")
        sb.appendLine("Outstanding Liabilities,${Money.formatInputValue(s.totalOutstandingLiabilitiesMinor)}")
        sb.appendLine("Outstanding Receivables,${Money.formatInputValue(s.totalOutstandingReceivablesMinor)}")
        sb.appendLine()
        sb.appendLine("Date,Time,Description,Category,Payment Method,Source Account,Destination,Amount,Type")
        ReportRowMapper.mapRows(payload).forEach { row ->
            sb.appendLine(
                listOf(
                    row.date,
                    row.time,
                    row.description,
                    row.category,
                    row.paymentMethod,
                    row.sourceAccount,
                    row.destinationAccount,
                    row.amountFormatted,
                    row.type,
                ).joinToString(",") { escape(it) }
            )
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escape(value: String): String {
        val sanitized = if (value.startsWith("=") || value.startsWith("+") || value.startsWith("@")) {
            "'$value"
        } else {
            value
        }
        return if (sanitized.contains(',') || sanitized.contains('"') || sanitized.contains('\n')) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }
}

/**
 * Generates genuine standards-compliant Excel `.xlsx` (OOXML SpreadsheetML) workbooks
 * containing two worksheets (`Summary` and `Transactions`) using pure JVM ZIP + XML.
 * Compatible with Microsoft Excel, Google Sheets, and LibreOffice Calc without Apache POI bloat.
 */
object XlsxReportExporter {
    fun generate(payload: ExportReportPayload): ByteArray {
        val rows = ReportRowMapper.mapRows(payload)
        val s = payload.summary

        val effectiveTitle = if (payload.isPracticeMode && !payload.reportTitle.startsWith("[PRACTICE MODE]")) {
            "[PRACTICE MODE] ${payload.reportTitle}"
        } else {
            payload.reportTitle
        }
        val summaryRows = buildList {
            add(listOf("Walletora Financial Report", effectiveTitle))
            if (payload.isPracticeMode) {
                add(listOf("Workspace", "PRACTICE MODE — Sample / Test Environment (Not Personal Records)"))
            }
            add(listOf("Date Range", "${payload.dateRange.startDate} to ${payload.dateRange.endDateInclusive}"))
            add(listOf("Currency", payload.currency))
            add(listOf("Disclaimer", "Manually recorded local balances — not a live bank statement."))
            add(listOf("", ""))
            add(listOf("Metric", "Amount (${payload.currency})"))
            add(listOf("Opening Liquid Balance", Money.format(s.openingLiquidBalanceMinor, payload.currency)))
            add(listOf("Closing Liquid Balance", Money.format(s.closingLiquidBalanceMinor, payload.currency)))
            add(listOf("Earned Income", Money.format(s.earnedIncomeMinor, payload.currency)))
            add(listOf("Recognized Expenses (Net)", Money.format(s.netRecognizedExpensesMinor, payload.currency)))
            add(listOf("External Cash Inflows", Money.format(s.externalCashInflowsMinor, payload.currency)))
            add(listOf("External Cash Outflows", Money.format(s.externalCashOutflowsMinor, payload.currency)))
            add(listOf("Net Cash Flow", Money.format(s.netCashFlowMinor, payload.currency)))
            add(listOf("Internal Transfers", Money.format(s.internalTransfersTotalMinor, payload.currency)))
            add(listOf("Refunds", Money.format(s.refundsMinor, payload.currency)))
            add(listOf("Outstanding Liabilities", Money.format(s.totalOutstandingLiabilitiesMinor, payload.currency)))
            add(listOf("Outstanding Receivables", Money.format(s.totalOutstandingReceivablesMinor, payload.currency)))
        }

        val txRows = buildList {
            add(listOf("Date", "Time", "Description", "Category", "Payment Method", "Source Account", "Destination", "Amount", "Type"))
            rows.forEach { r ->
                add(listOf(r.date, r.time, r.description, r.category, r.paymentMethod, r.sourceAccount, r.destinationAccount, r.amountFormatted, r.type))
            }
        }

        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                writeEntry(zos, "[Content_Types].xml", CONTENT_TYPES_XML)
                writeEntry(zos, "_rels/.rels", ROOT_RELS_XML)
                writeEntry(zos, "xl/workbook.xml", WORKBOOK_XML)
                writeEntry(zos, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
                writeEntry(zos, "xl/styles.xml", STYLES_XML)
                writeEntry(zos, "xl/worksheets/sheet1.xml", buildWorksheetXml(summaryRows))
                writeEntry(zos, "xl/worksheets/sheet2.xml", buildWorksheetXml(txRows))
            }
            baos.toByteArray()
        }
    }

    private fun writeEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rowIdx, cols ->
            val rNum = rowIdx + 1
            sb.append("""<row r="$rNum">""")
            cols.forEachIndexed { colIdx, raw ->
                val colRef = columnLetter(colIdx) + rNum
                val styleAttr = if (rowIdx == 0) """ s="1"""" else ""
                sb.append("""<c r="$colRef" t="inlineStr"$styleAttr><is><t>${xmlEscape(raw)}</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun columnLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A' + (i % 26)))
            i = (i / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Transactions" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF3730A3"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}

/**
 * Generates clean, standards-compliant multipage PDF 1.4 reports with Walletora Electric Indigo
 * branding (#3730A3 header + #A5B4FC accent on crisp white print-ready pages), date range,
 * generation timestamp, financial summary box, transaction table, totals, and page numbers
 * (`Page X of Y`). Works reliably across all Android devices and JVM tests.
 */
object PdfReportExporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36

    fun generate(payload: ExportReportPayload): ByteArray {
        val rows = ReportRowMapper.mapRows(payload)
        val genDate = Instant.ofEpochMilli(payload.generatedAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm"))

        val firstPageCapacity = 18
        val nextPageCapacity = 32
        val pageSlices = mutableListOf<List<ExportRow>>()
        if (rows.isEmpty()) {
            pageSlices.add(emptyList())
        } else {
            var cursor = 0
            while (cursor < rows.size) {
                val cap = if (pageSlices.isEmpty()) firstPageCapacity else nextPageCapacity
                val end = minOf(cursor + cap, rows.size)
                pageSlices.add(rows.subList(cursor, end))
                cursor = end
            }
        }

        val totalPages = pageSlices.size
        val contentStreams = pageSlices.mapIndexed { pageIdx, slice ->
            buildPageContentStream(payload, slice, rows.size, genDate, pageIdx, totalPages)
        }

        // Assemble valid PDF 1.4 object table + xref + trailer
        // Objects:
        // 1: Catalog
        // 2: Pages
        // 3: Font Helvetica (/F1)
        // 4: Font Helvetica-Bold (/F2)
        // 5: Font Courier (/F3) for tabular numbers
        // For each page i (0..N-1):
        //   pageObj = 6 + i*2
        //   contentObj = 7 + i*2
        val objects = mutableListOf<String>()
        val pageObjectIds = (0 until totalPages).map { 6 + it * 2 }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [${pageObjectIds.joinToString(" ") { "$it 0 R" }}] /Count $totalPages >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>")

        contentStreams.forEachIndexed { i, stream ->
            val contentObjId = 7 + i * 2
            objects.add(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_W $PAGE_H] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>"
            )
            val streamBytes = stream.toByteArray(Charsets.ISO_8859_1)
            objects.add("<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream")
        }

        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))

        writeAscii("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { idx, body ->
            offsets.add(out.size())
            writeAscii("${idx + 1} 0 obj\n$body\nendobj\n")
        }
        val xrefPos = out.size()
        writeAscii("xref\n0 ${objects.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        offsets.forEach { offset ->
            writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offset))
        }
        writeAscii("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return out.toByteArray()
    }

    private fun buildPageContentStream(
        payload: ExportReportPayload,
        slice: List<ExportRow>,
        totalRowCount: Int,
        genDate: String,
        pageIndex: Int,
        totalPages: Int,
    ): String {
        val sb = StringBuilder()

        fun drawRect(x: Int, yTop: Int, w: Int, h: Int, r: Float, g: Float, b: Float) {
            val pdfY = PAGE_H - yTop - h
            sb.append(String.format(java.util.Locale.US, "%.3f %.3f %.3f rg %d %d %d %d re f\n", r, g, b, x, pdfY, w, h))
        }

        fun drawLine(x1: Int, yTop: Int, x2: Int, r: Float = 0.867f, g: Float = 0.882f, b: Float = 0.941f) {
            val pdfY = PAGE_H - yTop
            sb.append(String.format(java.util.Locale.US, "%.3f %.3f %.3f RG 0.7 w %d %d m %d %d l S\n", r, g, b, x1, pdfY, x2, pdfY))
        }

        fun drawText(
            text: String,
            x: Int,
            yTop: Int,
            font: String = "F1",
            size: Int = 9,
            r: Float = 0.090f,
            g: Float = 0.094f,
            b: Float = 0.173f,
        ) {
            val pdfY = PAGE_H - yTop
            val escaped = pdfEscape(text)
            sb.append(
                String.format(
                    java.util.Locale.US,
                    "BT /%s %d Tf %.3f %.3f %.3f rg %d %d Td (%s) Tj ET\n",
                    font, size, r, g, b, x, pdfY, escaped,
                )
            )
        }

        // Electric Indigo Walletora header (#3730A3) + Indigo accent bar (#A5B4FC) on white page
        val pdfTitle = if (payload.isPracticeMode && !payload.reportTitle.startsWith("[PRACTICE MODE]")) {
            "[PRACTICE MODE] ${payload.reportTitle}"
        } else {
            payload.reportTitle
        }
        drawRect(0, 0, PAGE_W, 72, 0.216f, 0.188f, 0.639f)
        drawRect(0, 72, PAGE_W, 4, if (payload.isPracticeMode) 0.961f else 0.647f, if (payload.isPracticeMode) 0.620f else 0.706f, if (payload.isPracticeMode) 0.043f else 0.988f)
        drawText(
            if (payload.isPracticeMode) "WALLETORA  |  PRACTICE MODE" else "WALLETORA",
            MARGIN,
            30,
            font = "F2",
            size = 17,
            r = 1f,
            g = 1f,
            b = 1f,
        )
        drawText(pdfTitle, MARGIN, 48, font = "F1", size = 10, r = 0.851f, g = 0.871f, b = 1.000f)
        drawText(
            "${payload.dateRange.startDate} to ${payload.dateRange.endDateInclusive}  |  Generated: $genDate",
            MARGIN,
            63,
            font = "F1",
            size = 9,
            r = 0.851f,
            g = 0.871f,
            b = 1.000f,
        )

        var y = 98
        if (pageIndex == 0) {
            val s = payload.summary
            drawText("Financial Summary (Manually Recorded Local Ledger)", MARGIN, y, font = "F2", size = 11, r = 0.216f, g = 0.188f, b = 0.639f)
            y += 10
            drawRect(MARGIN, y, PAGE_W - MARGIN * 2, 144, 0.957f, 0.961f, 0.988f)

            val col1X = MARGIN + 12
            val col2X = PAGE_W / 2 + 12
            var rowY = y + 20

            fun drawMetricPair(l1: String, v1: String, l2: String, v2: String) {
                drawText(l1, col1X, rowY, font = "F1", size = 8, r = 0.376f, g = 0.396f, b = 0.490f)
                drawText(v1, col1X, rowY + 13, font = "F2", size = 10)
                drawText(l2, col2X, rowY, font = "F1", size = 8, r = 0.376f, g = 0.396f, b = 0.490f)
                drawText(v2, col2X, rowY + 13, font = "F2", size = 10)
                rowY += 32
            }

            drawMetricPair(
                "Opening Liquid Balance",
                Money.format(s.openingLiquidBalanceMinor, payload.currency),
                "Closing Liquid Balance",
                Money.format(s.closingLiquidBalanceMinor, payload.currency),
            )
            drawMetricPair(
                "Total Earned Income",
                Money.format(s.earnedIncomeMinor, payload.currency),
                "Recognized Expenses (Net)",
                Money.format(s.netRecognizedExpensesMinor, payload.currency),
            )
            drawMetricPair(
                "External Cash Inflows / Outflows",
                "${Money.format(s.externalCashInflowsMinor, payload.currency)} / ${Money.format(s.externalCashOutflowsMinor, payload.currency)}",
                "Net Cash Flow",
                Money.format(s.netCashFlowMinor, payload.currency, showSign = true),
            )
            drawMetricPair(
                "Outstanding Liabilities",
                Money.format(s.totalOutstandingLiabilitiesMinor, payload.currency),
                "Outstanding Receivables",
                Money.format(s.totalOutstandingReceivablesMinor, payload.currency),
            )

            y += 166
            drawText("Transactions ($totalRowCount)", MARGIN, y, font = "F2", size = 11, r = 0.216f, g = 0.188f, b = 0.639f)
            y += 14
        } else {
            drawText("Transactions (Continued)", MARGIN, y, font = "F2", size = 11, r = 0.216f, g = 0.188f, b = 0.639f)
            y += 14
        }

        drawLine(MARGIN, y, PAGE_W - MARGIN)
        y += 13
        drawText("Date", MARGIN, y, font = "F2", size = 8, r = 0.216f, g = 0.188f, b = 0.639f)
        drawText("Description", MARGIN + 66, y, font = "F2", size = 8, r = 0.216f, g = 0.188f, b = 0.639f)
        drawText("Category", MARGIN + 216, y, font = "F2", size = 8, r = 0.216f, g = 0.188f, b = 0.639f)
        drawText("Account / Method", MARGIN + 314, y, font = "F2", size = 8, r = 0.216f, g = 0.188f, b = 0.639f)
        drawText("Amount", PAGE_W - MARGIN - 86, y, font = "F2", size = 8, r = 0.216f, g = 0.188f, b = 0.639f)
        y += 6
        drawLine(MARGIN, y, PAGE_W - MARGIN)
        y += 14

        if (slice.isEmpty()) {
            drawText("No transactions recorded for the selected period.", MARGIN, y + 6, font = "F1", size = 9, r = 0.376f, g = 0.396f, b = 0.490f)
        } else {
            for (row in slice) {
                drawText(row.date, MARGIN, y, font = "F1", size = 8)
                drawText(row.description.take(26), MARGIN + 66, y, font = "F1", size = 8)
                drawText(row.category.take(18), MARGIN + 216, y, font = "F1", size = 8)
                drawText("${row.sourceAccount.take(12)} (${row.paymentMethod.take(8)})", MARGIN + 314, y, font = "F1", size = 8)
                drawText(row.amountFormatted.padStart(15), PAGE_W - MARGIN - 90, y, font = "F3", size = 8)
                y += 18
                drawLine(MARGIN, y - 5, PAGE_W - MARGIN)
            }
        }

        // Footer
        val footerY = PAGE_H - 22
        drawLine(MARGIN, footerY - 12, PAGE_W - MARGIN)
        drawText("Walletora Offline Ledger - Your money. Your control.", MARGIN, footerY, font = "F1", size = 8, r = 0.376f, g = 0.396f, b = 0.490f)
        drawText("Page ${pageIndex + 1} of $totalPages", PAGE_W - MARGIN - 54, footerY, font = "F1", size = 8, r = 0.376f, g = 0.396f, b = 0.490f)

        return sb.toString()
    }

    private fun pdfEscape(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val safe = when {
                ch == '\\' -> "\\\\"
                ch == '(' -> "\\("
                ch == ')' -> "\\)"
                ch.code in 32..126 -> ch.toString()
                ch == '—' || ch == '–' -> "-"
                ch == '→' -> "->"
                else -> " "
            }
            sb.append(safe)
        }
        return sb.toString()
    }
}
