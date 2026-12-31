package com.example.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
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
import com.example.model.TargetLanguage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object PdfLetterExporter {

    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842

    // Exact point conversions (72 pt = 25.4 mm):
    // 8 mm = 22.68 pt -> printable content width = 595 - 45.36 = 549.64 pt (~92.4% of A4 width)
    const val MARGIN_LEFT_RIGHT_8_MM = 22.68f
    const val MARGIN_TOP_BOTTOM_PT = 38f
    const val BODY_FONT_SIZE_PT = 15f
    const val META_FONT_SIZE_PT = 14f
    const val SUBJECT_FONT_SIZE_PT = 14f
    const val TOP_NAME_FONT_SIZE_PT = 16f
    const val LINE_SPACING_MULT = 1.25f
    const val BASE_PARAGRAPH_GAP_PT = 15f
    const val BASE_SECTION_GAP_PT = 13f
    const val MAX_PARAGRAPH_GAP_PT = 24f
    const val MAX_SECTION_GAP_PT = 21f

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

    data class SavedPdfResult(
        val fileName: String,
        val uri: Uri
    )

    /**
     * Automatically saves the PDF directly into the device Downloads folder
     * without launching a file picker or requesting broad storage permissions.
     */
    fun savePdfToDownloads(
        context: Context,
        fileName: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        letterText: String,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo = JobInfo()
    ): Result<SavedPdfResult> = runCatching {
        val bytes = buildPdfBytes(context, personalInfo, professionalInfo, letterText, standard, layoutConfig, jobInfo)
        val safeName = fileName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                ?: error("Could not create download entry")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Could not open download output stream")
                contentValues.clear()
                contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, contentValues, null, null)
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
            SavedPdfResult(fileName = safeName, uri = itemUri)
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads")
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, safeName)
            FileOutputStream(target).use { out ->
                out.write(bytes)
                out.flush()
            }
            val fileUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            SavedPdfResult(fileName = safeName, uri = fileUri)
        }
    }

    /**
     * Opens the saved PDF document with the user's preferred PDF viewer app.
     * Uses ClipData + FLAG_GRANT_READ_URI_PERMISSION for reliable cross-app access.
     */
    fun openPdfDocument(
        context: Context,
        uri: Uri,
        title: String? = null
    ): Boolean {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            clipData = ClipData.newRawUri(title ?: "PDF Document", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(viewIntent)
            true
        }.getOrElse {
            runCatching {
                val chooser = Intent.createChooser(viewIntent, title ?: "Fungua PDF").apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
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

    internal data class PdfLayoutPlan(
        val marginH: Float,
        val marginTop: Float,
        val marginBottom: Float,
        val paragraphGap: Float,
        val sectionGap: Float,
        val signatureTopGap: Float = 16f
    )

    private val defaultPlans = listOf(
        PdfLayoutPlan(MARGIN_LEFT_RIGHT_8_MM, MARGIN_TOP_BOTTOM_PT, 34f, BASE_PARAGRAPH_GAP_PT, BASE_SECTION_GAP_PT, 18f),
        PdfLayoutPlan(MARGIN_LEFT_RIGHT_8_MM, 32f, 28f, 11f, 10f, 15f),
        PdfLayoutPlan(MARGIN_LEFT_RIGHT_8_MM, 26f, 24f, 8f, 7f, 12f)
    )

    private val autoCondenseWordBudgets = listOf(190, 175, 160, 145, 130, 115, 100)

    /**
     * Smoothly distributes spare vertical space across top/bottom margins and paragraph/section gaps
     * so shorter letters occupy the A4 page naturally without looking cramped at the top.
     */
    internal fun balanceVerticalSpacing(spareHeight: Float): PdfLayoutPlan {
        val base = defaultPlans.first()
        if (spareHeight <= 24f) return base
        val ratio = (spareHeight / 300f).coerceIn(0f, 1f)
        return PdfLayoutPlan(
            marginH = MARGIN_LEFT_RIGHT_8_MM,
            marginTop = (base.marginTop + 18f * ratio).coerceAtMost(56f),
            marginBottom = (base.marginBottom + 12f * ratio).coerceAtMost(46f),
            paragraphGap = (base.paragraphGap + 9f * ratio).coerceAtMost(MAX_PARAGRAPH_GAP_PT),
            sectionGap = (base.sectionGap + 8f * ratio).coerceAtMost(MAX_SECTION_GAP_PT),
            signatureTopGap = (base.signatureTopGap + 10f * ratio).coerceAtMost(28f)
        )
    }

    private fun resolveOnePageBodyAndPlan(
        typeface: Typeface,
        parsed: com.example.model.ParsedLetter,
        rawLetterText: String,
        baseCleanBody: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        standard: RegionalStandard,
        layoutConfig: DocumentLayoutConfig,
        jobInfo: JobInfo
    ): Pair<String, PdfLayoutPlan> {
        // 1. Try baseline spacious plan first and gently expand vertical spacing if extra room exists.
        val baselinePlan = defaultPlans.first()
        val baselineAvailable = A4_HEIGHT - baselinePlan.marginTop - baselinePlan.marginBottom
        val baselineHeight = measureDocumentHeight(
            typeface = typeface,
            parsed = parsed,
            rawLetterText = rawLetterText,
            overrideBody = baseCleanBody,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo,
            plan = baselinePlan
        )
        if (baselineHeight <= baselineAvailable) {
            val spare = baselineAvailable - baselineHeight
            val expanded = balanceVerticalSpacing(spare)
            val expandedHeight = measureDocumentHeight(
                typeface = typeface,
                parsed = parsed,
                rawLetterText = rawLetterText,
                overrideBody = baseCleanBody,
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                standard = standard,
                layoutConfig = layoutConfig,
                jobInfo = jobInfo,
                plan = expanded
            )
            val expandedAvailable = A4_HEIGHT - expanded.marginTop - expanded.marginBottom
            return baseCleanBody to if (expandedHeight <= expandedAvailable) expanded else baselinePlan
        }

        // 2. Try slightly tighter vertical spacing (never shrinking fonts or changing 8 mm margins / 1.25 spacing).
        defaultPlans.drop(1).forEach { plan ->
            val h = measureDocumentHeight(
                typeface = typeface,
                parsed = parsed,
                rawLetterText = rawLetterText,
                overrideBody = baseCleanBody,
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                standard = standard,
                layoutConfig = layoutConfig,
                jobInfo = jobInfo,
                plan = plan
            )
            if (h <= A4_HEIGHT - plan.marginTop - plan.marginBottom) {
                return baseCleanBody to plan
            }
        }

        // 3. Still taller than 1 A4 page -> shorten repetitive wording while keeping exact font sizes intact.
        val tightPlan = defaultPlans.last()
        val tightAvailable = A4_HEIGHT - tightPlan.marginTop - tightPlan.marginBottom
        var bestBody = baseCleanBody
        for (budget in autoCondenseWordBudgets) {
            val condensed = LetterParser.condenseBodyForOnePage(baseCleanBody, maxWords = budget)
            bestBody = condensed
            val hTight = measureDocumentHeight(
                typeface = typeface,
                parsed = parsed,
                rawLetterText = rawLetterText,
                overrideBody = condensed,
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                standard = standard,
                layoutConfig = layoutConfig,
                jobInfo = jobInfo,
                plan = tightPlan
            )
            if (hTight <= tightAvailable) {
                val hBase = measureDocumentHeight(
                    typeface = typeface,
                    parsed = parsed,
                    rawLetterText = rawLetterText,
                    overrideBody = condensed,
                    personalInfo = personalInfo,
                    professionalInfo = professionalInfo,
                    standard = standard,
                    layoutConfig = layoutConfig,
                    jobInfo = jobInfo,
                    plan = baselinePlan
                )
                return condensed to if (hBase <= baselineAvailable) baselinePlan else tightPlan
            }
        }
        return bestBody to tightPlan
    }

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
        val rawBodyText = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
        val (resolvedBody, chosenPlan) = resolveOnePageBodyAndPlan(
            typeface = arimoTypeface,
            parsed = parsed,
            rawLetterText = letterText,
            baseCleanBody = rawBodyText,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo
        )
        val height = measureDocumentHeight(
            typeface = arimoTypeface,
            parsed = parsed,
            rawLetterText = letterText,
            overrideBody = resolvedBody,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo,
            plan = chosenPlan
        )
        return if (height <= (A4_HEIGHT - chosenPlan.marginTop - chosenPlan.marginBottom)) 1 else 2
    }

    private fun normalizeParagraphs(cleanBody: String): List<String> {
        return cleanBody
            .split(Regex("\n\\s*\n"))
            .map { para ->
                para.lines()
                    .joinToString("\n") { it.trimStart() }
                    .trim()
            }
            .filter { it.isNotEmpty() }
    }

    private fun measureDocumentHeight(
        typeface: Typeface,
        parsed: com.example.model.ParsedLetter,
        rawLetterText: String,
        overrideBody: String? = null,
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
        val rawBodyText = overrideBody ?: LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetterText)
        val rawClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)
        val isSwahili = rawSubject.startsWith("YAH", ignoreCase = true) ||
            rawClosing.contains("Wako", ignoreCase = true) ||
            rawBodyText.startsWith("Tafadhali rejea", ignoreCase = true)
        val cleanSubject = if (rawSubject.isNotBlank()) {
            LetterParser.formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else if (jobInfo.jobTitle.isNotBlank()) {
            if (isSwahili) "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().uppercase()}"
            else LetterParser.formatSubjectHeading("", jobInfo.jobTitle)
        } else {
            ""
        }
        val cleanBody = if (rawBodyText.isBlank()) {
            LetterParser.buildFallbackBody(
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                jobInfo = jobInfo,
                targetLanguage = if (isSwahili) TargetLanguage.SWAHILI else TargetLanguage.ENGLISH
            )
        } else {
            rawBodyText
        }
        val cleanClosing = rawClosing.ifBlank {
            if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
        }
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
        val bodyParagraphs = normalizeParagraphs(cleanBody)

        val topNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = TOP_NAME_FONT_SIZE_PT
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = META_FONT_SIZE_PT
        }
        val metaBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = META_FONT_SIZE_PT
        }
        val subjectBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = SUBJECT_FONT_SIZE_PT
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = BODY_FONT_SIZE_PT
        }
        val bodyBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = BODY_FONT_SIZE_PT
        }

        fun wrappedHeight(text: String, paint: TextPaint, width: Int, extraBottom: Float): Float {
            if (text.isBlank()) return 0f
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, LINE_SPACING_MULT)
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
            total += wrappedHeight(line, metaPaint, contentWidth, 1.5f)
        }
        if (cleanDate.isNotBlank()) {
            total += 5f + wrappedHeight(cleanDate, metaPaint, contentWidth, plan.sectionGap)
        } else {
            total += 5f
        }

        if (employerLines.isNotEmpty()) {
            employerLines.forEachIndexed { index, empLine ->
                val isLast = index == employerLines.lastIndex
                total += wrappedHeight(
                    text = empLine,
                    paint = if (index == 0) metaBoldPaint else metaPaint,
                    width = contentWidth,
                    extraBottom = if (isLast) plan.sectionGap else 1.5f
                )
            }
        }

        if (cleanSalutation.isNotBlank()) {
            total += wrappedHeight(cleanSalutation, bodyPaint, contentWidth, plan.sectionGap)
        }

        if (cleanSubject.isNotBlank()) {
            total += wrappedHeight(cleanSubject.uppercase(), subjectBoldPaint, contentWidth, plan.sectionGap)
        }

        bodyParagraphs.forEach { para ->
            val isRef = LetterParser.isSubjectLine(para) && !para.contains('\n')
            total += wrappedHeight(
                text = para,
                paint = if (isRef) subjectBoldPaint else bodyPaint,
                width = contentWidth,
                extraBottom = plan.paragraphGap
            )
        }

        if (cleanClosing.isNotBlank()) {
            total += 4f + wrappedHeight(cleanClosing, bodyPaint, contentWidth, 6f)
        }

        val hasUploadedSig = layoutConfig.signatureMode == SignatureMode.UPLOADED && personalInfo.signatureImagePath.isNotBlank()
        val sigBmp = if (hasUploadedSig) runCatching { BitmapFactory.decodeFile(personalInfo.signatureImagePath) }.getOrNull() else null
        total += when {
            sigBmp != null -> {
                val maxH = 38f
                val ratio = sigBmp.width.toFloat() / sigBmp.height.coerceAtLeast(1)
                val drawW = (maxH * ratio).coerceAtMost(130f)
                (drawW / ratio) + 8f
            }
            personalInfo.signatureText.isNotBlank() -> plan.signatureTopGap + 14f
            else -> plan.signatureTopGap + 12f
        }

        total += wrappedHeight(personalInfo.fullName, metaBoldPaint, contentWidth, 1.5f)
        if (personalInfo.phone.isNotBlank()) {
            total += wrappedHeight("Phone: ${personalInfo.phone}", metaPaint, contentWidth, 1.5f)
        }
        if (personalInfo.email.isNotBlank()) {
            total += wrappedHeight("Email: ${personalInfo.email}", metaPaint, contentWidth, 1.5f)
        }
        if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
            standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
            professionalInfo.currentPosition.isNotBlank()
        ) {
            total += wrappedHeight(professionalInfo.currentPosition, metaPaint, contentWidth, 1.5f)
        }
        return total
    }

    internal fun buildPdfBytes(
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
        val rawBodyText = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
        val rawClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)
        val isSwahili = rawSubject.startsWith("YAH", ignoreCase = true) ||
            rawClosing.contains("Wako", ignoreCase = true) ||
            rawBodyText.startsWith("Tafadhali rejea", ignoreCase = true)
        val cleanSubject = if (rawSubject.isNotBlank()) {
            LetterParser.formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else if (jobInfo.jobTitle.isNotBlank()) {
            if (isSwahili) "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().uppercase()}"
            else LetterParser.formatSubjectHeading("", jobInfo.jobTitle)
        } else {
            ""
        }
        val cleanBody = if (rawBodyText.isBlank()) {
            LetterParser.buildFallbackBody(
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                jobInfo = jobInfo,
                targetLanguage = if (isSwahili) TargetLanguage.SWAHILI else TargetLanguage.ENGLISH
            )
        } else {
            rawBodyText
        }
        val cleanClosing = rawClosing.ifBlank {
            if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
        }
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

        // Exact A4 specifications:
        // 8 mm left/right margins (22.68 pt, 549.64 pt content width = 92.4% of A4),
        // 16 pt bold applicant name, 15 pt body/salutation/closing, 14 pt bold subject,
        // 14 pt addresses/date/contact, 1.25 line spacing, balanced vertical spacing & 1-page fit.
        val (resolvedBody, chosenPlan) = resolveOnePageBodyAndPlan(
            typeface = arimoTypeface,
            parsed = parsed,
            rawLetterText = letterText,
            baseCleanBody = cleanBody,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            layoutConfig = layoutConfig,
            jobInfo = jobInfo
        )
        val bodyParagraphs = normalizeParagraphs(resolvedBody)

        val hasUploadedSig = layoutConfig.signatureMode == SignatureMode.UPLOADED && personalInfo.signatureImagePath.isNotBlank()
        val signatureBitmap = if (hasUploadedSig) {
            runCatching { BitmapFactory.decodeFile(personalInfo.signatureImagePath) }.getOrNull()
        } else {
            null
        }

        val marginH = chosenPlan.marginH
        val contentWidth = (A4_WIDTH - marginH * 2).toInt()

        val topNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(arimoTypeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = TOP_NAME_FONT_SIZE_PT
            color = inkBlack
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = arimoTypeface
            textSize = META_FONT_SIZE_PT
            color = inkBlack
        }
        val metaBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(arimoTypeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = META_FONT_SIZE_PT
            color = inkBlack
        }
        val subjectBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(arimoTypeface, Typeface.BOLD)
            isFakeBoldText = true
            textSize = SUBJECT_FONT_SIZE_PT
            color = inkBlack
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = arimoTypeface
            textSize = BODY_FONT_SIZE_PT
            color = inkBlack
        }
        val signatureScriptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = caveatTypeface
            textSize = 23f
            color = inkBlack
        }
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkBlack
            strokeWidth = 1.0f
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
                .setLineSpacing(0f, LINE_SPACING_MULT)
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
                    val underlineY = baseline + 2.3f
                    canvas.drawLine(drawX, underlineY, drawX + textWidth, underlineY, underlinePaint)
                }
                y += lineHeight
            }
            y += extraBottomSpace
        }

        // 1. Applicant's name (16 pt bold) and return address (14 pt), right-aligned
        drawWrapped(personalInfo.fullName, topNamePaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 2f)
        candidateAddressLines.forEach { addrLine ->
            drawWrapped(addrLine, metaPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = 1.5f)
        }
        // 2. Date (14 pt), right-aligned
        if (cleanDate.isNotBlank()) {
            y += 5f
            drawWrapped(cleanDate, metaPaint, alignment = Layout.Alignment.ALIGN_OPPOSITE, extraBottomSpace = chosenPlan.sectionGap)
        } else {
            y += 5f
        }

        // 3. Recipient's organisation and address (14 pt, company bold), left-aligned across full width
        if (employerLines.isNotEmpty()) {
            employerLines.forEachIndexed { index, empLine ->
                val isLast = index == employerLines.lastIndex
                drawWrapped(
                    text = empLine,
                    paint = if (index == 0) metaBoldPaint else metaPaint,
                    width = contentWidth,
                    extraBottomSpace = if (isLast) chosenPlan.sectionGap else 1.5f
                )
            }
        }

        // 4. Salutation (15 pt), left-aligned
        if (cleanSalutation.isNotBlank()) {
            drawWrapped(cleanSalutation, bodyPaint, extraBottomSpace = chosenPlan.sectionGap)
        }

        // 5. Subject heading in 14 pt bold underlined, left-aligned
        if (cleanSubject.isNotBlank()) {
            drawWrapped(
                text = cleanSubject.uppercase(),
                paint = subjectBoldPaint,
                extraBottomSpace = chosenPlan.sectionGap,
                underline = true
            )
        }

        // 6. Main letter paragraphs (Arial 15 pt, 1.25 line spacing, left-aligned across full 8 mm margin width)
        bodyParagraphs.forEach { trimmed ->
            val isRefHeading = LetterParser.isSubjectLine(trimmed) && !trimmed.contains('\n')
            drawWrapped(
                text = trimmed,
                paint = if (isRefHeading) subjectBoldPaint else bodyPaint,
                extraBottomSpace = chosenPlan.paragraphGap,
                underline = isRefHeading
            )
        }

        // 7. Complimentary closing (15 pt), left-aligned
        if (cleanClosing.isNotBlank()) {
            y += 4f
            drawWrapped(cleanClosing, bodyPaint, extraBottomSpace = 6f)
        }

        // 8. Signature space & 9. Applicant's full name and contact details (14 pt), visible & left-aligned
        ensureSpace(78f)
        if (signatureBitmap != null) {
            val maxH = 38f
            val ratio = signatureBitmap.width.toFloat() / signatureBitmap.height.coerceAtLeast(1)
            val drawW = (maxH * ratio).coerceAtMost(130f)
            val drawH = drawW / ratio
            val destRect = Rect(marginH.toInt(), y.toInt(), (marginH + drawW).toInt(), (y + drawH).toInt())
            canvas.drawBitmap(signatureBitmap, null, destRect, null)
            y += drawH + 8f
        } else if (personalInfo.signatureText.isNotBlank()) {
            canvas.save()
            canvas.rotate(-2f, marginH, y + chosenPlan.signatureTopGap + 2f)
            canvas.drawText(personalInfo.signatureText, marginH, y + chosenPlan.signatureTopGap + 4f, signatureScriptPaint)
            canvas.restore()
            y += chosenPlan.signatureTopGap + 14f
        } else {
            y += chosenPlan.signatureTopGap
            canvas.drawLine(marginH, y, marginH + 140f, y, dividerPaint)
            y += 12f
        }

        drawWrapped(personalInfo.fullName, metaBoldPaint, extraBottomSpace = 1.5f)
        if (personalInfo.phone.isNotBlank()) drawWrapped("Phone: ${personalInfo.phone}", metaPaint, extraBottomSpace = 1.5f)
        if (personalInfo.email.isNotBlank()) drawWrapped("Email: ${personalInfo.email}", metaPaint, extraBottomSpace = 1.5f)
        if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
            standard != RegionalStandard.EAST_AFRICAN_FORMAL &&
            professionalInfo.currentPosition.isNotBlank()
        ) {
            drawWrapped(professionalInfo.currentPosition, metaPaint, extraBottomSpace = 1.5f)
        }

        document.finishPage(page)
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
