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
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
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

data class RemoteAuthResult(
    val userId: String = "",
    val fullName: String = "",
    val mobileNumber: String = "",
    val balanceTsh: Long? = null,
    val authToken: String = ""
)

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

    suspend fun loginUser(mobileNumber: String, password: String): RemoteAuthResult {
        val response = api.loginUser(
            LoginRequest(
                identifier = mobileNumber.trim(),
                password = password
            )
        )
        val rawSuccess = if (response.isSuccessful) response.body()?.string() else null
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Sign in failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseAuthSuccessBody(
            rawBody = rawSuccess,
            fallbackName = "",
            fallbackMobile = mobileNumber.trim()
        )
    }

    suspend fun registerUser(
        fullName: String,
        mobileNumber: String,
        password: String
    ): RemoteAuthResult {
        val response = api.registerUser(
            RegisterRequest(
                name = fullName.trim(),
                phone = mobileNumber.trim(),
                password = password
            )
        )
        val rawSuccess = if (response.isSuccessful) response.body()?.string() else null
        if (!response.isSuccessful) {
            val err = parseErrorBody(response.errorBody()?.string())
                ?: "Registration failed (HTTP ${response.code()})."
            throw IllegalStateException(err)
        }
        return parseAuthSuccessBody(
            rawBody = rawSuccess,
            fallbackName = fullName.trim(),
            fallbackMobile = mobileNumber.trim()
        )
    }

    internal fun parseAuthSuccessBody(
        rawBody: String?,
        fallbackName: String,
        fallbackMobile: String
    ): RemoteAuthResult {
        if (rawBody.isNullOrBlank()) {
            return RemoteAuthResult(
                fullName = fallbackName,
                mobileNumber = fallbackMobile
            )
        }
        val root = runCatching {
            moshi.adapter(RemoteAuthResponseDto::class.java).fromJson(rawBody)
        }.getOrNull() ?: return RemoteAuthResult(fullName = fallbackName, mobileNumber = fallbackMobile)

        if (root.success == false || !root.error.isNullOrBlank()) {
            val err = firstNonBlank(root.error, root.message, root.detail)
            if (err.isNotBlank()) {
                throw IllegalStateException(err)
            }
        }

        val dataObj = root.data
        val userObj = root.user ?: dataObj?.user
        val walletObj = root.wallet ?: userObj?.wallet ?: dataObj?.wallet

        val token = firstNonBlank(
            root.token,
            root.accessToken,
            root.access_token,
            root.jwt,
            dataObj?.token,
            dataObj?.accessToken,
            dataObj?.access_token
        )

        val userId = firstNonBlank(
            userObj?.id,
            userObj?._id,
            userObj?.userId,
            userObj?.user_id,
            dataObj?.id,
            dataObj?._id,
            dataObj?.userId,
            root.userId
        )

        val resolvedName = firstNonBlank(
            userObj?.name,
            userObj?.fullName,
            userObj?.full_name,
            dataObj?.name,
            dataObj?.fullName,
            root.name,
            fallbackName
        )

        val resolvedMobile = firstNonBlank(
            userObj?.phone,
            userObj?.mobileNumber,
            userObj?.mobile,
            userObj?.identifier,
            dataObj?.phone,
            dataObj?.mobileNumber,
            root.phone,
            fallbackMobile
        )

        val balance = (
            userObj?.balanceTsh
                ?: userObj?.balance_tsh
                ?: userObj?.balance
                ?: userObj?.walletBalance
                ?: userObj?.wallet_balance
                ?: walletObj?.balanceTsh
                ?: walletObj?.balance_tsh
                ?: walletObj?.balance
                ?: walletObj?.amount
                ?: dataObj?.balanceTsh
                ?: dataObj?.balance
                ?: root.balanceTsh
                ?: root.balance_tsh
                ?: root.balance
                ?: root.walletBalance
                ?: root.wallet_balance
            )?.toLong()

        return RemoteAuthResult(
            userId = userId,
            fullName = resolvedName.ifBlank { fallbackName },
            mobileNumber = resolvedMobile.ifBlank { fallbackMobile },
            balanceTsh = balance,
            authToken = token
        )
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

        val educationSummary = buildEducationSummary(professionalInfo)
        val (effectiveYears, effectiveRole, experienceContextNote) = when (jobInfo.experienceType) {
            ExperienceMatchType.YES -> Triple(
                jobInfo.experienceYears.coerceAtLeast(1).toString(),
                "${jobInfo.jobTitle} at ${jobInfo.previousCompany}",
                "\n\n[APPLICANT EXPERIENCE CONTEXT: Applicant has ${jobInfo.experienceYears.coerceAtLeast(1)} years of direct experience as ${jobInfo.jobTitle} at ${jobInfo.previousCompany}. Highlight this experience.]"
            )
            ExperienceMatchType.RELATED -> Triple(
                jobInfo.experienceYears.coerceAtLeast(1).toString(),
                "${jobInfo.relatedPosition} at ${jobInfo.previousCompany}",
                "\n\n[APPLICANT EXPERIENCE CONTEXT: Applicant has ${jobInfo.experienceYears.coerceAtLeast(1)} years of related experience as ${jobInfo.relatedPosition} at ${jobInfo.previousCompany}. Highlight transferable skills from ${jobInfo.relatedPosition} to ${jobInfo.jobTitle}.]"
            )
            ExperienceMatchType.NO -> Triple(
                "0",
                professionalInfo.fieldOfStudy.ifBlank { professionalInfo.highestEducation },
                "\n\n[IMPORTANT INSTRUCTION: Applicant has NO prior work experience in this position. Do NOT mention work experience, years of experience, or previous employers anywhere in the letter. Focus strictly on academic education ($educationSummary), skills, and readiness to contribute.]"
            )
        }

            val onePageConstraint = "\n\n[ONE-PAGE A4 WORD STANDARD: Write at most 170-190 words across 3 concise, non-repetitive paragraphs so the complete letter fits cleanly on ONE A4 page at Arial 14pt with 1.5 cm side margins, 1.8 cm top/bottom margins, and 1.2 line spacing.]"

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
                    highestEducation = educationSummary,
                    yearsOfExperience = effectiveYears,
                    keySkills = professionalInfo.keySkills,
                    currentPosition = effectiveRole
                ),
                jobInfo = RemoteJobDto(
                    jobTitle = jobInfo.jobTitle,
                    companyName = jobInfo.companyName,
                    companyAddress = jobInfo.companyAddress,
                    jobDescription = jobInfo.jobDescription + experienceContextNote + onePageConstraint,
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
        val normalizedApplicationLetter = normalizeGeneratedLetter(
            rawLetter = body.applicationLetter,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            standard = standard,
            jobInfo = jobInfo,
            targetLanguage = targetLanguage
        )
        val rawCover = if (jobInfo.experienceType == ExperienceMatchType.NO) {
            sanitizeBodySection(body.coverLetter)
        } else {
            body.coverLetter
        }
        val completeCover = LetterParser.ensureCompleteSections(
            rawLetter = rawCover,
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            jobInfo = jobInfo,
            regionalStandard = standard,
            targetLanguage = targetLanguage
        )
        val normalizedCoverLetter = LetterParser.condenseLetterForOnePage(completeCover, maxWords = 190)

        val pkg = GeneratedLetterPackage(
            id = body.id?.takeIf { it.isNotBlank() } ?: "letter_${UUID.randomUUID().toString().take(8)}",
            createdAtMillis = parseIsoMillis(body.createdAt),
            personalInfo = personalInfo,
            professionalInfo = professionalInfo,
            jobInfo = jobInfo,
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

        return LetterParser.condenseLetterForOnePage(completed, maxWords = 190)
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
        return runCatching {
            val dto = moshi.adapter(RemoteAuthResponseDto::class.java).fromJson(raw)
            firstNonBlank(dto?.error, dto?.message, dto?.detail).takeIf { it.isNotBlank() }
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
