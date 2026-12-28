package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.export.PdfLetterExporter
import com.example.export.SignatureStorage
import com.example.model.DocumentLayoutConfig
import com.example.model.PaymentRequestStatus
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.ui.components.SavedLettersSheet
import com.example.ui.screens.AccountDashboardScreen
import com.example.ui.screens.AdminPaymentsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.StudioWorkspaceScreen
import com.example.ui.screens.WizardScreen
import com.example.ui.theme.LetterHubTheme
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.LetterStudioViewModel

private data class PendingPdfSavePayload(
    val letterText: String,
    val personalInfo: PersonalInfo,
    val professionalInfo: ProfessionalInfo,
    val regionalStandard: RegionalStandard,
    val layoutConfig: DocumentLayoutConfig
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LetterHubTheme {
                LetterHubAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LetterHubAppRoot(
    viewModel: LetterStudioViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedLetters by viewModel.savedLetters.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPdfPayload by remember { mutableStateOf<PendingPdfSavePayload?>(null) }

    val signaturePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = SignatureStorage.copyPickedImageToInternal(context, uri)
            if (savedPath != null) {
                viewModel.updatePersonalInfo { it.copy(signatureImagePath = savedPath) }
                viewModel.showMessage("Signature scan added")
            } else {
                viewModel.showMessage("Could not read selected image")
            }
        }
    }

    val pdfCreateDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val payload = pendingPdfPayload
        pendingPdfPayload = null
        if (uri != null && payload != null) {
            val ok = PdfLetterExporter.writePdfToUri(
                context = context,
                uri = uri,
                personalInfo = payload.personalInfo,
                professionalInfo = payload.professionalInfo,
                letterText = payload.letterText,
                standard = payload.regionalStandard,
                layoutConfig = payload.layoutConfig,
                jobInfo = state.currentPackage?.jobInfo ?: state.jobInfo
            )
            viewModel.showMessage(if (ok) "PDF saved successfully" else "Failed to write PDF file")
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val signedInAccount = state.currentAccount
    val isAuthenticated = signedInAccount != null
    val isShowingAdminPanel = state.isInAdminPanel && signedInAccount?.isAdmin == true
    val pendingAdminPaymentsCount = remember(state.allPaymentRequests) {
        state.allPaymentRequests.count { it.status == PaymentRequestStatus.PENDING }
    }

    BackHandler(
        enabled = isAuthenticated && (state.showArchiveSheet || isShowingAdminPanel || state.isInLetterWorkspace)
    ) {
        when {
            state.showArchiveSheet -> viewModel.setArchiveSheetVisible(false)
            isShowingAdminPanel -> viewModel.closeAdminPanel()
            state.isInStudio -> viewModel.returnToWizardFromStudio()
            state.isInLetterWorkspace && state.activeStep > 0 -> viewModel.previousStep()
            state.isInLetterWorkspace -> viewModel.returnToDashboard()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (signedInAccount != null) {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            navigationIcon = {
                                if (isShowingAdminPanel) {
                                    IconButton(
                                        onClick = { viewModel.closeAdminPanel() },
                                        modifier = Modifier.testTag("nav_back_from_admin")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back to dashboard"
                                        )
                                    }
                                } else if (state.isInLetterWorkspace) {
                                    IconButton(
                                        onClick = {
                                            if (state.isInStudio) {
                                                viewModel.returnToWizardFromStudio()
                                            } else {
                                                viewModel.returnToDashboard()
                                            }
                                        },
                                        modifier = Modifier.testTag(
                                            if (state.isInStudio) "nav_back_to_wizard" else "nav_back_to_dashboard"
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = if (state.isInStudio) {
                                                "Back to form"
                                            } else {
                                                "Back to dashboard"
                                            }
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 12.dp)
                                            .size(34.dp)
                                            .background(RoyalBlue, RoundedCornerShape(9.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "L",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = if (isShowingAdminPanel) {
                                            stringResource(R.string.admin_panel_title)
                                        } else {
                                            stringResource(R.string.app_name)
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = when {
                                            isShowingAdminPanel -> stringResource(R.string.admin_panel_subtitle)
                                            state.isInLetterWorkspace -> stringResource(R.string.brand_subtitle)
                                            else -> "Account Dashboard"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            actions = {
                                if (isShowingAdminPanel) {
                                    IconButton(
                                        onClick = { viewModel.logoutAccount() },
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .testTag("btn_logout")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = stringResource(R.string.dashboard_sign_out)
                                        )
                                    }
                                } else if (state.isInLetterWorkspace) {
                                    OutlinedButton(
                                        onClick = { viewModel.setArchiveSheetVisible(true) },
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .testTag("btn_open_archive")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (savedLetters.isNotEmpty()) {
                                                    Badge { Text("${savedLetters.size}") }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.History,
                                                contentDescription = "Saved Letters",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.saved_letters),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    if (signedInAccount.isAdmin) {
                                        IconButton(
                                            onClick = { viewModel.openAdminPanel() },
                                            modifier = Modifier.testTag("btn_open_admin_panel")
                                        ) {
                                            BadgedBox(
                                                badge = {
                                                    if (pendingAdminPaymentsCount > 0) {
                                                        Badge { Text("$pendingAdminPaymentsCount") }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AdminPanelSettings,
                                                    contentDescription = "Admin Payment Approvals"
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.setArchiveSheetVisible(true) },
                                        modifier = Modifier.testTag("btn_open_archive")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (savedLetters.isNotEmpty()) {
                                                    Badge { Text("${savedLetters.size}") }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.History,
                                                contentDescription = "Saved Letters"
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.logoutAccount() },
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .testTag("btn_logout")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = stringResource(R.string.dashboard_sign_out)
                                        )
                                    }
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        ) { innerPadding ->
            when {
                state.isAuthLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                signedInAccount == null -> {
                    AuthScreen(
                        isAuthBusy = state.isAuthBusy,
                        authError = state.authError,
                        onClearError = { viewModel.clearAuthError() },
                        onLogin = { mobile, password ->
                            viewModel.loginAccount(mobile, password)
                        },
                        onRegister = { fullName, mobile, password, confirmPassword ->
                            viewModel.registerAccount(fullName, mobile, password, confirmPassword)
                        },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                state.isInAdminPanel && signedInAccount.isAdmin -> {
                    AdminPaymentsScreen(
                        adminAccount = signedInAccount,
                        paymentRequests = state.allPaymentRequests,
                        isActionBusy = state.isAdminActionBusy,
                        onApproveRequest = { id, note, onResult ->
                            viewModel.approvePaymentRequest(id, note, onResult)
                        },
                        onRejectRequest = { id, note, onResult ->
                            viewModel.rejectPaymentRequest(id, note, onResult)
                        },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                !state.isInLetterWorkspace -> {
                    AccountDashboardScreen(
                        account = signedInAccount,
                        savedLettersCount = savedLetters.size,
                        transactions = state.walletTransactions,
                        userPaymentRequests = state.userPaymentRequests,
                        pendingAdminPaymentsCount = pendingAdminPaymentsCount,
                        isWalletLoading = state.isWalletLoading,
                        walletError = state.walletError,
                        onRefreshWallet = { viewModel.refreshWallet(silent = false) },
                        onSubmitPaymentRequest = { amount, payerName, senderPhoneOrAgent, onResult ->
                            viewModel.submitPaymentRequest(amount, payerName, senderPhoneOrAgent, onResult)
                        },
                        onDeductBalance = { amount, reason, onResult ->
                            viewModel.deductBalance(amount, reason, onResult)
                        },
                        onOpenAdminPanel = { viewModel.openAdminPanel() },
                        onCreateLetterClick = { viewModel.openLetterWorkspace() },
                        onOpenSavedLettersClick = { viewModel.setArchiveSheetVisible(true) },
                        showLetterFeeDialog = state.showLetterFeeDialog,
                        onDismissLetterFeeDialog = { viewModel.dismissLetterFeeDialog() },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                else -> {
                    val currentPkg = state.currentPackage
                    if (state.isInStudio && currentPkg != null) {
                        StudioWorkspaceScreen(
                            state = state,
                            pkg = currentPkg,
                            viewModel = viewModel,
                            onSavePdfClick = { text, isApp ->
                                pendingPdfPayload = PendingPdfSavePayload(
                                    letterText = text,
                                    personalInfo = state.personalInfo,
                                    professionalInfo = state.professionalInfo,
                                    regionalStandard = currentPkg.regionalStandard,
                                    layoutConfig = state.layoutConfig
                                )
                                val filename = PdfLetterExporter.buildSuggestedFilename(
                                    fullName = state.personalInfo.fullName,
                                    isApplicationLetter = isApp
                                )
                                pdfCreateDocumentLauncher.launch(filename)
                            },
                            onSharePdfClick = { text, isApp ->
                                val filename = PdfLetterExporter.buildSuggestedFilename(
                                    fullName = state.personalInfo.fullName,
                                    isApplicationLetter = isApp
                                )
                                val shareUri = PdfLetterExporter.createShareablePdfUri(
                                    context = context,
                                    fileName = filename,
                                    personalInfo = state.personalInfo,
                                    professionalInfo = state.professionalInfo,
                                    letterText = text,
                                    standard = currentPkg.regionalStandard,
                                    layoutConfig = state.layoutConfig,
                                    jobInfo = currentPkg.jobInfo
                                )
                                if (shareUri != null) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "${currentPkg.jobInfo.jobTitle} - ${state.personalInfo.fullName}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Letter PDF"))
                                } else {
                                    viewModel.showMessage("Could not prepare PDF for sharing")
                                }
                            },
                            onPrintClick = { text, docTitle ->
                                PdfLetterExporter.printLetter(
                                    context = context,
                                    documentTitle = docTitle,
                                    personalInfo = state.personalInfo,
                                    professionalInfo = state.professionalInfo,
                                    letterText = text,
                                    standard = currentPkg.regionalStandard,
                                    layoutConfig = state.layoutConfig,
                                    jobInfo = currentPkg.jobInfo
                                )
                            },
                            onCopyTextClick = { plainText ->
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Job Letter", plainText))
                                viewModel.showMessage("Letter text copied to clipboard")
                            },
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        )
                    } else {
                        WizardScreen(
                            state = state,
                            viewModel = viewModel,
                            onPickSignatureImage = {
                                signaturePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        )
                    }
                }
            }
        }

        if (state.showArchiveSheet && isAuthenticated) {
            SavedLettersSheet(
                letters = savedLetters,
                searchQuery = state.archiveSearchQuery,
                onSearchChange = { viewModel.updateArchiveSearch(it) },
                onSelectLetter = { viewModel.restoreSavedPackage(it) },
                onDeleteLetter = { viewModel.deleteSavedPackage(it) },
                onDismiss = { viewModel.setArchiveSheetVisible(false) }
            )
        }

        if (state.isGenerating && isAuthenticated) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Preparing Your Letters",
                            style = MaterialTheme.typography.titleLarge
                        )
                        androidx.compose.material3.Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.generationStage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
