package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.export.PdfLetterExporter
import com.example.export.PdfMergeEngine
import com.example.model.MergeDocumentItem
import com.example.model.MergeDocumentRole
import com.example.model.MergeProgressState
import com.example.model.formatMergeFileSize
import com.example.ui.components.NativeAdCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val SUPPORTED_MERGE_MIME_TYPES = arrayOf("application/pdf", "image/*")

/**
 * Full-page PDF Merge Tool:
 * Hatua 1: Upload barua uliyopakua hapo chini
 * Hatua 2: Upload Vyeti vyote au kimoja kimoja
 * Hatua 3: Upload CV yako
 * Preview with real thumbnails + drag-to-reorder + animated merge progress + bottom AdMob ad.
 */
@Composable
fun PdfMergeScreen(
    documents: List<MergeDocumentItem>,
    mergeProgress: MergeProgressState,
    mergedResultName: String?,
    mergedResultUri: String?,
    mergedResultPageCount: Int,
    onAddDocument: (Uri, MergeDocumentRole) -> Unit,
    onAddDocuments: (List<Uri>, MergeDocumentRole) -> Unit,
    onRemoveDocument: (String) -> Unit,
    onReorderDocument: (fromIndex: Int, toIndex: Int) -> Unit,
    onMergeClick: () -> Unit,
    onOpenMergedPdf: (Uri, String) -> Unit,
    onShareMergedPdf: (Uri, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val letterPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAddDocument(uri, MergeDocumentRole.LETTER)
    }

    val singleCertPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAddDocument(uri, MergeDocumentRole.CERTIFICATE)
    }

    val multiCertPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddDocuments(uris, MergeDocumentRole.CERTIFICATE)
    }

    val cvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAddDocument(uri, MergeDocumentRole.CV)
    }

    // Cache rendered PDF/image thumbnails safely across recompositions
    val thumbnails = remember { mutableStateMapOf<String, Bitmap?>() }
    LaunchedEffect(documents) {
        val activeIds = documents.map { it.id }.toSet()
        thumbnails.keys.toList().filterNot { it in activeIds }.forEach { thumbnails.remove(it) }
        documents.forEach { doc ->
            if (!thumbnails.containsKey(doc.id)) {
                val bmp = withContext(Dispatchers.IO) {
                    PdfMergeEngine.renderThumbnail(context, doc, maxWidthPx = 160)
                }
                thumbnails[doc.id] = bmp
            }
        }
    }

    val letterDocs = remember(documents) { documents.filter { it.role == MergeDocumentRole.LETTER } }
    val certDocs = remember(documents) { documents.filter { it.role == MergeDocumentRole.CERTIFICATE } }
    val cvDocs = remember(documents) { documents.filter { it.role == MergeDocumentRole.CV } }
    val totalPages = remember(documents) { documents.sumOf { it.pageCount.coerceAtLeast(1) } }

    // Drag-to-reorder state (long press drag handle or card)
    var draggedItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(with(density) { 104.dp.roundToPx() }) }
    val itemSpacingPx = with(density) { 10.dp.roundToPx() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState(), enabled = draggedItemId == null)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header Card
            MergeHeroCard(
                letterCount = letterDocs.size,
                certCount = certDocs.size,
                cvCount = cvDocs.size,
                totalPages = totalPages
            )

            // Merged Success Card (if already merged)
            if (!mergedResultName.isNullOrBlank() && !mergedResultUri.isNullOrBlank()) {
                val resultUri = remember(mergedResultUri) { Uri.parse(mergedResultUri) }
                MergedSuccessCard(
                    fileName = mergedResultName,
                    pageCount = mergedResultPageCount,
                    onOpenPdf = { onOpenMergedPdf(resultUri, mergedResultName) },
                    onSharePdf = { onShareMergedPdf(resultUri, mergedResultName) },
                    onDownloadAgain = onMergeClick
                )
            }

            // Hatua 1: Barua
            MergeStepCard(
                stepNumber = 1,
                title = "Upload barua uliyopakua hapo chini",
                subtitle = "Chagua PDF au picha ya barua ya maombi (itawekwa juu kwanza).",
                accentColor = RoyalBlue,
                containerColor = RoyalBlueContainer,
                countBadge = if (letterDocs.isNotEmpty()) "${letterDocs.size} Barua" else "Haijawekwa",
                isComplete = letterDocs.isNotEmpty()
            ) {
                if (letterDocs.isNotEmpty()) {
                    val letter = letterDocs.first()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (letter.isAutoAttachedLetter) EmeraldContainer else RoyalBlueContainer.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            if (letter.isAutoAttachedLetter) EmeraldGreen.copy(alpha = 0.45f) else RoyalBlue.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (letter.isAutoAttachedLetter) EmeraldGreen else RoyalBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = letter.displayName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (letter.isAutoAttachedLetter) OnEmeraldContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (letter.isAutoAttachedLetter) {
                                        "Imeambatishwa moja kwa moja kutoka barua yako"
                                    } else {
                                        "${letter.pageCount} uk. • ${formatMergeFileSize(letter.sizeBytes)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (letter.isAutoAttachedLetter) OnEmeraldContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { letterPicker.launch(SUPPORTED_MERGE_MIME_TYPES) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_merge_upload_letter")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (letterDocs.isEmpty()) "Upload Barua (PDF / Picha)" else "Badilisha Barua",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }

            // Hatua 2: Vyeti (All or one by one)
            MergeStepCard(
                stepNumber = 2,
                title = "Upload Vyeti vyote au kimoja kimoja",
                subtitle = "Ongeza vyeti vya elimu, taaluma au picha za vyeti (PDF / JPG / PNG).",
                accentColor = Color(0xFF0F6466),
                containerColor = Color(0xFFE0F2F1),
                countBadge = if (certDocs.isNotEmpty()) "${certDocs.size} Vyeti" else "Hiari / Ongeza",
                isComplete = certDocs.isNotEmpty()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { multiCertPicker.launch(SUPPORTED_MERGE_MIME_TYPES) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F6466),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_merge_upload_certs_multi")
                    ) {
                        Icon(Icons.Filled.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Upload Vyote",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { singleCertPicker.launch(SUPPORTED_MERGE_MIME_TYPES) },
                        border = BorderStroke(1.2.dp, Color(0xFF0F6466)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_merge_upload_cert_single")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color(0xFF0F6466),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kimoja Kimoja",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color(0xFF0F6466),
                            maxLines = 1
                        )
                    }
                }
            }

            // Hatua 3: CV
            MergeStepCard(
                stepNumber = 3,
                title = "Upload CV yako",
                subtitle = "Chagua PDF au picha ya CV yako (itawekwa mwishoni baada ya vyeti).",
                accentColor = AmberGold,
                containerColor = AmberContainer,
                countBadge = if (cvDocs.isNotEmpty()) "1 CV" else "Haijawekwa",
                isComplete = cvDocs.isNotEmpty()
            ) {
                OutlinedButton(
                    onClick = { cvPicker.launch(SUPPORTED_MERGE_MIME_TYPES) },
                    border = BorderStroke(1.2.dp, AmberGold),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_merge_upload_cv")
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (cvDocs.isEmpty()) "Upload CV (PDF / Picha)" else "Badilisha CV",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = OnAmberContainer
                    )
                }
            }

            // Preview & Drag-to-Reorder Section
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Preview & Panga Mpangilio",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.5.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mpangilio: Barua juu → Vyeti katikati → CV mwisho. Bonyeza kwa muda na buruta kupanga.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (documents.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = RoyalBlueContainer
                            ) {
                                Text(
                                    text = "$totalPages uk.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = RoyalBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))

                    if (documents.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureAsPdf,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "Hakuna document bado. Anza na Hatua 1 hapo juu.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            documents.forEachIndexed { index, doc ->
                                val isDragging = draggedItemId == doc.id
                                val elevation by animateDpAsState(
                                    targetValue = if (isDragging) 10.dp else 1.dp,
                                    label = "drag_elevation"
                                )
                                val scale by animateFloatAsState(
                                    targetValue = if (isDragging) 1.03f else 1f,
                                    label = "drag_scale"
                                )
                                val stepPx = (rowHeightPx + itemSpacingPx).coerceAtLeast(1)

                                ReorderableMergeDocRow(
                                    index = index,
                                    totalCount = documents.size,
                                    item = doc,
                                    thumbnail = thumbnails[doc.id],
                                    isDragging = isDragging,
                                    elevation = elevation,
                                    scale = scale,
                                    translationY = if (isDragging) dragOffsetY else 0f,
                                    onMoveUp = {
                                        if (index > 0) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onReorderDocument(index, index - 1)
                                        }
                                    },
                                    onMoveDown = {
                                        if (index < documents.lastIndex) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onReorderDocument(index, index + 1)
                                        }
                                    },
                                    onRemove = { onRemoveDocument(doc.id) },
                                    modifier = Modifier
                                        .zIndex(if (isDragging) 10f else 0f)
                                        .onSizeChanged { size ->
                                            if (size.height > 0 && !isDragging) {
                                                rowHeightPx = size.height
                                            }
                                        }
                                        .pointerInput(doc.id, index, documents.size) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggedItemId = doc.id
                                                    dragOffsetY = 0f
                                                },
                                                onDragEnd = {
                                                    draggedItemId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggedItemId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val currentIdx = documents.indexOfFirst { it.id == draggedItemId }
                                                    if (currentIdx >= 0) {
                                                        val shift = (dragOffsetY / stepPx.toFloat()).roundToInt()
                                                        if (shift != 0) {
                                                            val targetIdx = (currentIdx + shift).coerceIn(0, documents.lastIndex)
                                                            if (targetIdx != currentIdx) {
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                onReorderDocument(currentIdx, targetIdx)
                                                                dragOffsetY -= (targetIdx - currentIdx) * stepPx
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val canMerge = documents.size >= 2 && !mergeProgress.isMerging
                    Button(
                        onClick = onMergeClick,
                        enabled = canMerge,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("btn_merge_execute")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MergeType,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (documents.size >= 2) {
                                "Unganisha & Pakua Document Moja ($totalPages uk.)"
                            } else {
                                "Unganisha Document Moja"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            )
                        )
                    }
                    if (documents.size < 2) {
                        Text(
                            text = "Ongeza angalau nyaraka 2 (mfano Barua + Cheti au CV) ili kuunganisha kuwa PDF moja.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Policy-compliant AdMob Native Ad cleanly at the bottom of the PDF Merge tool
            NativeAdCard(
                compact = false,
                testTag = "pdf_merge_native_ad",
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MergeHeroCard(
    letterCount: Int,
    certCount: Int,
    cvCount: Int,
    totalPages: Int
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0A3278),
                            RoyalBlueDark,
                            Color(0xFF0F6466)
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MergeType,
                            contentDescription = "Unganisha Documents",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Unganisha Barua, CV na Vyeti",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Kuwa document moja ya PDF tayari kutuma kwa mwajiri.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            color = Color.White.copy(alpha = 0.90f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMetricPill(label = "Barua: $letterCount", modifier = Modifier.weight(1f))
                    HeroMetricPill(label = "Vyeti: $certCount", modifier = Modifier.weight(1f))
                    HeroMetricPill(label = "CV: $cvCount", modifier = Modifier.weight(1f))
                    HeroMetricPill(label = "Kurasa: $totalPages", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                ),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MergeStepCard(
    stepNumber: Int,
    title: String,
    subtitle: String,
    accentColor: Color,
    containerColor: Color,
    countBadge: String,
    isComplete: Boolean,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isComplete) 1.5.dp else 1.dp,
            color = if (isComplete) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(if (isComplete) accentColor else containerColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isComplete) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Imekamilika",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            Text(
                                text = "$stepNumber",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                color = accentColor
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hatua $stepNumber • $title",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 14.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = containerColor
                ) {
                    Text(
                        text = countBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun ReorderableMergeDocRow(
    index: Int,
    totalCount: Int,
    item: MergeDocumentItem,
    thumbnail: Bitmap?,
    isDragging: Boolean,
    elevation: androidx.compose.ui.unit.Dp,
    scale: Float,
    translationY: Float,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (roleBg, roleFg) = when (item.role) {
        MergeDocumentRole.LETTER -> RoyalBlueContainer to RoyalBlue
        MergeDocumentRole.CERTIFICATE -> Color(0xFFE0F2F1) to Color(0xFF0F6466)
        MergeDocumentRole.CV -> AmberContainer to OnAmberContainer
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDragging) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isDragging) 2.dp else 1.dp,
            color = if (isDragging) RoyalBlue else MaterialTheme.colorScheme.outline
        ),
        shadowElevation = elevation,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.translationY = translationY
            }
            .scale(scale)
            .testTag("merge_doc_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drag indicator + position number
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DragIndicator,
                    contentDescription = "Bonyeza na buruta kupanga",
                    tint = if (isDragging) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "#${index + 1}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 10.5.sp
                    ),
                    color = RoyalBlue
                )
            }

            // Thumbnail preview
            Box(
                modifier = Modifier
                    .size(width = 50.dp, height = 66.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = "Preview ya ${item.displayName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.isPdf) Icons.Filled.PictureAsPdf else Icons.Filled.Description,
                        contentDescription = item.displayName,
                        tint = roleFg,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Metadata column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = roleBg
                ) {
                    Text(
                        text = item.role.labelSw,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.5.sp
                        ),
                        color = roleFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeLabel = formatMergeFileSize(item.sizeBytes)
                val pageLabel = if (item.pageCount == 1) "Ukurasa 1" else "${item.pageCount} kurasa"
                Text(
                    text = if (sizeLabel.isNotBlank()) "$pageLabel • $sizeLabel" else pageLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Accessible reorder + delete actions (48.dp touch targets preserved)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.testTag("merge_move_up_${index}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Peleka juu",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalCount - 1,
                        modifier = Modifier.testTag("merge_move_down_${index}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Peleka chini",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("merge_remove_${index}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Ondoa faili",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MergedSuccessCard(
    fileName: String,
    pageCount: Int,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onDownloadAgain: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = EmeraldContainer,
        border = BorderStroke(1.5.dp, EmeraldGreen.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merged_success_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(EmeraldGreen, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Imekamilika",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Document moja iko tayari!",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 15.5.sp
                        ),
                        color = OnEmeraldContainer
                    )
                    Text(
                        text = "$fileName • $pageCount kurasa • Downloads",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = OnEmeraldContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_merged_pdf")
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fungua PDF", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    border = BorderStroke(1.2.dp, EmeraldGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_share_merged_pdf")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = OnEmeraldContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", color = OnEmeraldContainer, fontWeight = FontWeight.ExtraBold)
                }
            }
            OutlinedButton(
                onClick = onDownloadAgain,
                border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_download_merged_again")
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = OnEmeraldContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pakua Document Moja", color = OnEmeraldContainer, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
