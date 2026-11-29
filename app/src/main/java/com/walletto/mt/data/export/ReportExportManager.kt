package com.walletto.mt.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.walletto.mt.core.database.TransactionType
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.core.utils.DateRange
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.domain.calculator.FinancialDashboardSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF Statement", "pdf", "application/pdf"),
    XLSX("Excel Workbook (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("CSV Spreadsheet", "csv", "text/csv")
}

enum class ReportType(val title: String) {
    COMPLETE_STATEMENT("Complete Financial Statement"),
    MONTHLY_STATEMENT("Monthly Statement"),
    INCOME_REPORT("Income Report"),
    EXPENSE_REPORT("Expense Report"),
    PENDING_EARNINGS("Pending Earnings Report"),
    LENDING_REPORT("Lending Report"),
    BORROWING_REPORT("Borrowing Report"),
    SAVINGS_REPORT("Savings Report"),
    FOLDER_REPORT("Income Folder Report")
}

class ReportExportManager(private val context: Context) {

    data class ReportTable(
        val title: String,
        val subtitle: String,
        val summaryLines: List<Pair<String, String>>,
        val headers: List<String>,
        val rows: List<List<String>>
    )

    suspend fun exportReport(
        uri: Uri,
        format: ExportFormat,
        reportType: ReportType,
        snapshot: FinancialDashboardSnapshot,
        transactions: List<com.walletto.mt.core.database.TransactionEntity>,
        dateRange: DateRange,
        folderId: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val table = buildReportTable(reportType, snapshot, transactions, dateRange, folderId)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                when (format) {
                    ExportFormat.CSV -> writeCsv(out, table)
                    ExportFormat.PDF -> writePdf(out, table)
                    ExportFormat.XLSX -> writeXlsx(out, table)
                }
            } ?: error("Unable to open destination file.")
            "${reportType.title} exported as ${format.extension.uppercase()}."
        }
    }

    fun buildReportTable(
        reportType: ReportType,
        snapshot: FinancialDashboardSnapshot,
        transactions: List<com.walletto.mt.core.database.TransactionEntity>,
        dateRange: DateRange,
        folderId: Long? = null
    ): ReportTable {
        val walletNames = snapshot.walletSummaries.associate { it.wallet.id to it.wallet.name }
        val folderNames = snapshot.folderSummaries.associate { it.folder.id to it.folder.name }
        val periodLabel = if (dateRange.startMillis == 0L) "All Time" else {
            "${DateUtils.formatDate(dateRange.startMillis)} – ${DateUtils.formatDate(dateRange.endMillis)}"
        }
        val filteredTx = transactions.filter { dateRange.contains(it.dateMillis) }

        return when (reportType) {
            ReportType.COMPLETE_STATEMENT, ReportType.MONTHLY_STATEMENT -> {
                val summary = listOf(
                    "Available Wallet Balance" to CurrencyFormatter.formatPaise(snapshot.availableWalletBalancePaise),
                    "Net Worth" to CurrencyFormatter.formatPaise(snapshot.netWorthPaise),
                    "Period Income Received" to CurrencyFormatter.formatPaise(snapshot.periodIncomePaise),
                    "Period Expenses" to CurrencyFormatter.formatPaise(snapshot.periodExpensePaise),
                    "Total Savings" to CurrencyFormatter.formatPaise(snapshot.totalSavingsPaise),
                    "Pending Earnings" to CurrencyFormatter.formatPaise(snapshot.totalPendingEarningsPaise),
                    "Outstanding Receivables" to CurrencyFormatter.formatPaise(snapshot.outstandingReceivablesPaise),
                    "Outstanding Liabilities" to CurrencyFormatter.formatPaise(snapshot.outstandingLiabilitiesPaise)
                )
                val rows = filteredTx.map { tx ->
                    listOf(
                        DateUtils.formatDate(tx.dateMillis),
                        tx.type.replace("_", " "),
                        tx.description,
                        tx.relatedPerson.ifBlank { "-" },
                        walletNames[tx.walletId] ?: "-",
                        CurrencyFormatter.formatPaise(tx.amountPaise)
                    )
                }
                ReportTable(
                    title = "Wallettoᵐᵗ — ${reportType.title}",
                    subtitle = "Period: $periodLabel",
                    summaryLines = summary,
                    headers = listOf("Date", "Type", "Description", "Person", "Wallet", "Amount (INR)"),
                    rows = rows
                )
            }

            ReportType.INCOME_REPORT, ReportType.FOLDER_REPORT -> {
                val earnings = snapshot.earningDetails.filter {
                    dateRange.contains(it.earning.dateMillis) &&
                        (folderId == null || it.earning.folderId == folderId)
                }
                val totalEarned = earnings.sumOf { it.earning.totalAmountPaise }
                val totalReceived = earnings.sumOf { it.paidPaise }
                val totalPending = earnings.sumOf { it.pendingPaise }
                val folderTitle = folderId?.let { folderNames[it] } ?: "All Folders"
                ReportTable(
                    title = "Wallettoᵐᵗ — ${reportType.title} ($folderTitle)",
                    subtitle = "Period: $periodLabel",
                    summaryLines = listOf(
                        "Total Earnings" to CurrencyFormatter.formatPaise(totalEarned),
                        "Total Received" to CurrencyFormatter.formatPaise(totalReceived),
                        "Total Pending" to CurrencyFormatter.formatPaise(totalPending),
                        "Record Count" to earnings.size.toString()
                    ),
                    headers = listOf("Date", "Folder", "Customer", "Service", "Status", "Total", "Received", "Pending"),
                    rows = earnings.map { e ->
                        listOf(
                            DateUtils.formatDate(e.earning.dateMillis),
                            folderNames[e.earning.folderId] ?: "-",
                            e.earning.customerName.ifBlank { "-" },
                            e.earning.serviceDescription,
                            e.derivedStatus,
                            CurrencyFormatter.formatPaise(e.earning.totalAmountPaise),
                            CurrencyFormatter.formatPaise(e.paidPaise),
                            CurrencyFormatter.formatPaise(e.pendingPaise)
                        )
                    }
                )
            }

            ReportType.EXPENSE_REPORT -> {
                val expenses = filteredTx.filter { it.type == TransactionType.EXPENSE }
                val total = expenses.sumOf { it.amountPaise }
                ReportTable(
                    title = "Wallettoᵐᵗ — Expense Report",
                    subtitle = "Period: $periodLabel",
                    summaryLines = listOf(
                        "Total Expenses" to CurrencyFormatter.formatPaise(total),
                        "Transactions" to expenses.size.toString()
                    ),
                    headers = listOf("Date", "Title", "Wallet", "Method", "Notes", "Amount (INR)"),
                    rows = expenses.map { tx ->
                        listOf(
                            DateUtils.formatDate(tx.dateMillis),
                            tx.description,
                            walletNames[tx.walletId] ?: "-",
                            tx.paymentMethod,
                            tx.notes.ifBlank { "-" },
                            CurrencyFormatter.formatPaise(tx.amountPaise)
                        )
                    }
                )
            }

            ReportType.PENDING_EARNINGS -> {
                val pending = snapshot.earningDetails.filter { it.pendingPaise > 0L }
                ReportTable(
                    title = "Wallettoᵐᵗ — Pending Earnings Report",
                    subtitle = "Generated on ${DateUtils.formatDate(System.currentTimeMillis())}",
                    summaryLines = listOf(
                        "Total Pending" to CurrencyFormatter.formatPaise(pending.sumOf { it.pendingPaise }),
                        "Overdue Pending" to CurrencyFormatter.formatPaise(pending.filter { it.isOverdue }.sumOf { it.pendingPaise }),
                        "Open Invoices" to pending.size.toString()
                    ),
                    headers = listOf("Customer", "Folder", "Service", "Expected Date", "Total", "Paid", "Pending"),
                    rows = pending.map { e ->
                        listOf(
                            e.earning.customerName.ifBlank { "-" },
                            folderNames[e.earning.folderId] ?: "-",
                            e.earning.serviceDescription,
                            e.earning.expectedPaymentDateMillis?.let { DateUtils.formatDate(it) } ?: "-",
                            CurrencyFormatter.formatPaise(e.earning.totalAmountPaise),
                            CurrencyFormatter.formatPaise(e.paidPaise),
                            CurrencyFormatter.formatPaise(e.pendingPaise)
                        )
                    }
                )
            }

            ReportType.LENDING_REPORT -> {
                ReportTable(
                    title = "Wallettoᵐᵗ — Money I Lent Report",
                    subtitle = "Generated on ${DateUtils.formatDate(System.currentTimeMillis())}",
                    summaryLines = listOf(
                        "Total Lent" to CurrencyFormatter.formatPaise(snapshot.totalMoneyLentPaise),
                        "Outstanding Receivables" to CurrencyFormatter.formatPaise(snapshot.outstandingReceivablesPaise),
                        "Overdue Receivables" to CurrencyFormatter.formatPaise(snapshot.overdueLendingPaise)
                    ),
                    headers = listOf("Person", "Date", "Due Date", "Lent", "Received", "Remaining", "Status"),
                    rows = snapshot.lendingItems.map { item ->
                        listOf(
                            item.lending.personName,
                            DateUtils.formatDate(item.lending.lendingDateMillis),
                            item.lending.expectedReturnDateMillis?.let { DateUtils.formatDate(it) } ?: "-",
                            CurrencyFormatter.formatPaise(item.lending.amountPaise),
                            CurrencyFormatter.formatPaise(item.receivedBackPaise),
                            CurrencyFormatter.formatPaise(item.remainingPaise),
                            when {
                                item.isSettled -> "Settled"
                                item.isOverdue -> "Overdue"
                                else -> "Active"
                            }
                        )
                    }
                )
            }

            ReportType.BORROWING_REPORT -> {
                ReportTable(
                    title = "Wallettoᵐᵗ — Money I Borrowed Report",
                    subtitle = "Generated on ${DateUtils.formatDate(System.currentTimeMillis())}",
                    summaryLines = listOf(
                        "Total Borrowed" to CurrencyFormatter.formatPaise(snapshot.totalMoneyBorrowedPaise),
                        "Outstanding Liabilities" to CurrencyFormatter.formatPaise(snapshot.outstandingLiabilitiesPaise),
                        "Overdue Liabilities" to CurrencyFormatter.formatPaise(snapshot.overdueBorrowingPaise)
                    ),
                    headers = listOf("Lender", "Date", "Due Date", "Borrowed", "Repaid", "Remaining", "Status"),
                    rows = snapshot.borrowingItems.map { item ->
                        listOf(
                            item.borrowing.lenderName,
                            DateUtils.formatDate(item.borrowing.borrowingDateMillis),
                            item.borrowing.expectedRepaymentDateMillis?.let { DateUtils.formatDate(it) } ?: "-",
                            CurrencyFormatter.formatPaise(item.borrowing.amountPaise),
                            CurrencyFormatter.formatPaise(item.repaidPaise),
                            CurrencyFormatter.formatPaise(item.remainingPaise),
                            when {
                                item.isSettled -> "Settled"
                                item.isOverdue -> "Overdue"
                                else -> "Active"
                            }
                        )
                    }
                )
            }

            ReportType.SAVINGS_REPORT -> {
                ReportTable(
                    title = "Wallettoᵐᵗ — Savings Goals Report",
                    subtitle = "Generated on ${DateUtils.formatDate(System.currentTimeMillis())}",
                    summaryLines = listOf(
                        "Total Saved" to CurrencyFormatter.formatPaise(snapshot.totalSavingsPaise),
                        "Active Goals" to snapshot.savingsSummaries.size.toString()
                    ),
                    headers = listOf("Goal", "Target", "Saved", "Remaining", "Progress", "Target Date"),
                    rows = snapshot.savingsSummaries.map { s ->
                        listOf(
                            s.goal.name,
                            CurrencyFormatter.formatPaise(s.goal.targetAmountPaise),
                            CurrencyFormatter.formatPaise(s.currentSavedPaise),
                            CurrencyFormatter.formatPaise(s.remainingPaise),
                            "${String.format("%.1f", s.completionPercent)}%",
                            s.goal.targetDateMillis?.let { DateUtils.formatDate(it) } ?: "-"
                        )
                    }
                )
            }
        }
    }

    private fun writeCsv(out: OutputStream, table: ReportTable) {
        val sb = StringBuilder()
        sb.appendLine(csvEscape(table.title))
        sb.appendLine(csvEscape(table.subtitle))
        sb.appendLine()
        table.summaryLines.forEach { (k, v) ->
            sb.appendLine("${csvEscape(k)},${csvEscape(v)}")
        }
        sb.appendLine()
        sb.appendLine(table.headers.joinToString(",") { csvEscape(it) })
        table.rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { csvEscape(it) })
        }
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun csvEscape(value: String): String {
        val safe = value.replace("\"", "\"\"")
        return if (safe.contains(',') || safe.contains('"') || safe.contains('\n')) "\"$safe\"" else safe
    }

    private fun writePdf(out: OutputStream, table: ReportTable) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val lineHeight = 16f

        val headerBgPaint = Paint().apply { color = Color.parseColor("#101914") }
        val accentPaint = Paint().apply { color = Color.parseColor("#00B04F") }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#AAB5AE")
            textSize = 10f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#007A37")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#111111")
            textSize = 9.5f
            isAntiAlias = true
        }
        val boldBodyPaint = Paint().apply {
            color = Color.parseColor("#111111")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#D8E2DC")
            strokeWidth = 0.8f
        }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas

        // Brand header bar
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 76f, headerBgPaint)
        canvas.drawRect(0f, 72f, pageWidth.toFloat(), 76f, accentPaint)
        canvas.drawText(table.title, margin, 34f, titlePaint)
        canvas.drawText("YOUR MONEY. YOUR CONTROL.  |  ${table.subtitle}", margin, 54f, subtitlePaint)

        var y = 102f
        canvas.drawText("FINANCIAL SUMMARY", margin, y, sectionPaint)
        y += 18f

        table.summaryLines.forEach { (k, v) ->
            canvas.drawText(k, margin, y, bodyPaint)
            canvas.drawText(v, pageWidth - margin - 140f, y, boldBodyPaint)
            y += lineHeight
        }

        y += 12f
        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 18f
        canvas.drawText("RECORDS (${table.rows.size})", margin, y, sectionPaint)
        y += 16f

        val colCount = table.headers.size.coerceAtLeast(1)
        val colWidth = (pageWidth - margin * 2) / colCount

        fun drawTableHeaders() {
            table.headers.forEachIndexed { idx, h ->
                canvas.drawText(h.take(15), margin + idx * colWidth, y, boldBodyPaint)
            }
            y += 6f
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 14f
        }

        drawTableHeaders()

        table.rows.forEach { row ->
            if (y > pageHeight - 50f) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 44f
                drawTableHeaders()
            }
            row.forEachIndexed { idx, cell ->
                canvas.drawText(cell.take(16), margin + idx * colWidth, y, bodyPaint)
            }
            y += lineHeight
        }

        pdf.finishPage(page)
        pdf.writeTo(out)
        pdf.close()
        out.flush()
    }

    /**
     * Writes a standards-compliant OOXML .xlsx spreadsheet (readable by Excel, LibreOffice & Google Sheets)
     * with zero heavy third-party dependencies.
     */
    private fun writeXlsx(out: OutputStream, table: ReportTable) {
        val allRows = mutableListOf<List<String>>()
        allRows.add(listOf(table.title))
        allRows.add(listOf(table.subtitle))
        allRows.add(emptyList())
        table.summaryLines.forEach { (k, v) -> allRows.add(listOf(k, v)) }
        allRows.add(emptyList())
        allRows.add(table.headers)
        allRows.addAll(table.rows)

        fun xmlEscape(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        fun colRef(colIdx: Int): String {
            var n = colIdx + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.append(('A' + rem))
                n = (n - 1) / 26
            }
            return sb.reverse().toString()
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            allRows.forEachIndexed { rIdx, row ->
                append("""<row r="${rIdx + 1}">""")
                row.forEachIndexed { cIdx, cell ->
                    val ref = "${colRef(cIdx)}${rIdx + 1}"
                    append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(cell)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Walletto Report" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        ZipOutputStream(out).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rels)
            addEntry("xl/workbook.xml", workbook)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
    }
}
