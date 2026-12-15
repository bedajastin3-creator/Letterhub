package com.example.export

import android.content.Context
import android.graphics.BitmapFactory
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
import com.example.model.JobInfo
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.SignatureMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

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
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo = JobInfo()
    ): Boolean {
        val bytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig, jobInfo)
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
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo = JobInfo()
    ): Uri? {
        val bytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig, jobInfo)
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
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo = JobInfo()
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val pdfBytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig, jobInfo)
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

    private data class PdfLayoutPlan(
        val bodySize: Float,
        val marginTop: Float,
        val marginBottom: Float,
        val lineSpacingMult: Float,
        val paragraphGap: Float,
        val sectionGap: Float
    )

    private fun buildPdfBytes(
        context: Context,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo
    ): ByteArray {
        val document = PdfDocument()
        val parsed = LetterParser.parse(letterText)

        val interTypeface = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF
        val jakartaTypeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT_BOLD
        val caveatTypeface = ResourcesCompat.getFont(context, R.font.caveat) ?: Typeface.SERIF

        val marginH = when (layoutConfig.marginSize) {
            MarginSize.COMPACT -> 38f
            MarginSize.STANDARD -> 48f
            MarginSize.WIDE -> 58f
        }
        val preferredMarginTop = when (layoutConfig.marginSize) {
            MarginSize.COMPACT -> 34f
            MarginSize.STANDARD -> 44f
            MarginSize.WIDE -> 52f
        }
        val preferredMarginBottom = 36f
        val contentWidth = (A4_WIDTH - marginH * 2).toInt()

        val baseBodySize = when (layoutConfig.fontScale) {
            FontScale.SMALL -> 10.8f
            FontScale.MEDIUM -> 11.8f
            FontScale.LARGE -> 12.6f
        }

        val inkColor = Color.BLACK
        val bodyColor = Color.parseColor("#0A0A0A")
        val metaColor = Color.parseColor("#111111")
        val borderColor = Color.parseColor("#CBD5E1")
        val accentColorInt = (layoutConfig.accentPalette.hex or 0xFF000000L).toInt()

        val cleanDate = LetterParser.fallbackFormattedDate(parsed.date)
        val employerLines = LetterParser.formatEmployerLines(
            employer = parsed.employer,
            fallbackCompanyName = jobInfo.companyName,
            fallbackCompanyAddress = jobInfo.companyAddress
        )
        val rawSubject = LetterParser.stripMarkdownAndHtml(parsed.subject)
        val cleanSubject = if (rawSubject.isNotBlank()) {
            LetterParser.formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else {
            ""
        }
        val cleanBody = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
        val cleanClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)
        val cleanSalutation = LetterParser.resolveSalutation(
            rawSalutation = parsed.salutation,
            regionalStandard = standard,
            companyName = jobInfo.companyName,
            jobTitle = jobInfo.jobTitle,
            subject = cleanSubject,
            closing = cleanClosing,
            body = cleanBody
        )
        val candidateAddressLines = LetterParser.formatCandidateAddressLines(personalInfo.address)
        val bodyParagraphs = cleanBody.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }

        val hasUploadedSig = layoutConfig.signatureMode == SignatureMode.UPLOADED && personalInfo.signatureImagePath.isNotBlank()
        val signatureBitmap = if (hasUploadedSig) {
            runCatching { BitmapFactory.decodeFile(personalInfo.signatureImagePath) }.getOrNull()
        } else {
            null
        }

        fun measureWrappedHeight(text: String, paint: TextPaint, width: Int, lineSpacingMult: Float, extraBottom: Float): Float {
            if (text.isBlank()) return 0f
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineSpacingMult)
                .setIncludePad(false)
                .build()
            var h = 0f
            for (line in 0 until layout.lineCount) {
                h += (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
            }
            return h + extraBottom
        }

        fun measureDocumentHeight(plan: PdfLayoutPlan): Float {
            val subSize = (plan.bodySize - 0.6f).coerceAtLeast(8.8f)
            val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(jakartaTypeface, Typeface.BOLD)
                textSize = plan.bodySize
            }
            val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(interTypeface, Typeface.BOLD)
                textSize = plan.bodySize
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = interTypeface
                textSize = plan.bodySize
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = interTypeface
                textSize = subSize
            }

            var total = 0f
            total += measureWrappedHeight(personalInfo.fullName, namePaint, contentWidth, plan.lineSpacingMult, 2f)
            candidateAddressLines.forEach { line ->
                total += measureWrappedHeight(line, metaPaint, contentWidth, plan.lineSpacingMult, 2f)
            }
            if (cleanDate.isNotBlank()) {
                total += 4f + measureWrappedHeight(cleanDate, metaPaint, contentWidth, plan.lineSpacingMult, plan.sectionGap)
            } else {
                total += 4f
            }

            if (employerLines.isNotEmpty()) {
                employerLines.forEachIndexed { index, empLine ->
                    val isLast = index == employerLines.lastIndex
                    total += measureWrappedHeight(
                        text = empLine,
                        paint = if (index == 0) boldPaint else bodyPaint,
                        width = (contentWidth * 0.65f).toInt(),
                        lineSpacingMult = plan.lineSpacingMult,
                        extraBottom = if (isLast) plan.sectionGap else 2f
                    )
                }
            }

            if (cleanSalutation.isNotBlank()) {
                total += measureWrappedHeight(cleanSalutation, boldPaint, contentWidth, plan.lineSpacingMult, plan.sectionGap)
            }

            if (cleanSubject.isNotBlank()) {
                total += measureWrappedHeight(cleanSubject.uppercase(), boldPaint, contentWidth, plan.lineSpacingMult, plan.sectionGap)
            }

            bodyParagraphs.forEach { para ->
                val isRef = LetterParser.isSubjectLine(para) && !para.contains('\n')
                total += measureWrappedHeight(
                    text = para,
                    paint = if (isRef) boldPaint else bodyPaint,
                    width = contentWidth,
                    lineSpacingMult = plan.lineSpacingMult,
                    extraBottom = plan.paragraphGap
                )
            }

            if (cleanClosing.isNotBlank()) {
                total += 4f + measureWrappedHeight(cleanClosing, boldPaint, contentWidth, plan.lineSpacingMult, 6f)
            }

            total += when {
                signatureBitmap != null -> {
                    val maxH = 34f
                    val ratio = signatureBitmap.width.toFloat() / signatureBitmap.height.coerceAtLeast(1)
                    val drawW = (maxH * ratio).coerceAtMost(120f)
                    (drawW / ratio) + 6f
                }
                personalInfo.signatureText.isNotBlank() -> 28f
                else -> 24f
            }

            total += measureWrappedHeight(personalInfo.fullName, boldPaint, contentWidth, plan.lineSpacingMult, 2f)
            if (personalInfo.phone.isNotBlank()) {
                total += measureWrappedHeight("Phone: ${personalInfo.phone}", metaPaint, contentWidth, plan.lineSpacingMult, 1f)
            }
            if (personalInfo.email.isNotBlank()) {
                total += measureWrappedHeight("Email: ${personalInfo.email}", metaPaint, contentWidth, plan.lineSpacingMult, 1f)
            }
            if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
                standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
                professionalInfo.currentPosition.isNotBlank()
            ) {
                total += measureWrappedHeight(professionalInfo.currentPosition, metaPaint, contentWidth, plan.lineSpacingMult, 1f)
            }

            return total
        }

        // Automatically choose layout spacing/size so standard letters stay strictly on ONE A4 page
        val candidatePlans = buildList {
            add(PdfLayoutPlan(baseBodySize, preferredMarginTop, preferredMarginBottom, 1.35f, 9f, 9f))
            add(PdfLayoutPlan(baseBodySize, 30f, 28f, 1.26f, 7f, 7f))
            add(PdfLayoutPlan(baseBodySize, 26f, 24f, 1.18f, 5f, 6f))
            var stepSize = baseBodySize - 0.5f
            while (stepSize >= 9.6f) {
                add(PdfLayoutPlan(stepSize, 26f, 24f, 1.18f, 5f, 5.5f))
                stepSize -= 0.5f
            }
        }
        val chosenPlan = candidatePlans.firstOrNull { plan ->
            measureDocumentHeight(plan) <= (A4_HEIGHT - plan.marginTop - plan.marginBottom)
        } ?: PdfLayoutPlan(
            bodySize = (baseBodySize - 0.8f).coerceAtLeast(10.5f),
            marginTop = preferredMarginTop,
            marginBottom = preferredMarginBottom,
            lineSpacingMult = 1.28f,
            paragraphGap = 8f,
            sectionGap = 8f
        )

        val bodySize = chosenPlan.bodySize
        val headerNameSize = bodySize
        val subSize = (bodySize - 0.6f).coerceAtLeast(8.8f)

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
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = interTypeface
            textSize = subSize
            color = metaColor
        }
        val signatureScriptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = caveatTypeface
            textSize = 23f
            color = Color.parseColor("#1E3A8A")
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.FILL
        }
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            strokeWidth = 0.95f
            style = Paint.Style.STROKE
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            strokeWidth = 1f
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 4f, accentPaint)
        var y = chosenPlan.marginTop

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > A4_HEIGHT - chosenPlan.marginBottom) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 4f, accentPaint)
                y = chosenPlan.marginTop
            }
        }

        fun drawWrapped(
            text: String,
            paint: TextPaint,
            width: Int = contentWidth,
            x: Float = marginH,
            alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
            lineSpacingMult: Float = chosenPlan.lineSpacingMult,
            extraBottomSpace: Float = 6f,
            underline: Boolean = false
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
                val textWidth = paint.measureText(lineText)
                val drawX = when (alignment) {
                    Layout.Alignment.ALIGN_OPPOSITE -> x + width - textWidth
                    Layout.Alignment.ALIGN_CENTER -> x + (width - textWidth) / 2f
                    else -> x
                }
                val baseline = y + (layout.getLineBaseline(line) - lineTop)
                canvas.drawText(lineText, drawX, baseline, paint)
                if (underline && lineText.isNotBlank()) {
                    val underlineY = baseline + 2.2f
                    canvas.drawLine(drawX, underlineY, drawX + textWidth, underlineY, underlinePaint)
                }
                y += lineHeight
            }
            y += extraBottomSpace
        }

        // Top right: Candidate name, postal address (no location), and date
        drawWrapped(personalInfo.fullName, namePaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 2f)
        candidateAddressLines.forEach { addrLine ->
            drawWrapped(addrLine, metaPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 2f)
        }
        if (cleanDate.isNotBlank()) {
            y += 4f
            drawWrapped(cleanDate, metaPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = chosenPlan.sectionGap)
        } else {
            y += 4f
        }

        // Left: Company / institution address only
        if (employerLines.isNotEmpty()) {
            employerLines.forEachIndexed { index, empLine ->
                val isLast = index == employerLines.lastIndex
                drawWrapped(
                    text = empLine,
                    paint = if (index == 0) boldPaint else bodyPaint,
                    width = (contentWidth * 0.65f).toInt(),
                    extraBottomSpace = if (isLast) chosenPlan.sectionGap else 2f
                )
            }
        }

        // Salutation above REF:/YAH: subject line
        if (cleanSalutation.isNotBlank()) {
            drawWrapped(cleanSalutation, boldPaint, extraBottomSpace = chosenPlan.sectionGap)
        }

        // Underlined Ref:/YAH: subject line
        if (cleanSubject.isNotBlank()) {
            drawWrapped(
                text = cleanSubject.uppercase(),
                paint = boldPaint,
                extraBottomSpace = chosenPlan.sectionGap,
                underline = true
            )
        }

        bodyParagraphs.forEach { trimmed ->
            val isRefHeading = LetterParser.isSubjectLine(trimmed) && !trimmed.contains('\n')
            drawWrapped(
                text = trimmed,
                paint = if (isRefHeading) boldPaint else bodyPaint,
                extraBottomSpace = chosenPlan.paragraphGap,
                underline = isRefHeading
            )
        }

        if (cleanClosing.isNotBlank()) {
            y += 4f
            drawWrapped(cleanClosing, boldPaint, extraBottomSpace = 6f)
        }

        // Signature block
        ensureSpace(64f)
        if (signatureBitmap != null) {
            val maxH = 34f
            val ratio = signatureBitmap.width.toFloat() / signatureBitmap.height.coerceAtLeast(1)
            val drawW = (maxH * ratio).coerceAtMost(120f)
            val drawH = drawW / ratio
            val destRect = Rect(marginH.toInt(), y.toInt(), (marginH + drawW).toInt(), (y + drawH).toInt())
            canvas.drawBitmap(signatureBitmap, null, destRect, null)
            y += drawH + 6f
        } else if (personalInfo.signatureText.isNotBlank()) {
            canvas.save()
            canvas.rotate(-2f, marginH, y + 18f)
            canvas.drawText(personalInfo.signatureText, marginH, y + 20f, signatureScriptPaint)
            canvas.restore()
            y += 28f
        } else {
            y += 14f
            canvas.drawLine(marginH, y, marginH + 120f, y, dividerPaint)
            y += 10f
        }

        drawWrapped(personalInfo.fullName, boldPaint, extraBottomSpace = 2f)
        if (personalInfo.phone.isNotBlank()) drawWrapped("Phone: ${personalInfo.phone}", metaPaint, extraBottomSpace = 1f)
        if (personalInfo.email.isNotBlank()) drawWrapped("Email: ${personalInfo.email}", metaPaint, extraBottomSpace = 1f)
        if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
            standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
            professionalInfo.currentPosition.isNotBlank()
        ) {
            drawWrapped(professionalInfo.currentPosition, metaPaint, extraBottomSpace = 1f)
        }

        document.finishPage(page)
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
