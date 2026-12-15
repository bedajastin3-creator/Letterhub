package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.model.ExperienceMatchType
import com.example.ui.components.CountryGridSelector
import com.example.ui.components.HeroStudioBanner
import com.example.ui.components.LabeledTextField
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.RecruitmentCoachCard
import com.example.ui.components.SignatureSectionCard
import com.example.ui.components.SkillChipsPreview
import com.example.ui.components.WizardStepperBar
import com.example.ui.components.rememberKeyboardVisibilityTrigger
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
    "Professional Certificate"
)

@Composable
fun WizardScreen(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel,
    onPickSignatureImage: () -> Unit,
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
                        viewModel = viewModel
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            content()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun StepProfileSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel,
    onPickSignatureImage: () -> Unit
) {
    FlatStepSectionShell(
        icon = Icons.Filled.Person,
        title = "Personal Details",
        subtitle = "Saved automatically for future letters so you never need to re-enter."
    ) {
        LabeledTextField(
            value = state.personalInfo.fullName,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(fullName = v) } },
            label = "Full Name",
            placeholder = "e.g. Jastin Beda",
            isRequired = true,
            errorMessage = state.formErrors["fullName"],
            testTag = "input_full_name"
        )
        LabeledTextField(
            value = state.personalInfo.email,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(email = v) } },
            label = "Email Address",
            placeholder = "e.g. jastin.beda@gmail.com",
            isRequired = true,
            errorMessage = state.formErrors["email"],
            testTag = "input_email"
        )
        LabeledTextField(
            value = state.personalInfo.phone,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(phone = v) } },
            label = "Phone Number",
            placeholder = "e.g. +255 712 345 678",
            isRequired = true,
            errorMessage = state.formErrors["phone"],
            testTag = "input_phone"
        )
        LabeledTextField(
            value = state.personalInfo.address,
            onValueChange = { v -> viewModel.updatePersonalInfo { it.copy(address = v) } },
            label = "Postal Address",
            placeholder = "e.g. P.O. Box 1231, Dodoma",
            isRequired = true,
            errorMessage = state.formErrors["address"],
            testTag = "input_address"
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
                modifier = Modifier.testTag("btn_next_step_0")
            ) {
                Text("Next: Background")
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
        subtitle = "Add your university and professional degree or qualification."
    ) {
        Column {
            Text(
                text = "Highest Education Level",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            ExposedDropdownMenuBox(
                expanded = educationExpanded,
                onExpandedChange = { educationExpanded = !educationExpanded }
            ) {
                OutlinedTextField(
                    value = state.professionalInfo.highestEducation,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = educationExpanded) },
                    colors = studioTextFieldColors(),
                    shape = MaterialTheme.shapes.small,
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
                            text = { Text(level) },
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
            label = "University / College",
            placeholder = "e.g. University of Dodoma",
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StepJobSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel
) {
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Import Job from URL",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Paste a job advert link to automatically fill title, company, and duties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            fontSize = 13.5.sp
                        )
                    },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { urlFocused = it.isFocused }
                        .testTag("input_job_url")
                )
                Button(
                    onClick = { viewModel.importJobFromUrl() },
                    enabled = !state.isImportingUrl,
                    modifier = Modifier.testTag("btn_import_url")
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
                        Text("Import")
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
        Spacer(modifier = Modifier.height(8.dp))

        FlatStepSectionShell(
            icon = Icons.Filled.Description,
            title = "Target Job Details",
            subtitle = "Confirm the role details, your experience level, and the job description."
        ) {
            LabeledTextField(
                value = state.jobInfo.jobTitle,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobTitle = v) } },
                label = "Target Job Title",
                placeholder = "e.g. Accountant",
                isRequired = true,
                errorMessage = state.formErrors["jobTitle"],
                testTag = "input_job_title"
            )

            LabeledTextField(
                value = state.jobInfo.companyName,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(companyName = v) } },
                label = "Company / Institution Name",
                placeholder = "e.g. CRDB Bank",
                isRequired = true,
                errorMessage = state.formErrors["companyName"],
                testTag = "input_company_name"
            )

            LabeledTextField(
                value = state.jobInfo.companyAddress,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(companyAddress = v) } },
                label = "Company / Institution Address (Optional)",
                placeholder = "e.g. P.O. Box 1414, Dar es Salaam, Tanzania",
                testTag = "input_company_address"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Experience question (Yes / Related / No)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Do You Have Experience in This Position?",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val choices = ExperienceMatchType.entries
                    choices.forEachIndexed { index, type ->
                        val selected = state.jobInfo.experienceType == type
                        SegmentedButton(
                            selected = selected,
                            onClick = { viewModel.updateJobInfo { it.copy(experienceType = type) } },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
                            modifier = Modifier.testTag("exp_choice_${type.name}")
                        ) {
                            Text(type.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                when (state.jobInfo.experienceType) {
                    ExperienceMatchType.YES -> {
                        LabeledTextField(
                            value = state.jobInfo.previousCompany,
                            onValueChange = { v -> viewModel.updateJobInfo { it.copy(previousCompany = v) } },
                            label = "Company / Organization You Worked At",
                            placeholder = "e.g. NMB Bank Plc",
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
                            label = "Related Position Held",
                            placeholder = "e.g. Customer Care Officer, Administrative Assistant, Sales Rep",
                            isRequired = true,
                            errorMessage = state.formErrors["relatedPosition"],
                            testTag = "input_related_position"
                        )
                        LabeledTextField(
                            value = state.jobInfo.previousCompany,
                            onValueChange = { v -> viewModel.updateJobInfo { it.copy(previousCompany = v) } },
                            label = "Company / Organization You Worked At",
                            placeholder = "e.g. Vodacom Tanzania",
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
                            text = "No prior work experience will be mentioned in your letter—it will highlight your education, qualifications, and readiness to contribute.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LabeledTextField(
                    value = state.jobInfo.jobDescription,
                    onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobDescription = v) } },
                    label = "Full Job Description",
                    placeholder = "Paste duties, responsibilities, and qualifications from the job advert...",
                    isRequired = true,
                    errorMessage = state.formErrors["jobDescription"],
                    singleLine = false,
                    minLines = 5,
                    maxLines = 9,
                    testTag = "input_job_description"
                )
                Text(
                    text = "${state.jobInfo.jobDescription.length} characters",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            WizardBackNextRow(
                onBack = { viewModel.previousStep() },
                onNext = { viewModel.nextStep() },
                nextLabel = "Next: Market & Language",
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
                text = "Years of Experience",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$years Yr${if (years == 1) "" else "s"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Application Letter Language",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            LanguageSelectorRow(
                selectedLanguage = state.targetLanguage,
                onSelectLanguage = { viewModel.selectTargetLanguage(it) }
            )
        }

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
                modifier = Modifier.testTag("btn_back_step_3")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Back")
            }

            Button(
                onClick = { viewModel.generateLetters() },
                modifier = Modifier.testTag("btn_generate_letters")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate Letters")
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
        OutlinedButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Back")
        }
        Button(
            onClick = onNext,
            modifier = Modifier.testTag(nextTag)
        ) {
            Text(nextLabel)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}
