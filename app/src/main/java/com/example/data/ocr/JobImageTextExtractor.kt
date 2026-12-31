package com.example.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrBlockData(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class ImageOcrResult(
    val extractedText: String,
    val lineCount: Int,
    val wordCount: Int,
    val previewBitmap: Bitmap? = null
)

class NoReadableTextException(
    message: String = "Hakuna maandishi yaliyopatikana kwenye picha hii. Jaribu picha iliyo wazi zaidi."
) : Exception(message)

object JobImageTextExtractor {

    private const val MAX_PREVIEW_PX = 420
    private const val MAX_OCR_BITMAP_PX = 2048

    suspend fun extractTextFromUri(
        context: Context,
        uri: Uri
    ): ImageOcrResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val inputImage = try {
            InputImage.fromFilePath(appContext, uri)
        } catch (oom: OutOfMemoryError) {
            val scaled = decodeSampledBitmap(appContext, uri, MAX_OCR_BITMAP_PX)
                ?: throw IllegalStateException("Imeshindikana kufungua picha hii.")
            InputImage.fromBitmap(scaled, 0)
        } catch (e: Exception) {
            val scaled = decodeSampledBitmap(appContext, uri, MAX_OCR_BITMAP_PX)
                ?: throw IllegalStateException("Imeshindikana kusoma picha iliyochaguliwa.", e)
            InputImage.fromBitmap(scaled, 0)
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val visionText: Text = try {
            recognizer.process(inputImage).awaitTask()
        } catch (e: CancellationException) {
            throw e
        } finally {
            recognizer.close()
        }

        val blocks = visionText.textBlocks.mapNotNull { block ->
            val box = block.boundingBox ?: return@mapNotNull null
            val blockText = block.lines.joinToString("\n") { it.text.trim() }.trim()
            if (blockText.isBlank()) return@mapNotNull null
            OcrBlockData(
                text = blockText,
                left = box.left,
                top = box.top,
                right = box.right,
                bottom = box.bottom
            )
        }

        val cleanedText = if (blocks.isNotEmpty()) {
            normalizeAndOrderOcrBlocks(blocks)
        } else {
            cleanupExtractedText(visionText.text)
        }

        if (cleanedText.isBlank()) {
            throw NoReadableTextException()
        }

        val lines = cleanedText.lines().count { it.isNotBlank() }
        val words = cleanedText.split(Regex("\\s+")).count { it.isNotBlank() }
        val preview = runCatching {
            decodeSampledBitmap(appContext, uri, MAX_PREVIEW_PX)
        }.getOrNull()

        ImageOcrResult(
            extractedText = cleanedText,
            lineCount = lines,
            wordCount = words,
            previewBitmap = preview
        )
    }

    /**
     * Orders OCR text blocks into natural top-to-bottom, left-to-right reading order
     * using dynamic row-band tolerance so slightly tilted photos still read cleanly.
     */
    internal fun normalizeAndOrderOcrBlocks(blocks: List<OcrBlockData>): String {
        if (blocks.isEmpty()) return ""
        val avgHeight = blocks
            .map { (it.bottom - it.top).coerceAtLeast(12) }
            .average()
            .toInt()
            .coerceAtLeast(16)
        val rowBand = (avgHeight * 0.45).toInt().coerceAtLeast(12)

        val sorted = blocks.sortedWith(
            Comparator { a, b ->
                val bandDiff = (a.top / rowBand) - (b.top / rowBand)
                if (bandDiff != 0) bandDiff else a.left - b.left
            }
        )

        val rawCombined = buildString {
            var prevBottom = -1
            sorted.forEachIndexed { index, block ->
                if (index > 0) {
                    val verticalGap = block.top - prevBottom
                    if (verticalGap > avgHeight * 0.35) {
                        append("\n\n")
                    } else {
                        append("\n")
                    }
                }
                append(block.text)
                prevBottom = maxOf(prevBottom, block.bottom)
            }
        }
        return cleanupExtractedText(rawCombined)
    }

    /**
     * Cleans raw OCR output while keeping paragraph breaks, headings, and bullet points intact.
     */
    internal fun cleanupExtractedText(rawText: String): String {
        if (rawText.isBlank()) return ""

        // Rejoin words split across lines by trailing hyphens (e.g., "manage-\nment")
        val dehyphenated = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("([A-Za-zÀ-ÿ])\\-\\s*\\n\\s*([A-Za-zÀ-ÿ])"), "$1$2")

        val rawLines = dehyphenated.lines()
        val resultLines = mutableListOf<String>()
        var consecutiveBlank = 0

        for (rawLine in rawLines) {
            val normalizedLine = rawLine
                .replace(Regex("[\\t ]+"), " ")
                .replace(Regex("^[•▪◦●◆►]\\s*"), "• ")
                .trim()

            if (normalizedLine.isEmpty()) {
                consecutiveBlank++
                if (consecutiveBlank == 1 && resultLines.isNotEmpty()) {
                    resultLines.add("")
                }
                continue
            }

            consecutiveBlank = 0
            resultLines.add(normalizedLine)
        }

        while (resultLines.isNotEmpty() && resultLines.last().isEmpty()) {
            resultLines.removeAt(resultLines.lastIndex)
        }

        return resultLines.joinToString("\n").trim()
    }

    private fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }
            addOnFailureListener { exception ->
                if (continuation.isActive) {
                    continuation.resumeWithException(exception)
                }
            }
            addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.cancel()
                }
            }
        }
}
