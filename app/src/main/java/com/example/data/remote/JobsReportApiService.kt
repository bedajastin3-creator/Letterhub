package com.example.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface JobsReportApiService {

    @POST("api/auth/user/login")
    suspend fun loginUser(@Body request: LoginRequest): Response<ResponseBody>

    @POST("api/auth/user/register")
    suspend fun registerUser(@Body request: RegisterRequest): Response<ResponseBody>

    @GET("api/auth/user/me")
    suspend fun getCurrentUser(@Header("Authorization") authorization: String): Response<ResponseBody>

    @GET("api/user/wallet/me")
    suspend fun getWalletMe(@Header("Authorization") authorization: String): Response<ResponseBody>

    @POST("api/user/wallet/topup")
    suspend fun topUpWallet(
        @Header("Authorization") authorization: String,
        @Body request: WalletAmountRequest
    ): Response<ResponseBody>

    @POST("api/user/wallet/deduct")
    suspend fun deductWallet(
        @Header("Authorization") authorization: String,
        @Body request: WalletAmountRequest
    ): Response<ResponseBody>

    @POST("api/payments/submit")
    suspend fun submitPayment(
        @Header("Authorization") authorization: String,
        @Body request: SubmitPaymentRequestDto
    ): Response<ResponseBody>

    @POST("api/user/payments/request")
    suspend fun submitPaymentRequest(
        @Header("Authorization") authorization: String,
        @Body request: SubmitPaymentRequestDto
    ): Response<ResponseBody>

    @GET("api/user/payments/me")
    suspend fun getMyPayments(
        @Header("Authorization") authorization: String
    ): Response<ResponseBody>

    @GET("api/admin/payments")
    suspend fun getAdminPayments(
        @Header("Authorization") authorization: String,
        @Query("status") status: String = "ALL",
        @Query("limit") limit: Int = 100,
        @Query("search") search: String? = null
    ): Response<ResponseBody>

    @POST("api/admin/payments/{id}/approve")
    suspend fun approvePayment(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body request: ReviewPaymentRequestDto
    ): Response<ResponseBody>

    @POST("api/admin/payments/{id}/reject")
    suspend fun rejectPayment(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body request: ReviewPaymentRequestDto
    ): Response<ResponseBody>

    @GET("api/simulate-jobs")
    suspend fun getCuratedJobs(): SimulateJobsResponse

    @POST("api/scrape-url")
    suspend fun scrapeJobUrl(@Body request: ScrapeUrlRequest): Response<ScrapeUrlResponse>

    @POST("api/generate")
    suspend fun generateLetters(@Body request: GenerateLetterRequest): Response<GenerateLetterResponse>

    @GET("api/candidates")
    suspend fun getCandidateByEmail(@Query("email") email: String): CandidateLookupResponse

    @POST("api/candidates")
    suspend fun saveCandidate(@Body request: SaveCandidateRequest): Response<Unit>

    @GET("api/letters")
    suspend fun getLettersForCandidate(@Query("candidateId") candidateId: String): LettersListResponse

    @POST("api/letters")
    suspend fun saveLetter(@Body request: SaveLetterRequest): Response<Unit>

    @DELETE("api/letters")
    suspend fun deleteLetter(@Query("id") id: String): Response<Unit>
}
