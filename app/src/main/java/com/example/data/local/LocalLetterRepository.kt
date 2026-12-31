package com.example.data.local

import com.example.model.AtsAnalysis
import com.example.model.ExperienceMatchType
import com.example.model.GeneratedLetterPackage
import com.example.model.JobInfo
import com.example.model.MAX_TOPUP_AMOUNT_TSH
import com.example.model.MIN_TOPUP_AMOUNT_TSH
import com.example.model.PaymentRequest
import com.example.model.PaymentRequestStatus
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.example.model.UserAccount
import com.example.model.WalletTransaction
import com.example.model.currentLocalDayKey
import com.example.model.isDatabaseAdmin
import com.example.model.resolveEffectiveFreeLetterDate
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
            val resolvedIsAdmin = isDatabaseAdmin(it.role, it.isAdmin)
            UserAccount(
                mobileNumber = it.mobileNumber,
                fullName = it.fullName,
                balanceTsh = it.balanceTsh,
                createdAtMillis = it.createdAtMillis,
                remoteUserId = it.remoteUserId,
                authToken = it.authToken,
                role = it.role,
                isAdmin = resolvedIsAdmin,
                lastFreeLetterDate = it.lastFreeLetterDate
            )
        }
    }

    val allPaymentRequestsFlow: Flow<List<PaymentRequest>> = dao.observeAllPaymentRequests().map { list ->
        list.map { it.toDomain() }
    }

    fun observePaymentRequestsForUser(mobileNumber: String): Flow<List<PaymentRequest>> {
        val normalized = PasswordHasher.normalizeMobileNumber(mobileNumber)
        return dao.observePaymentRequestsForUser(normalized).map { list ->
            list.map { it.toDomain() }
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
        authToken: String,
        role: String = "user",
        isAdmin: Boolean = false
    ): UserAccount {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        val existing = dao.findAccountByMobile(cleanMobile)
        val resolvedName = fullName.trim().ifBlank { existing?.fullName.orEmpty() }.ifBlank { cleanMobile }
        val resolvedBalance = serverBalanceTsh ?: existing?.balanceTsh ?: 0L
        val createdAt = existing?.createdAtMillis ?: System.currentTimeMillis()
        val resolvedRole = role.trim().ifBlank { "user" }
        val resolvedIsAdmin = isDatabaseAdmin(
            role = resolvedRole,
            serverIsAdmin = isAdmin
        )
        val deviceMaxAccountDate = dao.getLatestFreeLetterDateAcrossAccounts()
        val latestLetterDay = dao.getLatestLetterCreatedAt()?.let { currentLocalDayKey(it) }.orEmpty()
        val preservedFreeLetterDate = listOf(
            existing?.lastFreeLetterDate.orEmpty(),
            deviceMaxAccountDate,
            latestLetterDay
        ).fold("") { acc, next -> resolveEffectiveFreeLetterDate(acc, next) }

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
            authToken = authToken.trim(),
            role = resolvedRole,
            isAdmin = resolvedIsAdmin,
            lastFreeLetterDate = preservedFreeLetterDate
        )
        dao.upsertAccount(entity)
        return UserAccount(
            mobileNumber = entity.mobileNumber,
            fullName = entity.fullName,
            balanceTsh = entity.balanceTsh,
            createdAtMillis = entity.createdAtMillis,
            remoteUserId = entity.remoteUserId,
            authToken = entity.authToken,
            role = entity.role,
            isAdmin = entity.isAdmin,
            lastFreeLetterDate = entity.lastFreeLetterDate
        )
    }

    suspend fun getDeviceWideLatestFreeLetterDate(): String {
        val maxAccountDate = dao.getLatestFreeLetterDateAcrossAccounts()
        val latestLetterDay = dao.getLatestLetterCreatedAt()?.let { currentLocalDayKey(it) }.orEmpty()
        return resolveEffectiveFreeLetterDate(maxAccountDate, latestLetterDay)
    }

    suspend fun logoutAccount() {
        dao.clearAllSessions()
    }

    suspend fun markFreeLetterUsedToday(mobileNumber: String, dayKey: String) {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        dao.setLastFreeLetterDate(cleanMobile, dayKey)
    }

    suspend fun deductLocalLetterFee(
        mobileNumber: String,
        amountTsh: Long,
        description: String
    ): Boolean {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        val rows = dao.deductBalanceIfSufficient(cleanMobile, amountTsh)
        if (rows == 0) return false
        dao.insertWalletTransaction(
            WalletTransactionEntity(
                id = "tx_let_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                mobileNumber = cleanMobile,
                amountTsh = -kotlin.math.abs(amountTsh),
                description = description,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return true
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

    suspend fun syncWalletSnapshot(
        mobileNumber: String,
        balanceTsh: Long?,
        transactions: List<WalletTransaction>?,
        replaceTransactions: Boolean = false
    ) {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        if (balanceTsh != null) {
            dao.setBalanceTsh(cleanMobile, balanceTsh)
        }
        if (transactions != null) {
            val entities = transactions.map { tx ->
                WalletTransactionEntity(
                    id = tx.id,
                    mobileNumber = cleanMobile,
                    amountTsh = tx.amountTsh,
                    description = tx.description,
                    createdAtMillis = tx.createdAtMillis
                )
            }
            if (replaceTransactions) {
                dao.replaceWalletTransactions(cleanMobile, entities)
            } else if (entities.isNotEmpty()) {
                dao.insertWalletTransactions(entities)
            }
        }
    }

    suspend fun recordWalletTransaction(tx: WalletTransaction) {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(tx.mobileNumber)
        dao.insertWalletTransaction(
            WalletTransactionEntity(
                id = tx.id,
                mobileNumber = cleanMobile,
                amountTsh = tx.amountTsh,
                description = tx.description,
                createdAtMillis = tx.createdAtMillis
            )
        )
    }

    suspend fun submitPaymentRequest(
        account: UserAccount,
        amountTsh: Long,
        payerName: String,
        senderPhoneOrAgent: String
    ): Result<PaymentRequest> {
        if (amountTsh < MIN_TOPUP_AMOUNT_TSH || amountTsh > MAX_TOPUP_AMOUNT_TSH) {
            return Result.failure(IllegalArgumentException("Kiasi cha malipo kiwe kati ya TSh 500 na TSh 10,000,000."))
        }
        val cleanPayerName = payerName.trim().take(100)
        if (cleanPayerName.length < 2) {
            return Result.failure(IllegalArgumentException("Weka jina ulilotumia kulipia."))
        }
        val cleanSender = senderPhoneOrAgent.trim().take(40)
        val allowedSenderPattern = Regex("^[A-Za-z0-9+\\-\\s/]+$")
        if (cleanSender.length < 4 || !allowedSenderPattern.matches(cleanSender)) {
            return Result.failure(IllegalArgumentException("Weka namba sahihi ya simu au wakala."))
        }
        val normalizedUserMobile = PasswordHasher.normalizeMobileNumber(account.mobileNumber)
        val entity = PaymentRequestEntity(
            id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userMobile = normalizedUserMobile,
            userFullName = account.fullName.trim().ifBlank { normalizedUserMobile },
            userRemoteId = account.remoteUserId.trim(),
            amountTsh = amountTsh,
            payerName = cleanPayerName,
            senderPhoneOrAgent = cleanSender,
            paymentMethod = "Halotel",
            status = PaymentRequestStatus.PENDING.name,
            createdAtMillis = System.currentTimeMillis(),
            serverSynced = false
        )
        dao.insertPaymentRequest(entity)
        return Result.success(entity.toDomain())
    }

    suspend fun findPaymentRequest(id: String): PaymentRequest? {
        return dao.findPaymentRequestById(id)?.toDomain()
    }

    suspend fun approvePaymentRequest(
        requestId: String,
        reviewedBy: String,
        reviewNote: String,
        creditLocalBalance: Boolean = true,
        serverSynced: Boolean = false
    ): Result<PaymentRequest> {
        val cleanNote = reviewNote.trim().take(200)
        val now = System.currentTimeMillis()
        val approved = dao.approvePaymentRequestAtomically(
            requestId = requestId,
            reviewedBy = reviewedBy.trim().ifBlank { "Admin" },
            reviewNote = cleanNote,
            reviewedAtMillis = now,
            creditLocalBalance = creditLocalBalance,
            serverSynced = serverSynced,
            txId = "tx_pay_${requestId.takeLast(12)}"
        ) ?: return Result.failure(IllegalStateException("This payment request has already been processed or could not be found."))
        return Result.success(approved.toDomain())
    }

    suspend fun markPaymentRequestServerSynced(requestId: String, synced: Boolean) {
        dao.markPaymentRequestServerSynced(requestId, synced)
    }

    suspend fun upsertRemotePaymentRequest(request: PaymentRequest) {
        dao.upsertPaymentRequest(request.copy(serverSynced = true).toEntity())
    }

    suspend fun syncUserPaymentRequestsFromServer(mobileNumber: String, requests: List<PaymentRequest>) {
        val cleanMobile = PasswordHasher.normalizeMobileNumber(mobileNumber)
        val entities = requests.map { req ->
            val resolvedMobile = req.userMobile.ifBlank { cleanMobile }
            req.copy(
                userMobile = PasswordHasher.normalizeMobileNumber(resolvedMobile).ifBlank { cleanMobile },
                serverSynced = true
            ).toEntity()
        }
        dao.replaceSyncedPaymentRequestsForUser(cleanMobile, entities)
    }

    suspend fun syncAllPaymentRequestsFromServer(requests: List<PaymentRequest>) {
        val entities = requests.map { req ->
            req.copy(
                userMobile = PasswordHasher.normalizeMobileNumber(req.userMobile).ifBlank { req.userMobile },
                serverSynced = true
            ).toEntity()
        }
        dao.replaceAllSyncedPaymentRequests(entities)
    }

    suspend fun rejectPaymentRequest(
        requestId: String,
        reviewedBy: String,
        reviewNote: String
    ): Result<PaymentRequest> {
        val cleanNote = reviewNote.trim().take(200)
        val rejected = dao.rejectPaymentRequestAtomically(
            requestId = requestId,
            reviewedBy = reviewedBy.trim().ifBlank { "Admin" },
            reviewNote = cleanNote,
            reviewedAtMillis = System.currentTimeMillis()
        ) ?: return Result.failure(IllegalStateException("This payment request has already been processed or could not be found."))
        return Result.success(rejected.toDomain())
    }

    private fun PaymentRequest.toEntity(): PaymentRequestEntity = PaymentRequestEntity(
        id = id,
        userMobile = userMobile,
        userFullName = userFullName,
        userRemoteId = userRemoteId,
        amountTsh = amountTsh,
        payerName = payerName,
        senderPhoneOrAgent = senderPhoneOrAgent,
        paymentMethod = paymentMethod,
        status = status.name,
        createdAtMillis = createdAtMillis,
        reviewedAtMillis = reviewedAtMillis,
        reviewedBy = reviewedBy,
        reviewNote = reviewNote,
        serverSynced = serverSynced
    )

    private fun PaymentRequestEntity.toDomain(): PaymentRequest = PaymentRequest(
        id = id,
        userMobile = userMobile,
        userFullName = userFullName,
        userRemoteId = userRemoteId,
        amountTsh = amountTsh,
        payerName = payerName,
        senderPhoneOrAgent = senderPhoneOrAgent,
        paymentMethod = paymentMethod,
        status = PaymentRequestStatus.fromStored(status),
        createdAtMillis = createdAtMillis,
        reviewedAtMillis = reviewedAtMillis,
        reviewedBy = reviewedBy,
        reviewNote = reviewNote,
        serverSynced = serverSynced
    )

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
