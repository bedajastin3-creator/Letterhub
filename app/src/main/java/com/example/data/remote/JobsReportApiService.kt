package com.example.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface JobsReportApiService {

    @POST("api/auth/user/login")
    suspend fun loginUser(@Body request: LoginRequest): Response<ResponseBody>

    @POST("api/auth/user/register")
    suspend fun registerUser(@Body request: RegisterRequest): Response<ResponseBody>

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
