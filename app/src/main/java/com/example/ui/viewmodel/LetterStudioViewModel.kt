package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.LetterParser
import com.example.data.local.AuthTokenStore
import com.example.data.local.JobDraftStore
import com.example.data.local.LetterHubDatabase
import com.example.data.local.LocalLetterRepository
import com.example.data.ocr.JobImageTextExtractor
import com.example.data.ocr.NoReadableTextException
import com.example.data.remote.LiveBackendRepository
import com.example.data.remote.UnauthorizedAuthException
import com.example.model.AccentPalette
import com.example.model.DocumentLayoutConfig
import com.example.model.EditableLetterFields
import com.example.model.ExperienceMatchType
import com.example.model.FontScale
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.SignatureMode
import com.example.data.local.PasswordHasher
import com.example.export.PdfLetterExporter
import com.example.export.PdfMergeEngine
import com.example.model.LETTER_COST_TSH
import com.example.model.MergeDocumentItem
import com.example.model.MergeDocumentRole
import com.example.model.MergeProgressState
import com.example.model.PaymentRequest
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.example.model.UserAccount
import com.example.model.WalletTransaction
import com.example.model.currentLocalDayKey
import com.example.model.reorderMergeItem
import com.example.model.resolveEffectiveFreeLetterDate
import com.example.model.upsertMergeDocuments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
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

enum class AdminTab {
    APPROVALS,
    REVENUE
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
    val isImportingImage: Boolean = false,
    val imageImportError: String? = null,
    val importedImagePreview: Bitmap? = null,
    val importedImageWordCount: Int = 0,
    val importedImageLineCount: Int = 0,
    val isGenerating: Boolean = false,
    val generationStage: String = "",
    val generationError: String? = null,
    val currentPackage: GeneratedLetterPackage? = null,
    val activeTab: StudioTab = StudioTab.APPLICATION,
    val isEditing: Boolean = false,
    val editedApplicationText: String = "",
    val editedCoverText: String = "",
    val editableFields: EditableLetterFields = EditableLetterFields(),
    val layoutConfig: DocumentLayoutConfig = DocumentLayoutConfig(),
    val showArchiveSheet: Boolean = false,
    val archiveSearchQuery: String = "",
    val isSyncingCloud: Boolean = false,
    val snackbarMessage: String? = null,
    val isAuthLoading: Boolean = true,
    val currentAccount: UserAccount? = null,
    val isInLetterWorkspace: Boolean = false,
    val authError: String? = null,
    val isAuthBusy: Boolean = false,
    val isWalletLoading: Boolean = false,
    val walletError: String? = null,
    val walletTransactions: List<WalletTransaction> = emptyList(),
    val userPaymentRequests: List<PaymentRequest> = emptyList(),
    val allPaymentRequests: List<PaymentRequest> = emptyList(),
    val isInAdminPanel: Boolean = false,
    val activeAdminTab: AdminTab = AdminTab.APPROVALS,
    val isAdminActionBusy: Boolean = false,
    val showLetterFeeDialog: Boolean = false,
    val rememberedMobile: String = "",
    val deviceFreeLetterDate: String = "",
    val isInPdfMerge: Boolean = false,
    val mergeDocuments: List<MergeDocumentItem> = emptyList(),
    val mergeProgress: MergeProgressState = MergeProgressState(),
    val mergedResultName: String? = null,
    val mergedResultUri: String? = null,
    val mergedResultPageCount: Int = 0
)

class LetterStudioViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val repository: LocalLetterRepository by lazy {
        val dao = LetterHubDatabase.getInstance(application).letterDao()
        LocalLetterRepository(dao)
    }

    private val authTokenStore: AuthTokenStore by lazy {
        AuthTokenStore(application)
    }

    private val jobDraftStore: JobDraftStore by lazy {
        JobDraftStore(application)
    }

    private val liveBackend: LiveBackendRepository by lazy {
        LiveBackendRepository()
    }

    private val _uiState = MutableStateFlow(LetterStudioUiState())
    val uiState: StateFlow<LetterStudioUiState> = _uiState.asStateFlow()

    private var walletTxJob: Job? = null
    private var userPaymentRequestsJob: Job? = null
    private var adminPaymentRequestsJob: Job? = null
    private var observedWalletMobile: String? = null
    private var observedAdminKey: String? = null
    private var hasAttemptedSessionRefresh: Boolean = false
    private var isRestoringFromToken: Boolean = false

    val savedLetters: StateFlow<List<GeneratedLetterPackage>> = repository.savedLettersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private fun withDeviceFreeLetterDate(account: UserAccount): UserAccount {
        val mergedDeviceDate = resolveEffectiveFreeLetterDate(
            accountDate = authTokenStore.getDeviceFreeLetterDate(),
            deviceDate = _uiState.value.deviceFreeLetterDate
        )
        return account.copy(
            lastFreeLetterDate = resolveEffectiveFreeLetterDate(
                accountDate = account.lastFreeLetterDate,
                deviceDate = mergedDeviceDate
            )
        )
    }

    init {
        val initialRememberedMobile = authTokenStore.getRememberedMobile()
        val initialDeviceFreeDate = authTokenStore.getDeviceFreeLetterDate()
        val savedJobDraft = jobDraftStore.loadDraft()
        if (initialRememberedMobile.isNotBlank() || initialDeviceFreeDate.isNotBlank() || savedJobDraft != null) {
            _uiState.update {
                it.copy(
                    rememberedMobile = initialRememberedMobile,
                    deviceFreeLetterDate = initialDeviceFreeDate,
                    jobInfo = savedJobDraft?.jobInfo ?: it.jobInfo,
                    targetLanguage = savedJobDraft?.targetLanguage ?: it.targetLanguage
                )
            }
        }
        viewModelScope.launch {
            val dbLatestDate = repository.getDeviceWideLatestFreeLetterDate()
            val mergedDeviceDate = resolveEffectiveFreeLetterDate(
                accountDate = authTokenStore.getDeviceFreeLetterDate(),
                deviceDate = dbLatestDate
            )
            if (mergedDeviceDate.isNotBlank()) {
                authTokenStore.saveDeviceFreeLetterDate(mergedDeviceDate)
                _uiState.update { state ->
                    val effectiveDeviceDate = resolveEffectiveFreeLetterDate(
                        accountDate = state.deviceFreeLetterDate,
                        deviceDate = mergedDeviceDate
                    )
                    state.copy(
                        deviceFreeLetterDate = effectiveDeviceDate,
                        currentAccount = state.currentAccount?.let { cur ->
                            cur.copy(
                                lastFreeLetterDate = resolveEffectiveFreeLetterDate(
                                    accountDate = cur.lastFreeLetterDate,
                                    deviceDate = effectiveDeviceDate
                                )
                            )
                        }
                    )
                }
            }
        }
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

        viewModelScope.launch {
            repository.loggedInAccountFlow.collectLatest { account ->
                if (account == null) {
                    walletTxJob?.cancel()
                    walletTxJob = null
                    userPaymentRequestsJob?.cancel()
                    userPaymentRequestsJob = null
                    adminPaymentRequestsJob?.cancel()
                    adminPaymentRequestsJob = null
                    observedWalletMobile = null
                    observedAdminKey = null
                    val storedToken = authTokenStore.getToken()
                    if (storedToken.isNotBlank() && !hasAttemptedSessionRefresh && !isRestoringFromToken) {
                        hasAttemptedSessionRefresh = true
                        isRestoringFromToken = true
                        restoreSessionFromToken(storedToken, fallbackAccount = null)
                    } else if (!isRestoringFromToken) {
                        _uiState.update {
                            it.copy(
                                isAuthLoading = false,
                                currentAccount = null,
                                rememberedMobile = authTokenStore.getRememberedMobile(),
                                isInLetterWorkspace = false,
                                isInStudio = false,
                                isInAdminPanel = false,
                                walletTransactions = emptyList(),
                                userPaymentRequests = emptyList(),
                                allPaymentRequests = emptyList()
                            )
                        }
                    }
                } else {
                    val activeToken = authTokenStore.getToken().ifBlank { account.authToken }
                    if (account.authToken.isNotBlank() && authTokenStore.getToken().isBlank()) {
                        authTokenStore.saveToken(account.authToken)
                    }
                    authTokenStore.saveRememberedMobile(account.mobileNumber)
                    val effectiveAccount = withDeviceFreeLetterDate(account.copy(authToken = activeToken))
                    _uiState.update { state ->
                        val updatedPersonal = state.personalInfo.copy(
                            fullName = state.personalInfo.fullName.ifBlank { effectiveAccount.fullName },
                            phone = state.personalInfo.phone.ifBlank { effectiveAccount.mobileNumber }
                        )
                        state.copy(
                            isAuthLoading = false,
                            currentAccount = effectiveAccount,
                            deviceFreeLetterDate = resolveEffectiveFreeLetterDate(
                                accountDate = state.deviceFreeLetterDate,
                                deviceDate = authTokenStore.getDeviceFreeLetterDate()
                            ),
                            rememberedMobile = effectiveAccount.mobileNumber,
                            personalInfo = updatedPersonal
                        )
                    }
                    if (observedWalletMobile != account.mobileNumber) {
                        observedWalletMobile = account.mobileNumber
                        walletTxJob?.cancel()
                        walletTxJob = viewModelScope.launch {
                            repository.observeWalletTransactions(account.mobileNumber).collectLatest { txs ->
                                _uiState.update { it.copy(walletTransactions = txs) }
                            }
                        }
                        userPaymentRequestsJob?.cancel()
                        userPaymentRequestsJob = viewModelScope.launch {
                            repository.observePaymentRequestsForUser(account.mobileNumber).collectLatest { reqs ->
                                _uiState.update { it.copy(userPaymentRequests = reqs) }
                            }
                        }
                    }
                    val adminKey = if (account.isAdmin) account.mobileNumber else null
                    if (observedAdminKey != adminKey) {
                        observedAdminKey = adminKey
                        adminPaymentRequestsJob?.cancel()
                        if (account.isAdmin) {
                            adminPaymentRequestsJob = viewModelScope.launch {
                                repository.allPaymentRequestsFlow.collectLatest { allReqs ->
                                    _uiState.update { it.copy(allPaymentRequests = allReqs) }
                                }
                            }
                        } else {
                            adminPaymentRequestsJob = null
                            _uiState.update { it.copy(allPaymentRequests = emptyList(), isInAdminPanel = false) }
                        }
                    }
                    if (activeToken.isNotBlank() && !hasAttemptedSessionRefresh && !isRestoringFromToken) {
                        hasAttemptedSessionRefresh = true
                        restoreSessionFromToken(activeToken, fallbackAccount = account)
                    }
                }
            }
        }
    }

    private suspend fun restoreSessionFromToken(
        token: String,
        fallbackAccount: UserAccount?
    ) {
        try {
            val profile = liveBackend.fetchCurrentUser(token)
            val resolvedToken = profile.authToken.ifBlank { token }
            authTokenStore.saveToken(resolvedToken)
            val mobile = profile.mobileNumber.ifBlank { fallbackAccount?.mobileNumber.orEmpty() }
            if (mobile.isBlank() && profile.userId.isBlank()) {
                isRestoringFromToken = false
                _uiState.update { it.copy(isAuthLoading = false) }
                return
            }
            val savedAccount = repository.saveAuthenticatedSession(
                userId = profile.userId.ifBlank { fallbackAccount?.remoteUserId.orEmpty() },
                fullName = profile.fullName.ifBlank { fallbackAccount?.fullName.orEmpty() },
                mobileNumber = mobile.ifBlank { profile.userId },
                serverBalanceTsh = profile.balanceTsh ?: fallbackAccount?.balanceTsh,
                authToken = resolvedToken,
                role = profile.role.ifBlank { "user" },
                isAdmin = profile.isAdmin
            )
            authTokenStore.saveRememberedMobile(savedAccount.mobileNumber)
            val effectiveAccount = withDeviceFreeLetterDate(savedAccount)
            isRestoringFromToken = false
            _uiState.update { state ->
                state.copy(
                    isAuthLoading = false,
                    currentAccount = effectiveAccount,
                    rememberedMobile = effectiveAccount.mobileNumber,
                    personalInfo = state.personalInfo.copy(
                        fullName = state.personalInfo.fullName.ifBlank { effectiveAccount.fullName },
                        phone = state.personalInfo.phone.ifBlank { effectiveAccount.mobileNumber }
                    )
                )
            }
            refreshWallet(silent = true)
            if (savedAccount.isAdmin) {
                refreshAdminPayments(silent = true, refreshWalletAfter = false)
            }
        } catch (e: CancellationException) {
            isRestoringFromToken = false
            throw e
        } catch (e: UnauthorizedAuthException) {
            Log.w(TAG, "Stored session token rejected by /api/auth/user/me", e)
            authTokenStore.clearToken()
            repository.logoutAccount()
            isRestoringFromToken = false
            _uiState.update {
                it.copy(
                    isAuthLoading = false,
                    currentAccount = null,
                    isInLetterWorkspace = false,
                    isInStudio = false,
                    authError = e.message ?: "Your session has expired. Please log in again."
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh profile from /api/auth/user/me", e)
            isRestoringFromToken = false
            _uiState.update {
                it.copy(
                    isAuthLoading = false,
                    currentAccount = fallbackAccount?.let(::withDeviceFreeLetterDate) ?: it.currentAccount
                )
            }
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun registerAccount(
        fullName: String,
        mobileNumber: String,
        password: String,
        confirmPassword: String
    ) {
        val cleanName = fullName.trim()
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        when {
            cleanName.length < 2 -> {
                _uiState.update { it.copy(authError = "Please enter your full name.") }
                return
            }
            !PasswordHasher.isValidMobileNumber(cleanMobile) -> {
                _uiState.update { it.copy(authError = "Enter a valid mobile number (e.g. 0712345678).") }
                return
            }
            password.length < 6 -> {
                _uiState.update { it.copy(authError = "Password must be at least 6 characters.") }
                return
            }
            password != confirmPassword -> {
                _uiState.update { it.copy(authError = "Passwords do not match.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, authError = null) }
            try {
                val remote = liveBackend.registerUser(
                    fullName = cleanName,
                    mobileNumber = cleanMobile,
                    password = password
                )
                if (remote.authToken.isNotBlank()) {
                    authTokenStore.saveToken(remote.authToken)
                }
                hasAttemptedSessionRefresh = true
                val account = repository.saveAuthenticatedSession(
                    userId = remote.userId,
                    fullName = remote.fullName.ifBlank { cleanName },
                    mobileNumber = remote.mobileNumber.ifBlank { cleanMobile },
                    serverBalanceTsh = remote.balanceTsh,
                    authToken = remote.authToken,
                    role = remote.role,
                    isAdmin = remote.isAdmin
                )
                authTokenStore.saveRememberedMobile(account.mobileNumber)
                val effectiveAccount = withDeviceFreeLetterDate(account)
                _uiState.update { state ->
                    state.copy(
                        isAuthBusy = false,
                        isAuthLoading = false,
                        currentAccount = effectiveAccount,
                        rememberedMobile = effectiveAccount.mobileNumber,
                        isInLetterWorkspace = false,
                        isInStudio = false,
                        authError = null,
                        personalInfo = state.personalInfo.copy(
                            fullName = state.personalInfo.fullName.ifBlank { effectiveAccount.fullName },
                            phone = state.personalInfo.phone.ifBlank { effectiveAccount.mobileNumber }
                        ),
                        snackbarMessage = "Account created. Welcome, ${effectiveAccount.fullName}"
                    )
                }
                refreshWallet(silent = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Remote registration failed", e)
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        authError = e.localizedMessage ?: "Unable to create account. Check your internet connection."
                    )
                }
            }
        }
    }

    fun loginAccount(mobileNumber: String, password: String) {
        val raw = mobileNumber.trim()
        val cleanIdentifier = if (raw.contains("@")) {
            raw
        } else {
            PasswordHasher.normalizeMobileNumber(raw)
        }
        when {
            cleanIdentifier.isBlank() -> {
                _uiState.update { it.copy(authError = "Enter your mobile number.") }
                return
            }
            password.isBlank() -> {
                _uiState.update { it.copy(authError = "Enter your password.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, authError = null) }
            try {
                val remote = liveBackend.loginUser(
                    mobileNumber = cleanIdentifier,
                    password = password
                )
                if (remote.authToken.isNotBlank()) {
                    authTokenStore.saveToken(remote.authToken)
                }
                hasAttemptedSessionRefresh = true
                val account = repository.saveAuthenticatedSession(
                    userId = remote.userId,
                    fullName = remote.fullName,
                    mobileNumber = remote.mobileNumber.ifBlank { cleanIdentifier },
                    serverBalanceTsh = remote.balanceTsh,
                    authToken = remote.authToken,
                    role = remote.role,
                    isAdmin = remote.isAdmin
                )
                authTokenStore.saveRememberedMobile(account.mobileNumber)
                val effectiveAccount = withDeviceFreeLetterDate(account)
                _uiState.update { state ->
                    state.copy(
                        isAuthBusy = false,
                        isAuthLoading = false,
                        currentAccount = effectiveAccount,
                        rememberedMobile = effectiveAccount.mobileNumber,
                        isInLetterWorkspace = false,
                        isInStudio = false,
                        authError = null,
                        personalInfo = state.personalInfo.copy(
                            fullName = state.personalInfo.fullName.ifBlank { effectiveAccount.fullName },
                            phone = state.personalInfo.phone.ifBlank { effectiveAccount.mobileNumber }
                        ),
                        snackbarMessage = "Welcome back, ${effectiveAccount.fullName}"
                    )
                }
                refreshWallet(silent = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Remote login failed", e)
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        authError = e.localizedMessage ?: "Sign in failed. Check your credentials and internet connection."
                    )
                }
            }
        }
    }

    fun logoutAccount() {
        viewModelScope.launch {
            authTokenStore.clearToken()
            hasAttemptedSessionRefresh = false
            isRestoringFromToken = false
            repository.logoutAccount()
            _uiState.update {
                it.copy(
                    currentAccount = null,
                    rememberedMobile = authTokenStore.getRememberedMobile(),
                    isInLetterWorkspace = false,
                    isInStudio = false,
                    isInAdminPanel = false,
                    showArchiveSheet = false,
                    authError = null,
                    isWalletLoading = false,
                    walletError = null,
                    userPaymentRequests = emptyList(),
                    allPaymentRequests = emptyList(),
                    snackbarMessage = "Signed out of your account"
                )
            }
        }
    }

    fun refreshWallet(silent: Boolean = false) {
        val account = _uiState.value.currentAccount ?: return
        val token = authTokenStore.getToken().ifBlank { account.authToken }
        if (token.isBlank()) {
            if (!silent) {
                _uiState.update { it.copy(walletError = "Please sign in again to sync your wallet.") }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isWalletLoading = true, walletError = if (silent) it.walletError else null) }
            try {
                val snapshot = liveBackend.fetchWalletMe(token = token, mobileNumber = account.mobileNumber)
                repository.syncWalletSnapshot(
                    mobileNumber = account.mobileNumber,
                    balanceTsh = snapshot.balanceTsh,
                    transactions = snapshot.transactions,
                    replaceTransactions = true
                )
                _uiState.update { state ->
                    val updatedAccount = state.currentAccount?.let { cur ->
                        val withBalance = if (snapshot.balanceTsh != null) cur.copy(balanceTsh = snapshot.balanceTsh) else cur
                        withDeviceFreeLetterDate(withBalance)
                    }
                    state.copy(
                        isWalletLoading = false,
                        walletError = null,
                        currentAccount = updatedAccount,
                        walletTransactions = snapshot.transactions
                    )
                }
                refreshUserPayments(silent = true)
                if (account.isAdmin) {
                    refreshAdminPayments(silent = true, refreshWalletAfter = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnauthorizedAuthException) {
                Log.w(TAG, "Wallet session rejected by server", e)
                authTokenStore.clearToken()
                repository.logoutAccount()
                _uiState.update {
                    it.copy(
                        isWalletLoading = false,
                        walletError = null,
                        currentAccount = null,
                        isInLetterWorkspace = false,
                        isInStudio = false,
                        authError = e.message ?: "Your session has expired. Please log in again."
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wallet sync failed", e)
                _uiState.update {
                    it.copy(
                        isWalletLoading = false,
                        walletError = if (silent && it.walletTransactions.isNotEmpty()) {
                            null
                        } else {
                            e.localizedMessage ?: "Unable to sync wallet right now."
                        }
                    )
                }
            }
        }
    }

    fun topUpBalance(amountTsh: Long, onResult: (Result<Long>) -> Unit) {
        val account = _uiState.value.currentAccount
        if (account == null) {
            onResult(Result.failure(IllegalStateException("Please sign in first.")))
            return
        }
        val token = authTokenStore.getToken().ifBlank { account.authToken }
        if (token.isBlank()) {
            onResult(Result.failure(IllegalStateException("Session expired. Please log in again.")))
            return
        }
        if (amountTsh < 500L || amountTsh > 10_000_000L) {
            onResult(Result.failure(IllegalArgumentException("Enter an amount between TSh 500 and TSh 10,000,000.")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isWalletLoading = true, walletError = null) }
            try {
                val snapshot = liveBackend.topUpWallet(
                    token = token,
                    mobileNumber = account.mobileNumber,
                    amountTsh = amountTsh,
                    description = "Wallet Top-Up"
                )
                val newBalance = snapshot.balanceTsh ?: (account.balanceTsh + amountTsh)
                repository.syncWalletSnapshot(
                    mobileNumber = account.mobileNumber,
                    balanceTsh = newBalance,
                    transactions = snapshot.transactions.takeIf { it.isNotEmpty() },
                    replaceTransactions = snapshot.transactions.isNotEmpty()
                )
                _uiState.update { state ->
                    state.copy(
                        isWalletLoading = false,
                        walletError = null,
                        currentAccount = state.currentAccount?.copy(balanceTsh = newBalance)?.let(::withDeviceFreeLetterDate),
                        walletTransactions = if (snapshot.transactions.isNotEmpty()) snapshot.transactions else state.walletTransactions,
                        snackbarMessage = snapshot.message.ifBlank {
                            "Balance topped up by ${PasswordHasher.formatTsh(amountTsh)}"
                        }
                    )
                }
                if (snapshot.transactions.isEmpty()) {
                    refreshWallet(silent = true)
                }
                onResult(Result.success(newBalance))
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnauthorizedAuthException) {
                authTokenStore.clearToken()
                repository.logoutAccount()
                _uiState.update {
                    it.copy(
                        isWalletLoading = false,
                        currentAccount = null,
                        isInLetterWorkspace = false,
                        isInStudio = false,
                        authError = e.message ?: "Your session has expired. Please log in again."
                    )
                }
                onResult(Result.failure(e))
            } catch (e: Exception) {
                Log.e(TAG, "Wallet top-up failed", e)
                _uiState.update { it.copy(isWalletLoading = false) }
                onResult(Result.failure(e))
            }
        }
    }

    fun deductBalance(amountTsh: Long, reason: String, onResult: (Result<Long>) -> Unit) {
        val account = _uiState.value.currentAccount
        if (account == null) {
            onResult(Result.failure(IllegalStateException("Please sign in first.")))
            return
        }
        val token = authTokenStore.getToken().ifBlank { account.authToken }
        if (token.isBlank()) {
            onResult(Result.failure(IllegalStateException("Session expired. Please log in again.")))
            return
        }
        if (amountTsh <= 0L) {
            onResult(Result.failure(IllegalArgumentException("Enter a valid amount greater than TSh 0.")))
            return
        }
        if (amountTsh > account.balanceTsh) {
            onResult(Result.failure(IllegalArgumentException("Insufficient balance (${PasswordHasher.formatTsh(account.balanceTsh)} available).")))
            return
        }
        val cleanReason = reason.trim().ifBlank { "Balance Deduction" }
        viewModelScope.launch {
            _uiState.update { it.copy(isWalletLoading = true, walletError = null) }
            try {
                val snapshot = liveBackend.deductWallet(
                    token = token,
                    mobileNumber = account.mobileNumber,
                    amountTsh = amountTsh,
                    description = cleanReason
                )
                val newBalance = snapshot.balanceTsh ?: (account.balanceTsh - amountTsh).coerceAtLeast(0L)
                repository.syncWalletSnapshot(
                    mobileNumber = account.mobileNumber,
                    balanceTsh = newBalance,
                    transactions = snapshot.transactions.takeIf { it.isNotEmpty() },
                    replaceTransactions = snapshot.transactions.isNotEmpty()
                )
                _uiState.update { state ->
                    state.copy(
                        isWalletLoading = false,
                        walletError = null,
                        currentAccount = state.currentAccount?.copy(balanceTsh = newBalance)?.let(::withDeviceFreeLetterDate),
                        walletTransactions = if (snapshot.transactions.isNotEmpty()) snapshot.transactions else state.walletTransactions,
                        snackbarMessage = snapshot.message.ifBlank {
                            "Deducted ${PasswordHasher.formatTsh(amountTsh)} from balance"
                        }
                    )
                }
                if (snapshot.transactions.isEmpty()) {
                    refreshWallet(silent = true)
                }
                onResult(Result.success(newBalance))
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnauthorizedAuthException) {
                authTokenStore.clearToken()
                repository.logoutAccount()
                _uiState.update {
                    it.copy(
                        isWalletLoading = false,
                        currentAccount = null,
                        isInLetterWorkspace = false,
                        isInStudio = false,
                        authError = e.message ?: "Your session has expired. Please log in again."
                    )
                }
                onResult(Result.failure(e))
            } catch (e: Exception) {
                Log.e(TAG, "Wallet deduction failed", e)
                _uiState.update { it.copy(isWalletLoading = false) }
                onResult(Result.failure(e))
            }
        }
    }

    fun refreshUserPayments(silent: Boolean = false) {
        val account = _uiState.value.currentAccount ?: return
        val token = authTokenStore.getToken().ifBlank { account.authToken }
        if (token.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val remoteList = liveBackend.fetchMyPaymentRequests(token)
                repository.syncUserPaymentRequestsFromServer(account.mobileNumber, remoteList)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Failed to refresh user payments from server", err)
                if (!silent) {
                    _uiState.update {
                        it.copy(snackbarMessage = err.message ?: "Unable to refresh payments from server.")
                    }
                }
            }
        }
    }

    fun refreshAdminPayments(
        silent: Boolean = false,
        refreshWalletAfter: Boolean = true
    ) {
        val admin = _uiState.value.currentAccount ?: return
        if (!admin.isAdmin) return
        val token = authTokenStore.getToken().ifBlank { admin.authToken }
        if (token.isBlank()) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isAdminActionBusy = true) }
            }
            runCatching {
                // Step 1: GET /api/admin/payments?status=ALL&limit=100
                val remoteList = liveBackend.fetchAdminPaymentRequests(
                    token = token,
                    status = "ALL",
                    limit = 100
                )
                repository.syncAllPaymentRequestsFromServer(remoteList)

                // Step 2: GET /api/user/wallet/me (chained right after admin payments)
                if (refreshWalletAfter) {
                    runCatching {
                        val snapshot = liveBackend.fetchWalletMe(
                            token = token,
                            mobileNumber = admin.mobileNumber
                        )
                        repository.syncWalletSnapshot(
                            mobileNumber = admin.mobileNumber,
                            balanceTsh = snapshot.balanceTsh,
                            transactions = snapshot.transactions,
                            replaceTransactions = true
                        )
                        _uiState.update { state ->
                            val updatedAccount = state.currentAccount?.let { cur ->
                                val withBalance = if (snapshot.balanceTsh != null) cur.copy(balanceTsh = snapshot.balanceTsh) else cur
                                withDeviceFreeLetterDate(withBalance)
                            }
                            state.copy(
                                currentAccount = updatedAccount,
                                walletTransactions = snapshot.transactions
                            )
                        }
                    }.onFailure { walletErr ->
                        if (walletErr is CancellationException) throw walletErr
                        Log.w(TAG, "Chained wallet refresh failed after admin payments", walletErr)
                    }
                }

                if (!silent) {
                    _uiState.update { it.copy(isAdminActionBusy = false) }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Failed to refresh admin payments from server", err)
                if (!silent) {
                    _uiState.update {
                        it.copy(
                            isAdminActionBusy = false,
                            snackbarMessage = err.message ?: "Unable to load payments from server."
                        )
                    }
                }
            }
        }
    }

    fun submitPaymentRequest(
        amountTsh: Long,
        payerName: String,
        senderPhoneOrAgent: String,
        onResult: (Result<PaymentRequest>) -> Unit
    ) {
        val account = _uiState.value.currentAccount
        if (account == null) {
            onResult(Result.failure(IllegalStateException("Tafadhali ingia kwenye akaunti kwanza.")))
            return
        }
        val token = authTokenStore.getToken().ifBlank { account.authToken }
        if (token.isBlank()) {
            onResult(Result.failure(IllegalStateException("Muda wa kuingia umeisha. Tafadhali ingia tena ili kutuma malipo.")))
            return
        }
        viewModelScope.launch {
            val res = runCatching {
                val created = liveBackend.submitPaymentRequest(
                    token = token,
                    amountTsh = amountTsh,
                    payerName = payerName,
                    senderPhoneOrAgent = senderPhoneOrAgent,
                    paymentMethod = "Halotel"
                )
                val normalized = created.copy(
                    userMobile = created.userMobile.ifBlank { account.mobileNumber },
                    userFullName = created.userFullName.ifBlank { account.fullName },
                    userRemoteId = created.userRemoteId.ifBlank { account.remoteUserId },
                    serverSynced = true
                )
                repository.upsertRemotePaymentRequest(normalized)
                normalized
            }
            res.onSuccess { req ->
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Ombi la malipo la ${PasswordHasher.formatTsh(req.amountTsh)} limetumwa kwenye database. Subiri dk 5 hadi 10 kwa uthibitisho."
                    )
                }
                refreshUserPayments(silent = true)
                if (account.isAdmin) {
                    refreshAdminPayments(silent = true)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Live payment submission failed", err)
            }
            onResult(res)
        }
    }

    fun openAdminPanel(initialTab: AdminTab = AdminTab.APPROVALS) {
        val account = _uiState.value.currentAccount ?: return
        if (!account.isAdmin) {
            _uiState.update { it.copy(snackbarMessage = "Admin access required.") }
            return
        }
        _uiState.update {
            it.copy(
                isInAdminPanel = true,
                activeAdminTab = initialTab,
                isInLetterWorkspace = false,
                isInStudio = false,
                showArchiveSheet = false
            )
        }
        refreshAdminPayments(silent = false, refreshWalletAfter = true)
    }

    fun selectAdminTab(tab: AdminTab) {
        _uiState.update { it.copy(activeAdminTab = tab) }
        refreshAdminPayments(silent = true, refreshWalletAfter = true)
    }

    fun closeAdminPanel() {
        _uiState.update {
            it.copy(
                isInAdminPanel = false,
                activeAdminTab = AdminTab.APPROVALS
            )
        }
    }

    fun approvePaymentRequest(
        requestId: String,
        reviewNote: String = "",
        onResult: (Result<PaymentRequest>) -> Unit = {}
    ) {
        val admin = _uiState.value.currentAccount
        if (admin == null || !admin.isAdmin) {
            onResult(Result.failure(SecurityException("Only platform administrators can approve payments.")))
            return
        }
        val adminToken = authTokenStore.getToken().ifBlank { admin.authToken }
        if (adminToken.isBlank()) {
            onResult(Result.failure(IllegalStateException("Admin session expired. Please sign in again.")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAdminActionBusy = true) }
            try {
                val approved = liveBackend.approvePaymentRequest(
                    token = adminToken,
                    requestId = requestId,
                    reviewNote = reviewNote
                )
                val existing = repository.findPaymentRequest(requestId)
                val merged = approved.copy(
                    userMobile = approved.userMobile.ifBlank { existing?.userMobile.orEmpty() },
                    userFullName = approved.userFullName.ifBlank { existing?.userFullName.orEmpty() },
                    amountTsh = if (approved.amountTsh > 0L) approved.amountTsh else existing?.amountTsh ?: 0L,
                    payerName = approved.payerName.ifBlank { existing?.payerName.orEmpty() },
                    senderPhoneOrAgent = approved.senderPhoneOrAgent.ifBlank { existing?.senderPhoneOrAgent.orEmpty() },
                    status = com.example.model.PaymentRequestStatus.APPROVED,
                    reviewedBy = approved.reviewedBy.ifBlank { admin.fullName.ifBlank { admin.mobileNumber } },
                    reviewNote = approved.reviewNote.ifBlank { reviewNote.trim() },
                    serverSynced = true
                )
                repository.upsertRemotePaymentRequest(merged)
                _uiState.update {
                    it.copy(
                        isAdminActionBusy = false,
                        snackbarMessage = "Approved ${PasswordHasher.formatTsh(merged.amountTsh)} for ${merged.userFullName.ifBlank { merged.payerName }} (live DB)"
                    )
                }
                refreshAdminPayments(silent = true, refreshWalletAfter = true)
                onResult(Result.success(merged))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live admin approval failed", e)
                _uiState.update {
                    it.copy(
                        isAdminActionBusy = false,
                        snackbarMessage = e.message ?: "Unable to approve payment on server."
                    )
                }
                onResult(Result.failure(e))
            }
        }
    }

    fun rejectPaymentRequest(
        requestId: String,
        reviewNote: String = "",
        onResult: (Result<PaymentRequest>) -> Unit = {}
    ) {
        val admin = _uiState.value.currentAccount
        if (admin == null || !admin.isAdmin) {
            onResult(Result.failure(SecurityException("Only platform administrators can reject payments.")))
            return
        }
        val adminToken = authTokenStore.getToken().ifBlank { admin.authToken }
        if (adminToken.isBlank()) {
            onResult(Result.failure(IllegalStateException("Admin session expired. Please sign in again.")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAdminActionBusy = true) }
            try {
                val rejected = liveBackend.rejectPaymentRequest(
                    token = adminToken,
                    requestId = requestId,
                    reviewNote = reviewNote
                )
                val existing = repository.findPaymentRequest(requestId)
                val merged = rejected.copy(
                    userMobile = rejected.userMobile.ifBlank { existing?.userMobile.orEmpty() },
                    userFullName = rejected.userFullName.ifBlank { existing?.userFullName.orEmpty() },
                    amountTsh = if (rejected.amountTsh > 0L) rejected.amountTsh else existing?.amountTsh ?: 0L,
                    payerName = rejected.payerName.ifBlank { existing?.payerName.orEmpty() },
                    senderPhoneOrAgent = rejected.senderPhoneOrAgent.ifBlank { existing?.senderPhoneOrAgent.orEmpty() },
                    status = com.example.model.PaymentRequestStatus.REJECTED,
                    reviewedBy = rejected.reviewedBy.ifBlank { admin.fullName.ifBlank { admin.mobileNumber } },
                    reviewNote = rejected.reviewNote.ifBlank { reviewNote.trim() },
                    serverSynced = true
                )
                repository.upsertRemotePaymentRequest(merged)
                _uiState.update {
                    it.copy(
                        isAdminActionBusy = false,
                        snackbarMessage = "Rejected ${PasswordHasher.formatTsh(merged.amountTsh)} request from ${merged.userFullName.ifBlank { merged.payerName }}"
                    )
                }
                refreshAdminPayments(silent = true)
                onResult(Result.success(merged))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live admin rejection failed", e)
                _uiState.update {
                    it.copy(
                        isAdminActionBusy = false,
                        snackbarMessage = e.message ?: "Unable to reject payment on server."
                    )
                }
                onResult(Result.failure(e))
            }
        }
    }

    fun openLetterWorkspace() {
        val account = _uiState.value.currentAccount ?: return
        val effectiveAccount = withDeviceFreeLetterDate(account)
        val todayKey = currentLocalDayKey()
        if (!effectiveAccount.canCreateLetterToday(todayKey)) {
            _uiState.update {
                it.copy(
                    isInLetterWorkspace = false,
                    isInStudio = false,
                    showLetterFeeDialog = true
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isInLetterWorkspace = true,
                isInStudio = false,
                isInAdminPanel = false,
                showLetterFeeDialog = false
            )
        }
    }

    fun dismissLetterFeeDialog() {
        _uiState.update { it.copy(showLetterFeeDialog = false) }
    }

    fun returnToDashboard() {
        _uiState.update {
            it.copy(
                isInLetterWorkspace = false,
                isInStudio = false,
                isInAdminPanel = false,
                isEditing = false,
                showArchiveSheet = false
            )
        }
        refreshWallet(silent = true)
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
        val currentLanguage = _uiState.value.targetLanguage
        _uiState.update { state ->
            state.copy(
                jobInfo = updated,
                formErrors = state.formErrors -
                    "jobTitle" -
                    "companyName" -
                    "jobDescription" -
                    "previousCompany" -
                    "relatedPosition"
            )
        }
        jobDraftStore.saveDraft(updated, currentLanguage)
    }

    fun selectTargetCountry(country: TargetCountry) {
        _uiState.update { it.copy(targetCountry = country) }
    }

    fun selectTargetLanguage(language: TargetLanguage) {
        val currentJobInfo = _uiState.value.jobInfo
        _uiState.update { it.copy(targetLanguage = language) }
        jobDraftStore.saveDraft(currentJobInfo, language)
    }

    fun importJobTextFromImage(uri: Uri, append: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingImage = true,
                    imageImportError = null
                )
            }
            try {
                val result = JobImageTextExtractor.extractTextFromUri(
                    context = getApplication(),
                    uri = uri
                )
                _uiState.update { state ->
                    val mergedDescription = if (append && state.jobInfo.jobDescription.isNotBlank()) {
                        "${state.jobInfo.jobDescription.trimEnd()}\n\n${result.extractedText}"
                    } else {
                        result.extractedText
                    }
                    state.copy(
                        isImportingImage = false,
                        imageImportError = null,
                        importedImagePreview = result.previewBitmap,
                        importedImageWordCount = result.wordCount,
                        importedImageLineCount = result.lineCount,
                        jobInfo = state.jobInfo.copy(jobDescription = mergedDescription),
                        formErrors = state.formErrors - "jobDescription",
                        snackbarMessage = if (append) {
                            "Added ${result.wordCount} words from image"
                        } else {
                            "Extracted ${result.wordCount} words from image"
                        }
                    )
                }
                val latestState = _uiState.value
                jobDraftStore.saveDraft(latestState.jobInfo, latestState.targetLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoReadableTextException) {
                _uiState.update {
                    it.copy(
                        isImportingImage = false,
                        imageImportError = e.message
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Image OCR extraction failed", e)
                _uiState.update {
                    it.copy(
                        isImportingImage = false,
                        imageImportError = e.localizedMessage
                            ?: "Imeshindikana kusoma maandishi kwenye picha. Tafadhali jaribu picha nyingine."
                    )
                }
            }
        }
    }

    fun clearImportedImage() {
        _uiState.update {
            it.copy(
                isImportingImage = false,
                imageImportError = null,
                importedImagePreview = null,
                importedImageWordCount = 0,
                importedImageLineCount = 0
            )
        }
    }

    fun goToStep(step: Int) {
        if (step in 0..3) {
            if (step == 3 && !validateStep(2)) {
                _uiState.update { it.copy(activeStep = 2, isInStudio = false, generationError = null) }
                return
            }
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
        val account = stateSnapshot.currentAccount
        if (account == null) {
            _uiState.update { it.copy(snackbarMessage = "Please sign in first to create a letter.") }
            return
        }
        val effectiveAccount = withDeviceFreeLetterDate(account)
        val todayKey = currentLocalDayKey()
        val isFreeDailyLetter = effectiveAccount.hasFreeLetterAvailableToday(todayKey)
        if (!isFreeDailyLetter && effectiveAccount.balanceTsh < LETTER_COST_TSH) {
            _uiState.update {
                it.copy(
                    isInLetterWorkspace = false,
                    isInStudio = false,
                    showLetterFeeDialog = true,
                    generationError = "Insufficient balance. Each extra letter today costs ${PasswordHasher.formatTsh(LETTER_COST_TSH)}."
                )
            }
            return
        }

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

                // Always record today's usage on this physical device (for both free and paid letters)
                // so switching accounts or creating a new account cannot expose the free daily letter again.
                authTokenStore.saveDeviceFreeLetterDate(todayKey)
                repository.markFreeLetterUsedToday(account.mobileNumber, todayKey)
                val mergedUsedDate = resolveEffectiveFreeLetterDate(effectiveAccount.lastFreeLetterDate, todayKey)

                var updatedAccount: UserAccount = effectiveAccount.copy(lastFreeLetterDate = mergedUsedDate)
                val chargeMessage: String
                if (isFreeDailyLetter) {
                    chargeMessage = "Free daily letter prepared. Next letter today costs ${PasswordHasher.formatTsh(LETTER_COST_TSH)}."
                } else {
                    val token = authTokenStore.getToken().ifBlank { account.authToken }
                    val chargeDesc = "Letter Generation (${stateSnapshot.jobInfo.jobTitle.ifBlank { "Application" }})"
                    var remoteDeducted = false
                    if (token.isNotBlank()) {
                        runCatching {
                            val snapshot = liveBackend.deductWallet(
                                token = token,
                                mobileNumber = account.mobileNumber,
                                amountTsh = LETTER_COST_TSH,
                                description = chargeDesc
                            )
                            val newBal = snapshot.balanceTsh ?: (account.balanceTsh - LETTER_COST_TSH).coerceAtLeast(0L)
                            repository.syncWalletSnapshot(
                                mobileNumber = account.mobileNumber,
                                balanceTsh = newBal,
                                transactions = snapshot.transactions.takeIf { it.isNotEmpty() },
                                replaceTransactions = snapshot.transactions.isNotEmpty()
                            )
                            updatedAccount = updatedAccount.copy(balanceTsh = newBal)
                            remoteDeducted = true
                        }.onFailure { err ->
                            Log.w(TAG, "Remote deduct failed after letter generation; falling back to local ledger", err)
                        }
                    }
                    if (!remoteDeducted) {
                        val deductedLocally = repository.deductLocalLetterFee(
                            mobileNumber = account.mobileNumber,
                            amountTsh = LETTER_COST_TSH,
                            description = chargeDesc
                        )
                        if (deductedLocally) {
                            updatedAccount = updatedAccount.copy(
                                balanceTsh = (account.balanceTsh - LETTER_COST_TSH).coerceAtLeast(0L)
                            )
                        }
                    }
                    chargeMessage = "Application Letters prepared • ${PasswordHasher.formatTsh(LETTER_COST_TSH)} deducted"
                }

                // Clear saved Target Job Details draft automatically once the letter is generated.
                jobDraftStore.clearDraft()

                val finalAccount = updatedAccount
                _uiState.update {
                    val nextDeviceDate = resolveEffectiveFreeLetterDate(it.deviceFreeLetterDate, todayKey)
                    it.copy(
                        isGenerating = false,
                        isInStudio = true,
                        deviceFreeLetterDate = nextDeviceDate,
                        currentAccount = it.currentAccount?.copy(
                            balanceTsh = finalAccount.balanceTsh,
                            lastFreeLetterDate = resolveEffectiveFreeLetterDate(
                                accountDate = finalAccount.lastFreeLetterDate,
                                deviceDate = nextDeviceDate
                            )
                        ),
                        jobInfo = JobInfo(),
                        importedImagePreview = null,
                        importedImageWordCount = 0,
                        importedImageLineCount = 0,
                        imageImportError = null,
                        formErrors = emptyMap(),
                        currentPackage = pkg,
                        activeTab = StudioTab.APPLICATION,
                        isEditing = false,
                        editedApplicationText = pkg.applicationLetter,
                        editedCoverText = pkg.coverLetter,
                        editableFields = LetterParser.extractEditableFields(
                            rawLetter = pkg.applicationLetter,
                            regionalStandard = pkg.regionalStandard,
                            jobInfo = pkg.jobInfo
                        ),
                        snackbarMessage = chargeMessage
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
        _uiState.update { state ->
            val pkg = state.currentPackage
            val activeRaw = if (tab == StudioTab.COVER) state.editedCoverText else state.editedApplicationText
            val fields = if (pkg != null && tab != StudioTab.ATS_INSIGHTS) {
                LetterParser.extractEditableFields(activeRaw, pkg.regionalStandard, pkg.jobInfo)
            } else {
                state.editableFields
            }
            state.copy(activeTab = tab, isEditing = false, editableFields = fields)
        }
    }

    fun toggleEditMode() {
        val current = _uiState.value
        if (current.isEditing) {
            saveCurrentEditsToDatabase()
            _uiState.update {
                it.copy(
                    isEditing = false,
                    snackbarMessage = "Changes saved with formatting preserved"
                )
            }
        } else {
            val pkg = current.currentPackage
            if (pkg != null && !com.example.model.isQuickEditAllowed(pkg.createdAtMillis)) {
                _uiState.update {
                    it.copy(
                        isEditing = false,
                        snackbarMessage = "Muda wa Quick Edit (saa 1) umeisha kwa barua hii."
                    )
                }
                return
            }
            val activeRaw = if (current.activeTab == StudioTab.COVER) {
                current.editedCoverText
            } else {
                current.editedApplicationText
            }
            val fields = if (pkg != null) {
                LetterParser.extractEditableFields(activeRaw, pkg.regionalStandard, pkg.jobInfo)
            } else {
                current.editableFields
            }
            _uiState.update { state ->
                state.copy(
                    isEditing = true,
                    editableFields = fields
                )
            }
        }
    }

    fun updateEditableFields(transform: (EditableLetterFields) -> EditableLetterFields) {
        _uiState.update { state ->
            val updatedFields = transform(state.editableFields)
            when (state.activeTab) {
                StudioTab.APPLICATION -> {
                    val rebuilt = LetterParser.applyEditableFields(
                        originalRawLetter = state.editedApplicationText,
                        fields = updatedFields,
                        personalInfo = state.personalInfo
                    )
                    state.copy(
                        editableFields = updatedFields,
                        editedApplicationText = rebuilt
                    )
                }
                StudioTab.COVER -> {
                    val rebuilt = LetterParser.applyEditableFields(
                        originalRawLetter = state.editedCoverText,
                        fields = updatedFields,
                        personalInfo = state.personalInfo
                    )
                    state.copy(
                        editableFields = updatedFields,
                        editedCoverText = rebuilt
                    )
                }
                StudioTab.ATS_INSIGHTS -> state
            }
        }
    }

    fun restoreOriginalDraft() {
        val pkg = _uiState.value.currentPackage ?: return
        _uiState.update { state ->
            when (state.activeTab) {
                StudioTab.APPLICATION -> state.copy(
                    editedApplicationText = pkg.originalApplicationLetter,
                    editableFields = LetterParser.extractEditableFields(
                        pkg.originalApplicationLetter,
                        pkg.regionalStandard,
                        pkg.jobInfo
                    ),
                    snackbarMessage = "Original Application Letter restored"
                )
                StudioTab.COVER -> state.copy(
                    editedCoverText = pkg.originalCoverLetter,
                    editableFields = LetterParser.extractEditableFields(
                        pkg.originalCoverLetter,
                        pkg.regionalStandard,
                        pkg.jobInfo
                    ),
                    snackbarMessage = "Original Cover Letter restored"
                )
                StudioTab.ATS_INSIGHTS -> state
            }
        }
        saveCurrentEditsToDatabase()
    }

    fun condenseCurrentLetterToOnePage() {
        val state = _uiState.value
        val pkg = state.currentPackage ?: return
        when (state.activeTab) {
            StudioTab.APPLICATION -> {
                val condensed = LetterParser.condenseLetterForOnePage(state.editedApplicationText, maxWords = 185)
                _uiState.update {
                    it.copy(
                        editedApplicationText = condensed,
                        editableFields = LetterParser.extractEditableFields(condensed, pkg.regionalStandard, pkg.jobInfo),
                        snackbarMessage = "Letter condensed concisely for 1 A4 page (Arial 15 pt)"
                    )
                }
                saveCurrentEditsToDatabase()
            }
            StudioTab.COVER -> {
                val condensed = LetterParser.condenseLetterForOnePage(state.editedCoverText, maxWords = 185)
                _uiState.update {
                    it.copy(
                        editedCoverText = condensed,
                        editableFields = LetterParser.extractEditableFields(condensed, pkg.regionalStandard, pkg.jobInfo),
                        snackbarMessage = "Cover letter condensed concisely for 1 A4 page (Arial 15 pt)"
                    )
                }
                saveCurrentEditsToDatabase()
            }
            StudioTab.ATS_INSIGHTS -> Unit
        }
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
        val repairedApp = if (LetterParser.isBodyMissingOrPlaceholder(pkg.applicationLetter) && pkg.originalApplicationLetter.isNotBlank() && !LetterParser.isBodyMissingOrPlaceholder(pkg.originalApplicationLetter)) {
            pkg.originalApplicationLetter
        } else {
            LetterParser.ensureCompleteSections(
                rawLetter = pkg.applicationLetter,
                personalInfo = pkg.personalInfo,
                professionalInfo = pkg.professionalInfo,
                jobInfo = pkg.jobInfo,
                regionalStandard = pkg.regionalStandard,
                targetLanguage = pkg.targetLanguage
            )
        }
        val repairedCover = LetterParser.ensureCompleteSections(
            rawLetter = pkg.coverLetter.ifBlank { repairedApp },
            personalInfo = pkg.personalInfo,
            professionalInfo = pkg.professionalInfo,
            jobInfo = pkg.jobInfo,
            regionalStandard = pkg.regionalStandard,
            targetLanguage = pkg.targetLanguage
        )
        val safePkg = pkg.copy(
            applicationLetter = repairedApp,
            coverLetter = repairedCover
        )
        _uiState.update {
            it.copy(
                personalInfo = safePkg.personalInfo,
                professionalInfo = safePkg.professionalInfo,
                jobInfo = safePkg.jobInfo,
                targetCountry = safePkg.targetCountry,
                targetLanguage = safePkg.targetLanguage,
                currentPackage = safePkg,
                isInLetterWorkspace = true,
                isInStudio = true,
                activeTab = StudioTab.APPLICATION,
                isEditing = false,
                editedApplicationText = safePkg.applicationLetter,
                editedCoverText = safePkg.coverLetter,
                editableFields = LetterParser.extractEditableFields(
                    safePkg.applicationLetter,
                    safePkg.regionalStandard,
                    safePkg.jobInfo
                ),
                showArchiveSheet = false,
                snackbarMessage = "Loaded ${safePkg.jobInfo.companyName} application"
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
        val account = _uiState.value.currentAccount
        if (account != null && !withDeviceFreeLetterDate(account).canCreateLetterToday(currentLocalDayKey())) {
            _uiState.update {
                it.copy(
                    isInLetterWorkspace = false,
                    isInStudio = false,
                    currentPackage = null,
                    isEditing = false,
                    showLetterFeeDialog = true
                )
            }
            return
        }
        val hasProfile = _uiState.value.hasSavedPersonalDetails
        jobDraftStore.clearDraft()
        _uiState.update {
            it.copy(
                activeStep = if (hasProfile) 2 else 0,
                isInStudio = false,
                jobInfo = JobInfo(),
                currentPackage = null,
                isEditing = false,
                formErrors = emptyMap(),
                generationError = null,
                imageImportError = null,
                importedImagePreview = null,
                importedImageWordCount = 0,
                importedImageLineCount = 0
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

    fun openPdfMergeTool(
        preAttachLetter: GeneratedLetterPackage? = null,
        overrideLetterText: String? = null
    ) {
        _uiState.update {
            it.copy(
                isInPdfMerge = true,
                showArchiveSheet = false,
                isInAdminPanel = false,
                mergedResultName = null,
                mergedResultUri = null,
                mergedResultPageCount = 0
            )
        }
        if (preAttachLetter != null) {
            val snapshot = _uiState.value
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) {
                    PdfMergeEngine.exportLetterPackageToTempPdf(
                        context = getApplication(),
                        pkg = preAttachLetter,
                        personalInfo = snapshot.personalInfo.takeIf { it.fullName.isNotBlank() } ?: preAttachLetter.personalInfo,
                        professionalInfo = snapshot.professionalInfo,
                        layoutConfig = snapshot.layoutConfig,
                        overrideLetterText = overrideLetterText
                    )
                }
                result.onSuccess { letterItem ->
                    _uiState.update { state ->
                        state.copy(
                            mergeDocuments = upsertMergeDocuments(
                                existing = state.mergeDocuments,
                                newItems = listOf(letterItem),
                                role = MergeDocumentRole.LETTER
                            ),
                            snackbarMessage = "Barua imewekwa kwenye Hatua 1. Ongeza Vyeti & CV!"
                        )
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed to auto-attach letter PDF for merge", err)
                    _uiState.update {
                        it.copy(snackbarMessage = "Unaweza ku-upload barua yako moja kwa moja kwenye Hatua 1.")
                    }
                }
            }
        }
    }

    fun closePdfMergeTool() {
        _uiState.update { it.copy(isInPdfMerge = false) }
    }

    fun addMergeDocument(uri: Uri, role: MergeDocumentRole) {
        addMergeDocuments(listOf(uri), role)
    }

    fun addMergeDocuments(uris: List<Uri>, role: MergeDocumentRole) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    PdfMergeEngine.inspectDocument(
                        context = getApplication(),
                        uri = uri,
                        role = role
                    ).getOrNull()
                }
            }
            if (inspected.isEmpty()) {
                _uiState.update {
                    it.copy(snackbarMessage = "Imeshindikana kusoma faili ulilochagua. Tumia PDF au picha (JPG/PNG).")
                }
                return@launch
            }
            val skippedCount = uris.size - inspected.size
            _uiState.update { state ->
                val msg = buildString {
                    append(
                        when (role) {
                            MergeDocumentRole.LETTER -> "Barua imeongezwa"
                            MergeDocumentRole.CERTIFICATE ->
                                if (inspected.size == 1) "Cheti kimeongezwa" else "Vyeti ${inspected.size} vimeongezwa"
                            MergeDocumentRole.CV -> "CV imeongezwa"
                        }
                    )
                    if (skippedCount > 0) append(" ($skippedCount hazikusomeka)")
                }
                state.copy(
                    mergeDocuments = upsertMergeDocuments(state.mergeDocuments, inspected, role),
                    mergedResultName = null,
                    mergedResultUri = null,
                    mergedResultPageCount = 0,
                    snackbarMessage = msg
                )
            }
        }
    }

    fun removeMergeDocument(id: String) {
        _uiState.update { state ->
            state.copy(
                mergeDocuments = state.mergeDocuments.filterNot { it.id == id },
                mergedResultName = null,
                mergedResultUri = null,
                mergedResultPageCount = 0
            )
        }
    }

    fun moveMergeDocument(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            state.copy(
                mergeDocuments = reorderMergeItem(state.mergeDocuments, fromIndex, toIndex),
                mergedResultName = null,
                mergedResultUri = null,
                mergedResultPageCount = 0
            )
        }
    }

    fun mergeAndDownloadDocuments(
        onSaved: (PdfLetterExporter.SavedPdfResult) -> Unit = {}
    ) {
        val docs = _uiState.value.mergeDocuments
        if (docs.size < 2) {
            _uiState.update {
                it.copy(snackbarMessage = "Ongeza angalau nyaraka 2 ili kuunganisha kuwa PDF moja.")
            }
            return
        }
        val totalPages = docs.sumOf { it.pageCount.coerceAtLeast(1) }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    mergeProgress = MergeProgressState(
                        isMerging = true,
                        totalDocuments = docs.size,
                        totalPages = totalPages,
                        stageText = "Inaandaa nyaraka zako..."
                    )
                )
            }
            val result = withContext(Dispatchers.IO) {
                PdfMergeEngine.mergeToDownloads(
                    context = getApplication(),
                    items = docs,
                    onProgress = { prog ->
                        _uiState.update { it.copy(mergeProgress = prog) }
                    }
                )
            }
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        mergeProgress = MergeProgressState(isMerging = false),
                        mergedResultName = saved.fileName,
                        mergedResultUri = saved.uri.toString(),
                        mergedResultPageCount = totalPages,
                        snackbarMessage = "Document moja imepakuliwa (Downloads): ${saved.fileName}"
                    )
                }
                onSaved(saved)
            }.onFailure { err ->
                Log.e(TAG, "PDF merge failed", err)
                _uiState.update {
                    it.copy(
                        mergeProgress = MergeProgressState(isMerging = false),
                        snackbarMessage = err.localizedMessage ?: "Imeshindikana kuunganisha document."
                    )
                }
            }
        }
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
            if (state.personalInfo.address.isBlank()) errors["address"] = "Postal address is required"
        }

        if (step == 2) {
            if (state.jobInfo.jobTitle.isBlank()) errors["jobTitle"] = "Nilazima kujaza hapa"
            if (state.jobInfo.companyName.isBlank()) errors["companyName"] = "Nilazima kujaza hapa"
            if (state.jobInfo.experienceType == ExperienceMatchType.YES && state.jobInfo.previousCompany.isBlank()) {
                errors["previousCompany"] = "Enter the company where you worked"
            }
            if (state.jobInfo.experienceType == ExperienceMatchType.RELATED) {
                if (state.jobInfo.relatedPosition.isBlank()) {
                    errors["relatedPosition"] = "Enter your related position (e.g. Customer Care)"
                }
                if (state.jobInfo.previousCompany.isBlank()) {
                    errors["previousCompany"] = "Enter the company where you worked"
                }
            }
            if (state.jobInfo.jobDescription.trim().length < 20) {
                errors["jobDescription"] = "Enter at least 20 characters of the job description"
            }
        }

        val immediateRequiredAlert = if (errors.containsKey("jobTitle") || errors.containsKey("companyName")) {
            "Nilazima kujaza hapa"
        } else {
            null
        }
        _uiState.update {
            it.copy(
                formErrors = errors,
                snackbarMessage = immediateRequiredAlert ?: it.snackbarMessage
            )
        }
        return errors.isEmpty()
    }
}
