package com.example.data.local

import com.example.model.AtsAnalysis
import com.example.model.ExperienceMatchType
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val LIST_SEPARATOR = "\u001F"

class LocalLetterRepository(private val dao: LetterDao) {

    val profileFlow: Flow<Pair<PersonalInfo, ProfessionalInfo>?> = dao.observeProfile().map { entity ->
        entity?.let {
            PersonalInfo(
                fullName = it.fullName,
                phone = it.phone,
                email = it.email,
                address = it.address,
                signatureText = it.signatureText,
                signatureImagePath = it.signatureImagePath
            ) to ProfessionalInfo(
                highestEducation = it.highestEducation,
                university = it.university,
                fieldOfStudy = it.fieldOfStudy,
                yearsOfExperience = it.yearsOfExperience,
                keySkills = it.keySkills,
                currentPosition = it.currentPosition
            )
        }
    }

    val savedLettersFlow: Flow<List<GeneratedLetterPackage>> = dao.observeAllLetters().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun saveProfile(personalInfo: PersonalInfo, professionalInfo: ProfessionalInfo) {
        dao.upsertProfile(
            CandidateProfileEntity(
                id = 1,
                fullName = personalInfo.fullName,
                phone = personalInfo.phone,
                email = personalInfo.email,
                address = personalInfo.address,
                signatureText = personalInfo.signatureText,
                signatureImagePath = personalInfo.signatureImagePath,
                highestEducation = professionalInfo.highestEducation,
                university = professionalInfo.university,
                fieldOfStudy = professionalInfo.fieldOfStudy,
                yearsOfExperience = professionalInfo.yearsOfExperience,
                keySkills = professionalInfo.keySkills,
                currentPosition = professionalInfo.currentPosition,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveLetterPackage(pkg: GeneratedLetterPackage) {
        dao.upsertLetter(pkg.toEntity())
    }

    suspend fun updateLetterTexts(pkg: GeneratedLetterPackage) {
        dao.upsertLetter(pkg.toEntity())
    }

    suspend fun deleteLetter(id: String) {
        dao.deleteLetterById(id)
    }

    private fun GeneratedLetterPackage.toEntity(): LetterRecordEntity = LetterRecordEntity(
        id = id,
        createdAtMillis = createdAtMillis,
        fullName = personalInfo.fullName,
        phone = personalInfo.phone,
        email = personalInfo.email,
        address = personalInfo.address,
        signatureText = personalInfo.signatureText,
        signatureImagePath = personalInfo.signatureImagePath,
        highestEducation = professionalInfo.highestEducation,
        university = professionalInfo.university,
        fieldOfStudy = professionalInfo.fieldOfStudy,
        yearsOfExperience = professionalInfo.yearsOfExperience,
        keySkills = professionalInfo.keySkills,
        currentPosition = professionalInfo.currentPosition,
        jobTitle = jobInfo.jobTitle,
        companyName = jobInfo.companyName,
        companyAddress = jobInfo.companyAddress,
        jobDescription = jobInfo.jobDescription,
        jobUrl = jobInfo.jobUrl,
        experienceTypeName = jobInfo.experienceType.name,
        experienceYears = jobInfo.experienceYears,
        previousCompany = jobInfo.previousCompany,
        relatedPosition = jobInfo.relatedPosition,
        targetCountryName = targetCountry.name,
        targetLanguageName = targetLanguage.name,
        regionalStandardName = regionalStandard.name,
        applicationLetter = applicationLetter,
        coverLetter = coverLetter,
        originalApplicationLetter = originalApplicationLetter,
        originalCoverLetter = originalCoverLetter,
        matchScore = atsAnalysis.matchScore,
        matchingSkillsCsv = atsAnalysis.matchingSkills.joinToString(LIST_SEPARATOR),
        missingSkillsCsv = atsAnalysis.missingSkills.joinToString(LIST_SEPARATOR),
        recommendationsJoined = atsAnalysis.recommendations.joinToString(LIST_SEPARATOR),
        cvImprovementsJoined = atsAnalysis.cvImprovements.joinToString(LIST_SEPARATOR)
    )

    private fun LetterRecordEntity.toDomain(): GeneratedLetterPackage = GeneratedLetterPackage(
        id = id,
        createdAtMillis = createdAtMillis,
        personalInfo = PersonalInfo(
            fullName = fullName,
            phone = phone,
            email = email,
            address = address,
            signatureText = signatureText,
            signatureImagePath = signatureImagePath
        ),
        professionalInfo = ProfessionalInfo(
            highestEducation = highestEducation,
            university = university,
            fieldOfStudy = fieldOfStudy,
            yearsOfExperience = yearsOfExperience,
            keySkills = keySkills,
            currentPosition = currentPosition
        ),
        jobInfo = JobInfo(
            jobTitle = jobTitle,
            companyName = companyName,
            companyAddress = companyAddress,
            jobDescription = jobDescription,
            jobUrl = jobUrl,
            experienceType = ExperienceMatchType.entries.firstOrNull { it.name == experienceTypeName }
                ?: ExperienceMatchType.NO,
            experienceYears = experienceYears,
            previousCompany = previousCompany,
            relatedPosition = relatedPosition
        ),
        targetCountry = TargetCountry.fromNameOrDefault(targetCountryName),
        targetLanguage = TargetLanguage.entries.firstOrNull { it.name == targetLanguageName } ?: TargetLanguage.ENGLISH,
        applicationLetter = applicationLetter,
        coverLetter = coverLetter,
        originalApplicationLetter = originalApplicationLetter,
        originalCoverLetter = originalCoverLetter,
        atsAnalysis = AtsAnalysis(
            matchScore = matchScore,
            matchingSkills = matchingSkillsCsv.splitList(),
            missingSkills = missingSkillsCsv.splitList(),
            recommendations = recommendationsJoined.splitList(),
            cvImprovements = cvImprovementsJoined.splitList()
        ),
        regionalStandard = RegionalStandard.entries.firstOrNull { it.name == regionalStandardName }
            ?: RegionalStandard.EAST_AFRICAN_FORMAL
    )

    private fun String.splitList(): List<String> =
        if (isBlank()) emptyList() else split(LIST_SEPARATOR).filter { it.isNotBlank() }
}
