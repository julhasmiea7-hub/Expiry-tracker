package com.example.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.entity.StockTransactionEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.CurrencyOption
import com.example.domain.ExpiryCalculator
import com.example.domain.ProductWithBatches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ReportType(val title: String, val subtitle: String) {
    ALL_PRODUCTS("All Products", "Complete catalog and stock overview"),
    EXPIRING_PRODUCTS("Expiring Products", "Items expiring within the next 30 days"),
    EXPIRED_PRODUCTS("Expired Products", "Batches past their expiry calendar date"),
    STOCK_SUMMARY("Stock Summary", "Unit totals, batch counts, and low-stock flags"),
    PURCHASE_VALUE("Purchase Value", "Inventory cost valuation by product and batch"),
    SELLING_VALUE("Selling Value", "Potential retail value and estimated profit"),
    STOCK_MOVEMENT("Stock Movement", "Audit ledger of additions, sales, and adjustments"),
    BATCH_WISE_EXPIRY("Batch-wise Expiry Report", "Granular batch breakdown sorted by expiry date")
}

data class ReportTable(
    val title: String,
    val subtitle: String,
    val generatedAtLabel: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryNotes: List<String>
)

class ReportExporter(private val context: Context) {
    private val timestampFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
    private val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun buildReportTable(
        type: ReportType,
        products: List<ProductWithBatches>,
        transactions: List<StockTransactionEntity>,
        currency: CurrencyOption
    ): ReportTable {
        val nowLabel = timestampFormat.format(Date())
        return when (type) {
            ReportType.ALL_PRODUCTS -> {
                val headers = listOf("Product", "Barcode", "Category", "Batches", "Qty", "Next Expiry")
                val rows = products.map { p ->
                    listOf(
                        p.product.name,
                        p.product.barcode ?: "—",
                        p.product.categoryName,
                        p.batches.size.toString(),
                        CurrencyFormatter.formatQuantity(p.totalQuantity, p.product.unit),
                        p.nextExpiringBatch?.let { ExpiryCalculator.formatDate(it.expiryDate) } ?: "—"
                    )
                }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf("Total Products: ${products.size}")
                )
            }

            ReportType.EXPIRING_PRODUCTS -> {
                val headers = listOf("Product", "Batch", "Qty", "Expiry Date", "Status", "Location")
                val batches = products.flatMap { p ->
                    p.batches.filter { !it.status.isExpired && it.status.daysRemaining in 0L..30L }
                        .map { b -> p to b }
                }.sortedBy { it.second.batch.expiryDateEpochDay }
                val rows = batches.map { (p, b) ->
                    listOf(
                        p.product.name,
                        b.batch.batchNumber,
                        CurrencyFormatter.formatQuantity(b.batch.quantity, p.product.unit),
                        ExpiryCalculator.formatDate(b.expiryDate),
                        b.status.badgeText,
                        b.batch.location.ifBlank { p.product.defaultLocation.ifBlank { "—" } }
                    )
                }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf("Expiring Batches (<=30 days): ${rows.size}")
                )
            }

            ReportType.EXPIRED_PRODUCTS -> {
                val headers = listOf("Product", "Batch", "Qty", "Expired On", "Days Overdue", "Cost Loss")
                val batches = products.flatMap { p ->
                    p.batches.filter { it.status.isExpired }.map { b -> p to b }
                }.sortedBy { it.second.batch.expiryDateEpochDay }
                val totalLoss = batches.sumOf { (_, b) -> b.batch.quantity * b.batch.purchasePrice }
                val rows = batches.map { (p, b) ->
                    listOf(
                        p.product.name,
                        b.batch.batchNumber,
                        CurrencyFormatter.formatQuantity(b.batch.quantity, p.product.unit),
                        ExpiryCalculator.formatDate(b.expiryDate),
                        b.status.badgeText,
                        CurrencyFormatter.format(b.batch.quantity * b.batch.purchasePrice, currency)
                    )
                }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf(
                        "Expired Batches: ${rows.size}",
                        "Estimated Cost Value at Risk: ${CurrencyFormatter.format(totalLoss, currency)}"
                    )
                )
            }

            ReportType.STOCK_SUMMARY -> {
                val headers = listOf("Product", "Category", "Total Qty", "Threshold", "Status", "Batches")
                val rows = products.map { p ->
                    listOf(
                        p.product.name,
                        p.product.categoryName,
                        CurrencyFormatter.formatQuantity(p.totalQuantity, p.product.unit),
                        CurrencyFormatter.formatQuantity(p.product.lowStockThreshold, p.product.unit),
                        if (p.isLowStock) "LOW STOCK" else "OK",
                        p.batches.size.toString()
                    )
                }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf(
                        "Total Stock Units: ${CurrencyFormatter.formatQuantity(products.sumOf { it.totalQuantity })}",
                        "Low Stock Products: ${products.count { it.isLowStock }}"
                    )
                )
            }

            ReportType.PURCHASE_VALUE -> {
                val headers = listOf("Product", "Batch", "Qty", "Unit Cost", "Total Purchase Value")
                val rows = products.flatMap { p ->
                    p.batches.map { b ->
                        listOf(
                            p.product.name,
                            b.batch.batchNumber,
                            CurrencyFormatter.formatQuantity(b.batch.quantity, p.product.unit),
                            CurrencyFormatter.format(b.batch.purchasePrice, currency),
                            CurrencyFormatter.format(b.batch.quantity * b.batch.purchasePrice, currency)
                        )
                    }
                }
                val totalPurchase = products.sumOf { it.totalPurchaseValue }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf("Total Purchase Valuation: ${CurrencyFormatter.format(totalPurchase, currency)}")
                )
            }

            ReportType.SELLING_VALUE -> {
                val headers = listOf("Product", "Qty", "Purchase Val", "Selling Val", "Est. Profit")
                val rows = products.map { p ->
                    listOf(
                        p.product.name,
                        CurrencyFormatter.formatQuantity(p.totalQuantity, p.product.unit),
                        CurrencyFormatter.format(p.totalPurchaseValue, currency),
                        CurrencyFormatter.format(p.potentialSellingValue, currency),
                        CurrencyFormatter.format(p.estimatedPotentialProfit, currency)
                    )
                }
                val totalSelling = products.sumOf { it.potentialSellingValue }
                val totalProfit = products.sumOf { it.estimatedPotentialProfit }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf(
                        "Potential Selling Value: ${CurrencyFormatter.format(totalSelling, currency)}",
                        "Estimated Potential Profit: ${CurrencyFormatter.format(totalProfit, currency)}"
                    )
                )
            }

            ReportType.STOCK_MOVEMENT -> {
                val headers = listOf("Date", "Product", "Batch", "Action", "Delta", "New Qty", "Notes")
                val rows = transactions.map { tx ->
                    listOf(
                        SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(tx.createdAt)),
                        tx.productName,
                        tx.batchNumber,
                        tx.type,
                        (if (tx.quantityDelta >= 0) "+" else "") + CurrencyFormatter.formatQuantity(tx.quantityDelta),
                        CurrencyFormatter.formatQuantity(tx.newQty),
                        tx.reason.ifBlank { if (tx.toLocation.isNotBlank()) "-> ${tx.toLocation}" else "—" }
                    )
                }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf("Recorded Movements: ${rows.size}")
                )
            }

            ReportType.BATCH_WISE_EXPIRY -> {
                val headers = listOf("Product", "Batch #", "Qty", "Received", "Expiry", "Status", "Supplier")
                val rows = products.flatMap { p ->
                    p.batches.map { b -> p to b }
                }.sortedBy { it.second.batch.expiryDateEpochDay }
                    .map { (p, b) ->
                        listOf(
                            p.product.name,
                            b.batch.batchNumber,
                            CurrencyFormatter.formatQuantity(b.batch.quantity, p.product.unit),
                            ExpiryCalculator.formatDate(b.batch.receivedDateEpochDay),
                            ExpiryCalculator.formatDate(b.expiryDate),
                            b.status.badgeText,
                            b.batch.supplier.ifBlank { p.product.defaultSupplier.ifBlank { "—" } }
                        )
                    }
                ReportTable(
                    title = type.title,
                    subtitle = type.subtitle,
                    generatedAtLabel = nowLabel,
                    headers = headers,
                    rows = rows,
                    summaryNotes = listOf("Total Active & Historical Batches: ${rows.size}")
                )
            }
        }
    }

    suspend fun exportPdf(report: ReportTable): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = report.title.replace(Regex("[^A-Za-z0-9]+"), "_")
        val outFile = File(dir, "${safeTitle}_${fileStampFormat.format(Date())}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 points at 72dpi
        val pageHeight = 842
        val margin = 32f
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            style = Paint.Style.FILL
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val rowTextPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.2f
            isAntiAlias = true
        }
        val zebraPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
            isAntiAlias = true
        }

        val colCount = report.headers.size.coerceAtLeast(1)
        val colWidth = contentWidth / colCount
        val rowHeight = 20f
        val footerY = pageHeight - 24f

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, report, margin, contentWidth, titlePaint, subtitlePaint, linePaint)

        fun drawTableHeader() {
            canvas.drawRect(margin, y, margin + contentWidth, y + 20f, headerBgPaint)
            report.headers.forEachIndexed { idx, h ->
                val text = truncateText(h, headerTextPaint, colWidth - 6f)
                canvas.drawText(text, margin + idx * colWidth + 4f, y + 13f, headerTextPaint)
            }
            y += 22f
        }

        fun drawFooter() {
            canvas.drawLine(margin, footerY - 12f, margin + contentWidth, footerY - 12f, linePaint)
            canvas.drawText(
                "EXPIRY TRACKER PRO  •  Prepared by Julhas Miea",
                margin,
                footerY,
                footerPaint
            )
            canvas.drawText(
                "Page $pageNumber",
                margin + contentWidth - 42f,
                footerY,
                footerPaint
            )
        }

        drawTableHeader()

        if (report.rows.isEmpty()) {
            canvas.drawText("No records match this report criteria.", margin + 4f, y + 14f, rowTextPaint)
            y += rowHeight
        } else {
            report.rows.forEachIndexed { rowIndex, row ->
                if (y + rowHeight > footerY - 30f) {
                    drawFooter()
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = margin + 12f
                    drawTableHeader()
                }
                if (rowIndex % 2 == 1) {
                    canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, zebraPaint)
                }
                row.forEachIndexed { colIndex, cell ->
                    val text = truncateText(cell, rowTextPaint, colWidth - 6f)
                    canvas.drawText(text, margin + colIndex * colWidth + 4f, y + 13f, rowTextPaint)
                }
                canvas.drawLine(margin, y + rowHeight, margin + contentWidth, y + rowHeight, linePaint)
                y += rowHeight
            }
        }

        y += 12f
        report.summaryNotes.forEach { note ->
            if (y < footerY - 18f) {
                canvas.drawText(note, margin, y, titlePaint.apply { textSize = 9.5f })
                y += 14f
            }
        }

        drawFooter()
        pdf.finishPage(page)

        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        outFile
    }

    suspend fun exportExcelXlsx(report: ReportTable): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = report.title.replace(Regex("[^A-Za-z0-9]+"), "_")
        val outFile = File(dir, "${safeTitle}_${fileStampFormat.format(Date())}.xlsx")

        val allRows = mutableListOf<List<String>>().apply {
            add(listOf("EXPIRY TRACKER PRO - ${report.title}"))
            add(listOf("${report.subtitle} | Generated: ${report.generatedAtLabel}"))
            add(emptyList())
            add(report.headers)
            addAll(report.rows)
            add(emptyList())
            report.summaryNotes.forEach { add(listOf(it)) }
            add(listOf("EXPIRY TRACKER PRO | Prepared by Julhas Miea | © 2026 Julhas Miea"))
        }

        val sheetXml = buildWorksheetXml(allRows)

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            writeZipText(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )
            writeZipText(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            writeZipText(
                zos,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Report" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            writeZipText(
                zos,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )
            writeZipText(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }

        outFile
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rowIdx, cells ->
            val rNum = rowIdx + 1
            sb.append("""<row r="$rNum">""")
            cells.forEachIndexed { colIdx, raw ->
                val ref = "${columnLetter(colIdx)}$rNum"
                val escaped = xmlEscape(raw)
                sb.append("""<c r="$ref" t="inlineStr"><is><t>$escaped</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun writeZipText(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun drawHeader(
        canvas: Canvas,
        report: ReportTable,
        margin: Float,
        contentWidth: Float,
        titlePaint: Paint,
        subtitlePaint: Paint,
        linePaint: Paint
    ): Float {
        var y = margin + 12f
        canvas.drawText("EXPIRY TRACKER PRO", margin, y, subtitlePaint.apply { textSize = 9f })
        y += 18f
        canvas.drawText(report.title, margin, y, titlePaint)
        y += 15f
        canvas.drawText("${report.subtitle}  •  ${report.generatedAtLabel}", margin, y, subtitlePaint)
        y += 10f
        canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
        return y + 12f
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
