package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.LetterParser
import com.example.data.local.LetterHubDatabase
import com.example.data.local.LocalLetterRepository
import com.example.data.remote.LiveBackendRepository
import com.example.model.AccentPalette
import com.example.model.CuratedJobOpportunity
import com.example.model.DocumentLayoutConfig
import com.example.model.FontScale
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.SignatureMode
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "LetterStudioViewModel"

enum class StudioTab {
    APPLICATION,
    COVER,
    ATS_INSIGHTS
}

data class LetterStudioUiState(
    val activeStep: Int = 0,
    val isInStudio: Boolean = false,
    val hasSavedPersonalDetails: Boolean = false,
    val personalInfo: PersonalInfo = PersonalInfo(),
    val professionalInfo: ProfessionalInfo = ProfessionalInfo(),
    val jobInfo: JobInfo = JobInfo(),
    val targetCountry: TargetCountry = TargetCountry.TANZANIA,
    val targetLanguage: TargetLanguage = TargetLanguage.ENGLISH,
    val formErrors: Map<String, String> = emptyMap(),
    val curatedJobs: List<CuratedJobOpportunity> = emptyList(),
    val isLoadingCuratedJobs: Boolean = false,
    val curatedJobsError: String? = null,
    val selectedOpportunityId: String? = null,
    val isImportingUrl: Boolean = false,
    val urlImportError: String? = null,
    val isGenerating: Boolean = false,
    val generationStage: String = "",
    val generationError: String? = null,
    val currentPackage: GeneratedLetterPackage? = null,
    val activeTab: StudioTab = StudioTab.APPLICATION,
    val isEditing: Boolean = false,
    val editedApplicationText: String = "",
    val editedCoverText: String = "",
    val layoutConfig: DocumentLayoutConfig = DocumentLayoutConfig(),
    val showArchiveSheet: Boolean = false,
    val archiveSearchQuery: String = "",
    val isSyncingCloud: Boolean = false,
    val snackbarMessage: String? = null
)

class LetterStudioViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val repository: LocalLetterRepository by lazy {
        val dao = LetterHubDatabase.getInstance(application).letterDao()
        LocalLetterRepository(dao)
    }

    private val liveBackend: LiveBackendRepository by lazy {
        LiveBackendRepository()
    }

    private val _uiState = MutableStateFlow(LetterStudioUiState())
    val uiState: StateFlow<LetterStudioUiState> = _uiState.asStateFlow()

    val savedLetters: StateFlow<List<GeneratedLetterPackage>> = repository.savedLettersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            val savedProfile = repository.profileFlow.firstOrNull()
            if (savedProfile != null) {
                val (personal, professional) = savedProfile
                val profileComplete = personal.fullName.isNotBlank() &&
                    personal.email.isNotBlank() &&
                    personal.phone.isNotBlank() &&
                    personal.address.isNotBlank()
                _uiState.update { state ->
                    val shouldAutoAdvance = profileComplete && state.activeStep == 0 && !state.isInStudio
                    state.copy(
                        personalInfo = personal,
                        professionalInfo = professional,
                        hasSavedPersonalDetails = profileComplete,
                        activeStep = if (shouldAutoAdvance) 2 else state.activeStep,
                        layoutConfig = state.layoutConfig.copy(
                            signatureMode = if (personal.signatureImagePath.isNotBlank()) {
                                SignatureMode.UPLOADED
                            } else {
                                SignatureMode.TYPED
                            }
                        )
                    )
                }
                if (personal.email.isNotBlank()) {
                    syncHistoryFromCloud(personal.email)
                }
            }
        }
        refreshCuratedJobs()
    }

    fun refreshCuratedJobs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCuratedJobs = true, curatedJobsError = null) }
            try {
                val jobs = liveBackend.fetchCuratedJobs()
                _uiState.update { it.copy(curatedJobs = jobs, isLoadingCuratedJobs = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to fetch live curated jobs", e)
                _uiState.update {
                    it.copy(
                        isLoadingCuratedJobs = false,
                        curatedJobsError = e.localizedMessage ?: "Unable to reach JobsReport API"
                    )
                }
            }
        }
    }

    fun syncHistoryFromCloud(email: String = _uiState.value.personalInfo.email) {
        if (email.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingCloud = true) }
            try {
                val current = _uiState.value
                val cloudLetters = liveBackend.fetchCloudLetterHistory(
                    email = email,
                    fallbackPersonal = current.personalInfo,
                    fallbackProfessional = current.professionalInfo
                )
                cloudLetters.forEach { repository.saveLetterPackage(it) }
                _uiState.update { it.copy(isSyncingCloud = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud history sync failed", e)
                _uiState.update { it.copy(isSyncingCloud = false) }
            }
        }
    }

    fun updatePersonalInfo(transform: (PersonalInfo) -> PersonalInfo) {
        val updated = transform(_uiState.value.personalInfo)
        val profileComplete = updated.fullName.isNotBlank() &&
            updated.email.isNotBlank() &&
            updated.phone.isNotBlank() &&
            updated.address.isNotBlank()
        _uiState.update { state ->
            state.copy(
                personalInfo = updated,
                hasSavedPersonalDetails = profileComplete,
                formErrors = state.formErrors - "fullName" - "email" - "phone" - "address",
                layoutConfig = if (updated.signatureImagePath.isNotBlank() && state.personalInfo.signatureImagePath != updated.signatureImagePath) {
                    state.layoutConfig.copy(signatureMode = SignatureMode.UPLOADED)
                } else if (updated.signatureImagePath.isBlank() && state.layoutConfig.signatureMode == SignatureMode.UPLOADED) {
                    state.layoutConfig.copy(signatureMode = SignatureMode.TYPED)
                } else {
                    state.layoutConfig
                }
            )
        }
        persistProfileAsync()
    }

    fun updateProfessionalInfo(transform: (ProfessionalInfo) -> ProfessionalInfo) {
        val updated = transform(_uiState.value.professionalInfo)
        _uiState.update { it.copy(professionalInfo = updated) }
        persistProfileAsync()
    }

    fun updateJobInfo(transform: (JobInfo) -> JobInfo) {
        val updated = transform(_uiState.value.jobInfo)
        _uiState.update { state ->
            state.copy(
                jobInfo = updated,
                formErrors = state.formErrors - "jobTitle" - "companyName" - "jobDescription",
                urlImportError = null
            )
        }
    }

    fun selectTargetCountry(country: TargetCountry) {
        _uiState.update { it.copy(targetCountry = country) }
    }

    fun selectTargetLanguage(language: TargetLanguage) {
        _uiState.update { it.copy(targetLanguage = language) }
    }

    fun applyCuratedOpportunity(opportunity: CuratedJobOpportunity) {
        _uiState.update { state ->
            state.copy(
                jobInfo = opportunity.jobInfo,
                targetCountry = opportunity.suggestedCountry,
                selectedOpportunityId = opportunity.id,
                formErrors = state.formErrors - "jobTitle" - "companyName" - "jobDescription",
                snackbarMessage = "Loaded ${opportunity.jobInfo.companyName} role from JobsReport API"
            )
        }
    }

    fun importJobFromUrl() {
        val url = _uiState.value.jobInfo.jobUrl.trim()
        if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            _uiState.update { it.copy(urlImportError = "Enter a valid listing URL starting with http:// or https://") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingUrl = true, urlImportError = null) }
            try {
                val imported = liveBackend.extractJobFromUrl(url)
                _uiState.update { state ->
                    state.copy(
                        isImportingUrl = false,
                        jobInfo = imported.copy(
                            jobTitle = imported.jobTitle.ifBlank { state.jobInfo.jobTitle },
                            companyName = imported.companyName.ifBlank { state.jobInfo.companyName },
                            companyAddress = imported.companyAddress.ifBlank { state.jobInfo.companyAddress },
                            jobDescription = imported.jobDescription.ifBlank { state.jobInfo.jobDescription }
                        ),
                        formErrors = state.formErrors - "jobTitle" - "companyName" - "jobDescription",
                        snackbarMessage = "Job details imported from URL via live AI"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "URL import failed", e)
                _uiState.update {
                    it.copy(
                        isImportingUrl = false,
                        urlImportError = e.localizedMessage ?: "Failed to analyze URL. Please paste details manually."
                    )
                }
            }
        }
    }

    fun goToStep(step: Int) {
        if (step in 0..3) {
            _uiState.update { it.copy(activeStep = step, isInStudio = false, generationError = null) }
        }
    }

    fun nextStep() {
        val current = _uiState.value.activeStep
        if (!validateStep(current)) return
        persistProfileAsync()
        if (current == 0 && _uiState.value.personalInfo.email.isNotBlank()) {
            syncHistoryFromCloud(_uiState.value.personalInfo.email)
        }
        if (current < 3) {
            _uiState.update { it.copy(activeStep = current + 1) }
        }
    }

    fun previousStep() {
        val current = _uiState.value.activeStep
        if (current > 0) {
            _uiState.update { it.copy(activeStep = current - 1) }
        }
    }

    fun generateLetters() {
        if (!validateStep(0)) {
            _uiState.update { it.copy(activeStep = 0) }
            return
        }
        if (!validateStep(2)) {
            _uiState.update { it.copy(activeStep = 2) }
            return
        }

        val stateSnapshot = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    generationError = null,
                    generationStage = "Connecting to coverletter.jobsreport.online..."
                )
            }
            try {
                repository.saveProfile(stateSnapshot.personalInfo, stateSnapshot.professionalInfo)
                val pkg = liveBackend.generateLetterPackage(
                    personalInfo = stateSnapshot.personalInfo,
                    professionalInfo = stateSnapshot.professionalInfo,
                    jobInfo = stateSnapshot.jobInfo,
                    targetCountry = stateSnapshot.targetCountry,
                    targetLanguage = stateSnapshot.targetLanguage,
                    onStageUpdate = { stage ->
                        _uiState.update { it.copy(generationStage = stage) }
                    }
                )
                repository.saveLetterPackage(pkg)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        isInStudio = true,
                        currentPackage = pkg,
                        activeTab = StudioTab.APPLICATION,
                        isEditing = false,
                        editedApplicationText = LetterParser.stripComments(pkg.applicationLetter),
                        editedCoverText = LetterParser.stripComments(pkg.coverLetter),
                        snackbarMessage = "Application Letters prepared via live backend"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Letter generation failed", e)
                val message = e.localizedMessage ?: "Unable to connect to coverletter.jobsreport.online"
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationError = message,
                        snackbarMessage = "Generation error: $message"
                    )
                }
            }
        }
    }

    fun dismissGenerationError() {
        _uiState.update { it.copy(generationError = null) }
    }

    fun selectStudioTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab, isEditing = false) }
    }

    fun toggleEditMode() {
        val current = _uiState.value
        if (current.isEditing) {
            saveCurrentEditsToDatabase()
            _uiState.update {
                it.copy(
                    isEditing = false,
                    snackbarMessage = "Changes saved to your archive"
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    isEditing = true,
                    editedApplicationText = LetterParser.stripComments(state.editedApplicationText),
                    editedCoverText = LetterParser.stripComments(state.editedCoverText)
                )
            }
        }
    }

    fun updateActiveEditedText(newText: String) {
        _uiState.update { state ->
            when (state.activeTab) {
                StudioTab.APPLICATION -> state.copy(editedApplicationText = newText)
                StudioTab.COVER -> state.copy(editedCoverText = newText)
                StudioTab.ATS_INSIGHTS -> state
            }
        }
    }

    fun restoreOriginalDraft() {
        val pkg = _uiState.value.currentPackage ?: return
        _uiState.update { state ->
            when (state.activeTab) {
                StudioTab.APPLICATION -> state.copy(
                    editedApplicationText = LetterParser.stripComments(pkg.originalApplicationLetter),
                    snackbarMessage = "Original Application Letter restored"
                )
                StudioTab.COVER -> state.copy(
                    editedCoverText = LetterParser.stripComments(pkg.originalCoverLetter),
                    snackbarMessage = "Original Cover Letter restored"
                )
                StudioTab.ATS_INSIGHTS -> state
            }
        }
        saveCurrentEditsToDatabase()
    }

    fun updateMarginSize(marginSize: MarginSize) {
        _uiState.update { it.copy(layoutConfig = it.layoutConfig.copy(marginSize = marginSize)) }
    }

    fun updateFontScale(fontScale: FontScale) {
        _uiState.update { it.copy(layoutConfig = it.layoutConfig.copy(fontScale = fontScale)) }
    }

    fun updateAccentPalette(palette: AccentPalette) {
        _uiState.update { it.copy(layoutConfig = it.layoutConfig.copy(accentPalette = palette)) }
    }

    fun setArchiveSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showArchiveSheet = visible) }
        if (visible && _uiState.value.personalInfo.email.isNotBlank()) {
            syncHistoryFromCloud(_uiState.value.personalInfo.email)
        }
    }

    fun updateArchiveSearch(query: String) {
        _uiState.update { it.copy(archiveSearchQuery = query) }
    }

    fun restoreSavedPackage(pkg: GeneratedLetterPackage) {
        _uiState.update {
            it.copy(
                personalInfo = pkg.personalInfo,
                professionalInfo = pkg.professionalInfo,
                jobInfo = pkg.jobInfo,
                targetCountry = pkg.targetCountry,
                targetLanguage = pkg.targetLanguage,
                currentPackage = pkg,
                isInStudio = true,
                activeTab = StudioTab.APPLICATION,
                isEditing = false,
                editedApplicationText = LetterParser.stripComments(pkg.applicationLetter),
                editedCoverText = LetterParser.stripComments(pkg.coverLetter),
                showArchiveSheet = false,
                snackbarMessage = "Loaded ${pkg.jobInfo.companyName} application"
            )
        }
    }

    fun deleteSavedPackage(id: String) {
        viewModelScope.launch {
            repository.deleteLetter(id)
            liveBackend.deleteCloudLetter(id)
            _uiState.update { state ->
                val clearedCurrent = state.currentPackage?.id == id
                state.copy(
                    currentPackage = if (clearedCurrent) null else state.currentPackage,
                    isInStudio = if (clearedCurrent) false else state.isInStudio,
                    snackbarMessage = "Letter deleted from archive"
                )
            }
        }
    }

    fun startNewDraftPreservingProfile() {
        val hasProfile = _uiState.value.hasSavedPersonalDetails
        _uiState.update {
            it.copy(
                activeStep = if (hasProfile) 2 else 0,
                isInStudio = false,
                jobInfo = JobInfo(),
                selectedOpportunityId = null,
                currentPackage = null,
                isEditing = false,
                formErrors = emptyMap(),
                generationError = null
            )
        }
    }

    fun openSavedProfileEditor() {
        _uiState.update { it.copy(activeStep = 0, isInStudio = false, generationError = null) }
    }

    fun returnToWizardFromStudio() {
        _uiState.update { it.copy(isInStudio = false, isEditing = false) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun saveCurrentEditsToDatabase() {
        val state = _uiState.value
        val pkg = state.currentPackage ?: return
        val updatedPkg = pkg.copy(
            applicationLetter = state.editedApplicationText,
            coverLetter = state.editedCoverText
        )
        _uiState.update { it.copy(currentPackage = updatedPkg) }
        viewModelScope.launch {
            repository.updateLetterTexts(updatedPkg)
        }
    }

    private fun persistProfileAsync() {
        val state = _uiState.value
        viewModelScope.launch {
            repository.saveProfile(state.personalInfo, state.professionalInfo)
            liveBackend.syncCandidateProfile(state.personalInfo, state.professionalInfo)
        }
    }

    private fun validateStep(step: Int): Boolean {
        val state = _uiState.value
        val errors = mutableMapOf<String, String>()

        if (step == 0) {
            if (state.personalInfo.fullName.isBlank()) errors["fullName"] = "Full name is required"
            if (state.personalInfo.email.isBlank()) {
                errors["email"] = "Email address is required"
            } else if (!Patterns.EMAIL_ADDRESS.matcher(state.personalInfo.email.trim()).matches()) {
                errors["email"] = "Enter a valid email address"
            }
            if (state.personalInfo.phone.isBlank()) errors["phone"] = "Phone number is required"
            if (state.personalInfo.address.isBlank()) errors["address"] = "Physical address is required"
        }

        if (step == 2) {
            if (state.jobInfo.jobTitle.isBlank()) errors["jobTitle"] = "Target job title is required"
            if (state.jobInfo.companyName.isBlank()) errors["companyName"] = "Company name is required"
            if (state.jobInfo.jobDescription.trim().length < 20) {
                errors["jobDescription"] = "Enter at least 20 characters of the job description"
            }
        }

        _uiState.update { it.copy(formErrors = errors) }
        return errors.isEmpty()
    }
}
