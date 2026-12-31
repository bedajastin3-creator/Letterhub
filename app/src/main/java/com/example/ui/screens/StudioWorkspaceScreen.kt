package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.export.PdfLetterExporter
import com.example.model.EditableLetterFields
import com.example.model.GeneratedLetterPackage
import com.example.model.QUICK_EDIT_WINDOW_MS
import com.example.model.formatPoBoxForLanguage
import com.example.model.isQuickEditAllowed
import com.example.model.localizeJobInfoForLanguage
import com.example.model.localizePersonalInfoForLanguage
import com.example.ui.components.LetterPreviewSheet
import com.example.ui.components.rememberKeyboardVisibilityTrigger
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.EmeraldGreen
import com.example.ui.viewmodel.LetterStudioUiState
import com.example.ui.viewmodel.LetterStudioViewModel
import com.example.ui.viewmodel.StudioTab
import kotlinx.coroutines.delay

@Composable
fun StudioWorkspaceScreen(
    state: LetterStudioUiState,
    pkg: GeneratedLetterPackage,
    viewModel: LetterStudioViewModel,
    isDownloadingPdf: Boolean,
    onDownloadPdfClick: (letterText: String) -> Unit,
    onOpenMergeClick: (letterText: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var confirmNewDraft by remember { mutableStateOf(false) }
    var confirmRestoreDraft by remember { mutableStateOf(false) }
    var nowMillis by remember(pkg.id, pkg.createdAtMillis) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    // Ensure the active tab stays on APPLICATION (Cover and ATS Score tabs are hidden).
    LaunchedEffect(state.activeTab) {
        if (state.activeTab != StudioTab.APPLICATION) {
            viewModel.selectStudioTab(StudioTab.APPLICATION)
        }
    }

    // Automatically hide Quick Edit the moment 1 hour passes since letter creation.
    LaunchedEffect(pkg.id, pkg.createdAtMillis) {
        val remaining = (pkg.createdAtMillis + QUICK_EDIT_WINDOW_MS) - System.currentTimeMillis()
        if (remaining > 0L) {
            delay(remaining + 250L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val canQuickEdit = isQuickEditAllowed(pkg.createdAtMillis, nowMillis)
    val showEditMode = canQuickEdit && state.isEditing
    val activeText = formatPoBoxForLanguage(state.editedApplicationText, pkg.targetLanguage)
    val previewPersonalInfo = remember(state.personalInfo, pkg.targetLanguage) {
        localizePersonalInfoForLanguage(state.personalInfo, pkg.targetLanguage)
    }
    val previewJobInfo = remember(pkg.jobInfo, pkg.targetLanguage) {
        localizeJobInfoForLanguage(pkg.jobInfo, pkg.targetLanguage)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 820.dp)
        ) {
            PreviewNoticeBanner()

            MergeDocumentsActionBanner(
                onClick = { onOpenMergeClick(activeText) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                DocumentActionBar(
                    isDownloadingPdf = isDownloadingPdf,
                    showQuickEdit = canQuickEdit,
                    isEditing = showEditMode,
                    onDownloadPdf = { onDownloadPdfClick(activeText) },
                    onToggleEdit = { viewModel.toggleEditMode() },
                    onRestoreOriginal = { confirmRestoreDraft = true }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            DocumentStandardStrip(
                state = state.copy(personalInfo = previewPersonalInfo),
                pkg = pkg.copy(personalInfo = previewPersonalInfo, jobInfo = previewJobInfo),
                activeText = activeText,
                onCondenseOnePage = { viewModel.condenseCurrentLetterToOnePage() }
            )

            Spacer(modifier = Modifier.height(8.dp))

            DocumentBodyArea(
                state = (if (showEditMode) state else state.copy(isEditing = false))
                    .copy(personalInfo = previewPersonalInfo),
                pkg = pkg.copy(personalInfo = previewPersonalInfo, jobInfo = previewJobInfo),
                activeText = activeText,
                onUpdateEditableFields = { transform -> viewModel.updateEditableFields(transform) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                OutlinedButton(
                    onClick = { confirmNewDraft = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("btn_new_draft_bottom")
                ) {
                    Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Draft Another Letter",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (showEditMode) 72.dp else 24.dp))
        }
    }

    if (confirmNewDraft) {
        AlertDialog(
            onDismissRequest = { confirmNewDraft = false },
            title = { Text("Start New Letter Draft?") },
            text = { Text("This opens a fresh job form while keeping your personal profile and saved archive intact.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmNewDraft = false
                        viewModel.startNewDraftPreservingProfile()
                    }
                ) { Text("Start New Draft") }
            },
            dismissButton = {
                TextButton(onClick = { confirmNewDraft = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmRestoreDraft) {
        AlertDialog(
            onDismissRequest = { confirmRestoreDraft = false },
            title = { Text("Restore Original Draft?") },
            text = { Text("Discard manual edits on this letter and restore the original generated version?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRestoreDraft = false
                        viewModel.restoreOriginalDraft()
                    }
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreDraft = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PreviewNoticeBanner() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("preview_swahili_notice_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Tahadhari",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.preview_swahili_disclaimer),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MergeDocumentsActionBanner(
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0F6466),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .heightIn(min = 54.dp)
                .testTag("btn_preview_merge_docs")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MergeType,
                    contentDescription = "Unganisha Barua na Vyeti",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Unganisha Barua na Vyeti",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Ongeza Vyeti & CV yako kuwa document moja ya PDF",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun DocumentActionBar(
    isDownloadingPdf: Boolean,
    showQuickEdit: Boolean,
    isEditing: Boolean,
    onDownloadPdf: () -> Unit,
    onToggleEdit: () -> Unit,
    onRestoreOriginal: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onDownloadPdf,
            enabled = !isDownloadingPdf,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .testTag("btn_download_pdf")
        ) {
            if (isDownloadingPdf) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Inapakua...",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp
                    )
                )
            } else {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pakua Barua",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp
                    )
                )
            }
        }

        if (showQuickEdit) {
            OutlinedButton(
                onClick = onToggleEdit,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("btn_toggle_edit")
            ) {
                Icon(
                    imageVector = if (isEditing) Icons.Filled.Visibility else Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEditing) "Save & Preview" else "Quick Edit",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }

    if (showQuickEdit && isEditing) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onRestoreOriginal,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_restore_original")
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Restore Draft",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun DocumentStandardStrip(
    state: LetterStudioUiState,
    pkg: GeneratedLetterPackage,
    activeText: String,
    onCondenseOnePage: () -> Unit
) {
    val context = LocalContext.current
    val pageCount = remember(
        activeText,
        state.personalInfo,
        state.professionalInfo,
        pkg.regionalStandard,
        state.layoutConfig,
        pkg.jobInfo
    ) {
        PdfLetterExporter.measurePageCount(
            context = context,
            personalInfo = state.personalInfo,
            professionalInfo = state.professionalInfo,
            letterText = activeText,
            standard = pkg.regionalStandard,
            layoutConfig = state.layoutConfig,
            jobInfo = pkg.jobInfo
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Word A4 standard active",
                    tint = if (pageCount == 1) EmeraldGreen else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "A4 • Arial 15 pt • 8 mm Margins • 1.25 Spacing • ${if (pageCount == 1) "1 Page" else "$pageCount Pages"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (pageCount > 1) {
                Spacer(modifier = Modifier.width(10.dp))
                TextButton(
                    onClick = onCondenseOnePage,
                    modifier = Modifier.testTag("btn_condense_one_page")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Fit 1 Page")
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun DocumentBodyArea(
    state: LetterStudioUiState,
    pkg: GeneratedLetterPackage,
    activeText: String,
    onUpdateEditableFields: ((EditableLetterFields) -> EditableLetterFields) -> Unit
) {
    if (state.isEditing) {
        val fields = state.editableFields
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Text(
                text = "Structured Edit Mode: Edit any section below freely. Your top-right address, left company alignment, underlined REF: heading, signature, and A4 PDF layout stay locked automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                EditorLabeledBlock(
                    label = "Company / Institution Address (Left)",
                    placeholder = "e.g. CRDB Bank\nP.O. Box 1414\nDar es Salaam, Tanzania",
                    value = fields.employer,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(employer = v) } },
                    minLines = 2,
                    maxLines = 4,
                    testTag = "editor_employer_field"
                )

                EditorLabeledBlock(
                    label = "Salutation (Above REF)",
                    placeholder = "e.g. Dear Sir/Madam,",
                    value = fields.salutation,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(salutation = v) } },
                    singleLine = true,
                    testTag = "editor_salutation_field"
                )

                EditorLabeledBlock(
                    label = "Subject Title (Bold & Underlined)",
                    placeholder = "e.g. REF: APPLICATION FOR THE POSITION OF ACCOUNTANT",
                    value = fields.subject,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(subject = v) } },
                    singleLine = true,
                    testTag = "editor_subject_field"
                )

                EditorLabeledBlock(
                    label = "Letter Body Paragraphs",
                    placeholder = "Write or refine the body paragraphs of your letter...",
                    value = fields.body,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(body = v) } },
                    minLines = 10,
                    maxLines = 24,
                    testTag = "editor_text_field"
                )

                EditorLabeledBlock(
                    label = "Closing",
                    placeholder = "e.g. Yours faithfully,",
                    value = fields.closing,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(closing = v) } },
                    singleLine = true,
                    testTag = "editor_closing_field"
                )
            }
        }
    } else {
        LetterPreviewSheet(
            letterText = activeText,
            personalInfo = state.personalInfo,
            professionalInfo = state.professionalInfo,
            regionalStandard = pkg.regionalStandard,
            layoutConfig = state.layoutConfig,
            jobInfo = pkg.jobInfo,
            modifier = Modifier.testTag("letter_preview_sheet")
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorLabeledBlock(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    testTag: String
) {
    val requester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }

    rememberKeyboardVisibilityTrigger(
        isFocused = isFocused,
        textLength = value.length,
        requester = requester,
        fieldSize = fieldSize
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .onSizeChanged { fieldSize = it },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = 13.5.sp
                )
            },
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFF000000)),
            colors = studioTextFieldColors(),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .testTag(testTag)
        )
    }
}
