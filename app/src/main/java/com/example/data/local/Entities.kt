package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "candidate_profile")
data class CandidateProfileEntity(
    @PrimaryKey val id: Int = 1,
    val fullName: String,
    val phone: String,
    val email: String,
    val address: String,
    val signatureText: String,
    val signatureImagePath: String,
    val highestEducation: String,
    val university: String = "",
    val fieldOfStudy: String = "",
    val yearsOfExperience: Int,
    val keySkills: String,
    val currentPosition: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "letter_records")
data class LetterRecordEntity(
    @PrimaryKey val id: String,
    val createdAtMillis: Long,
    val fullName: String,
    val phone: String,
    val email: String,
    val address: String,
    val signatureText: String,
    val signatureImagePath: String,
    val highestEducation: String,
    val university: String = "",
    val fieldOfStudy: String = "",
    val yearsOfExperience: Int,
    val keySkills: String,
    val currentPosition: String,
    val jobTitle: String,
    val companyName: String,
    val companyAddress: String,
    val jobDescription: String,
    val jobUrl: String,
    val experienceTypeName: String = "NO",
    val experienceYears: Int = 1,
    val previousCompany: String = "",
    val relatedPosition: String = "",
    val targetCountryName: String,
    val targetLanguageName: String,
    val regionalStandardName: String,
    val applicationLetter: String,
    val coverLetter: String,
    val originalApplicationLetter: String,
    val originalCoverLetter: String,
    val matchScore: Int,
    val matchingSkillsCsv: String,
    val missingSkillsCsv: String,
    val recommendationsJoined: String,
    val cvImprovementsJoined: String
)
