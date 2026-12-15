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

    private const val WORD_BODY_SIZE = 12f
    private const val WORD_TOP_NAME_SIZE = 15f
    private const val WORD_LINE_SPACING = 1.15f
    private const val WORD_MARGIN_254_CM = 72f // 2.54 cm = 1 inch = 72 pt

    private data class PdfLayoutPlan(
        val marginH: Float,
        val marginTop: Float,
        val marginBottom: Float,
        val paragraphGap: Float,
        val sectionGap: Float
    )

    fun measurePageCount(
        context: Context,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo = JobInfo()
    ): Int {
        val arimoTypeface = ResourcesCompat.getFont(context, R.font.arimo) ?: Typeface.SANS_SERIF
        val parsed = LetterParser.parse(letterText)
        val totalHeight = measureDocumentHeight(
            context = context,
            typeface = arimoTypeface,
            parsed = parsed,
            rawLetterText = letterText,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo,
            plan = PdfLayoutPlan(
                marginH = WORD_MARGIN_254_CM,
                marginTop = WORD_MARGIN_254_CM,
                marginBottom = WORD_MARGIN_254_CM,
                paragraphGap = 8f,
                sectionGap = 8f
            )
        )
        val singlePageUsable = A4_HEIGHT - (WORD_MARGIN_254_CM * 2f)
        if (totalHeight <= singlePageUsable) return 1

        // Check slightly adjusted margins/spacing (still strictly Arial 12pt, 1.15 spacing)
        val compactHeight = measureDocumentHeight(
            context = context,
            typeface = arimoTypeface,
            parsed = parsed,
            rawLetterText = letterText,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo,
            plan = PdfLayoutPlan(
                marginH = 60f,
                marginTop = 54f,
                marginBottom = 50f,
                paragraphGap = 6f,
                sectionGap = 6f
            )
        )
        return if (compactHeight <= (A4_HEIGHT - 104f)) 1 else 2
    }

    private fun measureDocumentHeight(
        context: Context,
        typeface: Typeface,
        parsed: com.example.model.ParsedLetter,
        rawLetterText: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo,
        plan: PdfLayoutPlan
    ): Float {
        val contentWidth = (A4_WIDTH - plan.marginH * 2).toInt()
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
        val cleanBody = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetterText)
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

        val topNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = WORD_TOP_NAME_SIZE
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = WORD_BODY_SIZE
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = WORD_BODY_SIZE
        }

        fun wrappedHeight(text: String, paint: TextPaint, width: Int, extraBottom: Float): Float {
            if (text.isBlank()) return 0f
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, WORD_LINE_SPACING)
                .setIncludePad(false)
                .build()
            var h = 0f
            for (line in 0 until layout.lineCount) {
                h += (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
            }
            return h + extraBottom
        }

        var total = 0f
        total += wrappedHeight(personalInfo.fullName, topNamePaint, contentWidth, 2f)
        candidateAddressLines.forEach { line ->
            total += wrappedHeight(line, bodyPaint, contentWidth, 1f)
        }
        if (cleanDate.isNotBlank()) {
            total += 6f + wrappedHeight(cleanDate, bodyPaint, contentWidth, plan.sectionGap)
        } else {
            total += 6f
        }

        if (employerLines.isNotEmpty()) {
            employerLines.forEachIndexed { index, empLine ->
                val isLast = index == employerLines.lastIndex
                total += wrappedHeight(
                    text = empLine,
                    paint = if (index == 0) boldPaint else bodyPaint,
                    width = (contentWidth * 0.65f).toInt(),
                    extraBottom = if (isLast) plan.sectionGap else 1f
                )
            }
        }

        if (cleanSalutation.isNotBlank()) {
            total += wrappedHeight(cleanSalutation, bodyPaint, contentWidth, plan.sectionGap)
        }

        if (cleanSubject.isNotBlank()) {
            total += wrappedHeight(cleanSubject.uppercase(), boldPaint, contentWidth, plan.sectionGap)
        }

        bodyParagraphs.forEach { para ->
            val isRef = LetterParser.isSubjectLine(para) && !para.contains('\n')
            total += wrappedHeight(
                text = para,
                paint = if (isRef) boldPaint else bodyPaint,
                width = contentWidth,
                extraBottom = plan.paragraphGap
            )
        }

        if (cleanClosing.isNotBlank()) {
            total += 2f + wrappedHeight(cleanClosing, bodyPaint, contentWidth, 4f)
        }

        val hasUploadedSig = layoutConfig.signatureMode == SignatureMode.UPLOADED && personalInfo.signatureImagePath.isNotBlank()
        val sigBmp = if (hasUploadedSig) runCatching { BitmapFactory.decodeFile(personalInfo.signatureImagePath) }.getOrNull() else null
        total += when {
            sigBmp != null -> {
                val maxH = 34f
                val ratio = sigBmp.width.toFloat() / sigBmp.height.coerceAtLeast(1)
                val drawW = (maxH * ratio).coerceAtMost(120f)
                (drawW / ratio) + 6f
            }
            personalInfo.signatureText.isNotBlank() -> 28f
            else -> 26f
        }

        total += wrappedHeight(personalInfo.fullName, boldPaint, contentWidth, 1f)
        if (personalInfo.phone.isNotBlank()) {
            total += wrappedHeight("Phone: ${personalInfo.phone}", bodyPaint, contentWidth, 1f)
        }
        if (personalInfo.email.isNotBlank()) {
            total += wrappedHeight("Email: ${personalInfo.email}", bodyPaint, contentWidth, 1f)
        }
        if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
            standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
            professionalInfo.currentPosition.isNotBlank()
        ) {
            total += wrappedHeight(professionalInfo.currentPosition, bodyPaint, contentWidth, 1f)
        }
        return total
    }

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

        // Use Arial-metric-identical Arimo typeface throughout the entire letter
        val arimoTypeface = ResourcesCompat.getFont(context, R.font.arimo) ?: Typeface.SANS_SERIF
        val caveatTypeface = ResourcesCompat.getFont(context, R.font.caveat) ?: Typeface.SERIF

        val inkBlack = Color.BLACK
        val borderColor = Color.parseColor("#94A3B8")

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

        // Strict Word A4 Layout Plans: ALWAYS 12pt body, 15pt bold top name, 1.15 line spacing, ~2.54cm margins.
        // Only adjust spacing (8pt -> 6pt) and balanced margins slightly if needed for 1-page fit — NEVER shrink below 12pt.
        val candidatePlans = listOf(
            PdfLayoutPlan(WORD_MARGIN_254_CM, WORD_MARGIN_254_CM, WORD_MARGIN_254_CM, 8f, 8f),
            PdfLayoutPlan(WORD_MARGIN_254_CM, WORD_MARGIN_254_CM, WORD_MARGIN_254_CM, 6f, 6f),
            PdfLayoutPlan(64f, 60f, 56f, 6f, 6f),
            PdfLayoutPlan(60f, 54f, 50f, 6f, 6f)
        )
        val chosenPlan = candidatePlans.firstOrNull { plan ->
            measureDocumentHeight(
                context = context,
                typeface = arimoTypeface,
                parsed = parsed,
                rawLetterText = letterText,
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                standard = standard,
                layoutConfig = layoutConfig,
                jobInfo = jobInfo,
                plan = plan
            ) <= (A4_HEIGHT - plan.marginTop - plan.marginBottom)
        } ?: candidatePlans.first()

        val marginH = chosenPlan.marginH
        val contentWidth = (A4_WIDTH - marginH * 2).toInt()

        val topNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(arimoTypeface, Typeface.BOLD)
            textSize = WORD_TOP_NAME_SIZE
            color = inkBlack
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(arimoTypeface, Typeface.BOLD)
            textSize = WORD_BODY_SIZE
            color = inkBlack
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = arimoTypeface
            textSize = WORD_BODY_SIZE
            color = inkBlack
        }
        val signatureScriptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = caveatTypeface
            textSize = 22f
            color = inkBlack
        }
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkBlack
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
        var y = chosenPlan.marginTop

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > A4_HEIGHT - chosenPlan.marginBottom) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = chosenPlan.marginTop
            }
        }

        fun drawWrapped(
            text: String,
            paint: TextPaint,
            width: Int = contentWidth,
            x: Float = marginH,
            alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
            extraBottomSpace: Float = 6f,
            underline: Boolean = false
        ) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(alignment)
                .setLineSpacing(0f, WORD_LINE_SPACING)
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

        // 1. Applicant's name (15pt bold) and address (12pt), 2. Date (12pt)
        drawWrapped(personalInfo.fullName, topNamePaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 2f)
        candidateAddressLines.forEach { addrLine ->
            drawWrapped(addrLine, bodyPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 1f)
        }
        if (cleanDate.isNotBlank()) {
            y += 6f
            drawWrapped(cleanDate, bodyPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = chosenPlan.sectionGap)
        } else {
            y += 6f
        }

        // 3. Recipient's organisation and address (12pt)
        if (employerLines.isNotEmpty()) {
            employerLines.forEachIndexed { index, empLine ->
                val isLast = index == employerLines.lastIndex
                drawWrapped(
                    text = empLine,
                    paint = if (index == 0) boldPaint else bodyPaint,
                    width = (contentWidth * 0.65f).toInt(),
                    extraBottomSpace = if (isLast) chosenPlan.sectionGap else 1f
                )
            }
        }

        // 4. Salutation (12pt)
        if (cleanSalutation.isNotBlank()) {
            drawWrapped(cleanSalutation, bodyPaint, extraBottomSpace = chosenPlan.sectionGap)
        }

        // 5. Subject heading in bold underlined (12pt bold)
        if (cleanSubject.isNotBlank()) {
            drawWrapped(
                text = cleanSubject.uppercase(),
                paint = boldPaint,
                extraBottomSpace = chosenPlan.sectionGap,
                underline = true
            )
        }

        // 6. Main letter paragraphs (12pt, 1.15 line spacing, 6-8pt paragraph spacing)
        bodyParagraphs.forEach { trimmed ->
            val isRefHeading = LetterParser.isSubjectLine(trimmed) && !trimmed.contains('\n')
            drawWrapped(
                text = trimmed,
                paint = if (isRefHeading) boldPaint else bodyPaint,
                extraBottomSpace = chosenPlan.paragraphGap,
                underline = isRefHeading
            )
        }

        // 7. Complimentary closing (12pt)
        if (cleanClosing.isNotBlank()) {
            y += 2f
            drawWrapped(cleanClosing, bodyPaint, extraBottomSpace = 4f)
        }

        // 8. Signature space & 9. Applicant's full name and contact details (12pt)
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
            y += 16f
            canvas.drawLine(marginH, y, marginH + 130f, y, dividerPaint)
            y += 10f
        }

        drawWrapped(personalInfo.fullName, boldPaint, extraBottomSpace = 1f)
        if (personalInfo.phone.isNotBlank()) drawWrapped("Phone: ${personalInfo.phone}", bodyPaint, extraBottomSpace = 1f)
        if (personalInfo.email.isNotBlank()) drawWrapped("Email: ${personalInfo.email}", bodyPaint, extraBottomSpace = 1f)
        if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
            standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
            professionalInfo.currentPosition.isNotBlank()
        ) {
            drawWrapped(professionalInfo.currentPosition, bodyPaint, extraBottomSpace = 1f)
        }

        document.finishPage(page)
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
