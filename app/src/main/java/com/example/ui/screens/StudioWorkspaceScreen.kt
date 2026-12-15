package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ai.LetterParser
import com.example.model.AccentPalette
import com.example.model.EditableLetterFields
import com.example.model.FontScale
import com.example.model.GeneratedLetterPackage
import com.example.model.MarginSize
import com.example.ui.components.AtsInsightsPanel
import com.example.ui.components.LetterPreviewSheet
import com.example.ui.viewmodel.LetterStudioUiState
import com.example.ui.viewmodel.LetterStudioViewModel
import com.example.ui.viewmodel.StudioTab

@Composable
fun StudioWorkspaceScreen(
    state: LetterStudioUiState,
    pkg: GeneratedLetterPackage,
    viewModel: LetterStudioViewModel,
    onSavePdfClick: (letterText: String, isApplicationLetter: Boolean) -> Unit,
    onSharePdfClick: (letterText: String, isApplicationLetter: Boolean) -> Unit,
    onPrintClick: (letterText: String, title: String) -> Unit,
    onCopyTextClick: (letterText: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmNewDraft by remember { mutableStateOf(false) }
    var confirmRestoreDraft by remember { mutableStateOf(false) }

    val activeIsApplication = state.activeTab != StudioTab.COVER
    val activeText = if (activeIsApplication) state.editedApplicationText else state.editedCoverText

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    AtsInsightsPanel(analysis = pkg.atsAnalysis)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp)
                    ) {
                        OutlinedButton(
                            onClick = { confirmNewDraft = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_new_draft")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Draft Another Letter")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    RegionalIntelligenceBanner(pkg = pkg)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DocumentTabSelector(
                            activeTab = if (state.activeTab == StudioTab.ATS_INSIGHTS) StudioTab.APPLICATION else state.activeTab,
                            includeAtsTab = false,
                            onSelectTab = { viewModel.selectStudioTab(it) }
                        )
                        DocumentActionBar(
                            isEditing = state.isEditing,
                            onToggleEdit = { viewModel.toggleEditMode() },
                            onRestoreOriginal = { confirmRestoreDraft = true },
                            onCopy = {
                                onCopyTextClick(
                                    LetterParser.toPlainReadableText(
                                        rawLetter = activeText,
                                        personalInfo = state.personalInfo,
                                        professionalInfo = state.professionalInfo,
                                        regionalStandard = pkg.regionalStandard,
                                        jobInfo = pkg.jobInfo
                                    )
                                )
                            },
                            onSavePdf = { onSavePdfClick(activeText, activeIsApplication) },
                            onSharePdf = { onSharePdfClick(activeText, activeIsApplication) },
                            onPrint = { onPrintClick(activeText, "${pkg.jobInfo.companyName}_${pkg.jobInfo.jobTitle}") }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DocumentSettingsStrip(
                        state = state,
                        onMarginChange = { viewModel.updateMarginSize(it) },
                        onFontChange = { viewModel.updateFontScale(it) },
                        onAccentChange = { viewModel.updateAccentPalette(it) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DocumentBodyArea(
                        state = state,
                        pkg = pkg,
                        activeText = activeText,
                        onUpdateEditableFields = { transform -> viewModel.updateEditableFields(transform) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                RegionalIntelligenceBanner(pkg = pkg)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    DocumentTabSelector(
                        activeTab = state.activeTab,
                        includeAtsTab = true,
                        onSelectTab = { viewModel.selectStudioTab(it) }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                if (state.activeTab == StudioTab.ATS_INSIGHTS) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AtsInsightsPanel(analysis = pkg.atsAnalysis)
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        OutlinedButton(
                            onClick = { confirmNewDraft = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_new_draft")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Draft Another Letter")
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        DocumentActionBar(
                            isEditing = state.isEditing,
                            onToggleEdit = { viewModel.toggleEditMode() },
                            onRestoreOriginal = { confirmRestoreDraft = true },
                            onCopy = {
                                onCopyTextClick(
                                    LetterParser.toPlainReadableText(
                                        rawLetter = activeText,
                                        personalInfo = state.personalInfo,
                                        professionalInfo = state.professionalInfo,
                                        regionalStandard = pkg.regionalStandard,
                                        jobInfo = pkg.jobInfo
                                    )
                                )
                            },
                            onSavePdf = { onSavePdfClick(activeText, activeIsApplication) },
                            onSharePdf = { onSharePdfClick(activeText, activeIsApplication) },
                            onPrint = { onPrintClick(activeText, "${pkg.jobInfo.companyName}_${pkg.jobInfo.jobTitle}") }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    DocumentSettingsStrip(
                        state = state,
                        onMarginChange = { viewModel.updateMarginSize(it) },
                        onFontChange = { viewModel.updateFontScale(it) },
                        onAccentChange = { viewModel.updateAccentPalette(it) }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    DocumentBodyArea(
                        state = state,
                        pkg = pkg,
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_new_draft_bottom")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Draft Another Letter")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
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
private fun RegionalIntelligenceBanner(pkg: GeneratedLetterPackage) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${pkg.targetCountry.flag} ${pkg.targetCountry.displayName} • ${pkg.regionalStandard.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${pkg.jobInfo.jobTitle} at ${pkg.jobInfo.companyName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun DocumentTabSelector(
    activeTab: StudioTab,
    includeAtsTab: Boolean,
    onSelectTab: (StudioTab) -> Unit
) {
    val tabs = if (includeAtsTab) {
        listOf(
            StudioTab.APPLICATION to ("Application" to Icons.Filled.Description),
            StudioTab.COVER to ("Cover" to Icons.Filled.WorkOutline),
            StudioTab.ATS_INSIGHTS to ("ATS Score" to Icons.Filled.Analytics)
        )
    } else {
        listOf(
            StudioTab.APPLICATION to ("Application Letter" to Icons.Filled.Description),
            StudioTab.COVER to ("Cover Letter" to Icons.Filled.WorkOutline)
        )
    }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, (tab, meta) ->
            val (label, icon) = meta
            SegmentedButton(
                selected = activeTab == tab,
                onClick = { onSelectTab(tab) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                icon = {
                    SegmentedButtonDefaults.Icon(active = activeTab == tab) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                },
                modifier = Modifier.testTag("studio_tab_${tab.name}")
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DocumentActionBar(
    isEditing: Boolean,
    onToggleEdit: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onCopy: () -> Unit,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    onPrint: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onSavePdf,
            modifier = Modifier.testTag("btn_save_pdf")
        ) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save PDF")
        }

        OutlinedButton(
            onClick = onSharePdf,
            modifier = Modifier.testTag("btn_share_pdf")
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share")
        }

        OutlinedButton(
            onClick = onPrint,
            modifier = Modifier.testTag("btn_print_pdf")
        ) {
            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Print")
        }

        OutlinedButton(
            onClick = onToggleEdit,
            modifier = Modifier.testTag("btn_toggle_edit")
        ) {
            Icon(
                imageVector = if (isEditing) Icons.Filled.Visibility else Icons.Filled.Edit,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isEditing) "Save & Preview" else "Quick Edit")
        }

        if (isEditing) {
            OutlinedButton(
                onClick = onRestoreOriginal,
                modifier = Modifier.testTag("btn_restore_original")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore Draft")
            }
        }

        OutlinedButton(
            onClick = onCopy,
            modifier = Modifier.testTag("btn_copy_text")
        ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Copy")
        }
    }
}

@Composable
private fun DocumentSettingsStrip(
    state: LetterStudioUiState,
    onMarginChange: (MarginSize) -> Unit,
    onFontChange: (FontScale) -> Unit,
    onAccentChange: (AccentPalette) -> Unit
) {
    var marginMenu by remember { mutableStateOf(false) }
    var fontMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Document Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "LAYOUT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                FilterChip(
                    selected = false,
                    onClick = { marginMenu = true },
                    label = { Text("Margins: ${state.layoutConfig.marginSize.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                )
                DropdownMenu(expanded = marginMenu, onDismissRequest = { marginMenu = false }) {
                    MarginSize.entries.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.label) },
                            onClick = {
                                onMarginChange(m)
                                marginMenu = false
                            }
                        )
                    }
                }
            }

            Box {
                FilterChip(
                    selected = false,
                    onClick = { fontMenu = true },
                    label = { Text("Font: ${state.layoutConfig.fontScale.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                )
                DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }) {
                    FontScale.entries.forEach { f ->
                        DropdownMenuItem(
                            text = { Text(f.label) },
                            onClick = {
                                onFontChange(f)
                                fontMenu = false
                            }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentPalette.entries.forEach { palette ->
                    val selected = palette == state.layoutConfig.accentPalette
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(palette.hex))
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onAccentChange(palette) }
                            .testTag("accent_${palette.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = palette.label,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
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
                    label = "COMPANY / INSTITUTION ADDRESS (LEFT)",
                    value = fields.employer,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(employer = v) } },
                    minLines = 2,
                    maxLines = 4,
                    testTag = "editor_employer_field"
                )

                EditorLabeledBlock(
                    label = "SALUTATION (ABOVE REF)",
                    value = fields.salutation,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(salutation = v) } },
                    singleLine = true,
                    testTag = "editor_salutation_field"
                )

                EditorLabeledBlock(
                    label = "SUBJECT TITLE (BOLD & UNDERLINED)",
                    value = fields.subject,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(subject = v) } },
                    singleLine = true,
                    testTag = "editor_subject_field"
                )

                EditorLabeledBlock(
                    label = "LETTER BODY PARAGRAPHS",
                    value = fields.body,
                    onValueChange = { v -> onUpdateEditableFields { it.copy(body = v) } },
                    minLines = 10,
                    maxLines = 24,
                    testTag = "editor_text_field"
                )

                EditorLabeledBlock(
                    label = "CLOSING",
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

@Composable
private fun EditorLabeledBlock(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFF000000)),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}
