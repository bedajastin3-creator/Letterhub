package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import com.example.model.ExperienceMatchType
import com.example.model.TargetLanguage
import com.example.model.suggestSwahiliJobTitle
import com.example.ui.components.CountryGridSelector
import com.example.ui.components.HeroStudioBanner
import com.example.ui.components.JobImageImportSection
import com.example.ui.components.LabeledTextField
import com.example.ui.components.RecruitmentCoachCard
import com.example.ui.components.SearchableTanzaniaRegionField
import com.example.ui.components.SignatureSectionCard
import com.example.ui.components.SkillChipsPreview
import com.example.ui.components.WizardStepperBar
import com.example.ui.components.combineCompanyAddress
import com.example.ui.components.rememberKeyboardVisibilityTrigger
import com.example.ui.components.splitCompanyAddress
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.EmeraldGreen
import com.example.ui.viewmodel.LetterStudioUiState
import com.example.ui.viewmodel.LetterStudioViewModel

private val EDUCATION_LEVELS = listOf(
    "Doctorate / PhD",
    "Master's Degree",
    "Bachelor's Degree",
    "Postgraduate Diploma",
    "Advanced Diploma",
    "Ordinary Diploma",
    "Professional Certificate",
    "Form 6",
    "Form 4",
    "Darasa la 7"
)

@Composable
fun WizardScreen(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel,
    onPickSignatureImage: () -> Unit,
    onPickJobImage: (append: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
        ) {
            if (state.activeStep == 0) {
                HeroStudioBanner()
            }

            WizardStepperBar(
                activeStep = state.activeStep,
                onSelectStep = { viewModel.goToStep(it) }
            )

            if (state.hasSavedPersonalDetails && state.activeStep != 0) {
                SavedProfileSummaryStrip(
                    fullName = state.personalInfo.fullName,
                    email = state.personalInfo.email,
                    phone = state.personalInfo.phone,
                    onEditClick = { viewModel.openSavedProfileEditor() }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = state.activeStep,
                label = "wizard_step_transition"
            ) { step ->
                when (step) {
                    0 -> StepProfileSection(
                        state = state,
                        viewModel = viewModel,
                        onPickSignatureImage = onPickSignatureImage
                    )
                    1 -> StepBackgroundSection(
                        state = state,
                        viewModel = viewModel
                    )
                    2 -> StepJobSection(
                        state = state,
                        viewModel = viewModel,
                        onPickJobImage = onPickJobImage
                    )
                    else -> StepMarketSection(
                        state = state,
                        viewModel = viewModel
                    )
                }
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@Composable
private fun SavedProfileSummaryStrip(
    fullName: String,
    email: String,
    phone: String,
    onEditClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Saved profile active",
                    tint = EmeraldGreen,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fullName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$email • $phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onEditClick,
                modifier = Modifier.testTag("btn_edit_saved_profile")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Edit Profile")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun FlatStepSectionShell(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(MaterialTheme.colorScheme.primary)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            content()
        }
        HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun StepProfileSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel,
    onPickSignatureImage: () -> Unit
) {
    // Keep P.O. Box and Location (Region) synchronized with personalInfo.address
    var personalPoBox by remember { mutableStateOf("") }
    var personalRegion by remember { mutableStateOf("") }
    var lastSyncedPersonalAddress by remember { mutableStateOf<String?>(null) }

    if (lastSyncedPersonalAddress != state.personalInfo.address) {
        val (parsedBox, parsedRegion) = splitCompanyAddress(state.personalInfo.address)
        personalPoBox = parsedBox
        personalRegion = parsedRegion
        lastSyncedPersonalAddress = state.personalInfo.address
    }

    FlatStepSectionShell(
        icon = Icons.Filled.Person,
        title = "Personal Details / Taarifa Binafsi",
        subtitle = "Saved automatically for future letters so you never need to re-enter."
    ) {
        LabeledTextField(
            value = state.personalInfo.fullName,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(fullName = v) } },
            label = "Full Name / Jina Kamili",
            placeholder = "Mfano: Jastin Beda",
            isRequired = true,
            errorMessage = state.formErrors["fullName"],
            testTag = "input_full_name"
        )
        LabeledTextField(
            value = state.personalInfo.email,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(email = v) } },
            label = "Email Address / Barua pepe",
            placeholder = "Mfano: jastin.beda@gmail.com",
            isRequired = true,
            errorMessage = state.formErrors["email"],
            testTag = "input_email"
        )
        LabeledTextField(
            value = state.personalInfo.phone,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(phone = v) } },
            label = "Phone Number / Namba ya Simu",
            placeholder = "Mfano: +255 712 345 678",
            isRequired = true,
            errorMessage = state.formErrors["phone"],
            testTag = "input_phone"
        )
        LabeledTextField(
            value = personalPoBox,
            onValueChange = { v ->
                personalPoBox = v
                val combined = combineCompanyAddress(v, personalRegion)
                lastSyncedPersonalAddress = combined
                viewModel.updatePersonalInfo { it.copy(address = combined) }
            },
            label = "P.O. Box / S.L.P",
            placeholder = "Mfano: P.O. Box 1231",
            isRequired = true,
            errorMessage = state.formErrors["address"],
            testTag = "input_address"
        )
        SearchableTanzaniaRegionField(
            label = "Location / Mkoa (Region)",
            selectedRegion = personalRegion,
            placeholder = "Chagua Mkoa (Select Region)",
            onRegionSelected = { region ->
                personalRegion = region
                val combined = combineCompanyAddress(personalPoBox, region)
                lastSyncedPersonalAddress = combined
                viewModel.updatePersonalInfo { it.copy(address = combined) }
            },
            testTag = "dropdown_personal_region"
        )

        SignatureSectionCard(
            signatureText = state.personalInfo.signatureText,
            signatureImagePath = state.personalInfo.signatureImagePath,
            onSignatureTextChange = { v -> viewModel.updatePersonalInfo { it.copy(signatureText = v) } },
            onPickSignatureImage = onPickSignatureImage,
            onClearSignatureImage = { viewModel.updatePersonalInfo { it.copy(signatureImagePath = "") } }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (state.hasSavedPersonalDetails) Arrangement.SpaceBetween else Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.hasSavedPersonalDetails) {
                TextButton(
                    onClick = { viewModel.goToStep(2) },
                    modifier = Modifier.testTag("btn_skip_to_job")
                ) {
                    Text("Skip to Target Job")
                }
            }
            Button(
                onClick = { viewModel.nextStep() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("btn_next_step_0")
            ) {
                Text(
                    text = "Next: Background",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepBackgroundSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel
) {
    var educationExpanded by remember { mutableStateOf(false) }

    FlatStepSectionShell(
        icon = Icons.Filled.School,
        title = "Academic & Professional Education",
        subtitle = "Chagua kiwango chako cha elimu na chuo au shule uliyosoma."
    ) {
        Column {
            Text(
                text = "Highest Education / Elimu yako",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = (-0.15).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(7.dp))
            ExposedDropdownMenuBox(
                expanded = educationExpanded,
                onExpandedChange = { educationExpanded = !educationExpanded }
            ) {
                OutlinedTextField(
                    value = state.professionalInfo.highestEducation,
                    onValueChange = {},
                    readOnly = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = educationExpanded) },
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("dropdown_education")
                )
                ExposedDropdownMenu(
                    expanded = educationExpanded,
                    onDismissRequest = { educationExpanded = false }
                ) {
                    EDUCATION_LEVELS.forEach { level ->
                        DropdownMenuItem(
                            text = { Text(level, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                viewModel.updateProfessionalInfo { it.copy(highestEducation = level) }
                                educationExpanded = false
                            }
                        )
                    }
                }
            }
        }

        LabeledTextField(
            value = state.professionalInfo.university,
            onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(university = v) } },
            label = "University / College / Shule",
            placeholder = "Mfano: University of Dodoma au Azania Sec",
            testTag = "input_university"
        )

        LabeledTextField(
            value = state.professionalInfo.fieldOfStudy,
            onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(fieldOfStudy = v) } },
            label = "Professional Qualification / Program",
            placeholder = "e.g. Bachelor of Education in Special Needs",
            testTag = "input_field_of_study"
        )

        LabeledTextField(
            value = state.professionalInfo.keySkills,
            onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(keySkills = v) } },
            label = "Key Skills & Certifications (Optional)",
            placeholder = "e.g. Financial Reporting, Inclusive Teaching, MS Excel (comma separated)",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            testTag = "input_key_skills"
        )
        SkillChipsPreview(state.professionalInfo.keySkills)

        WizardBackNextRow(
            onBack = { viewModel.previousStep() },
            onNext = { viewModel.nextStep() },
            nextLabel = "Next: Target Job",
            nextTag = "btn_next_step_1"
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun StepJobSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel,
    onPickJobImage: (append: Boolean) -> Unit
) {
    // Keep P.O. Box and Tanzania Region fields synchronized with jobInfo.companyAddress
    var poBoxText by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("") }
    var lastSyncedAddress by remember { mutableStateOf<String?>(null) }

    if (lastSyncedAddress != state.jobInfo.companyAddress) {
        val (parsedBox, parsedRegion) = splitCompanyAddress(state.jobInfo.companyAddress)
        poBoxText = parsedBox
        selectedRegion = parsedRegion
        lastSyncedAddress = state.jobInfo.companyAddress
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Import Job with URL section right at the top
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Import Job from URL",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Paste link ya tangazo kujaza taarifa moja kwa moja.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
            val urlRequester = remember { BringIntoViewRequester() }
            var urlFocused by remember { mutableStateOf(false) }
            var urlSize by remember { mutableStateOf(IntSize.Zero) }

            rememberKeyboardVisibilityTrigger(
                isFocused = urlFocused,
                textLength = state.jobInfo.jobUrl.length,
                requester = urlRequester,
                fieldSize = urlSize
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(urlRequester)
                    .onSizeChanged { urlSize = it },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.jobInfo.jobUrl,
                    onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobUrl = v) } },
                    placeholder = {
                        Text(
                            text = "https://...",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { urlFocused = it.isFocused }
                        .testTag("input_job_url")
                )
                Button(
                    onClick = { viewModel.importJobFromUrl() },
                    enabled = !state.isImportingUrl,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("btn_import_url")
                ) {
                    if (state.isImportingUrl) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Import",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        )
                    }
                }
            }
            if (!state.urlImportError.isNullOrBlank()) {
                Text(
                    text = state.urlImportError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        JobImageImportSection(
            isExtracting = state.isImportingImage,
            previewBitmap = state.importedImagePreview,
            extractedWordCount = state.importedImageWordCount,
            extractedLineCount = state.importedImageLineCount,
            errorMessage = state.imageImportError,
            onPickImageReplace = { onPickJobImage(false) },
            onPickImageAppend = { onPickJobImage(true) },
            onClearPreview = { viewModel.clearImportedImage() }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(8.dp))

        val isSwahili = state.targetLanguage == TargetLanguage.SWAHILI
        val swahiliTitleSuggestion = remember(state.jobInfo.jobTitle, isSwahili) {
            if (isSwahili) {
                suggestSwahiliJobTitle(state.jobInfo.jobTitle)?.takeUnless {
                    it.equals(state.jobInfo.jobTitle.trim(), ignoreCase = true)
                }
            } else {
                null
            }
        }

        FlatStepSectionShell(
            icon = Icons.Filled.Description,
            title = "Target Job Details / Taarifa za Kazi",
            subtitle = "Chagua lugha ya barua, kisha jaza nafasi unayoomba, kampuni, mkoa na tangazo la kazi."
        ) {
            // Cover letter language selection: Lugha ya Barua (Kiswahili / Kingereza)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Lugha ya Barua",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Cover Letter Language",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val languageChoices = listOf(
                    TargetLanguage.SWAHILI to "Kiswahili",
                    TargetLanguage.ENGLISH to "Kingereza"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    languageChoices.forEach { (language, displayLabel) ->
                        val selected = state.targetLanguage == language
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.selectTargetLanguage(language) }
                                .testTag("job_language_${language.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Text(text = language.flag, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = displayLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.5.sp
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (isSwahili) {
                    Text(
                        text = "Kwa Kiswahili: Andika jina la nafasi (Job Title) kwa Kiswahili. P.O. Box itaandikwa kama S.L.P kwenye barua.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabeledTextField(
                    value = state.jobInfo.jobTitle,
                    onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobTitle = v) } },
                    label = if (isSwahili) {
                        "Nafasi unayoomba (Kwa Kiswahili)"
                    } else {
                        "Target Job Title / Nafasi unayoomba"
                    },
                    placeholder = if (isSwahili) {
                        "Mfano: Mhasibu, Mwalimu, Dereva"
                    } else {
                        "Mfano: Accountant / Mhasibu"
                    },
                    isRequired = true,
                    errorMessage = state.formErrors["jobTitle"],
                    testTag = "input_job_title"
                )

                if (swahiliTitleSuggestion != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.updateJobInfo { it.copy(jobTitle = swahiliTitleSuggestion) }
                            }
                            .testTag("chip_use_swahili_job_title")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Pendekezo la Kiswahili: $swahiliTitleSuggestion",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tumia",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            LabeledTextField(
                value = state.jobInfo.companyName,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(companyName = v) } },
                label = "Company / Jina la Kampuni",
                placeholder = "Mfano: CRDB Bank",
                isRequired = true,
                errorMessage = state.formErrors["companyName"],
                testTag = "input_company_name"
            )

            LabeledTextField(
                value = poBoxText,
                onValueChange = { v ->
                    poBoxText = v
                    val combined = combineCompanyAddress(v, selectedRegion)
                    lastSyncedAddress = combined
                    viewModel.updateJobInfo { it.copy(companyAddress = combined) }
                },
                label = if (isSwahili) "S.L.P ya Kampuni" else "P.O. Box / S.L.P ya Kampuni",
                placeholder = if (isSwahili) "Mfano: S.L.P 1414" else "Mfano: P.O. Box 1414",
                testTag = "input_company_address"
            )

            SearchableTanzaniaRegionField(
                label = "Address / Mkoa (Region)",
                selectedRegion = selectedRegion,
                placeholder = "Chagua Mkoa (Select Region)",
                onRegionSelected = { region ->
                    selectedRegion = region
                    val combined = combineCompanyAddress(poBoxText, region)
                    lastSyncedAddress = combined
                    viewModel.updateJobInfo { it.copy(companyAddress = combined) }
                },
                testTag = "dropdown_company_region"
            )

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

            // Experience question in Swahili: Ndio / Hapana / Inayokaribiana
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Una uzoefu na nafasi hii?",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Do you have experience in this position?",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val experienceChoices = listOf(
                    ExperienceMatchType.YES to "Ndio",
                    ExperienceMatchType.NO to "Hapana",
                    ExperienceMatchType.RELATED to "Inayokaribiana"
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    experienceChoices.forEach { (type, swahiliLabel) ->
                        val selected = state.jobInfo.experienceType == type
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.updateJobInfo { it.copy(experienceType = type) } }
                                .testTag("exp_choice_${type.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = swahiliLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                when (state.jobInfo.experienceType) {
                    ExperienceMatchType.YES -> {
                        LabeledTextField(
                            value = state.jobInfo.previousCompany,
                            onValueChange = { v -> viewModel.updateJobInfo { it.copy(previousCompany = v) } },
                            label = "Previous Company / Kampuni uliyofanya kazi",
                            placeholder = "Mfano: NMB Bank Plc",
                            isRequired = true,
                            errorMessage = state.formErrors["previousCompany"],
                            testTag = "input_previous_company"
                        )
                        ExperienceYearsSlider(
                            years = state.jobInfo.experienceYears,
                            onYearsChange = { yrs -> viewModel.updateJobInfo { it.copy(experienceYears = yrs) } }
                        )
                    }
                    ExperienceMatchType.RELATED -> {
                        LabeledTextField(
                            value = state.jobInfo.relatedPosition,
                            onValueChange = { v -> viewModel.updateJobInfo { it.copy(relatedPosition = v) } },
                            label = "Related Position / Nafasi inayokaribiana",
                            placeholder = "Mfano: Customer Care Officer, Sales Rep",
                            isRequired = true,
                            errorMessage = state.formErrors["relatedPosition"],
                            testTag = "input_related_position"
                        )
                        LabeledTextField(
                            value = state.jobInfo.previousCompany,
                            onValueChange = { v -> viewModel.updateJobInfo { it.copy(previousCompany = v) } },
                            label = "Previous Company / Kampuni uliyofanya kazi",
                            placeholder = "Mfano: Vodacom Tanzania",
                            isRequired = true,
                            errorMessage = state.formErrors["previousCompany"],
                            testTag = "input_previous_company"
                        )
                        ExperienceYearsSlider(
                            years = state.jobInfo.experienceYears,
                            onYearsChange = { yrs -> viewModel.updateJobInfo { it.copy(experienceYears = yrs) } }
                        )
                    }
                    ExperienceMatchType.NO -> {
                        Text(
                            text = "Hakuna uzoefu wa kazi utakaotajwa — barua itaangazia elimu, sifa na utayari wako wa kufanya kazi.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

            // Education visibility toggle: Ndio / Hapana (smart default based on Background)
            val includeEducationSelected = com.example.model.resolveIncludeEducation(
                jobInfo = state.jobInfo,
                info = state.professionalInfo
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Ungependa tuonyeshe kiwango chako cha elimu na ulipo somea kwenye hii Barua?",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val helperNote = when {
                        state.professionalInfo.highestEducation.isBlank() &&
                            state.professionalInfo.university.isBlank() &&
                            state.professionalInfo.fieldOfStudy.isBlank() ->
                            "Hujaweka elimu kwenye Background — chaguo la msingi ni Hapana."
                        !com.example.model.shouldIncludeEducationByDefault(state.professionalInfo) ->
                            "Kwa ${state.professionalInfo.highestEducation.ifBlank { "kiwango hiki" }}, chaguo la msingi ni Hapana (unaweza kuchagua Ndio kama unataka)."
                        else ->
                            "Imewekwa Ndio kwa sababu umeweka elimu ya kitaaluma (${state.professionalInfo.highestEducation.ifBlank { state.professionalInfo.fieldOfStudy }})."
                    }
                    Text(
                        text = helperNote,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val educationChoices = listOf(
                    true to "Ndio",
                    false to "Hapana"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    educationChoices.forEach { (value, label) ->
                        val selected = includeEducationSelected == value
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.updateJobInfo { it.copy(includeEducationInLetter = value) }
                                }
                                .testTag(if (value) "edu_choice_YES" else "edu_choice_NO")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LabeledTextField(
                    value = state.jobInfo.jobDescription,
                    onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobDescription = v) } },
                    label = "Paste Tangazo la kazi",
                    placeholder = "Paste majukumu, sifa na maelezo yote ya tangazo la kazi hapa...",
                    isRequired = true,
                    errorMessage = state.formErrors["jobDescription"],
                    singleLine = false,
                    minLines = 5,
                    maxLines = 9,
                    testTag = "input_job_description"
                )
                Text(
                    text = "${state.jobInfo.jobDescription.length} characters",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            WizardBackNextRow(
                onBack = { viewModel.previousStep() },
                onNext = { viewModel.nextStep() },
                nextLabel = "Next: Country Market",
                nextTag = "btn_next_step_2"
            )
        }
    }
}

@Composable
private fun ExperienceYearsSlider(
    years: Int,
    onYearsChange: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Years of Experience / Miaka ya Uzoefu",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$years Yr${if (years == 1) "" else "s"}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Slider(
            value = years.coerceIn(1, 20).toFloat(),
            onValueChange = { v -> onYearsChange(v.toInt().coerceAtLeast(1)) },
            valueRange = 1f..20f,
            steps = 18,
            modifier = Modifier.testTag("slider_job_experience_years")
        )
    }
}

@Composable
private fun StepMarketSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel
) {
    FlatStepSectionShell(
        icon = Icons.Filled.Language,
        title = "Country Recruiting Standards",
        subtitle = "Automatically adapts salutation, layout geometry, and corporate tone."
    ) {
        CountryGridSelector(
            selectedCountry = state.targetCountry,
            onSelectCountry = { viewModel.selectTargetCountry(it) }
        )

        RecruitmentCoachCard(country = state.targetCountry)

        if (!state.generationError.isNullOrBlank()) {
            Text(
                text = state.generationError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { viewModel.previousStep() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("btn_back_step_3")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Back",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                )
            }

            Button(
                onClick = { viewModel.generateLetters() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("btn_generate_letters")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Generate Letters",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                )
            }
        }
    }
}

@Composable
private fun WizardBackNextRow(
    onBack: () -> Unit,
    onNext: () -> Unit,
    nextLabel: String,
    nextTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.heightIn(min = 50.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Back",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
            )
        }
        Button(
            onClick = onNext,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .heightIn(min = 50.dp)
                .testTag(nextTag)
        ) {
            Text(
                text = nextLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}
