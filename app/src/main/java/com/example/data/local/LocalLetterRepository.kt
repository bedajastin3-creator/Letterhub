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
import com.example.model.UserAccount
import com.example.model.WalletTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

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

    val loggedInAccountFlow: Flow<UserAccount?> = dao.observeLoggedInAccount().map { entity ->
        entity?.let {
            UserAccount(
                mobileNumber = it.mobileNumber,
                fullName = it.fullName,
                balanceTsh = it.balanceTsh,
                createdAtMillis = it.createdAtMillis,
                remoteUserId = it.remoteUserId,
                authToken = it.authToken
            )
        }
    }

    fun observeWalletTransactions(mobileNumber: String): Flow<List<WalletTransaction>> {
        val normalized = PasswordHasher.normalizeMobileNumber(mobileNumber)
        return dao.observeWalletTransactions(normalized).map { list ->
            list.map {
                WalletTransaction(
                    id = it.id,
                    mobileNumber = it.mobileNumber,
                    amountTsh = it.amountTsh,
                    description = it.description,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }
    }

    suspend fun registerAccount(fullName: String, mobileNumber: String, password: String): Result<UserAccount> {
        val cleanName = fullName.trim()
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Please enter your full name."))
        }
        if (!PasswordHasher.isValidMobileNumber(cleanMobile)) {
            return Result.failure(IllegalArgumentException("Enter a valid mobile number (e.g. 0712345678)."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        val existing = dao.findAccountByMobile(cleanMobile)
        if (existing != null) {
            return Result.failure(IllegalStateException("An account with this mobile number already exists. Please log in."))
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(password, salt)
        val now = System.currentTimeMillis()
        dao.clearAllSessions()
        val entity = UserAccountEntity(
            mobileNumber = cleanMobile,
            fullName = cleanName,
            passwordSalt = salt,
            passwordHash = hash,
            balanceTsh = 0L,
            isLoggedIn = true,
            createdAtMillis = now
        )
        dao.insertAccount(entity)
        return Result.success(
            UserAccount(
                mobileNumber = entity.mobileNumber,
                fullName = entity.fullName,
                balanceTsh = entity.balanceTsh,
                createdAtMillis = entity.createdAtMillis
            )
        )
    }

    suspend fun loginAccount(mobileNumber: String, password: String): Result<UserAccount> {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        if (!PasswordHasher.isValidMobileNumber(cleanMobile)) {
            return Result.failure(IllegalArgumentException("Enter your registered mobile number."))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your password."))
        }
        val existing = dao.findAccountByMobile(cleanMobile)
            ?: return Result.failure(IllegalArgumentException("No account found for this mobile number."))
        if (!PasswordHasher.verifyPassword(password, existing.passwordSalt, existing.passwordHash)) {
            return Result.failure(IllegalArgumentException("Incorrect password. Please try again."))
        }
        dao.clearAllSessions()
        dao.markAccountLoggedIn(cleanMobile)
        return Result.success(
            UserAccount(
                mobileNumber = existing.mobileNumber,
                fullName = existing.fullName,
                balanceTsh = existing.balanceTsh,
                createdAtMillis = existing.createdAtMillis
            )
        )
    }

    suspend fun saveAuthenticatedSession(
        userId: String,
        fullName: String,
        mobileNumber: String,
        serverBalanceTsh: Long?,
        authToken: String
    ): UserAccount {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        val existing = dao.findAccountByMobile(cleanMobile)
        val resolvedName = fullName.trim().ifBlank { existing?.fullName.orEmpty() }.ifBlank { cleanMobile }
        val resolvedBalance = serverBalanceTsh ?: existing?.balanceTsh ?: 0L
        val createdAt = existing?.createdAtMillis ?: System.currentTimeMillis()

        dao.clearAllSessions()
        val entity = UserAccountEntity(
            mobileNumber = cleanMobile,
            fullName = resolvedName,
            passwordSalt = "",
            passwordHash = "",
            balanceTsh = resolvedBalance,
            isLoggedIn = true,
            createdAtMillis = createdAt,
            remoteUserId = userId.trim(),
            authToken = authToken.trim()
        )
        dao.upsertAccount(entity)
        return UserAccount(
            mobileNumber = entity.mobileNumber,
            fullName = entity.fullName,
            balanceTsh = entity.balanceTsh,
            createdAtMillis = entity.createdAtMillis,
            remoteUserId = entity.remoteUserId,
            authToken = entity.authToken
        )
    }

    suspend fun logoutAccount() {
        dao.clearAllSessions()
    }

    suspend fun topUpAccountBalance(mobileNumber: String, amountTsh: Long): Result<Long> {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        if (amountTsh < 500L) {
            return Result.failure(IllegalArgumentException("Minimum top-up amount is TSh 500."))
        }
        if (amountTsh > 10_000_000L) {
            return Result.failure(IllegalArgumentException("Maximum single top-up is TSh 10,000,000."))
        }
        val account = dao.findAccountByMobile(cleanMobile)
            ?: return Result.failure(IllegalStateException("Account session not found."))
        dao.addBalanceTsh(cleanMobile, amountTsh)
        dao.insertWalletTransaction(
            WalletTransactionEntity(
                id = "tx_${UUID.randomUUID().toString().take(10)}",
                mobileNumber = cleanMobile,
                amountTsh = amountTsh,
                description = "Account Balance Top-Up",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return Result.success(account.balanceTsh + amountTsh)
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
