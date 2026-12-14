package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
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
import com.example.data.ai.LetterParser
import com.example.model.DocumentLayoutConfig
import com.example.model.FontScale
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.SignatureMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object PdfLetterExporter {

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig
    ): Boolean {
        val bytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig)
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun createShareablePdfUri(
        context: Context,
        fileName: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig
    ): Uri? {
        val bytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig)
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
            val file = File(exportDir, safeName)
            FileOutputStream(file).use { it.write(bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun printLetter(
        context: Context,
        documentTitle: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val pdfBytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig)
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
                val info = PrintDocumentInfo.Builder("$documentTitle.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                runCatching {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        out.write(pdfBytes)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure {
                    callback.onWriteFailed(it.localizedMessage)
                }
            }
        }
        printManager.print(documentTitle, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    fun buildSuggestedFilename(fullName: String, isApplicationLetter: Boolean): String {
        val safeName = fullName.trim()
            .ifBlank { "Candidate" }
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^A-Za-z0-9_]"), "")
        val suffix = if (isApplicationLetter) "Application_Letter" else "Cover_Letter"
        return "${safeName}_$suffix.pdf"
    }

    private fun buildPdfBytes(
        context: Context,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig
    ): ByteArray {
        val document = PdfDocument()
        val parsed = LetterParser.parse(letterText)

        val interTypeface = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF
        val jakartaTypeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT_BOLD
        val caveatTypeface = ResourcesCompat.getFont(context, R.font.caveat) ?: Typeface.SERIF

        val marginH = when (layoutConfig.marginSize) {
            MarginSize.COMPACT -> 40f
            MarginSize.STANDARD -> 52f
            MarginSize.WIDE -> 64f
        }
        val marginTop = when (layoutConfig.marginSize) {
            MarginSize.COMPACT -> 38f
            MarginSize.STANDARD -> 48f
            MarginSize.WIDE -> 58f
        }
        val marginBottom = 44f
        val contentWidth = (A4_WIDTH - marginH * 2).toInt()

        val bodySize = when (layoutConfig.fontScale) {
            FontScale.SMALL -> 10.2f
            FontScale.MEDIUM -> 11.2f
            FontScale.LARGE -> 12.2f
        }
        val headerNameSize = bodySize + 5.5f
        val subSize = bodySize - 0.8f

        val inkColor = Color.parseColor("#0F172A")
        val bodyColor = Color.parseColor("#1E293B")
        val mutedColor = Color.parseColor("#475569")
        val borderColor = Color.parseColor("#E2E8F0")
        val accentColorInt = (layoutConfig.accentPalette.hex or 0xFF000000L).toInt()

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(jakartaTypeface, Typeface.BOLD)
            textSize = headerNameSize
            color = inkColor
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(interTypeface, Typeface.BOLD)
            textSize = bodySize
            color = inkColor
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = interTypeface
            textSize = bodySize
            color = bodyColor
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = interTypeface
            textSize = subSize
            color = mutedColor
        }
        val signatureScriptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = caveatTypeface
            textSize = 24f
            color = Color.parseColor("#1E3A8A")
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            strokeWidth = 1f
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 5f, accentPaint)
        var y = marginTop

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > A4_HEIGHT - marginBottom) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 5f, accentPaint)
                y = marginTop
            }
        }

        fun drawWrapped(
            text: String,
            paint: TextPaint,
            width: Int = contentWidth,
            x: Float = marginH,
            alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
            lineSpacingMult: Float = 1.38f,
            extraBottomSpace: Float = 6f
        ) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(alignment)
                .setLineSpacing(0f, lineSpacingMult)
                .setIncludePad(false)
                .build()
            for (line in 0 until layout.lineCount) {
                val lineTop = layout.getLineTop(line)
                val lineBottom = layout.getLineBottom(line)
                val lineHeight = (lineBottom - lineTop).toFloat()
                ensureSpace(lineHeight + 2f)
                val lineText = text.substring(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd('\n')
                val drawX = when (alignment) {
                    Layout.Alignment.ALIGN_OPPOSITE -> x + width - paint.measureText(lineText)
                    Layout.Alignment.ALIGN_CENTER -> x + (width - paint.measureText(lineText)) / 2f
                    else -> x
                }
                val baseline = y + (layout.getLineBaseline(line) - lineTop)
                canvas.drawText(lineText, drawX, baseline, paint)
                y += lineHeight
            }
            y += extraBottomSpace
        }

        val cleanDate = LetterParser.stripMarkdownAndHtml(parsed.date)
        val cleanEmployer = LetterParser.stripMarkdownAndHtml(parsed.employer)
        val cleanSubject = LetterParser.stripMarkdownAndHtml(parsed.subject)
        val cleanSalutation = LetterParser.stripMarkdownAndHtml(parsed.salutation)
        val cleanBody = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
        val cleanClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)

        when (standard) {
            RegionalStandard.EAST_AFRICAN_FORMAL -> {
                drawWrapped(personalInfo.fullName, namePaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 3f)
                LetterParser.formatAddressLines(personalInfo.address).forEach { addrLine ->
                    drawWrapped(addrLine, mutedPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 2f)
                }
                if (cleanDate.isNotBlank()) {
                    y += 4f
                    drawWrapped(cleanDate, mutedPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 10f)
                }
                if (cleanEmployer.isNotBlank()) {
                    drawWrapped(cleanEmployer, bodyPaint, width = (contentWidth * 0.65f).toInt(), extraBottomSpace = 10f)
                }
                if (cleanSubject.isNotBlank()) {
                    val subjectPaint = TextPaint(boldPaint).apply { isUnderlineText = true }
                    drawWrapped(cleanSubject.uppercase(), subjectPaint, extraBottomSpace = 10f)
                }
            }
            RegionalStandard.NORTH_AMERICAN_ATS -> {
                drawWrapped(personalInfo.fullName.uppercase(), namePaint, extraBottomSpace = 2f)
                drawWrapped(professionalInfo.currentPosition, boldPaint, extraBottomSpace = 2f)
                val contact = listOf(personalInfo.address, personalInfo.phone, personalInfo.email)
                    .filter { it.isNotBlank() }.joinToString("  •  ")
                drawWrapped(contact, mutedPaint, extraBottomSpace = 8f)
                canvas.drawLine(marginH, y, A4_WIDTH - marginH, y, dividerPaint)
                y += 12f
                if (cleanDate.isNotBlank()) drawWrapped(cleanDate, mutedPaint, extraBottomSpace = 8f)
                if (cleanEmployer.isNotBlank()) drawWrapped(cleanEmployer, bodyPaint, extraBottomSpace = 10f)
            }
            else -> {
                drawWrapped(personalInfo.fullName, namePaint, extraBottomSpace = 2f)
                val contact = listOf(professionalInfo.currentPosition, personalInfo.phone, personalInfo.email, personalInfo.address)
                    .filter { it.isNotBlank() }.joinToString(" | ")
                drawWrapped(contact, mutedPaint, extraBottomSpace = 8f)
                canvas.drawLine(marginH, y, A4_WIDTH - marginH, y, dividerPaint)
                y += 12f
                if (cleanDate.isNotBlank()) drawWrapped(cleanDate, mutedPaint, extraBottomSpace = 8f)
                if (cleanEmployer.isNotBlank()) drawWrapped(cleanEmployer, bodyPaint, extraBottomSpace = 8f)
                if (cleanSubject.isNotBlank() && standard == RegionalStandard.GULF_PROFESSIONAL) {
                    drawWrapped(cleanSubject.uppercase(), boldPaint, extraBottomSpace = 8f)
                }
            }
        }

        if (cleanSalutation.isNotBlank()) {
            drawWrapped(cleanSalutation, boldPaint, extraBottomSpace = 10f)
        }

        cleanBody.split(Regex("\n\\s*\n")).forEach { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isNotEmpty()) {
                drawWrapped(trimmed, bodyPaint, extraBottomSpace = 10f)
            }
        }

        if (cleanClosing.isNotBlank()) {
            y += 6f
            drawWrapped(cleanClosing, boldPaint, extraBottomSpace = 6f)
        }

        // Signature block
        ensureSpace(78f)
        if (layoutConfig.signatureMode == SignatureMode.UPLOADED && personalInfo.signatureImagePath.isNotBlank()) {
            val bmp = BitmapFactory.decodeFile(personalInfo.signatureImagePath)
            if (bmp != null) {
                val maxH = 38f
                val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                val drawW = (maxH * ratio).coerceAtMost(130f)
                val drawH = drawW / ratio
                val destRect = Rect(marginH.toInt(), y.toInt(), (marginH + drawW).toInt(), (y + drawH).toInt())
                canvas.drawBitmap(bmp, null, destRect, null)
                y += drawH + 8f
            }
        } else if (personalInfo.signatureText.isNotBlank()) {
            canvas.save()
            canvas.rotate(-2f, marginH, y + 20f)
            canvas.drawText(personalInfo.signatureText, marginH, y + 22f, signatureScriptPaint)
            canvas.restore()
            y += 30f
        } else {
            y += 18f
            canvas.drawLine(marginH, y, marginH + 120f, y, dividerPaint)
            y += 10f
        }

        drawWrapped(personalInfo.fullName, boldPaint, extraBottomSpace = 2f)
        if (standard == RegionalStandard.EAST_AFRICAN_FORMAL) {
            if (personalInfo.phone.isNotBlank()) drawWrapped("Phone: ${personalInfo.phone}", mutedPaint, extraBottomSpace = 1f)
            if (personalInfo.email.isNotBlank()) drawWrapped("Email: ${personalInfo.email}", mutedPaint, extraBottomSpace = 1f)
        }

        document.finishPage(page)
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
