package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.DocumentLayoutConfig
import com.example.model.GeneratedLetterPackage
import com.example.model.MergeDocumentItem
import com.example.model.MergeDocumentRole
import com.example.model.MergeProgressState
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.buildMergedDocumentFilename
import com.example.model.formatPoBoxForLanguage
import com.example.model.localizeJobInfoForLanguage
import com.example.model.localizePersonalInfoForLanguage
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Zero-dependency offline PDF & Image Merge engine using Android's PdfRenderer + PdfDocument.
 * Merges PDFs and image certificates (JPG/PNG/WebP) into a single high-quality A4 PDF
 * without adding heavy native libraries or requesting broad storage permissions.
 */
object PdfMergeEngine {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val PDF_RENDER_MAX_DIM_PX = 1850
    private const val IMAGE_MAX_DIM_PX = 2000
    private const val IMAGE_PAGE_MARGIN_PT = 16f

    /**
     * Reads metadata (name, size, mime type, page count) from a user-selected document URI.
     */
    fun inspectDocument(
        context: Context,
        uri: Uri,
        role: MergeDocumentRole,
        isAutoAttachedLetter: Boolean = false
    ): Result<MergeDocumentItem> = runCatching {
        val resolver = context.contentResolver
        var displayName = ""
        var sizeBytes = 0L

        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx).orEmpty()
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }

        if (displayName.isBlank()) {
            displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                ?: "${role.labelEn}_${System.currentTimeMillis() % 10_000}"
        }

        val mimeType = resolver.getType(uri).orEmpty().ifBlank {
            guessMimeType(displayName)
        }
        val isPdf = mimeType.contains("pdf", ignoreCase = true) ||
            displayName.endsWith(".pdf", ignoreCase = true) ||
            hasPdfHeader(context, uri)

        val pageCount = if (isPdf) {
            readPdfPageCount(context, uri)
        } else {
            // Verify the selected image is readable
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                error("Faili hili haliwezi kusomwa kama PDF au picha.")
            }
            1
        }

        MergeDocumentItem(
            id = UUID.randomUUID().toString(),
            role = role,
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = if (isPdf) "application/pdf" else mimeType.ifBlank { "image/*" },
            pageCount = pageCount.coerceAtLeast(1),
            sizeBytes = sizeBytes,
            isPdf = isPdf,
            isAutoAttachedLetter = isAutoAttachedLetter
        )
    }

    /**
     * Generates a lightweight, crisp thumbnail bitmap for the preview/reorder card.
     */
    fun renderThumbnail(
        context: Context,
        item: MergeDocumentItem,
        maxWidthPx: Int = 180
    ): Bitmap? = runCatching {
        val uri = Uri.parse(item.uriString)
        if (item.isPdf) {
            openParcelFileDescriptor(context, uri)?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@runCatching null
                    renderer.openPage(0).use { page ->
                        val scale = maxWidthPx.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetW = (page.width * scale).roundToInt().coerceIn(64, maxWidthPx)
                        val targetH = (page.height * scale).roundToInt().coerceIn(64, (maxWidthPx * 1.6f).roundToInt())
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } else {
            decodeSampledOrientedBitmap(context, uri, maxDimPx = maxWidthPx * 2)
        }
    }.getOrNull()

    /**
     * Renders an existing generated letter package directly into a cached PDF and returns
     * it as a pre-attached [MergeDocumentItem] for Step 1 (Barua).
     */
    fun exportLetterPackageToTempPdf(
        context: Context,
        pkg: GeneratedLetterPackage,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        layoutConfig: DocumentLayoutConfig,
        overrideLetterText: String? = null
    ): Result<MergeDocumentItem> = runCatching {
        val localizedPersonal = localizePersonalInfoForLanguage(personalInfo, pkg.targetLanguage)
        val localizedJob = localizeJobInfoForLanguage(pkg.jobInfo, pkg.targetLanguage)
        val rawText = overrideLetterText ?: pkg.applicationLetter
        val localizedText = formatPoBoxForLanguage(rawText, pkg.targetLanguage)

        val bytes = PdfLetterExporter.buildPdfBytes(
            context = context,
            personalInfo = localizedPersonal,
            professionalInfo = professionalInfo,
            letterText = localizedText,
            standard = pkg.regionalStandard,
            layoutConfig = layoutConfig,
            jobInfo = localizedJob
        )

        val mergeDir = File(context.cacheDir, "exports/merge_sources").apply { mkdirs() }
        val suggestedName = PdfLetterExporter.buildSuggestedFilename(
            fullName = localizedPersonal.fullName.ifBlank { pkg.jobInfo.jobTitle },
            isApplicationLetter = true
        )
        val safeName = suggestedName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
        val tempFile = File(mergeDir, "letter_${pkg.id.take(8)}_$safeName")
        FileOutputStream(tempFile).use { out ->
            out.write(bytes)
            out.flush()
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        val pageCount = readPdfPageCount(context, uri)
        MergeDocumentItem(
            id = "auto_letter_${pkg.id}",
            role = MergeDocumentRole.LETTER,
            uriString = uri.toString(),
            displayName = safeName,
            mimeType = "application/pdf",
            pageCount = pageCount.coerceAtLeast(1),
            sizeBytes = bytes.size.toLong(),
            isPdf = true,
            isAutoAttachedLetter = true
        )
    }

    /**
     * Merges all [items] in their exact list order into a single A4 PDF saved in Downloads.
     * Supports mixing multi-page PDFs and image certificates (JPG/PNG/WebP).
     */
    suspend fun mergeToDownloads(
        context: Context,
        items: List<MergeDocumentItem>,
        onProgress: (MergeProgressState) -> Unit
    ): Result<PdfLetterExporter.SavedPdfResult> = runCatching {
        require(items.isNotEmpty()) { "Ongeza angalau document moja kabla ya kuunganisha." }

        val totalDocs = items.size
        val totalPages = items.sumOf { it.pageCount.coerceAtLeast(1) }.coerceAtLeast(1)
        var globalPage = 0

        onProgress(
            MergeProgressState(
                isMerging = true,
                currentDocumentIndex = 0,
                totalDocuments = totalDocs,
                currentPageGlobal = 0,
                totalPages = totalPages,
                currentFileName = items.first().displayName,
                stageText = "Inaandaa nyaraka zako..."
            )
        )
        delay(220L)

        val mergedDoc = PdfDocument()
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            items.forEachIndexed { docIdx, item ->
                val uri = Uri.parse(item.uriString)
                if (item.isPdf) {
                    openParcelFileDescriptor(context, uri)?.use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = renderer.pageCount.coerceAtLeast(0)
                            for (pageIdx in 0 until count) {
                                globalPage += 1
                                onProgress(
                                    MergeProgressState(
                                        isMerging = true,
                                        currentDocumentIndex = docIdx + 1,
                                        totalDocuments = totalDocs,
                                        currentPageGlobal = globalPage,
                                        totalPages = totalPages,
                                        currentFileName = item.displayName,
                                        stageText = "Inaunganisha ${item.role.labelSw}: ukurasa $globalPage kati ya $totalPages"
                                    )
                                )
                                renderer.openPage(pageIdx).use { srcPage ->
                                    val isLandscape = srcPage.width > srcPage.height
                                    val destW = if (isLandscape) A4_HEIGHT_PT else A4_WIDTH_PT
                                    val destH = if (isLandscape) A4_WIDTH_PT else A4_HEIGHT_PT

                                    val longest = max(srcPage.width, srcPage.height).coerceAtLeast(1)
                                    val renderScale = (PDF_RENDER_MAX_DIM_PX.toFloat() / longest.toFloat())
                                        .coerceIn(1.2f, 2.5f)
                                    val bmpW = (srcPage.width * renderScale).roundToInt().coerceAtLeast(1)
                                    val bmpH = (srcPage.height * renderScale).roundToInt().coerceAtLeast(1)

                                    val pageBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                    try {
                                        pageBitmap.eraseColor(Color.WHITE)
                                        srcPage.render(pageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        val pageInfo = PdfDocument.PageInfo.Builder(destW, destH, globalPage).create()
                                        val destPage = mergedDoc.startPage(pageInfo)
                                        drawBitmapFittedCentered(
                                            canvas = destPage.canvas,
                                            bitmap = pageBitmap,
                                            destWidth = destW.toFloat(),
                                            destHeight = destH.toFloat(),
                                            marginPt = 0f,
                                            paint = drawPaint
                                        )
                                        mergedDoc.finishPage(destPage)
                                    } finally {
                                        pageBitmap.recycle()
                                    }
                                }
                                delay(90L)
                            }
                        }
                    } ?: error("Imeshindikana kufungua faili: ${item.displayName}")
                } else {
                    globalPage += 1
                    onProgress(
                        MergeProgressState(
                            isMerging = true,
                            currentDocumentIndex = docIdx + 1,
                            totalDocuments = totalDocs,
                            currentPageGlobal = globalPage,
                            totalPages = totalPages,
                            currentFileName = item.displayName,
                            stageText = "Inaunganisha ${item.role.labelSw}: ukurasa $globalPage kati ya $totalPages"
                        )
                    )
                    val imgBitmap = decodeSampledOrientedBitmap(context, uri, maxDimPx = IMAGE_MAX_DIM_PX)
                        ?: error("Imeshindikana kusoma picha: ${item.displayName}")
                    try {
                        val isLandscape = imgBitmap.width > imgBitmap.height
                        val destW = if (isLandscape) A4_HEIGHT_PT else A4_WIDTH_PT
                        val destH = if (isLandscape) A4_WIDTH_PT else A4_HEIGHT_PT

                        val pageInfo = PdfDocument.PageInfo.Builder(destW, destH, globalPage).create()
                        val destPage = mergedDoc.startPage(pageInfo)
                        drawBitmapFittedCentered(
                            canvas = destPage.canvas,
                            bitmap = imgBitmap,
                            destWidth = destW.toFloat(),
                            destHeight = destH.toFloat(),
                            marginPt = IMAGE_PAGE_MARGIN_PT,
                            paint = drawPaint
                        )
                        mergedDoc.finishPage(destPage)
                    } finally {
                        imgBitmap.recycle()
                    }
                    delay(110L)
                }
            }

            onProgress(
                MergeProgressState(
                    isMerging = true,
                    currentDocumentIndex = totalDocs,
                    totalDocuments = totalDocs,
                    currentPageGlobal = totalPages,
                    totalPages = totalPages,
                    currentFileName = "",
                    stageText = "Inakamilisha na kuhifadhi PDF moja..."
                )
            )
            delay(260L)

            val outputBytes = ByteArrayOutputStream().use { baos ->
                mergedDoc.writeTo(baos)
                baos.toByteArray()
            }

            val letterHint = items.firstOrNull { it.role == MergeDocumentRole.LETTER }?.displayName.orEmpty()
            val fileName = buildMergedDocumentFilename(letterHint)
            saveRawPdfToDownloads(context, fileName, outputBytes)
        } finally {
            mergedDoc.close()
        }
    }

    private fun saveRawPdfToDownloads(
        context: Context,
        fileName: String,
        bytes: ByteArray
    ): PdfLetterExporter.SavedPdfResult {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
            PdfLetterExporter.SavedPdfResult(fileName = safeName, uri = itemUri)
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
            PdfLetterExporter.SavedPdfResult(fileName = safeName, uri = fileUri)
        }
    }

    private fun drawBitmapFittedCentered(
        canvas: Canvas,
        bitmap: Bitmap,
        destWidth: Float,
        destHeight: Float,
        marginPt: Float,
        paint: Paint
    ) {
        canvas.drawColor(Color.WHITE)
        val availW = (destWidth - marginPt * 2f).coerceAtLeast(1f)
        val availH = (destHeight - marginPt * 2f).coerceAtLeast(1f)
        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (destWidth - drawW) / 2f
        val top = (destHeight - drawH) / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
    }

    private fun openParcelFileDescriptor(context: Context, uri: Uri): ParcelFileDescriptor? {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")
        }.getOrNull()
    }

    private fun readPdfPageCount(context: Context, uri: Uri): Int {
        openParcelFileDescriptor(context, uri)?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                return renderer.pageCount
            }
        }
        error("Imeshindikana kusoma faili hili la PDF.")
    }

    private fun hasPdfHeader(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(5)
                val read = stream.read(buf)
                read >= 4 && String(buf, 0, read, Charsets.US_ASCII).startsWith("%PDF")
            } ?: false
        }.getOrDefault(false)
    }

    private fun guessMimeType(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            else -> ""
        }
    }

    private fun decodeSampledOrientedBitmap(
        context: Context,
        uri: Uri,
        maxDimPx: Int
    ): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimPx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return decoded
        }

        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }
}
