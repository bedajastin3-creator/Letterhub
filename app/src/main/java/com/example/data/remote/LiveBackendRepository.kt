package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.ai.AiRepository
import com.example.data.ai.LetterParser
import com.example.model.AtsAnalysis
import com.example.model.ExperienceMatchType
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.MAX_TOPUP_AMOUNT_TSH
import com.example.model.MIN_TOPUP_AMOUNT_TSH
import com.example.model.PaymentRequest
import com.example.model.PaymentRequestStatus
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.example.model.formatPoBoxForLanguage
import com.example.model.localizeJobInfoForLanguage
import com.example.model.localizePersonalInfoForLanguage
import com.example.model.WalletTransaction
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "LiveBackendRepository"
const val JOBSREPORT_BASE_URL = "https://coverletter.jobsreport.online/"

class UnauthorizedAuthException(message: String) : IllegalStateException(message)

data class RemoteAuthResult(
    val userId: String = "",
    val fullName: String = "",
    val mobileNumber: String = "",
    val email: String = "",
    val balanceTsh: Long? = null,
    val authToken: String = "",
    val role: String = "user",
    val isAdmin: Boolean = false
)

data class RemoteWalletSnapshot(
    val balanceTsh: Long? = null,
    val transactions: List<WalletTransaction> = emptyList(),
    val message: String = ""
)

class LiveBackendRepository(
    baseUrl: String = JOBSREPORT_BASE_URL
) : AiRepository {

    override val isPlaceholderMode: Boolean = false

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val jsonMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                redactHeader("Authorization")
                redactHeader("Cookie")
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    private val api: JobsReportApiService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(JobsReportApiService::class.java)

    suspend fun loginUser(mobileNumber: String, password: String): RemoteAuthResult {
        val cleanIdentifier = mobileNumber.trim()
        val response = api.loginUser(
            LoginRequest(
                identifier = cleanIdentifier,
                password = password
            )
        )
        if (!response.isSuccessful) {
            val rawErr = response.errorBody()?.string()
            val err = parseErrorBody(rawErr)
                ?: "Sign in failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        val rawSuccess = response.body()?.string()
        val loginParsed = parseAuthSuccessBody(
            rawBody = rawSuccess,
            fallbackName = "",
            fallbackMobile = cleanIdentifier,
            headers = response.headers()
        )
        if (loginParsed.authToken.isBlank()) {
            // If backend responded 200 without a token or user object, treat as failure with detail.
            if (loginParsed.userId.isBlank() && loginParsed.fullName.isBlank()) {
                val hint = parseErrorBody(rawSuccess)
                    ?: "Login succeeded without a session token. Please try again."
                throw IllegalStateException(hint)
            }
            return loginParsed
        }
        return enrichWithCurrentUser(loginParsed)
    }

    suspend fun registerUser(
        fullName: String,
        mobileNumber: String,
        password: String
    ): RemoteAuthResult {
        val cleanName = fullName.trim()
        val cleanMobile = mobileNumber.trim()
        val response = api.registerUser(
            RegisterRequest(
                name = cleanName,
                phone = cleanMobile,
                password = password
            )
        )
        if (!response.isSuccessful) {
            val rawErr = response.errorBody()?.string()
            val err = parseErrorBody(rawErr)
                ?: "Registration failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        val rawSuccess = response.body()?.string()
        val registerParsed = parseAuthSuccessBody(
            rawBody = rawSuccess,
            fallbackName = cleanName,
            fallbackMobile = cleanMobile,
            headers = response.headers()
        )
        if (registerParsed.authToken.isNotBlank()) {
            return enrichWithCurrentUser(registerParsed)
        }
        // Auto-login immediately when /register succeeds without returning a bearer token.
        val autoLogin = runCatching {
            loginUser(mobileNumber = cleanMobile, password = password)
        }.getOrNull()
        return if (autoLogin != null) {
            autoLogin.copy(
                userId = autoLogin.userId.ifBlank { registerParsed.userId },
                fullName = autoLogin.fullName.ifBlank { registerParsed.fullName.ifBlank { cleanName } },
                mobileNumber = autoLogin.mobileNumber.ifBlank { registerParsed.mobileNumber.ifBlank { cleanMobile } },
                email = autoLogin.email.ifBlank { registerParsed.email },
                balanceTsh = autoLogin.balanceTsh ?: registerParsed.balanceTsh
            )
        } else {
            registerParsed
        }
    }

    suspend fun fetchCurrentUser(token: String): RemoteAuthResult {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Missing session token.")
        }
        val response = api.getCurrentUser(authorization = "Bearer $cleanToken")
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Unable to load profile (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        val rawSuccess = response.body()?.string()
        val parsed = parseAuthSuccessBody(
            rawBody = rawSuccess,
            fallbackName = "",
            fallbackMobile = "",
            headers = response.headers()
        )
        return parsed.copy(authToken = parsed.authToken.ifBlank { cleanToken })
    }

    private suspend fun enrichWithCurrentUser(base: RemoteAuthResult): RemoteAuthResult {
        val token = normalizeBearerToken(base.authToken)
        if (token.isBlank()) return base
        return try {
            val me = fetchCurrentUser(token)
            mergeAuthResults(base = base, profile = me)
        } catch (e: UnauthorizedAuthException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Profile fetch /api/auth/user/me failed after auth; continuing with auth payload", e)
            base.copy(authToken = token)
        }
    }

    suspend fun fetchWalletMe(token: String, mobileNumber: String): RemoteWalletSnapshot {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in to view your wallet.")
        }
        val response = api.getWalletMe(authorization = "Bearer $cleanToken")
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Unable to load wallet (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseWalletResponseBody(
            rawBody = response.body()?.string(),
            mobileNumber = mobileNumber,
            fallbackIsDebit = false
        )
    }

    suspend fun topUpWallet(
        token: String,
        mobileNumber: String,
        amountTsh: Long,
        description: String? = "Wallet Top-Up"
    ): RemoteWalletSnapshot {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in to top up your wallet.")
        }
        if (amountTsh < 500L || amountTsh > 10_000_000L) {
            throw IllegalArgumentException("Top-up amount must be between TSh 500 and TSh 10,000,000.")
        }
        val response = api.topUpWallet(
            authorization = "Bearer $cleanToken",
            request = WalletAmountRequest(amount = amountTsh, description = description?.trim()?.ifBlank { null })
        )
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Top-up failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseWalletResponseBody(
            rawBody = response.body()?.string(),
            mobileNumber = mobileNumber,
            fallbackIsDebit = false
        )
    }

    suspend fun deductWallet(
        token: String,
        mobileNumber: String,
        amountTsh: Long,
        description: String? = "Wallet Deduction"
    ): RemoteWalletSnapshot {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in to update your wallet.")
        }
        if (amountTsh <= 0L || amountTsh > 10_000_000L) {
            throw IllegalArgumentException("Deduction amount must be between TSh 1 and TSh 10,000,000.")
        }
        val response = api.deductWallet(
            authorization = "Bearer $cleanToken",
            request = WalletAmountRequest(amount = amountTsh, description = description?.trim()?.ifBlank { null })
        )
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Balance deduction failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseWalletResponseBody(
            rawBody = response.body()?.string(),
            mobileNumber = mobileNumber,
            fallbackIsDebit = true
        )
    }

    suspend fun submitPaymentRequest(
        token: String,
        amountTsh: Long,
        payerName: String,
        senderPhoneOrAgent: String,
        paymentMethod: String = "Halotel"
    ): PaymentRequest {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in to submit a payment request.")
        }
        if (amountTsh < MIN_TOPUP_AMOUNT_TSH || amountTsh > MAX_TOPUP_AMOUNT_TSH) {
            throw IllegalArgumentException("Kiasi cha malipo kiwe kati ya TSh 500 na TSh 10,000,000.")
        }
        val cleanPayer = payerName.trim().take(80)
        if (cleanPayer.length < 2) {
            throw IllegalArgumentException("Weka jina ulilotumia kulipia.")
        }
        val cleanSender = senderPhoneOrAgent.trim().take(60)
        val allowedSenderPattern = Regex("^[A-Za-z0-9+\\-\\s/]+$")
        if (cleanSender.length < 4 || !allowedSenderPattern.matches(cleanSender)) {
            throw IllegalArgumentException("Weka namba sahihi ya simu au wakala.")
        }
        val dto = SubmitPaymentRequestDto(
            amountTsh = amountTsh,
            payerName = cleanPayer,
            senderPhoneOrAgent = cleanSender,
            paymentMethod = paymentMethod.trim().ifBlank { "Halotel" }.take(32)
        )
        val bearer = "Bearer $cleanToken"
        var response = api.submitPayment(authorization = bearer, request = dto)
        if (response.code() == 404 || response.code() == 405) {
            // Fallback to the companion route if /api/payments/submit is not deployed yet
            response = api.submitPaymentRequest(authorization = bearer, request = dto)
        }
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Imeshindikana kutuma ombi la malipo (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseSinglePaymentResponseBody(
            rawBody = response.body()?.string(),
            fallbackAmountTsh = amountTsh,
            fallbackPayerName = cleanPayer,
            fallbackSender = cleanSender,
            fallbackMethod = dto.paymentMethod
        ) ?: throw IllegalStateException("Server did not confirm the saved payment request.")
    }

    suspend fun fetchMyPaymentRequests(token: String): List<PaymentRequest> {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in to view your payment requests.")
        }
        val response = api.getMyPayments(authorization = "Bearer $cleanToken")
        if (response.code() == 401) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Your session has expired. Please log in again."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Unable to load payment requests (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parsePaymentListResponseBody(response.body()?.string())
    }

    suspend fun fetchAdminPaymentRequests(
        token: String,
        status: String = "ALL",
        search: String? = null,
        limit: Int = 100
    ): List<PaymentRequest> {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in as an admin to view payment requests.")
        }
        val response = api.getAdminPayments(
            authorization = "Bearer $cleanToken",
            status = status.trim().ifBlank { "ALL" },
            limit = limit.coerceIn(1, 500),
            search = search?.trim()?.ifBlank { null }
        )
        if (response.code() == 401 || response.code() == 403) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Admin authorization required."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Unable to load admin payments (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parsePaymentListResponseBody(response.body()?.string())
    }

    suspend fun approvePaymentRequest(
        token: String,
        requestId: String,
        reviewNote: String = ""
    ): PaymentRequest {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in as an admin to approve payments.")
        }
        val cleanNote = reviewNote.trim().take(200).ifBlank { null }
        val response = api.approvePayment(
            authorization = "Bearer $cleanToken",
            id = requestId.trim(),
            request = ReviewPaymentRequestDto(note = cleanNote, reviewNote = cleanNote)
        )
        if (response.code() == 401 || response.code() == 403) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Admin authorization required."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Failed to approve payment (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseSinglePaymentResponseBody(
            rawBody = response.body()?.string(),
            fallbackId = requestId,
            fallbackStatus = PaymentRequestStatus.APPROVED
        ) ?: throw IllegalStateException("Server did not return approved payment details.")
    }

    suspend fun rejectPaymentRequest(
        token: String,
        requestId: String,
        reviewNote: String = ""
    ): PaymentRequest {
        val cleanToken = normalizeBearerToken(token)
        if (cleanToken.isBlank()) {
            throw UnauthorizedAuthException("Please sign in as an admin to reject payments.")
        }
        val cleanNote = reviewNote.trim().take(200).ifBlank { null }
        val response = api.rejectPayment(
            authorization = "Bearer $cleanToken",
            id = requestId.trim(),
            request = ReviewPaymentRequestDto(note = cleanNote, reviewNote = cleanNote)
        )
        if (response.code() == 401 || response.code() == 403) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Admin authorization required."
            throw UnauthorizedAuthException(err)
        }
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Failed to reject payment (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseSinglePaymentResponseBody(
            rawBody = response.body()?.string(),
            fallbackId = requestId,
            fallbackStatus = PaymentRequestStatus.REJECTED
        ) ?: throw IllegalStateException("Server did not return rejected payment details.")
    }

    internal fun parseSinglePaymentResponseBody(
        rawBody: String?,
        fallbackId: String = "",
        fallbackAmountTsh: Long = 0L,
        fallbackPayerName: String = "",
        fallbackSender: String = "",
        fallbackMethod: String = "Halotel",
        fallbackStatus: PaymentRequestStatus = PaymentRequestStatus.PENDING
    ): PaymentRequest? {
        if (rawBody.isNullOrBlank()) {
            return if (fallbackId.isNotBlank()) {
                PaymentRequest(
                    id = fallbackId,
                    userMobile = "",
                    userFullName = "",
                    amountTsh = fallbackAmountTsh,
                    payerName = fallbackPayerName,
                    senderPhoneOrAgent = fallbackSender,
                    paymentMethod = fallbackMethod,
                    status = fallbackStatus,
                    serverSynced = true
                )
            } else {
                null
            }
        }
        val root = runCatching { jsonMapAdapter.fromJson(rawBody) }.getOrNull() ?: return null
        val successValue = root["success"]
        if (successValue == false || (successValue is String && successValue.equals("false", ignoreCase = true))) {
            val err = extractErrorFromMap(root)
            if (err.isNotBlank()) throw IllegalStateException(err)
        }
        val topError = asCleanString(root["error"])
        if (topError.isNotBlank()) {
            throw IllegalStateException(topError)
        }
        val dataMap = asMap(root["data"])
        val paymentMap = asMap(root["payment"])
            ?: asMap(root["request"])
            ?: asMap(root["paymentRequest"])
            ?: asMap(dataMap?.get("payment"))
            ?: asMap(dataMap?.get("request"))
            ?: asMap(dataMap?.get("paymentRequest"))
            ?: dataMap
            ?: root
        return parsePaymentMap(
            map = paymentMap,
            fallbackId = fallbackId,
            fallbackAmountTsh = fallbackAmountTsh,
            fallbackPayerName = fallbackPayerName,
            fallbackSender = fallbackSender,
            fallbackMethod = fallbackMethod,
            fallbackStatus = fallbackStatus
        )
    }

    internal fun parsePaymentListResponseBody(rawBody: String?): List<PaymentRequest> {
        if (rawBody.isNullOrBlank()) return emptyList()
        val root = runCatching { jsonMapAdapter.fromJson(rawBody) }.getOrNull() ?: return emptyList()
        val successValue = root["success"]
        if (successValue == false || (successValue is String && successValue.equals("false", ignoreCase = true))) {
            val err = extractErrorFromMap(root)
            if (err.isNotBlank()) throw IllegalStateException(err)
        }
        val topError = asCleanString(root["error"])
        if (topError.isNotBlank()) {
            throw IllegalStateException(topError)
        }
        val dataMap = asMap(root["data"])
        val containers = listOfNotNull(root, dataMap)
        val rawList: List<*> = containers.firstNotNullOfOrNull { map ->
            (map["payments"] as? List<*>)
                ?: (map["requests"] as? List<*>)
                ?: (map["paymentRequests"] as? List<*>)
                ?: (map["payment_requests"] as? List<*>)
                ?: (map["items"] as? List<*>)
                ?: (map["rows"] as? List<*>)
                ?: (map["data"] as? List<*>)
        }.orEmpty()
        return rawList.mapNotNull { item ->
            val map = asMap(item) ?: return@mapNotNull null
            parsePaymentMap(map)
        }.sortedByDescending { it.createdAtMillis }
    }

    private fun parsePaymentMap(
        map: Map<String, Any?>,
        fallbackId: String = "",
        fallbackAmountTsh: Long = 0L,
        fallbackPayerName: String = "",
        fallbackSender: String = "",
        fallbackMethod: String = "Halotel",
        fallbackStatus: PaymentRequestStatus = PaymentRequestStatus.PENDING
    ): PaymentRequest? {
        val id = firstNonBlankInMaps(listOf(map), "id", "_id", "paymentId", "payment_id", "requestId", "request_id")
            .ifBlank { fallbackId }
        if (id.isBlank()) return null

        val amount = firstBalanceInMaps(listOf(map), "amountTsh", "amount_tsh", "amount")
            ?: fallbackAmountTsh
        val userMobile = firstNonBlankInMaps(
            listOf(map),
            "userMobile", "user_mobile", "mobile", "phone", "userPhone", "user_phone"
        )
        val userFullName = firstNonBlankInMaps(
            listOf(map),
            "userFullName", "user_full_name", "userName", "user_name", "fullName", "full_name"
        )
        val userRemoteId = firstNonBlankInMaps(listOf(map), "userId", "user_id", "userRemoteId", "user_remote_id")
        val payerName = firstNonBlankInMaps(listOf(map), "payerName", "payer_name")
            .ifBlank { fallbackPayerName }
        val sender = firstNonBlankInMaps(
            listOf(map),
            "senderPhoneOrAgent", "sender_phone_or_agent", "senderPhone", "sender_phone", "sender"
        ).ifBlank { fallbackSender }
        val method = firstNonBlankInMaps(listOf(map), "paymentMethod", "payment_method", "method")
            .ifBlank { fallbackMethod }
        val statusRaw = firstNonBlankInMaps(listOf(map), "status")
        val status = if (statusRaw.isNotBlank()) PaymentRequestStatus.fromStored(statusRaw) else fallbackStatus
        val createdAt = map["createdAtMillis"] ?: map["created_at_millis"] ?: map["createdAt"] ?: map["created_at"]
        val createdAtMillis = if (createdAt != null) parseAnyTimestampMillis(createdAt) else System.currentTimeMillis()
        val reviewedAt = map["reviewedAtMillis"] ?: map["reviewed_at_millis"] ?: map["reviewedAt"] ?: map["reviewed_at"]
        val reviewedAtMillis = if (reviewedAt != null) parseAnyTimestampMillis(reviewedAt) else null
        val reviewedBy = firstNonBlankInMaps(listOf(map), "reviewedBy", "reviewed_by", "approvedBy", "approved_by")
        val reviewNote = firstNonBlankInMaps(listOf(map), "reviewNote", "review_note", "note", "reason")
        return PaymentRequest(
            id = id,
            userMobile = userMobile,
            userFullName = userFullName,
            userRemoteId = userRemoteId,
            amountTsh = amount,
            payerName = payerName,
            senderPhoneOrAgent = sender,
            paymentMethod = method,
            status = status,
            createdAtMillis = createdAtMillis,
            reviewedAtMillis = reviewedAtMillis,
            reviewedBy = reviewedBy,
            reviewNote = reviewNote,
            serverSynced = true
        )
    }

    internal fun parseWalletResponseBody(
        rawBody: String?,
        mobileNumber: String,
        fallbackIsDebit: Boolean = false
    ): RemoteWalletSnapshot {
        if (rawBody.isNullOrBlank()) return RemoteWalletSnapshot()
        val root = runCatching { jsonMapAdapter.fromJson(rawBody) }.getOrNull()
            ?: return RemoteWalletSnapshot()

        val successValue = root["success"]
        if (successValue == false || (successValue is String && successValue.equals("false", ignoreCase = true))) {
            val err = extractErrorFromMap(root)
            if (err.isNotBlank()) throw IllegalStateException(err)
        }
        val topError = asCleanString(root["error"])
        if (topError.isNotBlank()) {
            throw IllegalStateException(topError)
        }

        val dataMap = asMap(root["data"])
        val walletMap = asMap(root["wallet"])
            ?: asMap(dataMap?.get("wallet"))
        val userMap = asMap(root["user"])
            ?: asMap(dataMap?.get("user"))
        val balanceContainers = listOfNotNull(walletMap, dataMap, root, userMap)

        val balance = firstBalanceInMaps(
            balanceContainers,
            "newBalance", "new_balance", "currentBalance", "current_balance",
            "balanceTsh", "balance_tsh", "walletBalance", "wallet_balance", "balance"
        )

        val rawList = extractTransactionsList(listOfNotNull(root, dataMap, walletMap))
        val parsedTxs = rawList.mapIndexedNotNull { index, item ->
            val txMap = asMap(item) ?: return@mapIndexedNotNull null
            val rawAmount = firstBalanceInMaps(
                listOf(txMap),
                "amountTsh", "amount_tsh", "amount", "value"
            ) ?: return@mapIndexedNotNull null

            val typeText = firstNonBlankInMaps(
                listOf(txMap),
                "type", "kind", "direction", "action", "txType", "transaction_type"
            ).lowercase(Locale.US)

            val isDebit = when {
                rawAmount < 0L -> true
                typeText.contains("debit") ||
                    typeText.contains("deduct") ||
                    typeText.contains("spend") ||
                    typeText.contains("charge") ||
                    typeText.contains("payment") ||
                    typeText.contains("withdraw") ||
                    typeText == "out" -> true
                typeText.contains("credit") ||
                    typeText.contains("topup") ||
                    typeText.contains("top_up") ||
                    typeText.contains("top-up") ||
                    typeText.contains("deposit") ||
                    typeText.contains("refund") ||
                    typeText == "in" -> false
                else -> fallbackIsDebit
            }

            val absAmount = kotlin.math.abs(rawAmount)
            val signedAmount = if (isDebit) -absAmount else absAmount

            val desc = firstNonBlankInMaps(
                listOf(txMap),
                "description", "note", "reason", "label", "title", "memo", "service"
            ).ifBlank {
                if (isDebit) "Balance Deduction" else "Wallet Top-Up"
            }

            val id = firstNonBlankInMaps(
                listOf(txMap),
                "id", "_id", "transactionId", "transaction_id", "reference"
            ).ifBlank {
                "srv_tx_${index}_${absAmount}"
            }

            val createdAt = parseAnyTimestampMillis(
                txMap["createdAt"]
                    ?: txMap["created_at"]
                    ?: txMap["timestamp"]
                    ?: txMap["date"]
                    ?: txMap["time"]
            )

            WalletTransaction(
                id = id,
                mobileNumber = mobileNumber,
                amountTsh = signedAmount,
                description = desc,
                createdAtMillis = createdAt,
                isDebit = isDebit
            )
        }.sortedByDescending { it.createdAtMillis }

        val message = firstNonBlankInMaps(listOfNotNull(root, dataMap), "message", "statusMessage")
        return RemoteWalletSnapshot(
            balanceTsh = balance,
            transactions = parsedTxs,
            message = message
        )
    }

    private fun extractTransactionsList(containers: List<Map<String, Any?>>): List<*> {
        val keys = listOf(
            "transactions",
            "recentTransactions",
            "recent_transactions",
            "history",
            "ledger",
            "items",
            "records"
        )
        for (container in containers) {
            for (key in keys) {
                val value = container[key]
                if (value is List<*>) return value
            }
        }
        return emptyList<Any>()
    }

    private fun parseAnyTimestampMillis(value: Any?): Long {
        return when (value) {
            is Number -> {
                val num = value.toLong()
                // Convert Unix seconds to milliseconds when below year ~2001 ms threshold
                if (num in 1L..99_999_999_999L) num * 1000L else num
            }
            is String -> {
                val trimmed = value.trim()
                val numeric = trimmed.toLongOrNull()
                if (numeric != null) {
                    if (numeric in 1L..99_999_999_999L) numeric * 1000L else numeric
                } else {
                    parseIsoMillis(trimmed)
                }
            }
            else -> System.currentTimeMillis()
        }
    }

    internal fun mergeAuthResults(base: RemoteAuthResult, profile: RemoteAuthResult): RemoteAuthResult {
        val mergedRole = profile.role.trim().ifBlank { base.role.trim().ifBlank { "user" } }
        return RemoteAuthResult(
            userId = profile.userId.ifBlank { base.userId },
            fullName = profile.fullName.ifBlank { base.fullName },
            mobileNumber = profile.mobileNumber.ifBlank { base.mobileNumber },
            email = profile.email.ifBlank { base.email },
            balanceTsh = profile.balanceTsh ?: base.balanceTsh,
            authToken = profile.authToken.ifBlank { base.authToken },
            role = mergedRole,
            isAdmin = profile.isAdmin
        )
    }

    internal fun parseAuthSuccessBody(
        rawBody: String?,
        fallbackName: String,
        fallbackMobile: String,
        headers: Headers? = null
    ): RemoteAuthResult {
        val headerToken = extractTokenFromHeaders(headers)
        if (rawBody.isNullOrBlank()) {
            return RemoteAuthResult(
                fullName = fallbackName,
                mobileNumber = fallbackMobile,
                authToken = headerToken
            )
        }

        val root = runCatching { jsonMapAdapter.fromJson(rawBody) }.getOrNull()
            ?: return RemoteAuthResult(
                fullName = fallbackName,
                mobileNumber = fallbackMobile,
                authToken = headerToken
            )

        val successValue = root["success"]
        if (successValue == false || (successValue is String && successValue.equals("false", ignoreCase = true))) {
            val err = extractErrorFromMap(root)
            if (err.isNotBlank()) throw IllegalStateException(err)
        }
        val topError = asCleanString(root["error"])
        if (topError.isNotBlank()) {
            throw IllegalStateException(topError)
        }

        val dataMap = asMap(root["data"])
        val authMap = asMap(root["auth"]) ?: asMap(dataMap?.get("auth"))
        val sessionMap = asMap(root["session"]) ?: asMap(dataMap?.get("session"))
        val userMap = asMap(root["user"])
            ?: asMap(dataMap?.get("user"))
            ?: asMap(root["profile"])
            ?: asMap(dataMap?.get("profile"))
            ?: asMap(root["account"])
            ?: asMap(dataMap?.get("account"))
        val walletMap = asMap(root["wallet"])
            ?: asMap(userMap?.get("wallet"))
            ?: asMap(dataMap?.get("wallet"))
            ?: asMap(userMap?.get("account"))

        val containers = listOfNotNull(root, dataMap, authMap, sessionMap)
        val profileContainers = listOfNotNull(userMap, dataMap, root)

        val token = normalizeBearerToken(
            firstNonBlankInMaps(
                containers,
                "token", "accessToken", "access_token", "jwt", "authToken", "auth_token", "sessionToken", "session_token"
            ).ifBlank { headerToken }
        )

        val userId = firstNonBlankInMaps(
            profileContainers,
            "id", "_id", "userId", "user_id"
        )

        val resolvedName = firstNonBlankInMaps(
            profileContainers,
            "name", "fullName", "full_name", "displayName", "display_name"
        ).ifBlank { fallbackName }

        val resolvedMobile = firstNonBlankInMaps(
            profileContainers,
            "phone", "mobileNumber", "mobile_number", "mobile", "phoneNumber", "phone_number", "identifier"
        ).ifBlank { fallbackMobile }

        val resolvedEmail = firstNonBlankInMaps(
            profileContainers,
            "email", "emailAddress", "email_address"
        )

        val balanceContainers = listOfNotNull(userMap, walletMap, dataMap, root)
        val balance = firstBalanceInMaps(
            balanceContainers,
            "balanceTsh", "balance_tsh", "balance", "walletBalance", "wallet_balance", "credits", "amount"
        )

        val resolvedRole = firstNonBlankInMaps(
            profileContainers,
            "role", "accountType", "account_type", "userType", "user_type"
        ).ifBlank { "user" }

        val resolvedIsAdmin = extractBooleanFlag(
            profileContainers,
            "isAdmin", "is_admin", "admin", "isSuperAdmin", "is_super_admin"
        ) || resolvedRole.lowercase(Locale.US) in setOf("admin", "superadmin", "super_admin", "platform_admin", "owner")

        return RemoteAuthResult(
            userId = userId,
            fullName = resolvedName,
            mobileNumber = resolvedMobile,
            email = resolvedEmail,
            balanceTsh = balance,
            authToken = token,
            role = resolvedRole,
            isAdmin = resolvedIsAdmin
        )
    }

    private fun extractBooleanFlag(maps: List<Map<String, Any?>>, vararg keys: String): Boolean {
        for (map in maps) {
            for (key in keys) {
                when (val raw = map[key]) {
                    is Boolean -> if (raw) return true
                    is Number -> if (raw.toInt() == 1) return true
                    is String -> if (raw.equals("true", ignoreCase = true) || raw == "1") return true
                }
            }
        }
        return false
    }

    private fun extractTokenFromHeaders(headers: Headers?): String {
        if (headers == null) return ""
        val authHeader = headers["Authorization"] ?: headers["authorization"]
        if (!authHeader.isNullOrBlank()) {
            val cleaned = normalizeBearerToken(authHeader)
            if (cleaned.isNotBlank()) return cleaned
        }
        val altHeader = headers["X-Auth-Token"] ?: headers["x-auth-token"] ?: headers["X-Access-Token"]
        return normalizeBearerToken(altHeader.orEmpty())
    }

    private fun normalizeBearerToken(raw: String): String {
        return raw.trim()
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .trim()
    }

    @Suppress("UNCHECKED_CAST")
    private fun asMap(value: Any?): Map<String, Any?>? {
        return value as? Map<String, Any?>
    }

    private fun asCleanString(value: Any?): String {
        return when (value) {
            null -> ""
            is String -> value.trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
            is Number -> {
                val d = value.toDouble()
                if (d == Math.rint(d) && !d.isInfinite() && !d.isNaN()) {
                    value.toLong().toString()
                } else {
                    value.toString()
                }
            }
            is Boolean -> value.toString()
            else -> ""
        }
    }

    private fun firstNonBlankInMaps(maps: List<Map<String, Any?>>, vararg keys: String): String {
        for (map in maps) {
            for (key in keys) {
                val str = asCleanString(map[key])
                if (str.isNotBlank()) return str
            }
        }
        return ""
    }

    private fun firstBalanceInMaps(maps: List<Map<String, Any?>>, vararg keys: String): Long? {
        for (map in maps) {
            for (key in keys) {
                val raw = map[key] ?: continue
                val parsed = when (raw) {
                    is Number -> raw.toLong()
                    is String -> raw.trim().replace(",", "").replace("TSh", "", ignoreCase = true).trim().toDoubleOrNull()?.toLong()
                    else -> null
                }
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun extractErrorFromMap(map: Map<String, Any?>): String {
        val direct = firstNonBlankInMaps(listOf(map), "error", "message", "detail")
        if (direct.isNotBlank()) return direct
        val nestedErr = asMap(map["error"])
        if (nestedErr != null) {
            val nestedMsg = firstNonBlankInMaps(listOf(nestedErr), "message", "detail", "code")
            if (nestedMsg.isNotBlank()) return nestedMsg
        }
        val errorsList = map["errors"] as? List<*>
        val firstErr = errorsList?.firstOrNull()
        return when (firstErr) {
            is String -> firstErr.trim()
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                firstNonBlankInMaps(listOf(firstErr as Map<String, Any?>), "message", "msg", "detail")
            }
            else -> ""
        }
    }

    private fun firstNonBlank(vararg candidates: String?): String {
        for (candidate in candidates) {
            if (!candidate.isNullOrBlank() && !candidate.equals("null", ignoreCase = true)) {
                return candidate.trim()
            }
        }
        return ""
    }

    override suspend fun extractJobFromUrl(url: String): JobInfo {
        val response = api.scrapeJobUrl(ScrapeUrlRequest(url = url))
        if (!response.isSuccessful) {
            val errorMsg = parseErrorBody(response.errorBody()?.string())
                ?: "Failed to analyze listing URL (HTTP ${response.code()})."
            throw IllegalStateException(errorMsg)
        }
        val body = response.body() ?: throw IllegalStateException("Empty response from URL analyzer.")
        if (!body.error.isNullOrBlank()) {
            throw IllegalStateException(body.error)
        }
        return JobInfo(
            jobTitle = body.jobTitle.orEmpty(),
            companyName = body.companyName.orEmpty(),
            companyAddress = body.companyAddress.orEmpty(),
            jobDescription = body.jobDescription.orEmpty(),
            jobUrl = url
        )
    }

    override suspend fun generateLetterPackage(
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        jobInfo: JobInfo,
        targetCountry: TargetCountry,
        targetLanguage: TargetLanguage,
        onStageUpdate: (String) -> Unit
    ): GeneratedLetterPackage {
        onStageUpdate("Connecting to Letter Studio AI backend...")
        val signatureDataUri = encodeSignatureIfPresent(personalInfo.signatureImagePath)
        val langParam = if (targetLanguage == TargetLanguage.SWAHILI) "Swahili" else "English"

        val includeEducation = com.example.model.resolveIncludeEducation(jobInfo, professionalInfo)
        val educationSummary = if (includeEducation) buildEducationSummary(professionalInfo) else ""
        val expDurationEn = com.example.model.formatExperienceDuration(
            amount = jobInfo.experienceYears,
            unit = jobInfo.experienceUnit,
            isSwahili = false
        )
        val numericYearsParam = if (jobInfo.experienceUnit == com.example.model.ExperienceDurationUnit.YEARS) {
            jobInfo.experienceUnit.clamp(jobInfo.experienceYears).toString()
        } else {
            "0"
        }
        val (effectiveYears, effectiveRole, experienceContextNote) = when (jobInfo.experienceType) {
            ExperienceMatchType.YES -> Triple(
                numericYearsParam,
                "${jobInfo.jobTitle} at ${jobInfo.previousCompany}",
                "\n\n[APPLICANT EXPERIENCE CONTEXT: Applicant has EXACTLY $expDurationEn of direct experience as ${jobInfo.jobTitle} at ${jobInfo.previousCompany}. Use '$expDurationEn' exactly — do NOT change the unit to years if it is weeks or months.]"
            )
            ExperienceMatchType.RELATED -> Triple(
                numericYearsParam,
                "${jobInfo.relatedPosition} at ${jobInfo.previousCompany}",
                "\n\n[APPLICANT EXPERIENCE CONTEXT: Applicant has EXACTLY $expDurationEn of related experience as ${jobInfo.relatedPosition} at ${jobInfo.previousCompany}. Use '$expDurationEn' exactly — do NOT change the unit to years if it is weeks or months. Highlight transferable skills from ${jobInfo.relatedPosition} to ${jobInfo.jobTitle}.]"
            )
            ExperienceMatchType.NO -> Triple(
                "0",
                if (includeEducation) professionalInfo.fieldOfStudy.ifBlank { professionalInfo.highestEducation } else "",
                if (includeEducation && educationSummary.isNotBlank()) {
                    "\n\n[IMPORTANT INSTRUCTION: Applicant has NO prior work experience in this position. Do NOT mention work experience, years of experience, or previous employers anywhere in the letter. Focus strictly on academic education ($educationSummary), skills, and readiness to contribute.]"
                } else {
                    "\n\n[IMPORTANT INSTRUCTION: Applicant has NO prior work experience in this position. Do NOT mention work experience, years of experience, or previous employers anywhere in the letter. Focus strictly on skills, strengths, and readiness to contribute.]"
                }
            )
        }

        val educationConstraint = if (!includeEducation) {
            if (targetLanguage == TargetLanguage.SWAHILI) {
                "\n\n[MUHIMU - USITAJE ELIMU]: USITAJE kiwango cha elimu, jina la chuo au shule, wala fani aliyosomea mwombaji kwenye barua hii. Angazia ujuzi, utayari na uzoefu (kama upo) pekee."
            } else {
                "\n\n[IMPORTANT - OMIT EDUCATION]: Do NOT mention the applicant's education level, school/university name, or field of study anywhere in this letter. Focus strictly on skills, suitability, and relevant experience (if any)."
            }
        } else {
            ""
        }

        val effectivePersonalInfo = localizePersonalInfoForLanguage(personalInfo, targetLanguage)
        val effectiveJobInfo = localizeJobInfoForLanguage(jobInfo, targetLanguage)
        val onePageConstraint = "\n\n[ONE-PAGE A4 WORD STANDARD: Write at most 165-185 words across 3 concise, non-repetitive paragraphs so the complete letter fits cleanly on ONE A4 page at Arial 15pt body, 14pt meta/subject, 8 mm side margins, and 1.25 line spacing.]"
        val swahiliRulesConstraint = if (targetLanguage == TargetLanguage.SWAHILI) {
            "\n\n[MUHIMU - LUGHA YA KISWAHILI]: Barua yote lazima iandikwe kwa Kiswahili sanifu. Jina la nafasi ya kazi (Job Title) kwenye kichwa cha habari (YAH:) na ndani ya aya LAZIMA liandikwe kwa Kiswahili fasaha — kama limeingizwa kwa Kiingereza litafsiri kwa Kiswahili. Tumia 'S.L.P' badala ya 'P.O. Box' kwenye anwani zote (ya mwombaji na ya kampuni)."
        } else {
            ""
        }

        val request = GenerateLetterRequest(
            personalInfo = RemotePersonalInfoDto(
                fullName = effectivePersonalInfo.fullName,
                phone = effectivePersonalInfo.phone,
                email = effectivePersonalInfo.email,
                address = effectivePersonalInfo.address,
                signatureText = effectivePersonalInfo.signatureText,
                signatureImage = signatureDataUri
            ),
            professionalInfo = RemoteProfessionalInfoDto(
                highestEducation = educationSummary,
                yearsOfExperience = effectiveYears,
                keySkills = professionalInfo.keySkills,
                currentPosition = effectiveRole
            ),
            jobInfo = RemoteJobDto(
                jobTitle = effectiveJobInfo.jobTitle,
                companyName = effectiveJobInfo.companyName,
                companyAddress = effectiveJobInfo.companyAddress,
                jobDescription = effectiveJobInfo.jobDescription + experienceContextNote + educationConstraint + onePageConstraint + swahiliRulesConstraint,
                jobUrl = effectiveJobInfo.jobUrl
            ),
            targetCountry = targetCountry.displayName,
            targetLanguage = langParam
        )

        onStageUpdate("Generating tailored ${targetCountry.displayName} letters & ATS analysis...")
        val response = api.generateLetters(request)
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Server returned HTTP ${response.code()}"
            throw IllegalStateException(err)
        }

        val body = response.body() ?: throw IllegalStateException("Empty generation response from server.")
        if (!body.error.isNullOrBlank()) {
            throw IllegalStateException(body.error)
        }

        val standard = mapRegionalStandard(body.regionalStandard, targetCountry)
        val normalizedApplicationLetter = normalizeGeneratedLetter(
            rawLetter = body.applicationLetter,
            personalInfo = effectivePersonalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            jobInfo = effectiveJobInfo,
            targetLanguage = targetLanguage
        )
        val rawCover = if (effectiveJobInfo.experienceType == ExperienceMatchType.NO) {
            sanitizeBodySection(body.coverLetter)
        } else {
            body.coverLetter
        }
        val completeCover = LetterParser.ensureCompleteSections(
            rawLetter = rawCover,
            personalInfo = effectivePersonalInfo,
            professionalInfo = professionalInfo,
            jobInfo = effectiveJobInfo,
            regionalStandard = standard,
            targetLanguage = targetLanguage
        )
        val normalizedCoverLetter = formatPoBoxForLanguage(
            LetterParser.condenseLetterForOnePage(completeCover, maxWords = 190),
            targetLanguage
        )

        val pkg = GeneratedLetterPackage(
            id = body.id?.takeIf { it.isNotBlank() } ?: "letter_${UUID.randomUUID().toString().take(8)}",
            createdAtMillis = parseIsoMillis(body.createdAt),
            personalInfo = effectivePersonalInfo,
            professionalInfo = professionalInfo,
            jobInfo = effectiveJobInfo,
            targetCountry = targetCountry,
            targetLanguage = targetLanguage,
            applicationLetter = normalizedApplicationLetter,
            coverLetter = normalizedCoverLetter,
            originalApplicationLetter = normalizedApplicationLetter,
            originalCoverLetter = normalizedCoverLetter,
            atsAnalysis = AtsAnalysis(
                matchScore = body.atsAnalysis.matchScore,
                matchingSkills = body.atsAnalysis.matchingSkills,
                missingSkills = body.atsAnalysis.missingSkills,
                recommendations = body.atsAnalysis.recommendations,
                cvImprovements = body.atsAnalysis.cvImprovements
            ),
            regionalStandard = standard
        )

        if (personalInfo.email.isNotBlank()) {
            onStageUpdate("Syncing generated letters to your cloud archive...")
            syncLetterToCloud(pkg, signatureDataUri)
        }

        return pkg
    }

    private fun normalizeGeneratedLetter(
        rawLetter: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        standard: RegionalStandard,
        jobInfo: JobInfo,
        targetLanguage: TargetLanguage
    ): String {
        val parsed = LetterParser.parse(rawLetter)
        var result = rawLetter

        val variedSalutation = LetterParser.resolveSalutation(
            rawSalutation = parsed.salutation,
            regionalStandard = standard,
            companyName = jobInfo.companyName,
            jobTitle = jobInfo.jobTitle,
            subject = parsed.subject,
            closing = parsed.closing,
            body = parsed.body
        )
        if (variedSalutation.isNotBlank() && result.contains("<!-- SECTION_SALUTATION -->")) {
            result = result.replace(
                Regex("(<!-- SECTION_SALUTATION -->\\s*)([^\\r\\n<]+)"),
                "$1${Regex.escapeReplacement(variedSalutation)}"
            )
        }

        if (parsed.subject.isNotBlank() && result.contains("<!-- SECTION_SUBJECT -->")) {
            val formattedSubject = LetterParser.formatSubjectHeading(parsed.subject, jobInfo.jobTitle)
            if (formattedSubject.isNotBlank()) {
                result = result.replace(
                    Regex("(<!-- SECTION_SUBJECT -->\\s*)([^\\r\\n<]+)"),
                    "$1${Regex.escapeReplacement(formattedSubject)}"
                )
            }
        }

        if (jobInfo.experienceType == ExperienceMatchType.NO) {
            result = sanitizeBodySection(result)
        }

        val completed = LetterParser.ensureCompleteSections(
            rawLetter = result,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            jobInfo = jobInfo,
            regionalStandard = standard,
            targetLanguage = targetLanguage
        )

        return formatPoBoxForLanguage(
            LetterParser.condenseLetterForOnePage(completed, maxWords = 190),
            targetLanguage
        )
    }

    private fun sanitizeBodySection(rawLetter: String): String {
        val bodyMarker = "<!-- SECTION_BODY -->"
        val start = rawLetter.indexOf(bodyMarker, ignoreCase = true)
        if (start == -1) return LetterParser.sanitizeNoExperienceClaims(rawLetter)
        val contentStart = start + bodyMarker.length
        val nextMarkerIdx = rawLetter.indexOf("<!-- SECTION_", contentStart, ignoreCase = true)
        val rawBody = if (nextMarkerIdx != -1) {
            rawLetter.substring(contentStart, nextMarkerIdx)
        } else {
            rawLetter.substring(contentStart)
        }
        val sanitized = LetterParser.sanitizeNoExperienceClaims(rawBody.trim())
        return buildString {
            append(rawLetter.substring(0, contentStart))
            append("\n")
            append(sanitized)
            append("\n\n")
            if (nextMarkerIdx != -1) {
                append(rawLetter.substring(nextMarkerIdx))
            }
        }.trim()
    }

    private fun buildEducationSummary(info: ProfessionalInfo): String {
        val program = info.fieldOfStudy.trim()
        val level = info.highestEducation.trim()
        val uni = info.university.trim()
        val qualification = when {
            program.isNotEmpty() && uni.isNotEmpty() -> "$program ($uni)"
            program.isNotEmpty() -> program
            uni.isNotEmpty() -> "$level ($uni)"
            else -> level
        }
        return qualification
    }

    suspend fun fetchCloudLetterHistory(
        email: String,
        fallbackPersonal: PersonalInfo,
        fallbackProfessional: ProfessionalInfo
    ): List<GeneratedLetterPackage> {
        if (email.isBlank()) return emptyList()
        val candidateResp = api.getCandidateByEmail(email.trim())
        val candidateId = candidateResp.candidate?.id ?: return emptyList()
        val lettersResp = api.getLettersForCandidate(candidateId)
        return lettersResp.letters
            .filter { !LetterParser.isBodyMissingOrPlaceholder(it.applicationLetterText) }
            .map { dto ->
                val country = TargetCountry.fromNameOrDefault(dto.targetCountry ?: "Tanzania")
                val standard = mapRegionalStandard(dto.regionalStandard, country)
                val jobInfo = JobInfo(
                    jobTitle = dto.title.orEmpty(),
                    companyName = dto.companyName.orEmpty(),
                    jobDescription = dto.description.orEmpty()
                )
                val safeApp = LetterParser.ensureCompleteSections(
                    rawLetter = dto.applicationLetterText,
                    personalInfo = fallbackPersonal,
                    professionalInfo = fallbackProfessional,
                    jobInfo = jobInfo,
                    regionalStandard = standard,
                    targetLanguage = TargetLanguage.ENGLISH
                )
                val safeCover = if (dto.coverLetterText.isNotBlank()) {
                    LetterParser.ensureCompleteSections(
                        rawLetter = dto.coverLetterText,
                        personalInfo = fallbackPersonal,
                        professionalInfo = fallbackProfessional,
                        jobInfo = jobInfo,
                        regionalStandard = standard,
                        targetLanguage = TargetLanguage.ENGLISH
                    )
                } else {
                    safeApp
                }
                GeneratedLetterPackage(
                    id = dto.id,
                    createdAtMillis = parseIsoMillis(dto.createdAt),
                    personalInfo = fallbackPersonal,
                    professionalInfo = fallbackProfessional,
                    jobInfo = jobInfo,
                    targetCountry = country,
                    targetLanguage = TargetLanguage.ENGLISH,
                    applicationLetter = safeApp,
                    coverLetter = safeCover,
                    originalApplicationLetter = safeApp,
                    originalCoverLetter = safeCover,
                    atsAnalysis = AtsAnalysis(
                        matchScore = dto.matchScore ?: 70,
                        matchingSkills = dto.matchingSkills.orEmpty(),
                        missingSkills = dto.missingSkills.orEmpty(),
                        recommendations = dto.recommendations.orEmpty(),
                        cvImprovements = dto.cvImprovements.orEmpty()
                    ),
                    regionalStandard = standard
                )
            }
    }

    suspend fun syncCandidateProfile(personalInfo: PersonalInfo, professionalInfo: ProfessionalInfo) {
        if (personalInfo.email.isBlank()) return
        runCatching {
            api.saveCandidate(
                SaveCandidateRequest(
                    email = personalInfo.email.trim(),
                    fullName = personalInfo.fullName,
                    phone = personalInfo.phone,
                    address = personalInfo.address,
                    highestEducation = buildEducationSummary(professionalInfo),
                    yearsOfExperience = professionalInfo.yearsOfExperience,
                    currentPosition = professionalInfo.fieldOfStudy.ifBlank { professionalInfo.currentPosition },
                    keySkills = professionalInfo.keySkills.split(",").map { it.trim() }.filter { it.isNotBlank() },
                    signatureText = personalInfo.signatureText,
                    signatureImage = encodeSignatureIfPresent(personalInfo.signatureImagePath)
                )
            )
        }.onFailure {
            Log.w(TAG, "Cloud candidate sync failed", it)
        }
    }

    suspend fun syncLetterToCloud(pkg: GeneratedLetterPackage, preEncodedSig: String? = null) {
        if (pkg.personalInfo.email.isBlank()) return
        runCatching {
            val sig = preEncodedSig ?: encodeSignatureIfPresent(pkg.personalInfo.signatureImagePath)
            api.saveCandidate(
                SaveCandidateRequest(
                    email = pkg.personalInfo.email.trim(),
                    fullName = pkg.personalInfo.fullName,
                    phone = pkg.personalInfo.phone,
                    address = pkg.personalInfo.address,
                    highestEducation = buildEducationSummary(pkg.professionalInfo),
                    yearsOfExperience = if (pkg.jobInfo.experienceType == ExperienceMatchType.NO) 0 else pkg.jobInfo.experienceYears,
                    currentPosition = pkg.professionalInfo.fieldOfStudy.ifBlank { pkg.professionalInfo.currentPosition },
                    keySkills = pkg.professionalInfo.keySkills.split(",").map { it.trim() }.filter { it.isNotBlank() },
                    signatureText = pkg.personalInfo.signatureText,
                    signatureImage = sig
                )
            )
            api.saveLetter(
                SaveLetterRequest(
                    candidateEmail = pkg.personalInfo.email.trim(),
                    title = pkg.jobInfo.jobTitle,
                    companyName = pkg.jobInfo.companyName,
                    description = pkg.jobInfo.jobDescription,
                    targetCountry = pkg.targetCountry.displayName,
                    applicationLetterText = pkg.applicationLetter,
                    coverLetterText = pkg.coverLetter,
                    matchScore = pkg.atsAnalysis.matchScore,
                    matchingSkills = pkg.atsAnalysis.matchingSkills,
                    missingSkills = pkg.atsAnalysis.missingSkills,
                    recommendations = pkg.atsAnalysis.recommendations,
                    cvImprovements = pkg.atsAnalysis.cvImprovements,
                    regionalStandard = pkg.regionalStandard.label,
                    employerCountry = pkg.targetCountry.displayName
                )
            )
        }.onFailure {
            Log.w(TAG, "Cloud letter sync failed", it)
        }
    }

    suspend fun deleteCloudLetter(id: String) {
        runCatching {
            api.deleteLetter(id)
        }.onFailure {
            Log.w(TAG, "Cloud letter delete failed", it)
        }
    }

    private fun mapRegionalStandard(label: String?, fallbackCountry: TargetCountry): RegionalStandard {
        if (label.isNullOrBlank()) return fallbackCountry.standard
        return RegionalStandard.entries.firstOrNull {
            it.label.equals(label.trim(), ignoreCase = true) || it.name.equals(label.trim(), ignoreCase = true)
        } ?: fallbackCountry.standard
    }

    private fun encodeSignatureIfPresent(path: String): String {
        if (path.isBlank()) return ""
        val file = File(path)
        if (!file.exists()) return ""
        return runCatching {
            val raw = BitmapFactory.decodeFile(path) ?: return ""
            val maxW = 400
            val scaled = if (raw.width > maxW) {
                val h = (raw.height * (maxW.toFloat() / raw.width)).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, maxW, h, true)
            } else {
                raw
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
            "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun parseErrorBody(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val fromMap = runCatching {
            val map = jsonMapAdapter.fromJson(trimmed)
            if (map != null) extractErrorFromMap(map) else ""
        }.getOrNull()
        if (!fromMap.isNullOrBlank()) return fromMap
        if (!trimmed.startsWith("<") && trimmed.length <= 180) {
            return trimmed
        }
        return null
    }

    private fun parseIsoMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(iso)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return System.currentTimeMillis()
    }
}
