package com.example.model

import java.util.Locale

enum class MergeDocumentRole(
    val labelSw: String,
    val labelEn: String,
    val sortOrder: Int
) {
    LETTER("Barua", "Letter", 0),
    CERTIFICATE("Cheti", "Certificate", 1),
    CV("CV", "CV", 2)
}

data class MergeDocumentItem(
    val id: String,
    val role: MergeDocumentRole,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val isPdf: Boolean,
    val isAutoAttachedLetter: Boolean = false
)

data class MergeProgressState(
    val isMerging: Boolean = false,
    val currentDocumentIndex: Int = 0,
    val totalDocuments: Int = 0,
    val currentPageGlobal: Int = 0,
    val totalPages: Int = 0,
    val currentFileName: String = "",
    val stageText: String = ""
) {
    val fraction: Float
        get() = if (totalPages <= 0) 0f else (currentPageGlobal.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
}

/**
 * Ensures the canonical default order: Barua (first) -> Vyeti (middle) -> CV (last),
 * while preserving the relative order of items within the same category.
 */
fun sortMergeDocumentsByDefaultOrder(items: List<MergeDocumentItem>): List<MergeDocumentItem> {
    return items
        .withIndex()
        .sortedWith(compareBy({ it.value.role.sortOrder }, { it.index }))
        .map { it.value }
}

/**
 * Safely moves an item from [fromIndex] to [toIndex] without mutating the source list.
 */
fun reorderMergeItem(
    items: List<MergeDocumentItem>,
    fromIndex: Int,
    toIndex: Int
): List<MergeDocumentItem> {
    if (fromIndex == toIndex) return items
    if (fromIndex !in items.indices || toIndex !in items.indices) return items
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}

/**
 * Replaces the single LETTER or CV slot (or appends when adding CERTIFICATE items),
 * then applies the default ordering (Barua -> Vyeti -> CV).
 */
fun upsertMergeDocuments(
    existing: List<MergeDocumentItem>,
    newItems: List<MergeDocumentItem>,
    role: MergeDocumentRole
): List<MergeDocumentItem> {
    val base = if (role == MergeDocumentRole.LETTER || role == MergeDocumentRole.CV) {
        existing.filterNot { it.role == role }
    } else {
        existing
    }
    return sortMergeDocumentsByDefaultOrder(base + newItems)
}

fun formatMergeFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    return if (kb < 1024.0) {
        "${kb.toInt().coerceAtLeast(1)} KB"
    } else {
        String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }
}

fun buildMergedDocumentFilename(letterNameHint: String = ""): String {
    val cleanBase = letterNameHint
        .substringBeforeLast(".")
        .replace(Regex("[^A-Za-z0-9]+"), "_")
        .trim('_')
        .take(28)
        .ifBlank { "Barua_Vyeti_CV" }
    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        .format(java.util.Date())
    return "${cleanBase}_Merged_$stamp.pdf"
}
