package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.ai.AiRepository
import com.example.model.AtsAnalysis
import com.example.model.CuratedJobOpportunity
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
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

class LiveBackendRepository(
    baseUrl: String = JOBSREPORT_BASE_URL
) : AiRepository {

    override val isPlaceholderMode: Boolean = false

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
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

    suspend fun fetchCuratedJobs(): List<CuratedJobOpportunity> {
        val response = api.getCuratedJobs()
        return response.jobs.mapIndexed { idx, dto ->
            val suggested = if (dto.companyAddress.orEmpty().contains("Kenya", ignoreCase = true)) {
                TargetCountry.KENYA
            } else if (dto.companyAddress.orEmpty().contains("Dubai", ignoreCase = true) ||
                dto.companyAddress.orEmpty().contains("UAE", ignoreCase = true)
            ) {
                TargetCountry.UAE
            } else {
                TargetCountry.TANZANIA
            }
            CuratedJobOpportunity(
                id = "live_job_$idx",
                jobInfo = JobInfo(
                    jobTitle = dto.jobTitle,
                    companyName = dto.companyName,
                    companyAddress = dto.companyAddress.orEmpty(),
                    jobDescription = dto.jobDescription,
                    jobUrl = dto.jobUrl.orEmpty()
                ),
                suggestedCountry = suggested,
                tag = dto.companyName.ifBlank { "Partner Listing" }
            )
        }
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
        onStageUpdate("Connecting to coverletter.jobsreport.online AI Studio...")
        val signatureDataUri = encodeSignatureIfPresent(personalInfo.signatureImagePath)
        val langParam = if (targetLanguage == TargetLanguage.SWAHILI) "Swahili" else "English"

        val request = GenerateLetterRequest(
            personalInfo = RemotePersonalInfoDto(
                fullName = personalInfo.fullName,
                phone = personalInfo.phone,
                email = personalInfo.email,
                address = personalInfo.address,
                signatureText = personalInfo.signatureText,
                signatureImage = signatureDataUri
            ),
            professionalInfo = RemoteProfessionalInfoDto(
                highestEducation = professionalInfo.highestEducation,
                yearsOfExperience = professionalInfo.yearsOfExperience.toString(),
                keySkills = professionalInfo.keySkills,
                currentPosition = professionalInfo.currentPosition
            ),
            jobInfo = RemoteJobDto(
                jobTitle = jobInfo.jobTitle,
                companyName = jobInfo.companyName,
                companyAddress = jobInfo.companyAddress,
                jobDescription = jobInfo.jobDescription,
                jobUrl = jobInfo.jobUrl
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
        val pkg = GeneratedLetterPackage(
            id = body.id?.takeIf { it.isNotBlank() } ?: "letter_${UUID.randomUUID().toString().take(8)}",
            createdAtMillis = parseIsoMillis(body.createdAt),
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            jobInfo = jobInfo,
            targetCountry = targetCountry,
            targetLanguage = targetLanguage,
            applicationLetter = body.applicationLetter,
            coverLetter = body.coverLetter,
            originalApplicationLetter = body.applicationLetter,
            originalCoverLetter = body.coverLetter,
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
            onStageUpdate("Syncing generated letters to your JobsReport cloud archive...")
            syncLetterToCloud(pkg, signatureDataUri)
        }

        return pkg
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
        return lettersResp.letters.map { dto ->
            val country = TargetCountry.fromNameOrDefault(dto.targetCountry ?: "Tanzania")
            val standard = mapRegionalStandard(dto.regionalStandard, country)
            GeneratedLetterPackage(
                id = dto.id,
                createdAtMillis = parseIsoMillis(dto.createdAt),
                personalInfo = fallbackPersonal,
                professionalInfo = fallbackProfessional,
                jobInfo = JobInfo(
                    jobTitle = dto.title.orEmpty(),
                    companyName = dto.companyName.orEmpty(),
                    jobDescription = dto.description.orEmpty()
                ),
                targetCountry = country,
                targetLanguage = TargetLanguage.ENGLISH,
                applicationLetter = dto.applicationLetterText,
                coverLetter = dto.coverLetterText,
                originalApplicationLetter = dto.applicationLetterText,
                originalCoverLetter = dto.coverLetterText,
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
                    highestEducation = professionalInfo.highestEducation,
                    yearsOfExperience = professionalInfo.yearsOfExperience,
                    currentPosition = professionalInfo.currentPosition,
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
                    highestEducation = pkg.professionalInfo.highestEducation,
                    yearsOfExperience = pkg.professionalInfo.yearsOfExperience,
                    currentPosition = pkg.professionalInfo.currentPosition,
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
        return runCatching {
            JSONObject(raw).optString("error").takeIf { it.isNotBlank() }
        }.getOrNull()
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
