package com.example.data.ai

import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.TargetCountry
import com.example.model.TargetLanguage

interface AiRepository {
    val isPlaceholderMode: Boolean

    suspend fun generateLetterPackage(
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        jobInfo: JobInfo,
        targetCountry: TargetCountry,
        targetLanguage: TargetLanguage,
        onStageUpdate: (String) -> Unit
    ): GeneratedLetterPackage

    suspend fun extractJobFromUrl(url: String): JobInfo
}
