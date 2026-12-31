package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.PasswordHasher
import com.example.model.DEFAULT_TOPUP_PLANS
import com.example.model.LETTER_COST_TSH
import com.example.model.MIN_TOPUP_AMOUNT_TSH
import com.example.model.PaymentRequest
import com.example.model.PaymentRequestStatus
import com.example.model.TopUpPlan
import com.example.model.UserAccount
import com.example.model.WalletTransaction
import com.example.model.currentLocalDayKey
import com.example.model.hasFreeLetterAvailable
import com.example.ui.components.NativeAdCard
import com.example.ui.components.TopUpPaymentSheet
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AccountDashboardScreen(
    account: UserAccount,
    savedLettersCount: Int,
    transactions: List<WalletTransaction>,
    userPaymentRequests: List<PaymentRequest>,
    pendingAdminPaymentsCount: Int,
    isWalletLoading: Boolean,
    walletError: String?,
    onRefreshWallet: () -> Unit,
    onSubmitPaymentRequest: (
        amountTsh: Long,
        payerName: String,
        senderPhoneOrAgent: String,
        onResult: (Result<PaymentRequest>) -> Unit
    ) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onCreateLetterClick: () -> Unit,
    onOpenSavedLettersClick: () -> Unit,
    showLetterFeeDialog: Boolean = false,
    onDismissLetterFeeDialog: () -> Unit = {},
    deviceFreeLetterDate: String = "",
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showTopUpSheet by rememberSaveable { mutableStateOf(false) }
    var selectedTopUpAmountTsh by rememberSaveable { mutableLongStateOf(MIN_TOPUP_AMOUNT_TSH) }
    var showCvComingSoonDialog by rememberSaveable { mutableStateOf(false) }
    val todayKey = currentLocalDayKey()
    val hasFreeLetterToday = remember(account.lastFreeLetterDate, deviceFreeLetterDate, todayKey) {
        hasFreeLetterAvailable(
            accountDate = account.lastFreeLetterDate,
            deviceDate = deviceFreeLetterDate,
            todayKey = todayKey
        )
    }
    val hasBalanceForLetter = account.balanceTsh >= LETTER_COST_TSH
    val createLetterBadgeText = when {
        hasFreeLetterToday -> "1 Free Today"
        hasBalanceForLetter -> "TSh 500 / letter"
        else -> "TSh 500 required"
    }
    val createLetterBadgeContainer = when {
        hasFreeLetterToday -> Color(0xFF0E9F6E)
        hasBalanceForLetter -> Color.White.copy(alpha = 0.22f)
        else -> Color(0xFFFDE68A)
    }
    val createLetterBadgeContent = when {
        hasFreeLetterToday -> Color.White
        hasBalanceForLetter -> Color.White
        else -> Color(0xFF5C3400)
    }
    val createLetterActionLabel = when {
        hasFreeLetterToday -> "Start Free Letter"
        hasBalanceForLetter -> "Open Letter Studio"
        else -> "Top Up to Create"
    }
    val createLetterGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0A3278),
                Color(0xFF1456C4),
                Color(0xFF2278F6)
            )
        )
    }
    val createCvGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0A4352),
                Color(0xFF0F6466),
                Color(0xFF168378)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AccountIdentityStrip(account = account)

            if (account.isAdmin) {
                AdminPaymentsEntryCard(
                    pendingCount = pendingAdminPaymentsCount,
                    onClick = onOpenAdminPanel
                )
            }

            WalletHeroCard(
                balanceTsh = account.balanceTsh,
                mobileNumber = account.mobileNumber,
                isWalletLoading = isWalletLoading,
                onRefreshClick = onRefreshWallet,
                onTopUpClick = {
                    selectedTopUpAmountTsh = MIN_TOPUP_AMOUNT_TSH
                    showTopUpSheet = true
                }
            )

            if (!walletError.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Wallet sync error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = walletError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRefreshWallet,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_wallet_retry")
                        ) {
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            TopUpPlansStrip(
                onSelectPlan = { amount ->
                    selectedTopUpAmountTsh = amount
                    showTopUpSheet = true
                }
            )

            if (userPaymentRequests.isNotEmpty()) {
                SubmittedPaymentRequestsCard(requests = userPaymentRequests)
            }

            Text(
                text = stringResource(R.string.dashboard_services_heading),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.2).sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp)
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 560.dp
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ServiceActionCard(
                            title = stringResource(R.string.dashboard_create_letter_title),
                            description = stringResource(R.string.dashboard_create_letter_desc),
                            badgeText = createLetterBadgeText,
                            badgeContainer = createLetterBadgeContainer,
                            badgeContent = createLetterBadgeContent,
                            icon = Icons.Filled.Description,
                            backgroundBrush = createLetterGradient,
                            actionPillContentColor = Color(0xFF0A3278),
                            actionLabel = createLetterActionLabel,
                            onClick = onCreateLetterClick,
                            testTag = "card_create_letter",
                            modifier = Modifier.weight(1f)
                        )
                        ServiceActionCard(
                            title = stringResource(R.string.dashboard_create_cv_title),
                            description = stringResource(R.string.dashboard_create_cv_desc),
                            badgeText = stringResource(R.string.dashboard_coming_soon_badge),
                            badgeContainer = Color(0xFFFDE68A),
                            badgeContent = Color(0xFF5C3400),
                            icon = Icons.Filled.AssignmentInd,
                            backgroundBrush = createCvGradient,
                            actionPillContentColor = Color(0xFF0A4352),
                            actionLabel = "Preview Status",
                            onClick = { showCvComingSoonDialog = true },
                            testTag = "card_create_cv",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ServiceActionCard(
                            title = stringResource(R.string.dashboard_create_letter_title),
                            description = stringResource(R.string.dashboard_create_letter_desc),
                            badgeText = createLetterBadgeText,
                            badgeContainer = createLetterBadgeContainer,
                            badgeContent = createLetterBadgeContent,
                            icon = Icons.Filled.Description,
                            backgroundBrush = createLetterGradient,
                            actionPillContentColor = Color(0xFF0A3278),
                            actionLabel = createLetterActionLabel,
                            onClick = onCreateLetterClick,
                            testTag = "card_create_letter",
                            modifier = Modifier.fillMaxWidth()
                        )
                        ServiceActionCard(
                            title = stringResource(R.string.dashboard_create_cv_title),
                            description = stringResource(R.string.dashboard_create_cv_desc),
                            badgeText = stringResource(R.string.dashboard_coming_soon_badge),
                            badgeContainer = Color(0xFFFDE68A),
                            badgeContent = Color(0xFF5C3400),
                            icon = Icons.Filled.AssignmentInd,
                            backgroundBrush = createCvGradient,
                            actionPillContentColor = Color(0xFF0A4352),
                            actionLabel = "Preview Status",
                            onClick = { showCvComingSoonDialog = true },
                            testTag = "card_create_cv",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SavedLettersShortcutCard(
                savedLettersCount = savedLettersCount,
                onClick = onOpenSavedLettersClick
            )

            NativeAdCard(
                modifier = Modifier.padding(top = 4.dp),
                compact = false,
                testTag = "dashboard_native_ad"
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showTopUpSheet) {
        TopUpPaymentSheet(
            initialAmountTsh = selectedTopUpAmountTsh,
            currentBalanceTsh = account.balanceTsh,
            onDismiss = { showTopUpSheet = false },
            onSubmitPaymentRequest = onSubmitPaymentRequest
        )
    }

    if (showLetterFeeDialog) {
        AlertDialog(
            onDismissRequest = onDismissLetterFeeDialog,
            modifier = Modifier.testTag("dialog_letter_fee_required"),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(AmberContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = "Balance required",
                        tint = AmberGold,
                        modifier = Modifier.size(26.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Balance Required (${PasswordHasher.formatTsh(LETTER_COST_TSH)})",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "You have already used your 1 free letter for today. Each additional letter costs ${PasswordHasher.formatTsh(LETTER_COST_TSH)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Current balance: ${PasswordHasher.formatTsh(account.balanceTsh)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissLetterFeeDialog()
                        selectedTopUpAmountTsh = LETTER_COST_TSH
                        showTopUpSheet = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_letter_fee_topup")
                ) {
                    Text("Top Up Balance")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissLetterFeeDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_letter_fee_close")
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showCvComingSoonDialog) {
        AlertDialog(
            onDismissRequest = { showCvComingSoonDialog = false },
            modifier = Modifier.testTag("dialog_cv_coming_soon"),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(AmberContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "Coming Soon",
                        tint = AmberGold,
                        modifier = Modifier.size(26.dp)
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.dashboard_cv_coming_soon_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dashboard_cv_coming_soon_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { showCvComingSoonDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_cv_coming_soon_ok")
                ) {
                    Text("Got It")
                }
            }
        )
    }
}

@Composable
private fun AccountIdentityStrip(account: UserAccount) {
    val initials = remember(account.fullName) {
        account.fullName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "U" }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(RoyalBlueContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = RoyalBlue
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Welcome back,",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = account.fullName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dashboard_user_name")
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = account.mobileNumber,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("dashboard_user_mobile")
                )
            }
        }
    }
}

@Composable
private fun WalletHeroCard(
    balanceTsh: Long,
    mobileNumber: String,
    isWalletLoading: Boolean,
    onRefreshClick: () -> Unit,
    onTopUpClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF042A66),
                            RoyalBlueDark,
                            RoyalBlue
                        )
                    )
                )
                .padding(22.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = "Account wallet",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.dashboard_wallet_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "TSh Wallet",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = onRefreshClick,
                            enabled = !isWalletLoading,
                            modifier = Modifier.testTag("btn_refresh_wallet")
                        ) {
                            if (isWalletLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh wallet balance",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = PasswordHasher.formatTsh(balanceTsh),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 32.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.testTag("dashboard_balance_text")
                )

                Text(
                    text = "Linked mobile account: $mobileNumber",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )

                Button(
                    onClick = onTopUpClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = RoyalBlueDark
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("btn_topup_balance")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dashboard_topup_cta),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceActionCard(
    title: String,
    description: String,
    badgeText: String,
    badgeContainer: Color,
    badgeContent: Color,
    icon: ImageVector,
    backgroundBrush: Brush,
    actionPillContentColor: Color,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundBrush)
        ) {
            // Subtle decorative highlight circle for depth
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .align(Alignment.TopEnd)
                    .padding(top = 0.dp)
                    .background(
                        Color.White.copy(alpha = 0.07f),
                        CircleShape
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(
                                Color.White.copy(alpha = 0.20f),
                                RoundedCornerShape(15.dp)
                            )
                            .clip(RoundedCornerShape(15.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeContainer,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.25.sp
                            ),
                            color = badgeContent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 21.sp,
                            lineHeight = 26.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        color = Color.White.copy(alpha = 0.90f),
                        minLines = 2
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp
                            ),
                            color = actionPillContentColor
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = actionPillContentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedLettersShortcutCard(
    savedLettersCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("card_saved_letters_shortcut")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = "Saved Letters",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.saved_letters),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (savedLettersCount == 0) {
                        "No saved letters yet — create your first application letter"
                    } else {
                        "$savedLettersCount saved document(s) ready to view or export"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open saved letters",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RecentTransactionsCard(
    transactions: List<WalletTransaction>,
    isWalletLoading: Boolean,
    onRefreshClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_recent_transactions")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Balance Activity",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onRefreshClick,
                    enabled = !isWalletLoading,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (isWalletLoading) "Syncing..." else "Refresh",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            when {
                isWalletLoading && transactions.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Loading recent transactions...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                transactions.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = "No transactions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No wallet transactions yet",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Top-ups and deductions will appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    transactions.take(10).forEachIndexed { index, tx ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        }
                        val accentColor = if (tx.isDebit) {
                            MaterialTheme.colorScheme.error
                        } else {
                            EmeraldGreen
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (tx.isDebit) {
                                        Icons.Filled.RemoveCircleOutline
                                    } else {
                                        Icons.Filled.CheckCircle
                                    },
                                    contentDescription = if (tx.isDebit) "Deduction" else "Top-up",
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = tx.description,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatter.format(Date(tx.createdAtMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = (if (tx.isDebit) "- " else "+ ") + PasswordHasher.formatTsh(tx.displayAmountTsh),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPaymentsEntryCard(
    pendingCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = RoyalBlueContainer,
        border = BorderStroke(1.5.dp, RoyalBlue.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("card_admin_payments")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(RoyalBlue, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = "Platform Admin Panel",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_panel_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (pendingCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AmberGold
                        ) {
                            Text(
                                text = "$pendingCount Pending",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (pendingCount > 0) {
                        "$pendingCount Halotel payment request(s) waiting for your approval."
                    } else {
                        "Open full page to review and approve all user payments."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open payment approvals",
                tint = RoyalBlue,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TopUpPlansStrip(
    onSelectPlan: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.topup_plans_heading),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    letterSpacing = (-0.2).sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RoyalBlueContainer,
                border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f))
            ) {
                Text(
                    text = "Tap cost",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    ),
                    color = RoyalBlueDark,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(DEFAULT_TOPUP_PLANS, key = { it.amountTsh }) { plan ->
                TopUpPlanCard(
                    plan = plan,
                    onClick = { onSelectPlan(plan.amountTsh) }
                )
            }
        }
    }
}

@Composable
private fun TopUpPlanCard(
    plan: TopUpPlan,
    onClick: () -> Unit
) {
    val lettersCount = remember(plan.amountTsh) { (plan.amountTsh / LETTER_COST_TSH).coerceAtLeast(1L) }
    val lettersLabel = if (lettersCount == 1L) "1 extra letter" else "$lettersCount extra letters"
    val isBestValue = plan.amountTsh >= 5_000L && !plan.isPopular
    val accentColor = when {
        plan.isPopular -> RoyalBlue
        isBestValue -> EmeraldGreen
        else -> RoyalBlue
    }
    val cardShape = RoundedCornerShape(18.dp)

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (plan.isPopular) 0.dp else 1.5.dp,
            color = if (plan.isPopular) Color.Transparent else accentColor.copy(alpha = 0.28f)
        ),
        shadowElevation = if (plan.isPopular) 6.dp else 2.dp,
        modifier = Modifier
            .width(164.dp)
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag("dashboard_plan_${plan.amountTsh}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (plan.isPopular) {
                        Modifier.background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF042A66), RoyalBlueDark, RoyalBlue)
                            )
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!plan.isPopular) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(accentColor, accentColor.copy(alpha = 0.55f))
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = plan.title.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = when {
                                plan.isPopular -> Color.White.copy(alpha = 0.92f)
                                isBestValue -> EmeraldGreen
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (plan.isPopular) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = AmberContainer
                            ) {
                                Text(
                                    text = "POPULAR",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = OnAmberContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        } else if (isBestValue) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = EmeraldContainer
                            ) {
                                Text(
                                    text = "VALUE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = OnEmeraldContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = PasswordHasher.formatTsh(plan.amountTsh),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                letterSpacing = (-0.4).sp
                            ),
                            color = if (plan.isPopular) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = lettersLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = if (plan.isPopular) {
                                Color.White.copy(alpha = 0.88f)
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (plan.isPopular) {
                            Color.White
                        } else if (isBestValue) {
                            EmeraldContainer.copy(alpha = 0.8f)
                        } else {
                            RoyalBlueContainer
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pay Halotel",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.1.sp
                                ),
                                color = when {
                                    plan.isPopular -> RoyalBlueDark
                                    isBestValue -> OnEmeraldContainer
                                    else -> RoyalBlueDark
                                }
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = when {
                                    plan.isPopular -> RoyalBlueDark
                                    isBestValue -> OnEmeraldContainer
                                    else -> RoyalBlueDark
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubmittedPaymentRequestsCard(
    requests: List<PaymentRequest>
) {
    val formatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_user_payment_requests")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Payments,
                    contentDescription = "Submitted payments",
                    tint = RoyalBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.topup_pending_heading),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            requests.take(2).forEachIndexed { index, req ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
                val (badgeBg, badgeFg, icon) = when (req.status) {
                    PaymentRequestStatus.PENDING -> Triple(AmberContainer, OnAmberContainer, Icons.Filled.Schedule)
                    PaymentRequestStatus.APPROVED -> Triple(EmeraldContainer, OnEmeraldContainer, Icons.Filled.CheckCircle)
                    PaymentRequestStatus.REJECTED -> Triple(
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.error,
                        Icons.Filled.Cancel
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${PasswordHasher.formatTsh(req.amountTsh)} • ${req.payerName}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${req.senderPhoneOrAgent} • ${formatter.format(Date(req.createdAtMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (req.reviewNote.isNotBlank()) {
                            Text(
                                text = "Note: ${req.reviewNote}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = req.status.label,
                                tint = badgeFg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = req.status.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badgeFg
                            )
                        }
                    }
                }
            }
        }
    }
}
