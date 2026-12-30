package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueDark
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class RevenuePeriod(val label: String) {
    DAY("Day"),
    YESTERDAY("Yesterday"),
    WEEK("Week"),
    MONTH("Month"),
    CUSTOM("Custom")
}

data class RevenueDateRange(
    val startMillis: Long,
    val endMillis: Long,
    val label: String
)

data class RevenueSummary(
    val approvedRevenueTsh: Long,
    val approvedCount: Int,
    val averageApprovedTsh: Long,
    val pendingValueTsh: Long,
    val pendingCount: Int,
    val rejectedCount: Int,
    val approvedPayments: List<PaymentRequest>
)

data class RevenueBucket(
    val label: String,
    val amountTsh: Long
)

fun resolveRevenueDateRange(
    period: RevenuePeriod,
    nowMillis: Long = System.currentTimeMillis(),
    customStartMillis: Long? = null,
    customEndMillis: Long? = null,
    timeZone: TimeZone = TimeZone.getDefault()
): RevenueDateRange {
    val dayFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
    val shortFmt = SimpleDateFormat("dd MMM", Locale.getDefault()).apply { this.timeZone = timeZone }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDay(millis: Long): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    return when (period) {
        RevenuePeriod.DAY -> {
            val start = startOfDay(nowMillis)
            val end = endOfDay(nowMillis)
            RevenueDateRange(start, end, "Today • ${dayFmt.format(Date(start))}")
        }
        RevenuePeriod.YESTERDAY -> {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -1)
            }
            val start = startOfDay(cal.timeInMillis)
            val end = endOfDay(cal.timeInMillis)
            RevenueDateRange(start, end, "Yesterday • ${dayFmt.format(Date(start))}")
        }
        RevenuePeriod.WEEK -> {
            val end = endOfDay(nowMillis)
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -6)
            }
            val start = startOfDay(cal.timeInMillis)
            RevenueDateRange(start, end, "${shortFmt.format(Date(start))} – ${dayFmt.format(Date(end))}")
        }
        RevenuePeriod.MONTH -> {
            val end = endOfDay(nowMillis)
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val start = startOfDay(cal.timeInMillis)
            val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
            RevenueDateRange(start, end, monthFmt.format(Date(start)))
        }
        RevenuePeriod.CUSTOM -> {
            val rawStart = customStartMillis ?: nowMillis
            val rawEnd = customEndMillis ?: rawStart
            val orderedStart = minOf(rawStart, rawEnd)
            val orderedEnd = maxOf(rawStart, rawEnd)
            val start = startOfDay(orderedStart)
            val end = endOfDay(orderedEnd)
            val label = if (startOfDay(orderedStart) == startOfDay(orderedEnd)) {
                dayFmt.format(Date(start))
            } else {
                "${shortFmt.format(Date(start))} – ${dayFmt.format(Date(end))}"
            }
            RevenueDateRange(start, end, label)
        }
    }
}

private fun utcPickerMillisToLocalDayMillis(utcMillis: Long, localTz: TimeZone = TimeZone.getDefault()): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    val localCal = Calendar.getInstance(localTz).apply {
        clear()
        set(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH),
            utcCal.get(Calendar.DAY_OF_MONTH),
            12,
            0,
            0
        )
    }
    return localCal.timeInMillis
}

fun paymentRevenueTimestamp(request: PaymentRequest): Long {
    return if (request.status == PaymentRequestStatus.APPROVED && request.reviewedAtMillis != null && request.reviewedAtMillis > 0L) {
        request.reviewedAtMillis
    } else {
        request.createdAtMillis
    }
}

fun computeRevenueSummary(
    paymentRequests: List<PaymentRequest>,
    range: RevenueDateRange
): RevenueSummary {
    val inRange = paymentRequests.filter { req ->
        val ts = paymentRevenueTimestamp(req)
        ts in range.startMillis..range.endMillis
    }
    val approved = inRange
        .filter { it.status == PaymentRequestStatus.APPROVED }
        .sortedByDescending { paymentRevenueTimestamp(it) }
    val pending = inRange.filter { it.status == PaymentRequestStatus.PENDING }
    val rejected = inRange.filter { it.status == PaymentRequestStatus.REJECTED }

    val approvedTotal = approved.sumOf { it.amountTsh }
    val pendingTotal = pending.sumOf { it.amountTsh }
    val avgApproved = if (approved.isNotEmpty()) approvedTotal / approved.size else 0L

    return RevenueSummary(
        approvedRevenueTsh = approvedTotal,
        approvedCount = approved.size,
        averageApprovedTsh = avgApproved,
        pendingValueTsh = pendingTotal,
        pendingCount = pending.size,
        rejectedCount = rejected.size,
        approvedPayments = approved
    )
}

fun buildRevenueBuckets(
    approvedPayments: List<PaymentRequest>,
    range: RevenueDateRange,
    period: RevenuePeriod,
    timeZone: TimeZone = TimeZone.getDefault()
): List<RevenueBucket> {
    if (period == RevenuePeriod.DAY || period == RevenuePeriod.YESTERDAY) {
        val slots = listOf(
            "00–05" to (0..5),
            "06–11" to (6..11),
            "12–17" to (12..17),
            "18–23" to (18..23)
        )
        return slots.map { (label, hours) ->
            val sum = approvedPayments.sumOf { req ->
                val cal = Calendar.getInstance(timeZone).apply {
                    timeInMillis = paymentRevenueTimestamp(req)
                }
                if (cal.get(Calendar.HOUR_OF_DAY) in hours) req.amountTsh else 0L
            }
            RevenueBucket(label = label, amountTsh = sum)
        }
    }

    val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
    val labelFmt = SimpleDateFormat("dd MMM", Locale.getDefault()).apply { this.timeZone = timeZone }
    val totalsByDay = mutableMapOf<String, Long>()
    approvedPayments.forEach { req ->
        val key = dayKeyFmt.format(Date(paymentRevenueTimestamp(req)))
        totalsByDay[key] = (totalsByDay[key] ?: 0L) + req.amountTsh
    }

    val buckets = mutableListOf<RevenueBucket>()
    val cursor = Calendar.getInstance(timeZone).apply { timeInMillis = range.startMillis }
    val maxBuckets = 31
    while (cursor.timeInMillis <= range.endMillis && buckets.size < maxBuckets) {
        val key = dayKeyFmt.format(cursor.time)
        val label = labelFmt.format(cursor.time)
        buckets.add(RevenueBucket(label = label, amountTsh = totalsByDay[key] ?: 0L))
        cursor.add(Calendar.DAY_OF_YEAR, 1)
    }
    return buckets
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminRevenueScreen(
    adminAccount: UserAccount,
    paymentRequests: List<PaymentRequest>,
    isActionBusy: Boolean,
    onRefresh: () -> Unit,
    onBackToApprovals: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackToApprovals() }

    var selectedPeriod by rememberSaveable { mutableStateOf(RevenuePeriod.DAY) }
    var customStartLocal by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEndLocal by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCustomPicker by remember { mutableStateOf(false) }

    val dateRange = remember(selectedPeriod, customStartLocal, customEndLocal) {
        resolveRevenueDateRange(
            period = selectedPeriod,
            customStartMillis = customStartLocal,
            customEndMillis = customEndLocal
        )
    }

    val summary = remember(paymentRequests, dateRange) {
        computeRevenueSummary(paymentRequests, dateRange)
    }

    val buckets = remember(summary.approvedPayments, dateRange, selectedPeriod) {
        buildRevenueBuckets(summary.approvedPayments, dateRange, selectedPeriod)
    }

    val rowFormatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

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
                RevenueHeroCard(
                    revenueTsh = summary.approvedRevenueTsh,
                    rangeLabel = dateRange.label,
                    approvedCount = summary.approvedCount,
                    isBusy = isActionBusy,
                    onRefresh = onRefresh
                )
            }

            item {
                AdminWalletSyncCard(
                    walletBalanceTsh = adminAccount.balanceTsh,
                    totalServerRecords = paymentRequests.size
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filter Revenue Period",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RevenuePeriod.entries.forEach { period ->
                            val isSelected = selectedPeriod == period
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (period == RevenuePeriod.CUSTOM) {
                                        showCustomPicker = true
                                    } else {
                                        selectedPeriod = period
                                    }
                                },
                                leadingIcon = if (period == RevenuePeriod.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = "Select custom date range",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                label = {
                                    Text(
                                        text = period.label,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_revenue_${period.name.lowercase(Locale.US)}")
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RevenueKpiCard(
                        label = "Approved",
                        value = "${summary.approvedCount}",
                        subtitle = "payments",
                        accentColor = EmeraldGreen,
                        modifier = Modifier.weight(1f)
                    )
                    RevenueKpiCard(
                        label = "Avg. Payment",
                        value = PasswordHasher.formatTsh(summary.averageApprovedTsh),
                        subtitle = "per approval",
                        accentColor = RoyalBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RevenueKpiCard(
                        label = "Pending",
                        value = PasswordHasher.formatTsh(summary.pendingValueTsh),
                        subtitle = "${summary.pendingCount} waiting",
                        accentColor = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    RevenueKpiCard(
                        label = "Rejected",
                        value = "${summary.rejectedCount}",
                        subtitle = "declined",
                        accentColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                RevenueBarChartCard(
                    title = if (selectedPeriod == RevenuePeriod.DAY || selectedPeriod == RevenuePeriod.YESTERDAY) {
                        "Hourly Revenue Breakdown"
                    } else {
                        "Daily Revenue Breakdown"
                    },
                    buckets = buckets
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Approved Payments (${summary.approvedPayments.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = dateRange.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (summary.approvedPayments.isEmpty()) {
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
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = "No approved revenue in range",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No approved payments for this period",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Try choosing Week, Month, or a Custom date range.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(summary.approvedPayments, key = { it.id }) { req ->
                    ApprovedRevenueRowCard(
                        request = req,
                        timestampFormatted = rowFormatter.format(Date(paymentRevenueTimestamp(req)))
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showCustomPicker) {
        val pickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val startUtc = pickerState.selectedStartDateMillis
                        val endUtc = pickerState.selectedEndDateMillis ?: startUtc
                        if (startUtc != null) {
                            customStartLocal = utcPickerMillisToLocalDayMillis(startUtc)
                            customEndLocal = utcPickerMillisToLocalDayMillis(endUtc ?: startUtc)
                            selectedPeriod = RevenuePeriod.CUSTOM
                        }
                        showCustomPicker = false
                    },
                    enabled = pickerState.selectedStartDateMillis != null,
                    modifier = Modifier.testTag("btn_apply_custom_revenue_range")
                ) {
                    Text("Apply", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomPicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        text = "Select Custom Revenue Dates",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            )
        }
    }
}

@Composable
private fun RevenueHeroCard(
    revenueTsh: Long,
    rangeLabel: String,
    approvedCount: Int,
    isBusy: Boolean,
    onRefresh: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF065F46), EmeraldGreen, Color(0xFF047857))
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrendingUp,
                                contentDescription = "Revenue overview",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Approved Revenue",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = rangeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("btn_revenue_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh revenue data",
                            tint = Color.White
                        )
                    }
                }

                Text(
                    text = PasswordHasher.formatTsh(revenueTsh),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 30.sp
                    ),
                    color = Color.White
                )

                Text(
                    text = "$approvedCount approved transaction${if (approvedCount == 1) "" else "s"} in selected range",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun AdminWalletSyncCard(
    walletBalanceTsh: Long,
    totalServerRecords: Int
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = RoyalBlueContainer,
        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AccountBalanceWallet,
                contentDescription = "Wallet balance",
                tint = RoyalBlueDark,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Admin Wallet Balance",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Synced live ($totalServerRecords payments • status=ALL)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            Text(
                text = PasswordHasher.formatTsh(walletBalanceTsh),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalBlueDark
            )
        }
    }
}

@Composable
private fun RevenueKpiCard(
    label: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RevenueBarChartCard(
    title: String,
    buckets: List<RevenueBucket>
) {
    val maxVal = remember(buckets) { buckets.maxOfOrNull { it.amountTsh }?.coerceAtLeast(1L) ?: 1L }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (buckets.all { it.amountTsh == 0L }) {
                Text(
                    text = "No approved revenue recorded in this chart window yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    buckets.forEach { bucket ->
                        val ratio = (bucket.amountTsh.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val barHeight = (ratio * 110f).dp.coerceAtLeast(if (bucket.amountTsh > 0L) 10.dp else 4.dp)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.width(52.dp)
                        ) {
                            Text(
                                text = if (bucket.amountTsh > 0L) compactTshLabel(bucket.amountTsh) else "-",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = if (bucket.amountTsh > 0L) EmeraldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        if (bucket.amountTsh > 0L) EmeraldGreen
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun compactTshLabel(amount: Long): String {
    return when {
        amount >= 1_000_000L -> String.format(Locale.US, "%.1fM", amount / 1_000_000.0)
        amount >= 1_000L -> String.format(Locale.US, "%.0fk", amount / 1_000.0)
        else -> "$amount"
    }
}

@Composable
private fun ApprovedRevenueRowCard(
    request: PaymentRequest,
    timestampFormatted: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("revenue_row_${request.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(EmeraldContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Approved payment",
                            tint = OnEmeraldContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = request.userFullName.ifBlank { request.payerName.ifBlank { "Customer" } },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${request.paymentMethod} • $timestampFormatted",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "+${PasswordHasher.formatTsh(request.amountTsh)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = EmeraldGreen
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Payer: ${request.payerName.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = request.senderPhoneOrAgent.ifBlank { request.userMobile },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
