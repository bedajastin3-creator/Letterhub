package com.example.data.local

import android.content.Context
import com.example.model.ExperienceDurationUnit
import com.example.model.ExperienceMatchType
import com.example.model.JobInfo
import com.example.model.TargetLanguage

data class SavedJobDraft(
    val jobInfo: JobInfo,
    val targetLanguage: TargetLanguage
)

/**
 * Persists Target Job Details across app closes, process deaths, and long absences
 * until a letter is successfully generated (or the user explicitly starts a fresh draft).
 */
class JobDraftStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveDraft(jobInfo: JobInfo, targetLanguage: TargetLanguage) {
        val hasAnyContent = hasMeaningfulJobContent(jobInfo)
        if (!hasAnyContent) {
            clearDraft()
            return
        }
        prefs.edit()
            .putBoolean(KEY_HAS_DRAFT, true)
            .putString(KEY_JOB_TITLE, jobInfo.jobTitle)
            .putString(KEY_COMPANY_NAME, jobInfo.companyName)
            .putString(KEY_COMPANY_ADDRESS, jobInfo.companyAddress)
            .putString(KEY_JOB_DESCRIPTION, jobInfo.jobDescription)
            .putString(KEY_EXPERIENCE_TYPE, jobInfo.experienceType.name)
            .putInt(KEY_EXPERIENCE_YEARS, jobInfo.experienceYears)
            .putString(KEY_EXPERIENCE_UNIT, jobInfo.experienceUnit.name)
            .putString(KEY_PREVIOUS_COMPANY, jobInfo.previousCompany)
            .putString(KEY_RELATED_POSITION, jobInfo.relatedPosition)
            .putString(KEY_INCLUDE_EDUCATION, encodeNullableBoolean(jobInfo.includeEducationInLetter))
            .putString(KEY_TARGET_LANGUAGE, targetLanguage.name)
            .apply()
    }

    fun loadDraft(): SavedJobDraft? {
        if (!prefs.getBoolean(KEY_HAS_DRAFT, false)) return null
        val jobInfo = JobInfo(
            jobTitle = prefs.getString(KEY_JOB_TITLE, "").orEmpty(),
            companyName = prefs.getString(KEY_COMPANY_NAME, "").orEmpty(),
            companyAddress = prefs.getString(KEY_COMPANY_ADDRESS, "").orEmpty(),
            jobDescription = prefs.getString(KEY_JOB_DESCRIPTION, "").orEmpty(),
            experienceType = parseExperienceMatchType(prefs.getString(KEY_EXPERIENCE_TYPE, null)),
            experienceYears = prefs.getInt(KEY_EXPERIENCE_YEARS, 1).coerceAtLeast(1),
            experienceUnit = parseExperienceDurationUnit(prefs.getString(KEY_EXPERIENCE_UNIT, null)),
            previousCompany = prefs.getString(KEY_PREVIOUS_COMPANY, "").orEmpty(),
            relatedPosition = prefs.getString(KEY_RELATED_POSITION, "").orEmpty(),
            includeEducationInLetter = decodeNullableBoolean(prefs.getString(KEY_INCLUDE_EDUCATION, null))
        )
        if (!hasMeaningfulJobContent(jobInfo)) return null
        val language = parseTargetLanguage(prefs.getString(KEY_TARGET_LANGUAGE, null))
        return SavedJobDraft(jobInfo = jobInfo, targetLanguage = language)
    }

    fun clearDraft() {
        prefs.edit().clear().commit()
    }

    companion object {
        const val PREFS_NAME = "letterhub_job_draft_prefs"
        private const val KEY_HAS_DRAFT = "has_draft"
        private const val KEY_JOB_TITLE = "job_title"
        private const val KEY_COMPANY_NAME = "company_name"
        private const val KEY_COMPANY_ADDRESS = "company_address"
        private const val KEY_JOB_DESCRIPTION = "job_description"
        private const val KEY_EXPERIENCE_TYPE = "experience_type"
        private const val KEY_EXPERIENCE_YEARS = "experience_years"
        private const val KEY_EXPERIENCE_UNIT = "experience_unit"
        private const val KEY_PREVIOUS_COMPANY = "previous_company"
        private const val KEY_RELATED_POSITION = "related_position"
        private const val KEY_INCLUDE_EDUCATION = "include_education"
        private const val KEY_TARGET_LANGUAGE = "target_language"

        fun hasMeaningfulJobContent(jobInfo: JobInfo): Boolean =
            jobInfo.jobTitle.isNotBlank() ||
                jobInfo.companyName.isNotBlank() ||
                jobInfo.companyAddress.isNotBlank() ||
                jobInfo.jobDescription.isNotBlank() ||
                jobInfo.previousCompany.isNotBlank() ||
                jobInfo.relatedPosition.isNotBlank() ||
                jobInfo.experienceType != ExperienceMatchType.NO ||
                jobInfo.includeEducationInLetter != null

        fun encodeNullableBoolean(value: Boolean?): String = when (value) {
            true -> "true"
            false -> "false"
            null -> ""
        }

        fun decodeNullableBoolean(raw: String?): Boolean? = when (raw?.trim()?.lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }

        fun parseExperienceMatchType(raw: String?): ExperienceMatchType =
            ExperienceMatchType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: ExperienceMatchType.NO

        fun parseExperienceDurationUnit(raw: String?): ExperienceDurationUnit =
            ExperienceDurationUnit.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: ExperienceDurationUnit.YEARS

        fun parseTargetLanguage(raw: String?): TargetLanguage =
            TargetLanguage.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: TargetLanguage.ENGLISH
    }
}
