package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RemotePersonalInfoDto(
    val fullName: String,
    val phone: String,
    val email: String,
    val address: String,
    val signatureText: String = "",
    val signatureImage: String = ""
)

@JsonClass(generateAdapter = true)
data class RemoteProfessionalInfoDto(
    val highestEducation: String,
    val yearsOfExperience: String,
    val keySkills: String,
    val currentPosition: String
)

@JsonClass(generateAdapter = true)
data class RemoteJobDto(
    val jobTitle: String = "",
    val companyName: String = "",
    val companyAddress: String? = "",
    val jobDescription: String = "",
    val jobUrl: String? = ""
)

@JsonClass(generateAdapter = true)
data class SimulateJobsResponse(
    val jobs: List<RemoteJobDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ScrapeUrlRequest(
    val url: String
)

@JsonClass(generateAdapter = true)
data class ScrapeUrlResponse(
    val jobTitle: String? = null,
    val companyName: String? = null,
    val companyAddress: String? = null,
    val jobDescription: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class GenerateLetterRequest(
    val personalInfo: RemotePersonalInfoDto,
    val professionalInfo: RemoteProfessionalInfoDto,
    val jobInfo: RemoteJobDto,
    val targetCountry: String,
    val targetLanguage: String
)

@JsonClass(generateAdapter = true)
data class RemoteAtsAnalysisDto(
    val matchScore: Int = 70,
    val matchingSkills: List<String> = emptyList(),
    val missingSkills: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val cvImprovements: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GenerateLetterResponse(
    val id: String? = null,
    val createdAt: String? = null,
    val applicationLetter: String = "",
    val coverLetter: String = "",
    val atsAnalysis: RemoteAtsAnalysisDto = RemoteAtsAnalysisDto(),
    val employerCountry: String? = null,
    val regionalStandard: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class RemoteCandidateDto(
    val id: String
)

@JsonClass(generateAdapter = true)
data class CandidateLookupResponse(
    val candidate: RemoteCandidateDto? = null
)

@JsonClass(generateAdapter = true)
data class SaveCandidateRequest(
    val email: String,
    val fullName: String,
    val phone: String,
    val address: String,
    val highestEducation: String,
    val yearsOfExperience: Int,
    val currentPosition: String,
    val keySkills: List<String>,
    val signatureText: String,
    val signatureImage: String
)

@JsonClass(generateAdapter = true)
data class RemoteLetterRecordDto(
    val id: String,
    @Json(name = "created_at") val createdAt: String? = null,
    val title: String? = "",
    @Json(name = "company_name") val companyName: String? = "",
    val description: String? = "",
    @Json(name = "target_country") val targetCountry: String? = "Tanzania",
    @Json(name = "application_letter_text") val applicationLetterText: String = "",
    @Json(name = "cover_letter_text") val coverLetterText: String = "",
    @Json(name = "match_score") val matchScore: Int? = 70,
    @Json(name = "matching_skills") val matchingSkills: List<String>? = emptyList(),
    @Json(name = "missing_skills") val missingSkills: List<String>? = emptyList(),
    val recommendations: List<String>? = emptyList(),
    @Json(name = "cv_improvements") val cvImprovements: List<String>? = emptyList(),
    @Json(name = "regional_standard") val regionalStandard: String? = "East African Formal",
    @Json(name = "employer_country") val employerCountry: String? = null
)

@JsonClass(generateAdapter = true)
data class LettersListResponse(
    val letters: List<RemoteLetterRecordDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SaveLetterRequest(
    val candidateEmail: String,
    val title: String,
    val companyName: String,
    val description: String,
    val targetCountry: String,
    val applicationLetterText: String,
    val coverLetterText: String,
    val matchScore: Int,
    val matchingSkills: List<String>,
    val missingSkills: List<String>,
    val recommendations: List<String>,
    val cvImprovements: List<String>,
    val regionalStandard: String,
    val employerCountry: String
)
