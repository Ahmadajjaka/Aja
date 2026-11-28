package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.StoreSettingsEntity
import com.example.domain.model.CurrencyCode
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.InvoiceType
import com.example.domain.model.NumeralStyle
import com.example.domain.model.PaymentMethod
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class PdfInvoiceGenerator(private val context: Context) {

    private fun cairoTypeface(): Typeface =
        ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT

    fun generateInvoicePdf(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        settings: StoreSettingsEntity,
        numeralStyle: NumeralStyle
    ): File {
        val outDir = File(context.filesDir, "invoices").apply { mkdirs() }
        val file = File(outDir, "invoice_${invoice.invoiceNumber}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width in pt
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val tf = cairoTypeface()
        val headerBgPaint = Paint().apply { color = Color.parseColor("#1B3B6F") }
        val accentPaint = Paint().apply { color = Color.parseColor("#EA580C") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val rowBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 20f
            color = Color.WHITE
        }
        val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = 11f
            color = Color.parseColor("#E2E8F0")
        }
        val boldDarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 12f
            color = Color.parseColor("#0F172A")
        }
        val regularDarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = 11f
            color = Color.parseColor("#334155")
        }

        // Top header band
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 105f, headerBgPaint)
        canvas.drawRect(0f, 105f, pageWidth.toFloat(), 110f, accentPaint)

        drawRtlText(canvas, settings.storeName, 40f, 22f, pageWidth - 80, titlePaint)
        drawRtlText(
            canvas,
            "بإدارة ${settings.ownerName}" +
                (if (settings.phone.isNotBlank()) "  •  هاتف: ${settings.phone}" else ""),
            40f,
            54f,
            pageWidth - 80,
            subHeaderPaint
        )
        if (settings.address.isNotBlank()) {
            drawRtlText(canvas, settings.address, 40f, 74f, pageWidth - 80, subHeaderPaint)
        }

        // Invoice metadata box
        var y = 128f
        val invType = InvoiceType.fromString(invoice.invoiceType)
        val payMethod = PaymentMethod.fromString(invoice.paymentMethod)
        val invCurrency = CurrencyCode.fromString(invoice.currency)
        val rate = invoice.exchangeRateSnapshot

        canvas.drawRect(36f, y, pageWidth - 36f, y + 72f, rowBgPaint)
        canvas.drawRect(36f, y, pageWidth - 36f, y + 72f, borderPaint)

        drawRtlText(
            canvas,
            "${invType.labelAr}  •  رقم: ${invoice.invoiceNumber}",
            48f,
            y + 10f,
            pageWidth - 96,
            boldDarkPaint
        )
        drawRtlText(
            canvas,
            "العميل/الطرف: ${invoice.partyName}   |   الدفع: ${payMethod.labelAr}   |   التاريخ: ${CurrencyUtils.formatDateTime(invoice.createdAt, numeralStyle)}",
            48f,
            y + 32f,
            pageWidth - 96,
            regularDarkPaint
        )
        drawRtlText(
            canvas,
            "البائع: ${invoice.createdByName}   |   سعر الصرف المثبت: 1$ = ${CurrencyUtils.formatAmount(rate, CurrencyCode.SYP, numeralStyle, false)} ل.س",
            48f,
            y + 50f,
            pageWidth - 96,
            regularDarkPaint
        )

        y += 90f
        // Table Header
        canvas.drawRect(36f, y, pageWidth - 36f, y + 26f, headerBgPaint)
        val headerWhite = TextPaint(regularDarkPaint).apply {
            color = Color.WHITE
            typeface = Typeface.create(tf, Typeface.BOLD)
        }
        drawRtlText(canvas, "الصنف", 300f, y + 5f, 245, headerWhite)
        drawRtlText(canvas, "الكمية", 230f, y + 5f, 65, headerWhite)
        drawRtlText(canvas, "السعر", 140f, y + 5f, 85, headerWhite)
        drawRtlText(canvas, "الإجمالي", 44f, y + 5f, 90, headerWhite)

        y += 28f
        items.forEachIndexed { idx, item ->
            if (y > pageHeight - 170f) return@forEachIndexed
            if (idx % 2 == 1) {
                canvas.drawRect(36f, y, pageWidth - 36f, y + 24f, rowBgPaint)
            }
            val unitPriceDisplay = CurrencyUtils.fromUsd(item.unitPriceUsdSnapshot, invCurrency, rate)
            val lineTotalDisplay = CurrencyUtils.fromUsd(item.lineTotalUsd, invCurrency, rate)
            drawRtlText(canvas, "${item.productName} (${item.unit})", 300f, y + 4f, 245, regularDarkPaint)
            drawRtlText(canvas, CurrencyUtils.formatQuantity(item.quantity, numeralStyle), 230f, y + 4f, 65, regularDarkPaint)
            drawRtlText(canvas, CurrencyUtils.formatAmount(unitPriceDisplay, invCurrency, numeralStyle), 140f, y + 4f, 85, regularDarkPaint)
            drawRtlText(canvas, CurrencyUtils.formatAmount(lineTotalDisplay, invCurrency, numeralStyle), 44f, y + 4f, 90, boldDarkPaint)
            y += 24f
        }

        // Totals Summary Box
        y += 16f
        canvas.drawLine(36f, y, pageWidth - 36f, y, borderPaint)
        y += 12f
        val totalDisplay = CurrencyUtils.fromUsd(invoice.totalUsd, invCurrency, rate)
        val paidDisplay = CurrencyUtils.fromUsd(invoice.paidUsd, invCurrency, rate)
        val remDisplay = CurrencyUtils.fromUsd(invoice.remainingUsd, invCurrency, rate)
        val otherCurrency = if (invCurrency == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
        val totalOther = CurrencyUtils.fromUsd(invoice.totalUsd, otherCurrency, rate)

        drawRtlText(
            canvas,
            "الإجمالي النهائي: ${CurrencyUtils.formatAmount(totalDisplay, invCurrency, numeralStyle)}  (${CurrencyUtils.formatAmount(totalOther, otherCurrency, numeralStyle)})",
            44f,
            y,
            pageWidth - 88,
            boldDarkPaint
        )
        y += 22f
        drawRtlText(
            canvas,
            "المدفوع: ${CurrencyUtils.formatAmount(paidDisplay, invCurrency, numeralStyle)}   |   المتبقي (دين): ${CurrencyUtils.formatAmount(remDisplay, invCurrency, numeralStyle)}",
            44f,
            y,
            pageWidth - 88,
            regularDarkPaint
        )

        // Footer
        drawRtlText(
            canvas,
            settings.receiptFooter.ifBlank { "شكراً لتعاملكم معنا" },
            36f,
            (pageHeight - 50).toFloat(),
            pageWidth - 72,
            regularDarkPaint
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun generateTextReportPdf(
        fileName: String,
        title: String,
        lines: List<String>,
        settings: StoreSettingsEntity
    ): File {
        val outDir = File(context.filesDir, "invoices").apply { mkdirs() }
        val file = File(outDir, fileName)
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val tf = cairoTypeface()
        val headerPaint = Paint().apply { color = Color.parseColor("#1B3B6F") }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 16f
            color = Color.WHITE
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = 11f
            color = Color.parseColor("#0F172A")
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 64f, headerPaint)
        drawRtlText(canvas, "${settings.storeName} — $title", 36f, 18f, pageWidth - 72, titlePaint)
        var y = 84f

        for (line in lines) {
            if (y > pageHeight - 48f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 40f
            }
            drawRtlText(canvas, line, 36f, y, pageWidth - 72, bodyPaint)
            y += 22f
        }
        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun shareFile(file: File, mimeType: String = "application/pdf", chooserTitle: String = "مشاركة الفاتورة") {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printPdfViaAndroidPrintManager(file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Int,
        paint: TextPaint
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
