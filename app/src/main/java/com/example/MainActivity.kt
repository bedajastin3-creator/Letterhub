package com.example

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
import android.content.ClipData
import android.content.Intent
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.model.PaymentRequestStatus
import com.example.ui.components.PdfMergeAnimationOverlay
import com.example.ui.components.ThinkingWritingLoaderOverlay
import com.example.ui.screens.AccountDashboardScreen
import com.example.ui.screens.AdminPaymentsScreen
import com.example.ui.screens.AdminRevenueScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.PdfMergeScreen
import com.example.ui.screens.SavedLettersScreen
import com.example.ui.screens.StudioWorkspaceScreen
import com.example.ui.screens.WizardScreen
import com.example.ui.theme.LetterHubTheme
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.AdminTab
import com.example.ui.viewmodel.LetterStudioViewModel
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.IO) {
            MobileAds.initialize(this@MainActivity) {}
        }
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
    val coroutineScope = rememberCoroutineScope()
    var isDownloadingPdf by remember { mutableStateOf(false) }
    var topMenuExpanded by remember { mutableStateOf(false) }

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

    var pendingJobImageAppend by remember { mutableStateOf(false) }
    val jobImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importJobTextFromImage(uri, append = pendingJobImageAppend)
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
        enabled = isAuthenticated && (state.isInPdfMerge || state.showArchiveSheet || isShowingAdminPanel || state.isInLetterWorkspace)
    ) {
        when {
            state.mergeProgress.isMerging -> { /* keep overlay intact until finished */ }
            state.isInPdfMerge -> viewModel.closePdfMergeTool()
            state.showArchiveSheet -> viewModel.setArchiveSheetVisible(false)
            isShowingAdminPanel && state.activeAdminTab == AdminTab.REVENUE -> viewModel.selectAdminTab(AdminTab.APPROVALS)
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
                                if (state.isInPdfMerge) {
                                    IconButton(
                                        onClick = { viewModel.closePdfMergeTool() },
                                        modifier = Modifier.testTag("nav_back_from_merge")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back"
                                        )
                                    }
                                } else if (state.showArchiveSheet) {
                                    IconButton(
                                        onClick = { viewModel.setArchiveSheetVisible(false) },
                                        modifier = Modifier.testTag("nav_back_from_archive")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back"
                                        )
                                    }
                                } else if (isShowingAdminPanel) {
                                    IconButton(
                                        onClick = {
                                            if (state.activeAdminTab == AdminTab.REVENUE) {
                                                viewModel.selectAdminTab(AdminTab.APPROVALS)
                                            } else {
                                                viewModel.closeAdminPanel()
                                            }
                                        },
                                        modifier = Modifier.testTag("nav_back_from_admin")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = if (state.activeAdminTab == AdminTab.REVENUE) {
                                                "Back to approvals"
                                            } else {
                                                "Back to dashboard"
                                            }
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
                                        text = when {
                                            state.isInPdfMerge -> "Unganisha Documents"
                                            state.showArchiveSheet -> stringResource(R.string.saved_letters)
                                            isShowingAdminPanel && state.activeAdminTab == AdminTab.REVENUE ->
                                                stringResource(R.string.admin_revenue_title)
                                            isShowingAdminPanel -> stringResource(R.string.admin_panel_title)
                                            else -> stringResource(R.string.app_name)
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = when {
                                            state.isInPdfMerge -> "Barua, Vyeti & CV → PDF moja"
                                            state.showArchiveSheet -> "${savedLetters.size} letter(s) • Newest first"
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
                                if (state.isInPdfMerge || state.showArchiveSheet) {
                                    // Keep top bar clean on full-page PDF Merge / Saved Letters
                                } else if (isShowingAdminPanel) {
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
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
                                        Box {
                                            IconButton(
                                                onClick = { topMenuExpanded = true },
                                                modifier = Modifier
                                                    .padding(end = 4.dp)
                                                    .testTag("btn_top_more_menu")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.MoreVert,
                                                    contentDescription = "Menu zaidi"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = topMenuExpanded,
                                                onDismissRequest = { topMenuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = if (savedLetters.isNotEmpty()) {
                                                                "Saved Letters (${savedLetters.size})"
                                                            } else {
                                                                "Saved Letters"
                                                            },
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.History, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        topMenuExpanded = false
                                                        viewModel.setArchiveSheetVisible(true)
                                                    },
                                                    modifier = Modifier.testTag("menu_saved_letters")
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = "Unganisha documents",
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.MergeType, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        topMenuExpanded = false
                                                        viewModel.openPdfMergeTool()
                                                    },
                                                    modifier = Modifier.testTag("menu_merge_documents")
                                                )
                                            }
                                        }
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
                                    Box {
                                        IconButton(
                                            onClick = { topMenuExpanded = true },
                                            modifier = Modifier.testTag("btn_top_more_menu")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Menu zaidi"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = topMenuExpanded,
                                            onDismissRequest = { topMenuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (savedLetters.isNotEmpty()) {
                                                            "Saved Letters (${savedLetters.size})"
                                                        } else {
                                                            "Saved Letters"
                                                        },
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.History, contentDescription = null)
                                                },
                                                onClick = {
                                                    topMenuExpanded = false
                                                    viewModel.setArchiveSheetVisible(true)
                                                },
                                                modifier = Modifier.testTag("menu_saved_letters")
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Unganisha documents",
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.MergeType, contentDescription = null)
                                                },
                                                onClick = {
                                                    topMenuExpanded = false
                                                    viewModel.openPdfMergeTool()
                                                },
                                                modifier = Modifier.testTag("menu_merge_documents")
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
                        if (isShowingAdminPanel) {
                            TabRow(
                                selectedTabIndex = if (state.activeAdminTab == AdminTab.APPROVALS) 0 else 1,
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = RoyalBlue
                            ) {
                                Tab(
                                    selected = state.activeAdminTab == AdminTab.APPROVALS,
                                    onClick = { viewModel.selectAdminTab(AdminTab.APPROVALS) },
                                    text = {
                                        Text(
                                            text = if (pendingAdminPaymentsCount > 0) {
                                                "Approvals ($pendingAdminPaymentsCount)"
                                            } else {
                                                "Approvals"
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Filled.AdminPanelSettings,
                                            contentDescription = "Payment approvals",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_admin_approvals")
                                )
                                Tab(
                                    selected = state.activeAdminTab == AdminTab.REVENUE,
                                    onClick = { viewModel.selectAdminTab(AdminTab.REVENUE) },
                                    text = {
                                        Text(
                                            text = "Revenue",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Filled.TrendingUp,
                                            contentDescription = "Admin revenue",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_admin_revenue")
                                )
                            }
                        }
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
                        initialMobile = state.rememberedMobile,
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                state.isInPdfMerge -> {
                    PdfMergeScreen(
                        documents = state.mergeDocuments,
                        mergeProgress = state.mergeProgress,
                        mergedResultName = state.mergedResultName,
                        mergedResultUri = state.mergedResultUri,
                        mergedResultPageCount = state.mergedResultPageCount,
                        onAddDocument = { uri, role -> viewModel.addMergeDocument(uri, role) },
                        onAddDocuments = { uris, role -> viewModel.addMergeDocuments(uris, role) },
                        onRemoveDocument = { id -> viewModel.removeMergeDocument(id) },
                        onReorderDocument = { from, to -> viewModel.moveMergeDocument(from, to) },
                        onMergeClick = {
                            viewModel.mergeAndDownloadDocuments { saved ->
                                val opened = PdfLetterExporter.openPdfDocument(
                                    context = context,
                                    uri = saved.uri,
                                    title = saved.fileName
                                )
                                if (!opened) {
                                    viewModel.showMessage("PDF imepakuliwa (${saved.fileName}). Hakuna programu ya kufungua PDF.")
                                }
                            }
                        },
                        onOpenMergedPdf = { uri, name ->
                            val opened = PdfLetterExporter.openPdfDocument(context, uri, name)
                            if (!opened) {
                                viewModel.showMessage("Hakuna programu ya kufungua PDF kwenye simu hii.")
                            }
                        },
                        onShareMergedPdf = { uri, name ->
                            runCatching {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, name)
                                    clipData = ClipData.newRawUri(name, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share PDF"))
                            }.onFailure {
                                viewModel.showMessage("Imeshindikana kushare PDF.")
                            }
                        },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                state.showArchiveSheet -> {
                    SavedLettersScreen(
                        letters = savedLetters,
                        searchQuery = state.archiveSearchQuery,
                        onSearchChange = { viewModel.updateArchiveSearch(it) },
                        onSelectLetter = { viewModel.restoreSavedPackage(it) },
                        onDeleteLetter = { viewModel.deleteSavedPackage(it) },
                        onMergeLetterClick = { letter ->
                            viewModel.openPdfMergeTool(preAttachLetter = letter)
                        },
                        onCreateNewClick = {
                            viewModel.setArchiveSheetVisible(false)
                            viewModel.openLetterWorkspace()
                        },
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }

                state.isInAdminPanel && signedInAccount.isAdmin -> {
                    if (state.activeAdminTab == AdminTab.REVENUE) {
                        AdminRevenueScreen(
                            adminAccount = signedInAccount,
                            paymentRequests = state.allPaymentRequests,
                            isActionBusy = state.isAdminActionBusy,
                            onRefresh = {
                                viewModel.refreshAdminPayments(silent = false, refreshWalletAfter = true)
                            },
                            onBackToApprovals = {
                                viewModel.selectAdminTab(AdminTab.APPROVALS)
                            },
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        )
                    } else {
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
                            onRefresh = {
                                viewModel.refreshAdminPayments(silent = false, refreshWalletAfter = true)
                            },
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        )
                    }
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
                        onOpenAdminPanel = { viewModel.openAdminPanel() },
                        onCreateLetterClick = { viewModel.openLetterWorkspace() },
                        onOpenSavedLettersClick = { viewModel.setArchiveSheetVisible(true) },
                        showLetterFeeDialog = state.showLetterFeeDialog,
                        onDismissLetterFeeDialog = { viewModel.dismissLetterFeeDialog() },
                        deviceFreeLetterDate = state.deviceFreeLetterDate,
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
                            isDownloadingPdf = isDownloadingPdf,
                            onDownloadPdfClick = { text ->
                                if (!isDownloadingPdf) {
                                    isDownloadingPdf = true
                                    val filename = PdfLetterExporter.buildSuggestedFilename(
                                        fullName = state.personalInfo.fullName,
                                        isApplicationLetter = true
                                    )
                                    val personal = com.example.model.localizePersonalInfoForLanguage(
                                        state.personalInfo,
                                        currentPkg.targetLanguage
                                    )
                                    val professional = state.professionalInfo
                                    val standard = currentPkg.regionalStandard
                                    val layout = state.layoutConfig
                                    val job = com.example.model.localizeJobInfoForLanguage(
                                        currentPkg.jobInfo,
                                        currentPkg.targetLanguage
                                    )
                                    val localizedText = com.example.model.formatPoBoxForLanguage(
                                        text,
                                        currentPkg.targetLanguage
                                    )
                                    coroutineScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            PdfLetterExporter.savePdfToDownloads(
                                                context = context,
                                                fileName = filename,
                                                personalInfo = personal,
                                                professionalInfo = professional,
                                                letterText = localizedText,
                                                standard = standard,
                                                layoutConfig = layout,
                                                jobInfo = job
                                            )
                                        }
                                        isDownloadingPdf = false
                                        result.onSuccess { saved ->
                                            val opened = PdfLetterExporter.openPdfDocument(
                                                context = context,
                                                uri = saved.uri,
                                                title = saved.fileName
                                            )
                                            if (opened) {
                                                viewModel.showMessage("Barua imepakuliwa (Downloads): ${saved.fileName}")
                                            } else {
                                                viewModel.showMessage("Barua imepakuliwa (${saved.fileName}). Hakuna programu ya kufungua PDF.")
                                            }
                                        }.onFailure {
                                            viewModel.showMessage("Imeshindikana kupakua barua PDF")
                                        }
                                    }
                                }
                            },
                            onOpenMergeClick = { activeText ->
                                viewModel.openPdfMergeTool(
                                    preAttachLetter = currentPkg,
                                    overrideLetterText = activeText
                                )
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
                            onPickJobImage = { append ->
                                pendingJobImageAppend = append
                                jobImagePickerLauncher.launch(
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

        if (state.isGenerating && isAuthenticated) {
            ThinkingWritingLoaderOverlay(stageText = state.generationStage)
        }
        if (state.mergeProgress.isMerging && isAuthenticated) {
            PdfMergeAnimationOverlay(progress = state.mergeProgress)
        }
    }
}
