package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Work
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.CountryGridSelector
import com.example.ui.components.CuratedJobCard
import com.example.ui.components.HeroStudioBanner
import com.example.ui.components.LabeledTextField
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.RecruitmentCoachCard
import com.example.ui.components.SignatureSectionCard
import com.example.ui.components.SkillChipsPreview
import com.example.ui.components.WizardStepperBar
import com.example.ui.theme.EmeraldGreen
import com.example.ui.viewmodel.LetterStudioUiState
import com.example.ui.viewmodel.LetterStudioViewModel

private val EDUCATION_LEVELS = listOf(
    "Doctorate / PhD",
    "Master's Degree",
    "Bachelor's Degree",
    "Advanced Diploma",
    "Ordinary Diploma",
    "High School Certificate",
    "Professional Certification"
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

            Spacer(modifier = Modifier.height(24.dp))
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
            label = "Physical Address / Location",
            placeholder = "e.g. Mikocheni B, P.O. Box 45123, Dar es Salaam",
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
        icon = Icons.Filled.Work,
        title = "Professional Background",
        subtitle = "Highlight your qualification, experience, and core strengths."
    ) {
        LabeledTextField(
            value = state.professionalInfo.currentPosition,
            onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(currentPosition = v) } },
            label = "Current Title / Role",
            placeholder = "e.g. Software Developer or Jobseeker",
            testTag = "input_current_position"
        )

        Column {
            Text(
                text = "HIGHEST EDUCATION ATTAINED",
                style = MaterialTheme.typography.labelSmall,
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

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "YEARS OF EXPERIENCE",
                    style = MaterialTheme.typography.labelSmall
                )
                val yrs = state.professionalInfo.yearsOfExperience
                Text(
                    text = "$yrs Yr${if (yrs == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Slider(
                value = state.professionalInfo.yearsOfExperience.toFloat(),
                onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(yearsOfExperience = v.toInt()) } },
                valueRange = 0f..20f,
                steps = 19,
                modifier = Modifier.testTag("slider_experience")
            )
        }

        LabeledTextField(
            value = state.professionalInfo.keySkills,
            onValueChange = { v -> viewModel.updateProfessionalInfo { it.copy(keySkills = v) } },
            label = "Key Skills & Certifications (Optional)",
            placeholder = "e.g. Kotlin, SQL, Project Management (comma separated)",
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

@Composable
private fun StepJobSection(
    state: LetterStudioUiState,
    viewModel: LetterStudioViewModel
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        if (state.isLoadingCuratedJobs || state.curatedJobs.isNotEmpty() || state.curatedJobsError != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "JOBSREPORT.ONLINE PREFILL API",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (!state.isLoadingCuratedJobs) {
                        TextButton(onClick = { viewModel.refreshCuratedJobs() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Refresh")
                        }
                    }
                }

                when {
                    state.isLoadingCuratedJobs -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Fetching live job opportunities...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    state.curatedJobsError != null && state.curatedJobs.isEmpty() -> {
                        Text(
                            text = "Could not load partner jobs: ${state.curatedJobsError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> {
                        state.curatedJobs.forEachIndexed { index, opp ->
                            CuratedJobCard(
                                opportunity = opp,
                                isSelected = state.selectedOpportunityId == opp.id,
                                onClick = { viewModel.applyCuratedOpportunity(opp) }
                            )
                            if (index < state.curatedJobs.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(8.dp))
        }

        FlatStepSectionShell(
            icon = Icons.Filled.Description,
            title = "Target Job Parameters",
            subtitle = "Pick a sample role above, import from URL, or paste the job advert."
        ) {
            LabeledTextField(
                value = state.jobInfo.jobTitle,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobTitle = v) } },
                label = "Target Job Title",
                placeholder = "e.g. Senior Systems Developer",
                isRequired = true,
                errorMessage = state.formErrors["jobTitle"],
                testTag = "input_job_title"
            )

            LabeledTextField(
                value = state.jobInfo.companyName,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(companyName = v) } },
                label = "Company / Employer Name",
                placeholder = "e.g. CRDB Bank Plc",
                isRequired = true,
                errorMessage = state.formErrors["companyName"],
                testTag = "input_company_name"
            )

            LabeledTextField(
                value = state.jobInfo.companyAddress,
                onValueChange = { v -> viewModel.updateJobInfo { it.copy(companyAddress = v) } },
                label = "Company Address (Optional)",
                placeholder = "e.g. P.O. Box 7234, Azikiwe Street, Dar es Salaam",
                testTag = "input_company_address"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "LISTING WEB URL (OPTIONAL)",
                    style = MaterialTheme.typography.labelSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.jobInfo.jobUrl,
                        onValueChange = { v -> viewModel.updateJobInfo { it.copy(jobUrl = v) } },
                        placeholder = { Text("https://jobsreport.online/...") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_job_url")
                    )
                    OutlinedButton(
                        onClick = { viewModel.importJobFromUrl() },
                        enabled = !state.isImportingUrl,
                        modifier = Modifier.testTag("btn_import_url")
                    ) {
                        if (state.isImportingUrl) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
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
                text = "APPLICATION LETTER LANGUAGE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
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
