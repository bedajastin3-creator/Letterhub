package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PasswordHasher
import com.example.model.PaymentRequest
import com.example.model.PaymentRequestStatus
import com.example.model.UserAccount
import com.example.ui.components.studioTextFieldColors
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

private enum class AdminPaymentFilter(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    ALL("All")
}

private data class ReviewDialogState(
    val request: PaymentRequest,
    val isApprove: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPaymentsScreen(
    adminAccount: UserAccount,
    paymentRequests: List<PaymentRequest>,
    isActionBusy: Boolean,
    onApproveRequest: (requestId: String, note: String, onResult: (Result<PaymentRequest>) -> Unit) -> Unit,
    onRejectRequest: (requestId: String, note: String, onResult: (Result<PaymentRequest>) -> Unit) -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedFilter by rememberSaveable { mutableStateOf(AdminPaymentFilter.PENDING) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeDialog by remember { mutableStateOf<ReviewDialogState?>(null) }

    val pendingRequests = remember(paymentRequests) {
        paymentRequests.filter { it.status == PaymentRequestStatus.PENDING }
    }
    val approvedRequests = remember(paymentRequests) {
        paymentRequests.filter { it.status == PaymentRequestStatus.APPROVED }
    }
    val rejectedRequests = remember(paymentRequests) {
        paymentRequests.filter { it.status == PaymentRequestStatus.REJECTED }
    }

    val pendingTotalTsh = remember(pendingRequests) { pendingRequests.sumOf { it.amountTsh } }
    val approvedTotalTsh = remember(approvedRequests) { approvedRequests.sumOf { it.amountTsh } }

    val filteredRequests = remember(paymentRequests, selectedFilter, searchQuery) {
        val byStatus = when (selectedFilter) {
            AdminPaymentFilter.PENDING -> pendingRequests
            AdminPaymentFilter.APPROVED -> approvedRequests
            AdminPaymentFilter.REJECTED -> rejectedRequests
            AdminPaymentFilter.ALL -> paymentRequests
        }
        val query = searchQuery.trim().lowercase(Locale.US)
        if (query.isBlank()) {
            byStatus
        } else {
            byStatus.filter { req ->
                req.userFullName.lowercase(Locale.US).contains(query) ||
                    req.userMobile.lowercase(Locale.US).contains(query) ||
                    req.payerName.lowercase(Locale.US).contains(query) ||
                    req.senderPhoneOrAgent.lowercase(Locale.US).contains(query) ||
                    req.amountTsh.toString().contains(query)
            }
        }
    }

    val formatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(14.dp))
                AdminHeaderHero(
                    adminName = adminAccount.fullName,
                    pendingCount = pendingRequests.size,
                    pendingTotalTsh = pendingTotalTsh,
                    approvedCount = approvedRequests.size,
                    approvedTotalTsh = approvedTotalTsh,
                    rejectedCount = rejectedRequests.size
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = RoyalBlueContainer,
                    border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Info",
                            tint = RoyalBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Connected live to your server database. Approving a payment credits the user's wallet on the server immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isActionBusy,
                            modifier = Modifier.testTag("btn_admin_refresh_payments")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh payments",
                                tint = RoyalBlue
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search by name, payer, phone/wakala, or amount...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = "Search")
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(imageVector = Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    colors = studioTextFieldColors(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_search")
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminPaymentFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            AdminPaymentFilter.PENDING -> pendingRequests.size
                            AdminPaymentFilter.APPROVED -> approvedRequests.size
                            AdminPaymentFilter.REJECTED -> rejectedRequests.size
                            AdminPaymentFilter.ALL -> paymentRequests.size
                        }
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chip_admin_filter_${filter.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            if (filteredRequests.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Payments,
                                    contentDescription = "No payment requests",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = when (selectedFilter) {
                                    AdminPaymentFilter.PENDING -> "No pending payments to approve"
                                    AdminPaymentFilter.APPROVED -> "No approved payments yet"
                                    AdminPaymentFilter.REJECTED -> "No rejected payments"
                                    AdminPaymentFilter.ALL -> "No payment requests submitted yet"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Try clearing your search filter."
                                } else {
                                    "When users submit Halotel top-up forms, they will appear here for review."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredRequests, key = { it.id }) { request ->
                    AdminPaymentRequestCard(
                        request = request,
                        formatter = formatter,
                        isActionBusy = isActionBusy,
                        onApproveClick = { activeDialog = ReviewDialogState(request, isApprove = true) },
                        onRejectClick = { activeDialog = ReviewDialogState(request, isApprove = false) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    val dialogState = activeDialog
    if (dialogState != null) {
        AdminConfirmReviewDialog(
            state = dialogState,
            onDismiss = { if (!isActionBusy) activeDialog = null },
            onConfirm = { note, onDone ->
                if (dialogState.isApprove) {
                    onApproveRequest(dialogState.request.id, note) { res ->
                        onDone(res)
                    }
                } else {
                    onRejectRequest(dialogState.request.id, note) { res ->
                        onDone(res)
                    }
                }
            }
        )
    }
}

@Composable
private fun AdminHeaderHero(
    adminName: String,
    pendingCount: Int,
    pendingTotalTsh: Long,
    approvedCount: Int,
    approvedTotalTsh: Long,
    rejectedCount: Int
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
                        colors = listOf(Color(0xFF042A66), RoyalBlueDark, RoyalBlue)
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = "Platform Admin",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Payment Approvals",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White
                            )
                            Text(
                                text = "Signed in as $adminName",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (pendingCount > 0) AmberGold else Color.White.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "$pendingCount Pending",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminMetricTile(
                        label = "Pending Total",
                        value = PasswordHasher.formatTsh(pendingTotalTsh),
                        subValue = "$pendingCount request(s)",
                        modifier = Modifier.weight(1f)
                    )
                    AdminMetricTile(
                        label = "Approved Total",
                        value = PasswordHasher.formatTsh(approvedTotalTsh),
                        subValue = "$approvedCount approved",
                        modifier = Modifier.weight(1f)
                    )
                    AdminMetricTile(
                        label = "Rejected",
                        value = "$rejectedCount",
                        subValue = "requests",
                        modifier = Modifier.weight(0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminMetricTile(
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AdminPaymentRequestCard(
    request: PaymentRequest,
    formatter: SimpleDateFormat,
    isActionBusy: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val (badgeBg, badgeText, badgeIcon) = when (request.status) {
        PaymentRequestStatus.PENDING -> Triple(AmberContainer, OnAmberContainer, Icons.Filled.Schedule)
        PaymentRequestStatus.APPROVED -> Triple(EmeraldContainer, OnEmeraldContainer, Icons.Filled.CheckCircle)
        PaymentRequestStatus.REJECTED -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            Icons.Filled.Cancel
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (request.status == PaymentRequestStatus.PENDING) 1.5.dp else 1.dp,
            color = if (request.status == PaymentRequestStatus.PENDING) {
                AmberGold.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outline
            }
        ),
        shadowElevation = if (request.status == PaymentRequestStatus.PENDING) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_payment_card_${request.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = PasswordHasher.formatTsh(request.amountTsh),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${request.paymentMethod} • ${formatter.format(Date(request.createdAtMillis))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = request.status.label,
                            tint = badgeText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = request.status.label.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeText
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PaymentDetailLine(
                    icon = Icons.Filled.Person,
                    label = "Account",
                    value = "${request.userFullName} (${request.userMobile})"
                )
                PaymentDetailLine(
                    icon = Icons.Filled.Payments,
                    label = "Jina ulilotumia kulipia",
                    value = request.payerName
                )
                PaymentDetailLine(
                    icon = Icons.Filled.PhoneAndroid,
                    label = "Namba ya simu / Wakala",
                    value = request.senderPhoneOrAgent
                )
            }

            if (request.status == PaymentRequestStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = !isActionBusy,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_reject_payment_${request.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cancel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reject", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onApproveClick,
                        enabled = !isActionBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGreen,
                            contentColor = Color.White
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_approve_payment_${request.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val reviewedTime = request.reviewedAtMillis?.let { formatter.format(Date(it)) } ?: "—"
                        Text(
                            text = "${request.status.label} by ${request.reviewedBy.ifBlank { "Admin" }} • $reviewedTime",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (request.reviewNote.isNotBlank()) {
                            Text(
                                text = "Note: ${request.reviewNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (request.serverSynced) {
                            Text(
                                text = "Synced to remote wallet",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentDetailLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AdminConfirmReviewDialog(
    state: ReviewDialogState,
    onDismiss: () -> Unit,
    onConfirm: (note: String, onDone: (Result<PaymentRequest>) -> Unit) -> Unit
) {
    var note by rememberSaveable(state.request.id, state.isApprove) { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (state.isApprove) "Approve Payment?" else "Reject Payment?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (state.isApprove) {
                        "Confirm receipt of ${PasswordHasher.formatTsh(state.request.amountTsh)} via Halotel from ${state.request.payerName} (${state.request.senderPhoneOrAgent}). This will credit ${state.request.userFullName}'s dashboard balance immediately."
                    } else {
                        "Reject ${PasswordHasher.formatTsh(state.request.amountTsh)} payment claim from ${state.request.payerName} (${state.request.senderPhoneOrAgent}). The user's balance will not be credited."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(if (state.isApprove) "Admin note (optional)" else "Reason for rejection (optional)") },
                    colors = studioTextFieldColors(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_review_note")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSubmitting = true
                    errorMsg = null
                    onConfirm(note) { res ->
                        isSubmitting = false
                        res.onSuccess {
                            onDismiss()
                        }.onFailure { err ->
                            errorMsg = err.message ?: "Action failed."
                        }
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isApprove) EmeraldGreen else MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_confirm_admin_review")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(if (state.isApprove) "Confirm Approval" else "Confirm Reject")
            }
        }
    )
}
