package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.PasswordHasher
import com.example.model.DEFAULT_TOPUP_PLANS
import com.example.model.HALOTEL_NETWORK_NAME
import com.example.model.HALOTEL_PAYMENT_NAME
import com.example.model.HALOTEL_PAYMENT_NUMBER
import com.example.model.MIN_TOPUP_AMOUNT_TSH
import com.example.model.PaymentRequest
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopUpPaymentSheet(
    initialAmountTsh: Long,
    currentBalanceTsh: Long,
    onDismiss: () -> Unit,
    onSubmitPaymentRequest: (
        amountTsh: Long,
        payerName: String,
        senderPhoneOrAgent: String,
        onResult: (Result<PaymentRequest>) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var amountInput by rememberSaveable(initialAmountTsh) {
        mutableStateOf(initialAmountTsh.coerceAtLeast(MIN_TOPUP_AMOUNT_TSH).toString())
    }
    var payerName by rememberSaveable { mutableStateOf("") }
    var senderPhoneOrAgent by rememberSaveable { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var copiedNumber by remember { mutableStateOf(false) }
    var submittedRequest by remember { mutableStateOf<PaymentRequest?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (submittedRequest != null) "Ombi Limewasilishwa" else stringResource(R.string.dashboard_topup_cta),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Current balance: ${PasswordHasher.formatTsh(currentBalanceTsh)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { if (!isSubmitting) onDismiss() },
                    modifier = Modifier.testTag("btn_close_topup_sheet")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close top-up sheet"
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            val confirmed = submittedRequest
            if (confirmed != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(EmeraldContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Submitted",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = PasswordHasher.formatTsh(confirmed.amountTsh),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = EmeraldGreen
                    )
                    Text(
                        text = "Taarifa zako za malipo zimepokelewa na zinamsubiri Admin kuthibitisha. Subiri dakika 5 hadi 10 kisha akaunti yako itasoma kiwango ulicholipia.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Jina ulilotumia: ${confirmed.payerName}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Namba ya simu / Wakala: ${confirmed.senderPhoneOrAgent}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Status: Pending Admin Approval",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = AmberGold
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_topup_done")
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Plan selector starting from TSh 500
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.topup_plans_heading),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DEFAULT_TOPUP_PLANS.forEach { plan ->
                                val selected = amountInput.trim().toLongOrNull() == plan.amountTsh
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        amountInput = plan.amountTsh.toString()
                                        errorMessage = null
                                    },
                                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoyalBlue,
                                        selectedLabelColor = Color.White,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = RoyalBlue.copy(alpha = 0.35f),
                                        selectedBorderColor = RoyalBlue,
                                        borderWidth = 1.5.dp
                                    ),
                                    label = {
                                        Text(
                                            text = PasswordHasher.formatTsh(plan.amountTsh),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chip_plan_${plan.amountTsh}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { raw ->
                                amountInput = raw.filter { it.isDigit() }
                                errorMessage = null
                            },
                            placeholder = {
                                Text(
                                    text = "Mfano: 500",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            },
                            prefix = { Text("TSh ", fontWeight = FontWeight.Bold) },
                            colors = studioTextFieldColors(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_topup_amount")
                        )
                    }

                    // 2. Highlighted Halotel Payment Instructions Card
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = AmberContainer,
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_halotel_instructions")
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
                                    contentDescription = "Halotel Payment",
                                    tint = AmberGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.topup_payment_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnAmberContainer
                                )
                            }

                            Text(
                                text = buildAnnotatedString {
                                    append("Lipa au tuma kupitia ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                        append(HALOTEL_NETWORK_NAME)
                                    }
                                    append(" ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = RoyalBlue)) {
                                        append(HALOTEL_PAYMENT_NUMBER)
                                    }
                                    append(" jina ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                        append(HALOTEL_PAYMENT_NAME)
                                    }
                                    append(" kisha subili dk 5 hadi Kumi kuthibitisha Muamala na account yako itasoma kiwango ulicholipia")
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = OnAmberContainer
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$HALOTEL_NETWORK_NAME • $HALOTEL_PAYMENT_NAME",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = OnAmberContainer.copy(alpha = 0.8f)
                                        )
                                        Text(
                                            text = HALOTEL_PAYMENT_NUMBER,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = Color.Black
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Halotel Number", HALOTEL_PAYMENT_NUMBER))
                                            copiedNumber = true
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_copy_halotel_number")
                                    ) {
                                        Icon(
                                            imageVector = if (copiedNumber) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                            contentDescription = "Copy Halotel number",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (copiedNumber) "Copied" else "Copy")
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = OnAmberContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Kiasi unachotuma: ${PasswordHasher.formatTsh(amountInput.trim().toLongOrNull() ?: MIN_TOPUP_AMOUNT_TSH)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OnAmberContainer
                                )
                            }
                        }
                    }

                    // 3. Payment Confirmation Form
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.topup_payer_name_label),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = payerName,
                                onValueChange = {
                                    payerName = it
                                    errorMessage = null
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.topup_payer_name_placeholder),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp)
                                    )
                                },
                                colors = studioTextFieldColors(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_payment_payer_name")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.topup_sender_number_label),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = senderPhoneOrAgent,
                                onValueChange = {
                                    senderPhoneOrAgent = it
                                    errorMessage = null
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.topup_sender_number_placeholder),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp)
                                    )
                                },
                                colors = studioTextFieldColors(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_payment_sender_number")
                            )
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    // 4. Submit button
                    Button(
                        onClick = {
                            val parsedAmount = amountInput.trim().toLongOrNull()
                            when {
                                parsedAmount == null || parsedAmount < MIN_TOPUP_AMOUNT_TSH -> {
                                    errorMessage = "Weka kiasi kisichopungua TSh 500."
                                    return@Button
                                }
                                payerName.trim().length < 2 -> {
                                    errorMessage = "Tafadhali jaza jina ulilotumia kulipia."
                                    return@Button
                                }
                                senderPhoneOrAgent.trim().length < 4 -> {
                                    errorMessage = "Tafadhali jaza namba ya simu au wakala."
                                    return@Button
                                }
                            }
                            isSubmitting = true
                            errorMessage = null
                            onSubmitPaymentRequest(
                                parsedAmount,
                                payerName.trim(),
                                senderPhoneOrAgent.trim()
                            ) { result ->
                                isSubmitting = false
                                result.onSuccess { req ->
                                    submittedRequest = req
                                }.onFailure { err ->
                                    errorMessage = err.message ?: "Imeshindikana kutuma ombi la malipo."
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = Color.White
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("btn_submit_payment_request")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(R.string.topup_submit_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
