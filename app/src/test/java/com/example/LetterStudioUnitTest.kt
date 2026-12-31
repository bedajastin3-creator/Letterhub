package com.example

import com.example.data.ai.LetterParser
import com.example.data.local.PasswordHasher
import com.example.data.remote.JOBSREPORT_BASE_URL
import com.example.data.remote.LiveBackendRepository
import com.example.data.remote.LoginRequest
import com.example.data.remote.RegisterRequest
import com.example.export.PdfLetterExporter
import com.example.model.JobInfo
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterStudioUnitTest {

    @Test
    fun `base url points to live coverletter jobsreport backend`() {
        assertEquals("https://coverletter.jobsreport.online/", JOBSREPORT_BASE_URL)
    }

    @Test
    fun `letter parser extracts regional sections cleanly`() {
        val raw = """
            <!-- SECTION_APPLICANT -->
            Jastin Beda
            Dar es Salaam
            <!-- SECTION_DATE -->
            13 December 2026
            <!-- SECTION_EMPLOYER -->
            The HR Manager,
            CRDB Bank Plc
            <!-- SECTION_SUBJECT -->
            REF: APPLICATION FOR MOBILE DEVELOPER
            <!-- SECTION_SALUTATION -->
            Dear Sir/Madam,
            <!-- SECTION_BODY -->
            I am writing to apply for the role.
            <!-- SECTION_CLOSING -->
            Yours faithfully,
            <!-- SECTION_SIGNATURE -->
            Jastin Beda
        """.trimIndent()

        val parsed = LetterParser.parse(raw)
        assertTrue(parsed.isParsed)
        assertEquals("13 December 2026", parsed.date)
        assertEquals("REF: APPLICATION FOR MOBILE DEVELOPER", parsed.subject)
        assertEquals("Dear Sir/Madam,", parsed.salutation)
        assertEquals("I am writing to apply for the role.", parsed.body)
        assertEquals("Yours faithfully,", parsed.closing)
        assertEquals(RegionalStandard.EAST_AFRICAN_FORMAL, TargetCountry.TANZANIA.standard)
    }

    @Test
    fun `stripComments removes section markers cleanly for live editor`() {
        val raw = "<!-- SECTION_SUBJECT -->\nREF: APPLICATION\n<!-- SECTION_BODY -->\nHello world"
        val stripped = LetterParser.stripComments(raw)
        assertTrue(!stripped.contains("<!--"))
        assertTrue(stripped.contains("REF: APPLICATION"))
        assertTrue(stripped.contains("Hello world"))
    }

    @Test
    fun `formatEmployerLines keeps only company and institution address lines`() {
        val lines = LetterParser.formatEmployerLines(
            employer = "The HR Manager,\nCRDB Bank\nP.Box: 1414\nDar es Salaam, Tanzania"
        )
        assertEquals(listOf("CRDB Bank", "P.Box: 1414", "Dar es Salaam, Tanzania"), lines)
    }

    @Test
    fun `formatEmployerLines prepends company name when missing from employer section`() {
        val lines = LetterParser.formatEmployerLines(
            employer = "P.o.Box 1412\nDodoma",
            fallbackCompanyName = "Vodafone Tanzania",
            fallbackCompanyAddress = "P.o.Box 1412, Dodoma"
        )
        assertEquals(listOf("Vodafone Tanzania", "P.o.Box 1412", "Dodoma"), lines)
    }

    @Test
    fun `formatCandidateAddressLines omits location name before PO Box`() {
        val lines = LetterParser.formatCandidateAddressLines("Mikocheni B, P.o.Box 1231, Dodoma")
        assertEquals(listOf("P.o.Box 1231", "Dodoma"), lines)
    }

    @Test
    fun `isSubjectLine matches Ref and Yah headings case insensitively`() {
        assertTrue(LetterParser.isSubjectLine("Ref: Application for Software Developer"))
        assertTrue(LetterParser.isSubjectLine("REF: APPLICATION FOR ACCOUNTANT"))
        assertTrue(LetterParser.isSubjectLine("YAH: MAOMBI YA NAFASI YA KAZI"))
    }

    @Test
    fun `resolveSalutation replaces generic Dear Hiring Manager and varies by role`() {
        val salutation = LetterParser.resolveSalutation(
            rawSalutation = "Dear Hiring Manager,",
            regionalStandard = RegionalStandard.EAST_AFRICAN_FORMAL,
            companyName = "Vodafone Tanzania",
            jobTitle = "Systems Analyst",
            subject = "REF: APPLICATION FOR SYSTEMS ANALYST"
        )
        assertTrue(salutation != "Dear Hiring Manager,")
        assertTrue(salutation.startsWith("Dear "))

        val swahiliSalutation = LetterParser.resolveSalutation(
            rawSalutation = "",
            regionalStandard = RegionalStandard.EAST_AFRICAN_FORMAL,
            subject = "YAH: MAOMBI YA NAFASI YA KAZI",
            closing = "Wako mwaminifu,"
        )
        assertEquals("", swahiliSalutation)
    }

    @Test
    fun `formatSubjectHeading produces professional position wording`() {
        assertEquals(
            "REF: APPLICATION FOR THE POSITION OF ACCOUNTANT",
            LetterParser.formatSubjectHeading("REF: APPLICATION FOR ACCOUNTANT", "Accountant")
        )
        assertEquals(
            "REF: APPLICATION FOR ACCOUNTANT POSITION",
            LetterParser.formatSubjectHeading("REF: APPLICATION FOR ACCOUNTANT POSITION", "Accountant")
        )
        assertEquals(
            "YAH: MAOMBI YA NAFASI YA MHASIBU",
            LetterParser.formatSubjectHeading("YAH: MAOMBI YA NAFASI YA MHASIBU", "Accountant")
        )
    }

    @Test
    fun `sanitizeNoExperienceClaims strips prior experience sentences cleanly`() {
        val body = "I hold a Bachelor of Education in Special Needs from University of Dodoma. " +
            "With 3 years of experience as an Accountant, I delivered great results. " +
            "Although I have no prior work experience in this area, I learn fast. " +
            "I am eager to apply my academic training to your institution."
        val sanitized = LetterParser.sanitizeNoExperienceClaims(body)
        assertTrue(sanitized.contains("Bachelor of Education in Special Needs"))
        assertTrue(!sanitized.contains("3 years of experience"))
        assertTrue(!sanitized.contains("no prior work experience"))
        assertTrue(sanitized.contains("eager to apply my academic training"))
    }

    @Test
    fun `structured edit round trip preserves letter arrangement and markers`() {
        val original = """
            <!-- SECTION_APPLICANT -->
            Jastin Beda
            P.O. Box 1231
            Dodoma

            <!-- SECTION_DATE -->
            15 December 2026

            <!-- SECTION_EMPLOYER -->
            CRDB Bank
            P.O. Box 1414
            Dar es Salaam

            <!-- SECTION_SUBJECT -->
            REF: APPLICATION FOR THE POSITION OF ACCOUNTANT

            <!-- SECTION_SALUTATION -->
            Dear Sir/Madam,

            <!-- SECTION_BODY -->
            First paragraph.

            <!-- SECTION_CLOSING -->
            Yours sincerely,

            <!-- SECTION_SIGNATURE -->
            Jastin Beda
        """.trimIndent()

        val personal = PersonalInfo(fullName = "Jastin Beda", address = "P.O. Box 1231, Dodoma")
        val job = JobInfo(jobTitle = "Accountant", companyName = "CRDB Bank")

        val extracted = LetterParser.extractEditableFields(original, RegionalStandard.EAST_AFRICAN_FORMAL, job)
        val modified = extracted.copy(
            employer = "NMB Bank Plc\nP.O. Box 9213\nDar es Salaam",
            salutation = "Dear Human Resources Manager,",
            body = "Updated opening paragraph.\n\nAdded second detailed paragraph with achievements.",
            closing = "Yours faithfully,"
        )

        val rebuilt = LetterParser.applyEditableFields(original, modified, personal)
        val reparsed = LetterParser.parse(rebuilt)

        assertTrue(reparsed.isParsed)
        assertEquals("15 December 2026", reparsed.date)
        assertEquals("Dear Human Resources Manager,", reparsed.salutation)
        assertEquals("REF: APPLICATION FOR THE POSITION OF ACCOUNTANT", reparsed.subject)
        assertEquals("Updated opening paragraph.\n\nAdded second detailed paragraph with achievements.", reparsed.body)
        assertEquals("Yours faithfully,", reparsed.closing)
        assertEquals(
            listOf("NMB Bank Plc", "P.O. Box 9213", "Dar es Salaam"),
            LetterParser.formatEmployerLines(reparsed.employer, job.companyName, job.companyAddress)
        )

        val readable = LetterParser.toPlainReadableText(rebuilt, personal, ProfessionalInfo(), RegionalStandard.EAST_AFRICAN_FORMAL, job)
        assertTrue(!readable.contains("<!--"))
        assertTrue(readable.contains("NMB Bank Plc"))
        assertTrue(readable.contains("Added second detailed paragraph"))
    }

    @Test
    fun `condenseLetterForOnePage trims filler and keeps qualifications and sections intact`() {
        val verboseBody = """
            I am writing to express my strong interest in applying for the Accountant position at CRDB Bank. I hold a Bachelor Degree in Accounting from University of Dodoma with strong skills in financial reporting.

            As a dedicated and highly motivated individual, I bring practical analytical strengths to every assignment. Should you require any further information, please do not hesitate to contact me. Additionally, I would like to mention that I am committed to accuracy and teamwork in daily financial operations.

            Please find attached my curriculum vitae and copies of my academic certificates for your review and kind consideration. Thank you very much in advance for your valuable time and kind consideration. I look forward to hearing from you at your earliest convenience.
        """.trimIndent()

        val raw = """
            <!-- SECTION_SUBJECT -->
            REF: APPLICATION FOR THE POSITION OF ACCOUNTANT
            <!-- SECTION_BODY -->
            $verboseBody
            <!-- SECTION_CLOSING -->
            Yours sincerely,
        """.trimIndent()

        val condensed = LetterParser.condenseLetterForOnePage(raw, maxWords = 85)
        val parsed = LetterParser.parse(condensed)
        assertTrue(parsed.isParsed)
        assertTrue(LetterParser.countWords(parsed.body) <= 85)
        assertTrue(parsed.body.contains("University of Dodoma"))
        assertTrue(parsed.body.contains("Accounting"))
        assertEquals("REF: APPLICATION FOR THE POSITION OF ACCOUNTANT", parsed.subject)
    }

    @Test
    fun `pdf exporter enforces A4 8mm side margins 15pt body 14pt meta 16pt name and 1_25 spacing`() {
        assertEquals(595, PdfLetterExporter.A4_WIDTH)
        assertEquals(842, PdfLetterExporter.A4_HEIGHT)
        assertEquals(22.68f, PdfLetterExporter.MARGIN_LEFT_RIGHT_8_MM, 0.02f)
        assertEquals(15f, PdfLetterExporter.BODY_FONT_SIZE_PT, 0.01f)
        assertEquals(14f, PdfLetterExporter.META_FONT_SIZE_PT, 0.01f)
        assertEquals(14f, PdfLetterExporter.SUBJECT_FONT_SIZE_PT, 0.01f)
        assertEquals(16f, PdfLetterExporter.TOP_NAME_FONT_SIZE_PT, 0.01f)
        assertEquals(1.25f, PdfLetterExporter.LINE_SPACING_MULT, 0.01f)

        val contentWidthRatio = (PdfLetterExporter.A4_WIDTH - PdfLetterExporter.MARGIN_LEFT_RIGHT_8_MM * 2f) / PdfLetterExporter.A4_WIDTH
        assertTrue(contentWidthRatio >= 0.92f)

        // Balanced vertical spacing expands smoothly when spare vertical room exists
        val expanded = PdfLetterExporter.balanceVerticalSpacing(200f)
        assertEquals(PdfLetterExporter.MARGIN_LEFT_RIGHT_8_MM, expanded.marginH, 0.01f)
        assertTrue(expanded.paragraphGap > PdfLetterExporter.BASE_PARAGRAPH_GAP_PT)
        assertTrue(expanded.sectionGap > PdfLetterExporter.BASE_SECTION_GAP_PT)
        assertTrue(expanded.marginTop > PdfLetterExporter.MARGIN_TOP_BOTTOM_PT)

        // Tight fit keeps baseline spacing without shrinking font sizes
        val unexpanded = PdfLetterExporter.balanceVerticalSpacing(10f)
        assertEquals(PdfLetterExporter.BASE_PARAGRAPH_GAP_PT, unexpanded.paragraphGap, 0.01f)
        assertEquals(PdfLetterExporter.BASE_SECTION_GAP_PT, unexpanded.sectionGap, 0.01f)
    }

    @Test
    fun `ensureCompleteSections recovers missing subject body and closing on incomplete response`() {
        val personal = PersonalInfo(
            fullName = "Jastin Beda",
            phone = "0616069692",
            email = "bedajastin3@gmail.com",
            address = "P.o.Box 1414, Kagera"
        )
        val professional = ProfessionalInfo(
            highestEducation = "Bachelor's Degree",
            university = "University of Dodoma",
            fieldOfStudy = "Bachelor of Education"
        )
        val job = JobInfo(
            jobTitle = "Teacher",
            companyName = "St Thomas School Engaruka",
            companyAddress = "P.o.Box 1244, Kilimanjaro"
        )

        val incomplete = """
            <!-- SECTION_APPLICANT -->
            Jastin Beda
            P.o.Box 1414
            Kagera
            <!-- SECTION_BODY -->
            [WRITE BODY HERE]
        """.trimIndent()

        assertTrue(LetterParser.isBodyMissingOrPlaceholder(incomplete))

        val completed = LetterParser.ensureCompleteSections(
            rawLetter = incomplete,
            personalInfo = personal,
            professionalInfo = professional,
            jobInfo = job,
            regionalStandard = RegionalStandard.EAST_AFRICAN_FORMAL,
            targetLanguage = TargetLanguage.ENGLISH
        )

        val parsed = LetterParser.parse(completed)
        assertTrue(parsed.subject.contains("TEACHER"))
        assertTrue(LetterParser.countWords(parsed.body) >= 35)
        assertTrue(parsed.body.contains("St Thomas School Engaruka"))
        assertEquals("Yours sincerely,", parsed.closing)
    }

    @Test
    fun `password hasher uses unique salts and verifies passwords accurately`() {
        val salt1 = PasswordHasher.generateSalt()
        val salt2 = PasswordHasher.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash1 = PasswordHasher.hashPassword("SecretPass123", salt1)
        val hash2 = PasswordHasher.hashPassword("SecretPass123", salt2)
        assertNotEquals(hash1, hash2)

        assertTrue(PasswordHasher.verifyPassword("SecretPass123", salt1, hash1))
        assertFalse(PasswordHasher.verifyPassword("WrongPass123", salt1, hash1))
        assertFalse(PasswordHasher.verifyPassword("", salt1, hash1))
    }

    @Test
    fun `mobile normalization validation and TSh formatting behave accurately`() {
        assertEquals("0712345678", PasswordHasher.normalizeMobileNumber(" 0712-345 678 "))
        assertTrue(PasswordHasher.isValidMobileNumber("0712 345 678"))
        assertTrue(PasswordHasher.isValidMobileNumber("+255712345678"))
        assertFalse(PasswordHasher.isValidMobileNumber("12345"))
        assertFalse(PasswordHasher.isValidMobileNumber("0712abc678"))

        assertEquals("TSh 0", PasswordHasher.formatTsh(0L))
        assertEquals("TSh 25,000", PasswordHasher.formatTsh(25_000L))
    }

    @Test
    fun `remote auth parses nested user wallet and error responses cleanly`() {
        val loginReq = LoginRequest(identifier = "0712345678", password = "secret")
        assertEquals("0712345678", loginReq.identifier)
        assertEquals("secret", loginReq.password)

        val regReq = RegisterRequest(name = "Jastin Beda", phone = "0712345678", password = "secret")
        assertEquals("Jastin Beda", regReq.name)
        assertEquals("0712345678", regReq.phone)

        val repo = LiveBackendRepository()
        val parsed = repo.parseAuthSuccessBody(
            rawBody = """
                {
                  "token": "jwt_abc_123",
                  "user": {
                    "id": "usr_42",
                    "name": "Jastin Beda",
                    "phone": "0712345678",
                    "balanceTsh": 15000
                  }
                }
            """.trimIndent(),
            fallbackName = "",
            fallbackMobile = "0712345678"
        )
        assertEquals("usr_42", parsed.userId)
        assertEquals("Jastin Beda", parsed.fullName)
        assertEquals("0712345678", parsed.mobileNumber)
        assertEquals(15_000L, parsed.balanceTsh)
        assertEquals("jwt_abc_123", parsed.authToken)
    }

    @Test
    fun `remote auth handles numeric id string balance bearer header and me profile merge`() {
        val repo = LiveBackendRepository()
        val headers = okhttp3.Headers.headersOf("Authorization", "Bearer hdr_token_99")
        val parsedHeaderOnly = repo.parseAuthSuccessBody(
            rawBody = """
                {
                  "data": {
                    "user": {
                      "id": 42,
                      "full_name": "Amina Hassan",
                      "phone_number": "0755123456",
                      "email": "amina@example.com",
                      "wallet": { "balance": "25,000.00" }
                    }
                  }
                }
            """.trimIndent(),
            fallbackName = "",
            fallbackMobile = "0755123456",
            headers = headers
        )
        assertEquals("42", parsedHeaderOnly.userId)
        assertEquals("Amina Hassan", parsedHeaderOnly.fullName)
        assertEquals("0755123456", parsedHeaderOnly.mobileNumber)
        assertEquals("amina@example.com", parsedHeaderOnly.email)
        assertEquals(25_000L, parsedHeaderOnly.balanceTsh)
        assertEquals("hdr_token_99", parsedHeaderOnly.authToken)

        val base = com.example.data.remote.RemoteAuthResult(
            mobileNumber = "0755123456",
            authToken = "hdr_token_99"
        )
        val merged = repo.mergeAuthResults(base = base, profile = parsedHeaderOnly)
        assertEquals("42", merged.userId)
        assertEquals("Amina Hassan", merged.fullName)
        assertEquals("amina@example.com", merged.email)
        assertEquals(25_000L, merged.balanceTsh)
        assertEquals("hdr_token_99", merged.authToken)
    }

    @Test
    fun `wallet parser extracts nested balance sorts transactions and distinguishes debits and credits`() {
        val req = com.example.data.remote.WalletAmountRequest(amount = 5000L, description = "M-Pesa Top-Up")
        assertEquals(5000L, req.amount)
        assertEquals("M-Pesa Top-Up", req.description)

        val repo = LiveBackendRepository()
        val snapshot = repo.parseWalletResponseBody(
            rawBody = """
                {
                  "success": true,
                  "message": "Wallet loaded",
                  "data": {
                    "wallet": {
                      "balanceTsh": "12,500.00"
                    },
                    "recent_transactions": [
                      {
                        "id": "tx_old_credit",
                        "type": "topup",
                        "amount": 15000,
                        "description": "Initial deposit",
                        "created_at": 1700000000
                      },
                      {
                        "id": "tx_new_debit",
                        "type": "deduct",
                        "amount": 2500,
                        "note": "Cover letter export",
                        "timestamp": 1700003600000
                      },
                      {
                        "id": "tx_neg_amount",
                        "amount_tsh": -1000,
                        "reason": "Adjustment",
                        "createdAt": 1700001800
                      }
                    ]
                  }
                }
            """.trimIndent(),
            mobileNumber = "0712345678",
            fallbackIsDebit = false
        )

        assertEquals(12_500L, snapshot.balanceTsh)
        assertEquals("Wallet loaded", snapshot.message)
        assertEquals(3, snapshot.transactions.size)

        val first = snapshot.transactions[0]
        assertEquals("tx_new_debit", first.id)
        assertTrue(first.isDebit)
        assertEquals(-2500L, first.amountTsh)
        assertEquals(2500L, first.displayAmountTsh)
        assertEquals("Cover letter export", first.description)
        assertEquals(1700003600000L, first.createdAtMillis)

        val second = snapshot.transactions[1]
        assertEquals("tx_neg_amount", second.id)
        assertTrue(second.isDebit)
        assertEquals(-1000L, second.amountTsh)
        assertEquals(1000L, second.displayAmountTsh)
        assertEquals(1700001800000L, second.createdAtMillis)

        val third = snapshot.transactions[2]
        assertEquals("tx_old_credit", third.id)
        assertFalse(third.isDebit)
        assertEquals(15000L, third.amountTsh)
        assertEquals(15000L, third.displayAmountTsh)
        assertEquals("Initial deposit", third.description)
        assertEquals(1700000000000L, third.createdAtMillis)
    }

    @Test(expected = IllegalStateException::class)
    fun `wallet parser throws server error when success is false`() {
        val repo = LiveBackendRepository()
        repo.parseWalletResponseBody(
            rawBody = """{ "success": false, "message": "Insufficient balance" }""",
            mobileNumber = "0712345678"
        )
    }

    @Test
    fun `wallet parser uses fallbackIsDebit when server omits transaction type`() {
        val repo = LiveBackendRepository()
        val snapshot = repo.parseWalletResponseBody(
            rawBody = """
                {
                  "newBalance": 8000,
                  "transactions": [
                    { "id": "tx_1", "amount": 2000, "title": "Service fee", "createdAt": 1700005000 }
                  ]
                }
            """.trimIndent(),
            mobileNumber = "0712345678",
            fallbackIsDebit = true
        )
        assertEquals(8000L, snapshot.balanceTsh)
        assertEquals(1, snapshot.transactions.size)
        assertTrue(snapshot.transactions[0].isDebit)
        assertEquals(-2000L, snapshot.transactions[0].amountTsh)
        assertEquals(2000L, snapshot.transactions[0].displayAmountTsh)
    }

    @Test
    fun `topup plans start from 500 and use Halotel Jastin Beda details`() {
        assertEquals(500L, com.example.model.MIN_TOPUP_AMOUNT_TSH)
        assertEquals(500L, com.example.model.DEFAULT_TOPUP_PLANS.first().amountTsh)
        assertTrue(com.example.model.DEFAULT_TOPUP_PLANS.all { it.amountTsh >= 500L })
        assertEquals("0616069692", com.example.model.HALOTEL_PAYMENT_NUMBER)
        assertEquals("Jastin Beda", com.example.model.HALOTEL_PAYMENT_NAME)
        assertEquals("Halotel", com.example.model.HALOTEL_NETWORK_NAME)
        assertEquals(
            com.example.model.PaymentRequestStatus.APPROVED,
            com.example.model.PaymentRequestStatus.fromStored("approved")
        )
        assertEquals(
            com.example.model.PaymentRequestStatus.PENDING,
            com.example.model.PaymentRequestStatus.fromStored("unknown_value")
        )
    }

    @Test
    fun `database admin detection and auth role demotion behave accurately`() {
        assertTrue(com.example.model.isDatabaseAdmin("admin", false))
        assertTrue(com.example.model.isDatabaseAdmin("platform_admin", false))
        assertTrue(com.example.model.isDatabaseAdmin("user", true))
        // Phone number alone must never grant admin access if DB says user
        assertFalse(com.example.model.isDatabaseAdmin("user", false))
        assertFalse(com.example.model.isDatabaseAdmin("", false))

        val repo = LiveBackendRepository()
        val parsedAdmin = repo.parseAuthSuccessBody(
            rawBody = """
                {
                  "token": "admin_jwt",
                  "user": {
                    "id": 1,
                    "name": "Jastin Beda",
                    "phone": "0616069692",
                    "role": "platform_admin",
                    "is_admin": true
                  }
                }
            """.trimIndent(),
            fallbackName = "",
            fallbackMobile = "0616069692"
        )
        assertEquals("platform_admin", parsedAdmin.role)
        assertTrue(parsedAdmin.isAdmin)

        // Promotion from /me profile
        val promoted = repo.mergeAuthResults(
            base = com.example.data.remote.RemoteAuthResult(role = "user", isAdmin = false),
            profile = parsedAdmin
        )
        assertEquals("platform_admin", promoted.role)
        assertTrue(promoted.isAdmin)

        // Demotion from /me profile must revoke admin immediately
        val parsedUser = repo.parseAuthSuccessBody(
            rawBody = """
                {
                  "token": "user_jwt",
                  "user": {
                    "id": 1,
                    "name": "Jastin Beda",
                    "phone": "0616069692",
                    "role": "user",
                    "is_admin": false
                  }
                }
            """.trimIndent(),
            fallbackName = "",
            fallbackMobile = "0616069692"
        )
        val demoted = repo.mergeAuthResults(
            base = com.example.data.remote.RemoteAuthResult(role = "platform_admin", isAdmin = true),
            profile = parsedUser
        )
        assertEquals("user", demoted.role)
        assertFalse(demoted.isAdmin)
    }

    @Test
    fun `daily free letter allowance and 500 TSh balance gate behave accurately`() {
        assertEquals(500L, com.example.model.LETTER_COST_TSH)
        val today = "2026-12-28"
        val yesterday = "2026-12-27"

        // Brand-new account with 0 balance gets 1 free letter today
        val freshAccount = com.example.model.UserAccount(
            mobileNumber = "0712345678",
            fullName = "Asha Ali",
            balanceTsh = 0L,
            lastFreeLetterDate = ""
        )
        assertTrue(freshAccount.hasFreeLetterAvailableToday(today))
        assertTrue(freshAccount.canCreateLetterToday(today))

        // Account that used free letter yesterday gets a new free letter today
        val nextDayAccount = freshAccount.copy(lastFreeLetterDate = yesterday, balanceTsh = 0L)
        assertTrue(nextDayAccount.hasFreeLetterAvailableToday(today))
        assertTrue(nextDayAccount.canCreateLetterToday(today))

        // Used today with 0 or 499 balance -> blocked
        val usedZeroBalance = freshAccount.copy(lastFreeLetterDate = today, balanceTsh = 0L)
        assertFalse(usedZeroBalance.hasFreeLetterAvailableToday(today))
        assertFalse(usedZeroBalance.canCreateLetterToday(today))

        val usedLowBalance = freshAccount.copy(lastFreeLetterDate = today, balanceTsh = 499L)
        assertFalse(usedLowBalance.hasFreeLetterAvailableToday(today))
        assertFalse(usedLowBalance.canCreateLetterToday(today))

        // Used today with >= 500 balance -> allowed (paid letter)
        val usedFundedAccount = freshAccount.copy(lastFreeLetterDate = today, balanceTsh = 500L)
        assertFalse(usedFundedAccount.hasFreeLetterAvailableToday(today))
        assertTrue(usedFundedAccount.canCreateLetterToday(today))
    }

    @Test
    fun `all 31 Tanzania regions are listed and address helpers split and combine accurately`() {
        val regions = com.example.ui.components.TANZANIA_REGIONS
        assertEquals(31, regions.size)
        assertEquals(31, regions.distinct().size)
        assertTrue(regions.contains("Dar es Salaam"))
        assertTrue(regions.contains("Dodoma"))
        assertTrue(regions.contains("Kilimanjaro"))
        assertTrue(regions.contains("Songwe"))
        assertTrue(regions.contains("Mjini Magharibi"))
        assertTrue(regions.contains("Kaskazini Pemba"))

        assertEquals(
            "P.O. Box 1414" to "Dar es Salaam",
            com.example.ui.components.splitCompanyAddress("P.O. Box 1414, Dar es Salaam, Tanzania")
        )
        assertEquals(
            "P.o.Box 1244" to "Kilimanjaro",
            com.example.ui.components.splitCompanyAddress("P.o.Box 1244, Kilimanjaro")
        )
        assertEquals(
            "S.L.P 1231, Dodoma",
            com.example.ui.components.combineCompanyAddress("S.L.P 1231", "Dodoma")
        )
        assertEquals(
            "Arusha",
            com.example.ui.components.combineCompanyAddress("", "Arusha")
        )
    }

    @Test
    fun `quick edit is allowed only within one hour of letter creation`() {
        assertEquals(3_600_000L, com.example.model.QUICK_EDIT_WINDOW_MS)
        val createdAt = 1_700_000_000_000L

        // At creation time (0 min) -> allowed
        assertTrue(com.example.model.isQuickEditAllowed(createdAt, createdAt))
        // 59 minutes 59 seconds later -> allowed
        assertTrue(com.example.model.isQuickEditAllowed(createdAt, createdAt + 3_599_000L))
        // Exactly 1 hour later -> hidden/expired
        assertFalse(com.example.model.isQuickEditAllowed(createdAt, createdAt + 3_600_000L))
        // 2 hours later -> hidden/expired
        assertFalse(com.example.model.isQuickEditAllowed(createdAt, createdAt + 7_200_000L))
    }

    @Test
    fun `swahili language uses Kiswahili and Kingereza labels converts PO Box to SLP and suggests Swahili job titles`() {
        assertEquals("Kiswahili", TargetLanguage.SWAHILI.label)
        assertEquals("Kingereza", TargetLanguage.ENGLISH.label)

        // All P.O. Box variants convert to S.L.P in Swahili
        assertEquals(
            "S.L.P 1414, Dar es Salaam",
            com.example.model.formatPoBoxForLanguage("P.O. Box 1414, Dar es Salaam", TargetLanguage.SWAHILI)
        )
        assertEquals(
            "S.L.P 1231\nDodoma",
            com.example.model.formatPoBoxForLanguage("P.o.Box 1231\nDodoma", TargetLanguage.SWAHILI)
        )
        assertEquals(
            "S.L.P 9213",
            com.example.model.formatPoBoxForLanguage("PO Box 9213", TargetLanguage.SWAHILI)
        )
        assertEquals(
            "S.L.P 500",
            com.example.model.formatPoBoxForLanguage("P.Box 500", TargetLanguage.SWAHILI)
        )
        // English leaves P.O. Box untouched
        assertEquals(
            "P.O. Box 1414, Dar es Salaam",
            com.example.model.formatPoBoxForLanguage("P.O. Box 1414, Dar es Salaam", TargetLanguage.ENGLISH)
        )

        val personal = PersonalInfo(fullName = "Amina Ali", address = "P.O. Box 1231, Dodoma")
        val job = JobInfo(jobTitle = "Accountant", companyAddress = "P.o.Box 1414, Dar es Salaam")
        assertEquals(
            "S.L.P 1231, Dodoma",
            com.example.model.localizePersonalInfoForLanguage(personal, TargetLanguage.SWAHILI).address
        )
        assertEquals(
            "S.L.P 1414, Dar es Salaam",
            com.example.model.localizeJobInfoForLanguage(job, TargetLanguage.SWAHILI).companyAddress
        )
        assertEquals(
            "P.O. Box 1231, Dodoma",
            com.example.model.localizePersonalInfoForLanguage(personal, TargetLanguage.ENGLISH).address
        )

        // Swahili job title suggestions
        assertEquals("Mhasibu", com.example.model.suggestSwahiliJobTitle("Accountant"))
        assertEquals("Mwalimu", com.example.model.suggestSwahiliJobTitle("teacher"))
        assertEquals("Dereva", com.example.model.suggestSwahiliJobTitle("Driver"))
        assertEquals("Afisa Mauzo", com.example.model.suggestSwahiliJobTitle("Sales Officer"))
    }

    @Test
    fun `live payment response parser handles submit and admin list JSON payloads cleanly`() {
        val repo = LiveBackendRepository()
        val submitted = repo.parseSinglePaymentResponseBody(
            rawBody = """
                {
                  "success": true,
                  "message": "Payment request submitted. Awaiting admin approval.",
                  "payment": {
                    "id": "pay_srv_001",
                    "user_id": "42",
                    "user_full_name": "Juma Hassan",
                    "user_mobile": "0712345678",
                    "payer_name": "Juma H. Ally",
                    "sender_phone_or_agent": "0621123456",
                    "amount_tsh": 5000,
                    "payment_method": "Halotel",
                    "status": "PENDING",
                    "created_at": "2026-12-30T10:15:00Z",
                    "server_synced": 1
                  }
                }
            """.trimIndent()
        )
        assertEquals("pay_srv_001", submitted?.id)
        assertEquals("42", submitted?.userRemoteId)
        assertEquals("Juma Hassan", submitted?.userFullName)
        assertEquals("0712345678", submitted?.userMobile)
        assertEquals("Juma H. Ally", submitted?.payerName)
        assertEquals("0621123456", submitted?.senderPhoneOrAgent)
        assertEquals(5000L, submitted?.amountTsh)
        assertEquals("Halotel", submitted?.paymentMethod)
        assertEquals(com.example.model.PaymentRequestStatus.PENDING, submitted?.status)
        assertTrue(submitted?.serverSynced == true)

        val list = repo.parsePaymentListResponseBody(
            rawBody = """
                {
                  "payments": [
                    {
                      "id": "pay_srv_002",
                      "userFullName": "Amina Ali",
                      "userMobile": "0755000111",
                      "payerName": "Amina Ali",
                      "senderPhoneOrAgent": "0622000111",
                      "amountTsh": 10000,
                      "status": "APPROVED",
                      "reviewedBy": "Admin",
                      "reviewNote": "Verified Halotel SMS",
                      "createdAt": 1700009000000
                    }
                  ]
                }
            """.trimIndent()
        )
        assertEquals(1, list.size)
        assertEquals("pay_srv_002", list.first().id)
        assertEquals(com.example.model.PaymentRequestStatus.APPROVED, list.first().status)
        assertEquals("Verified Halotel SMS", list.first().reviewNote)
        assertEquals(10_000L, list.first().amountTsh)
    }

    @Test(expected = IllegalStateException::class)
    fun `live payment response parser throws server error when request fails`() {
        val repo = LiveBackendRepository()
        repo.parseSinglePaymentResponseBody(
            rawBody = """{ "error": "You already have 5 pending payment requests. Please wait for admin review." }"""
        )
    }

    @Test
    fun `admin revenue filters compute Day Yesterday Week Month and Custom totals accurately`() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
            return java.util.Calendar.getInstance(tz).apply {
                clear()
                set(year, monthZeroBased, day, hour, minute, 0)
            }.timeInMillis
        }

        val now = utcMillis(2026, java.util.Calendar.DECEMBER, 30, 14, 0)
        val todayApproved1 = com.example.model.PaymentRequest(
            id = "p_today_1", userMobile = "0711000001", userFullName = "Amina",
            amountTsh = 5000L, payerName = "Amina", senderPhoneOrAgent = "0621000001",
            status = com.example.model.PaymentRequestStatus.APPROVED,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 30, 9, 0),
            reviewedAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 30, 10, 0)
        )
        val todayApproved2 = com.example.model.PaymentRequest(
            id = "p_today_2", userMobile = "0711000002", userFullName = "Juma",
            amountTsh = 15000L, payerName = "Juma", senderPhoneOrAgent = "0621000002",
            status = com.example.model.PaymentRequestStatus.APPROVED,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 30, 13, 0)
        )
        val todayPending = com.example.model.PaymentRequest(
            id = "p_today_p", userMobile = "0711000003", userFullName = "Musa",
            amountTsh = 2000L, payerName = "Musa", senderPhoneOrAgent = "0621000003",
            status = com.example.model.PaymentRequestStatus.PENDING,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 30, 11, 0)
        )
        val yesterdayApproved = com.example.model.PaymentRequest(
            id = "p_yest", userMobile = "0711000004", userFullName = "Neema",
            amountTsh = 8000L, payerName = "Neema", senderPhoneOrAgent = "0621000004",
            status = com.example.model.PaymentRequestStatus.APPROVED,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 29, 15, 0)
        )
        val weekApproved = com.example.model.PaymentRequest(
            id = "p_week", userMobile = "0711000005", userFullName = "Baraka",
            amountTsh = 4000L, payerName = "Baraka", senderPhoneOrAgent = "0621000005",
            status = com.example.model.PaymentRequestStatus.APPROVED,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 25, 11, 0)
        )
        val monthRejected = com.example.model.PaymentRequest(
            id = "p_month_rej", userMobile = "0711000006", userFullName = "Salim",
            amountTsh = 3000L, payerName = "Salim", senderPhoneOrAgent = "0621000006",
            status = com.example.model.PaymentRequestStatus.REJECTED,
            createdAtMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 5, 10, 0)
        )
        val all = listOf(todayApproved1, todayApproved2, todayPending, yesterdayApproved, weekApproved, monthRejected)

        val dayRange = com.example.ui.screens.resolveRevenueDateRange(com.example.ui.screens.RevenuePeriod.DAY, now, timeZone = tz)
        val daySummary = com.example.ui.screens.computeRevenueSummary(all, dayRange)
        assertEquals(20_000L, daySummary.approvedRevenueTsh)
        assertEquals(2, daySummary.approvedCount)
        assertEquals(10_000L, daySummary.averageApprovedTsh)
        assertEquals(2_000L, daySummary.pendingValueTsh)
        assertEquals(1, daySummary.pendingCount)
        assertEquals(0, daySummary.rejectedCount)

        val dayBuckets = com.example.ui.screens.buildRevenueBuckets(daySummary.approvedPayments, dayRange, com.example.ui.screens.RevenuePeriod.DAY, tz)
        assertEquals(4, dayBuckets.size)
        assertEquals(5_000L, dayBuckets[1].amountTsh) // 06–11
        assertEquals(15_000L, dayBuckets[2].amountTsh) // 12–17

        val yestRange = com.example.ui.screens.resolveRevenueDateRange(com.example.ui.screens.RevenuePeriod.YESTERDAY, now, timeZone = tz)
        val yestSummary = com.example.ui.screens.computeRevenueSummary(all, yestRange)
        assertEquals(8_000L, yestSummary.approvedRevenueTsh)
        assertEquals(1, yestSummary.approvedCount)

        val weekRange = com.example.ui.screens.resolveRevenueDateRange(com.example.ui.screens.RevenuePeriod.WEEK, now, timeZone = tz)
        val weekSummary = com.example.ui.screens.computeRevenueSummary(all, weekRange)
        assertEquals(32_000L, weekSummary.approvedRevenueTsh)
        assertEquals(4, weekSummary.approvedCount)

        val monthRange = com.example.ui.screens.resolveRevenueDateRange(com.example.ui.screens.RevenuePeriod.MONTH, now, timeZone = tz)
        val monthSummary = com.example.ui.screens.computeRevenueSummary(all, monthRange)
        assertEquals(32_000L, monthSummary.approvedRevenueTsh)
        assertEquals(1, monthSummary.rejectedCount)

        val customRange = com.example.ui.screens.resolveRevenueDateRange(
            period = com.example.ui.screens.RevenuePeriod.CUSTOM,
            nowMillis = now,
            customStartMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 29),
            customEndMillis = utcMillis(2026, java.util.Calendar.DECEMBER, 30),
            timeZone = tz
        )
        val customSummary = com.example.ui.screens.computeRevenueSummary(all, customRange)
        assertEquals(28_000L, customSummary.approvedRevenueTsh)
        assertEquals(3, customSummary.approvedCount)
    }

    @Test
    fun `device free letter tracking persists across account switches and guards clock rollback`() {
        val today = "2026-12-30"
        val yesterday = "2026-12-29"
        val tomorrow = "2026-12-31"

        // Fresh account on a phone that already used today's free letter -> blocked
        assertEquals(today, com.example.model.resolveEffectiveFreeLetterDate("", today))
        assertFalse(com.example.model.hasFreeLetterAvailable("", today, today))

        // Used on another phone today, fresh device -> still blocked
        assertEquals(today, com.example.model.resolveEffectiveFreeLetterDate(today, ""))
        assertFalse(com.example.model.hasFreeLetterAvailable(today, "", today))

        // Next day -> resets cleanly
        assertTrue(com.example.model.hasFreeLetterAvailable("", today, tomorrow))
        assertTrue(com.example.model.hasFreeLetterAvailable(yesterday, yesterday, today))

        // Clock rollback (device recorded later date than reported today) -> still blocked
        assertFalse(com.example.model.hasFreeLetterAvailable("", today, yesterday))

        // UserAccount.hasFreeLetterAvailableToday also blocks clock rollback
        val futureUsedAccount = com.example.model.UserAccount(
            mobileNumber = "0712000000",
            fullName = "New Account",
            balanceTsh = 0L,
            lastFreeLetterDate = today
        )
        assertFalse(futureUsedAccount.hasFreeLetterAvailableToday(yesterday))
        assertFalse(futureUsedAccount.hasFreeLetterAvailableToday(today))
        assertTrue(futureUsedAccount.hasFreeLetterAvailableToday(tomorrow))
    }

    @Test
    fun `education visibility defaults to Hapana for blank and Form 4 or 6 and Ndio for professional education`() {
        // Blank background -> Hapana
        val blank = ProfessionalInfo()
        assertFalse(com.example.model.shouldIncludeEducationByDefault(blank))
        assertFalse(com.example.model.resolveIncludeEducation(JobInfo(), blank))

        // Form 4, Form 6, Darasa la 7 -> Hapana by default
        val form4 = ProfessionalInfo(highestEducation = "Form 4", university = "Azania Secondary")
        val form6 = ProfessionalInfo(highestEducation = "Form 6", university = "Tambaza High School")
        val std7 = ProfessionalInfo(highestEducation = "Darasa la 7")
        assertFalse(com.example.model.shouldIncludeEducationByDefault(form4))
        assertFalse(com.example.model.shouldIncludeEducationByDefault(form6))
        assertFalse(com.example.model.shouldIncludeEducationByDefault(std7))

        // User explicitly chooses Ndio for Form 4 -> respected
        assertTrue(com.example.model.resolveIncludeEducation(JobInfo(includeEducationInLetter = true), form4))

        // Professional / higher education -> Ndio by default
        val degree = ProfessionalInfo(highestEducation = "Bachelor's Degree", university = "UDSM", fieldOfStudy = "Accounting")
        val diploma = ProfessionalInfo(highestEducation = "Ordinary Diploma")
        val cert = ProfessionalInfo(highestEducation = "Professional Certificate")
        assertTrue(com.example.model.shouldIncludeEducationByDefault(degree))
        assertTrue(com.example.model.shouldIncludeEducationByDefault(diploma))
        assertTrue(com.example.model.shouldIncludeEducationByDefault(cert))

        // User explicitly chooses Hapana for degree -> respected and omitted from fallback body
        val omitJob = JobInfo(jobTitle = "Accountant", companyName = "CRDB Bank", includeEducationInLetter = false)
        assertFalse(com.example.model.resolveIncludeEducation(omitJob, degree))
        val enBody = LetterParser.buildFallbackBody(PersonalInfo(), degree, omitJob, TargetLanguage.ENGLISH)
        assertFalse(enBody.contains("UDSM"))
        assertFalse(enBody.contains("Accounting"))
        val swBody = LetterParser.buildFallbackBody(PersonalInfo(), degree, omitJob, TargetLanguage.SWAHILI)
        assertFalse(swBody.contains("UDSM"))
        assertFalse(swBody.contains("Accounting"))
    }

    @Test
    fun `image ocr extractor orders blocks naturally cleans hyphens and normalizes bullets`() {
        val blocks = listOf(
            com.example.data.ocr.OcrBlockData(
                text = "Requirements:\n▪  Strong   account-\ning skills\n\n\n•  Team player",
                left = 20, top = 120, right = 500, bottom = 220
            ),
            com.example.data.ocr.OcrBlockData(
                text = "VACANCY",
                left = 20, top = 20, right = 200, bottom = 52
            ),
            com.example.data.ocr.OcrBlockData(
                text = "DAR ES SALAAM",
                left = 260, top = 22, right = 480, bottom = 52
            )
        )

        val ordered = com.example.data.ocr.JobImageTextExtractor.normalizeAndOrderOcrBlocks(blocks)
        assertEquals(
            "VACANCY\nDAR ES SALAAM\n\nRequirements:\n• Strong accounting skills\n\n• Team player",
            ordered
        )

        assertEquals("", com.example.data.ocr.JobImageTextExtractor.cleanupExtractedText("   \n\t\n  "))
    }

    @Test
    fun `po box digits helper strips non digits and auto prefixes English and Swahili addresses`() {
        assertEquals("3535", com.example.model.extractPoBoxDigits("P.O. Box: 3535"))
        assertEquals("3535", com.example.model.extractPoBoxDigits("S.L.P 3535"))
        assertEquals("1414", com.example.model.extractPoBoxDigits("abc 14-14!"))
        assertEquals("", com.example.model.extractPoBoxDigits("P.O. Box"))

        assertEquals("P.O. Box: 3535", com.example.model.formatPoBoxWithPrefix("3535", isSwahili = false))
        assertEquals("S.L.P: 3535", com.example.model.formatPoBoxWithPrefix("3535", isSwahili = true))
        assertEquals("", com.example.model.formatPoBoxWithPrefix("", isSwahili = true))

        assertEquals(
            "P.O. Box: 3535, Dodoma",
            com.example.ui.components.combinePoBoxDigitsAddress("3535", "Dodoma", isSwahili = false)
        )
        assertEquals(
            "S.L.P: 3535, Dodoma",
            com.example.ui.components.combinePoBoxDigitsAddress("3535", "Dodoma", isSwahili = true)
        )

        // Swahili conversion preserves automatic colon format
        assertEquals(
            "S.L.P: 3535, Dodoma",
            com.example.model.formatPoBoxForLanguage("P.O. Box: 3535, Dodoma", TargetLanguage.SWAHILI)
        )

        // LetterParser recognizes S.L.P: when splitting applicant location & box lines
        assertEquals(
            listOf("S.L.P: 3535", "Dodoma"),
            LetterParser.formatCandidateAddressLines("Mikocheni, S.L.P: 3535, Dodoma")
        )
        assertEquals(
            listOf("CRDB Bank", "S.L.P: 3535", "Dar es Salaam"),
            LetterParser.formatEmployerLines("S.L.P: 3535\nDar es Salaam", fallbackCompanyName = "CRDB Bank")
        )
    }

    @Test
    fun `experience duration supports weeks 1 to 3 months 1 to 8 years 1 to 20 and formats bodies accurately`() {
        assertEquals(listOf(1, 2, 3), com.example.model.ExperienceDurationUnit.WEEKS.allowedValues)
        assertEquals((1..11).toList(), com.example.model.ExperienceDurationUnit.MONTHS.allowedValues)
        assertEquals((1..20).toList(), com.example.model.ExperienceDurationUnit.YEARS.allowedValues)

        assertEquals(3, com.example.model.ExperienceDurationUnit.WEEKS.clamp(10))
        assertEquals(11, com.example.model.ExperienceDurationUnit.MONTHS.clamp(12))
        assertEquals(1, com.example.model.ExperienceDurationUnit.YEARS.clamp(0))

        assertEquals("2 months", com.example.model.formatExperienceDuration(2, com.example.model.ExperienceDurationUnit.MONTHS, false))
        assertEquals("miezi 2", com.example.model.formatExperienceDuration(2, com.example.model.ExperienceDurationUnit.MONTHS, true))
        assertEquals("2 months of experience", com.example.model.formatExperienceDurationSentence(2, com.example.model.ExperienceDurationUnit.MONTHS, false))
        assertEquals("Miezi 2 ya uzoefu", com.example.model.formatExperienceDurationSentence(2, com.example.model.ExperienceDurationUnit.MONTHS, true))
        assertEquals("1 week", com.example.model.formatExperienceDuration(1, com.example.model.ExperienceDurationUnit.WEEKS, false))
        assertEquals("wiki 3", com.example.model.formatExperienceDuration(3, com.example.model.ExperienceDurationUnit.WEEKS, true))

        val monthsJob = JobInfo(
            jobTitle = "Cashier",
            companyName = "CRDB Bank",
            experienceType = com.example.model.ExperienceMatchType.YES,
            experienceYears = 2,
            experienceUnit = com.example.model.ExperienceDurationUnit.MONTHS,
            previousCompany = "NMB Bank"
        )
        val enBody = LetterParser.buildFallbackBody(PersonalInfo(), ProfessionalInfo(), monthsJob, TargetLanguage.ENGLISH)
        assertTrue(enBody.contains("2 months"))
        assertFalse(enBody.contains("2 year"))

        val swBody = LetterParser.buildFallbackBody(PersonalInfo(), ProfessionalInfo(), monthsJob, TargetLanguage.SWAHILI)
        assertTrue(swBody.contains("miezi 2"))
        assertFalse(swBody.contains("miaka 2"))
    }

    @Test
    fun `job draft store helpers detect meaningful content and round trip enums and flags`() {
        assertFalse(com.example.data.local.JobDraftStore.hasMeaningfulJobContent(JobInfo()))
        assertTrue(com.example.data.local.JobDraftStore.hasMeaningfulJobContent(JobInfo(jobTitle = "Accountant")))
        assertTrue(com.example.data.local.JobDraftStore.hasMeaningfulJobContent(JobInfo(companyName = "NMB Bank")))
        assertTrue(com.example.data.local.JobDraftStore.hasMeaningfulJobContent(JobInfo(jobDescription = "Vacancy details")))
        assertTrue(com.example.data.local.JobDraftStore.hasMeaningfulJobContent(JobInfo(includeEducationInLetter = true)))

        assertEquals("true", com.example.data.local.JobDraftStore.encodeNullableBoolean(true))
        assertEquals("false", com.example.data.local.JobDraftStore.encodeNullableBoolean(false))
        assertEquals("", com.example.data.local.JobDraftStore.encodeNullableBoolean(null))
        assertEquals(true, com.example.data.local.JobDraftStore.decodeNullableBoolean("true"))
        assertEquals(false, com.example.data.local.JobDraftStore.decodeNullableBoolean("false"))
        assertEquals(null, com.example.data.local.JobDraftStore.decodeNullableBoolean(""))

        assertEquals(
            com.example.model.ExperienceMatchType.RELATED,
            com.example.data.local.JobDraftStore.parseExperienceMatchType("RELATED")
        )
        assertEquals(
            com.example.model.ExperienceMatchType.NO,
            com.example.data.local.JobDraftStore.parseExperienceMatchType("invalid")
        )
        assertEquals(
            com.example.model.ExperienceDurationUnit.MONTHS,
            com.example.data.local.JobDraftStore.parseExperienceDurationUnit("MONTHS")
        )
        assertEquals(
            TargetLanguage.SWAHILI,
            com.example.data.local.JobDraftStore.parseTargetLanguage("SWAHILI")
        )
    }

    @Test
    fun `pdf merge helpers enforce Barua Vyeti CV default order upsert reorder and naming`() {
        val letter = com.example.model.MergeDocumentItem(
            id = "l1",
            role = com.example.model.MergeDocumentRole.LETTER,
            uriString = "content://letter1",
            displayName = "Barua_Accountant.pdf",
            mimeType = "application/pdf",
            pageCount = 1,
            sizeBytes = 120_000L,
            isPdf = true
        )
        val newLetter = letter.copy(id = "l2", displayName = "Barua_Mhasibu.pdf")
        val cert1 = com.example.model.MergeDocumentItem(
            id = "c1",
            role = com.example.model.MergeDocumentRole.CERTIFICATE,
            uriString = "content://cert1",
            displayName = "Degree.pdf",
            mimeType = "application/pdf",
            pageCount = 1,
            sizeBytes = 2_600_000L,
            isPdf = true
        )
        val cert2 = cert1.copy(id = "c2", displayName = "NIDA.jpg", mimeType = "image/jpeg", isPdf = false)
        val cv = com.example.model.MergeDocumentItem(
            id = "v1",
            role = com.example.model.MergeDocumentRole.CV,
            uriString = "content://cv1",
            displayName = "My_CV.pdf",
            mimeType = "application/pdf",
            pageCount = 2,
            sizeBytes = 500L,
            isPdf = true
        )

        val sorted = com.example.model.sortMergeDocumentsByDefaultOrder(listOf(cv, cert1, letter, cert2))
        assertEquals(listOf("l1", "c1", "c2", "v1"), sorted.map { it.id })

        // Replacing LETTER keeps certificates & CV and preserves Barua -> Vyeti -> CV
        val replacedLetter = com.example.model.upsertMergeDocuments(
            existing = sorted,
            newItems = listOf(newLetter),
            role = com.example.model.MergeDocumentRole.LETTER
        )
        assertEquals(listOf("l2", "c1", "c2", "v1"), replacedLetter.map { it.id })

        // Appending CERTIFICATE preserves existing certificates and keeps CV last
        val cert3 = cert1.copy(id = "c3", displayName = "Transcript.pdf")
        val addedCert = com.example.model.upsertMergeDocuments(
            existing = replacedLetter,
            newItems = listOf(cert3),
            role = com.example.model.MergeDocumentRole.CERTIFICATE
        )
        assertEquals(listOf("l2", "c1", "c2", "c3", "v1"), addedCert.map { it.id })

        // Replacing CV replaces only the CV slot
        val cv2 = cv.copy(id = "v2", displayName = "Updated_CV.pdf")
        val replacedCv = com.example.model.upsertMergeDocuments(
            existing = addedCert,
            newItems = listOf(cv2),
            role = com.example.model.MergeDocumentRole.CV
        )
        assertEquals(listOf("l2", "c1", "c2", "c3", "v2"), replacedCv.map { it.id })

        // Reorder safely moves items without mutating source
        val reordered = com.example.model.reorderMergeItem(sorted, fromIndex = 3, toIndex = 1)
        assertEquals(listOf("l1", "v1", "c1", "c2"), reordered.map { it.id })
        assertEquals(listOf("l1", "c1", "c2", "v1"), sorted.map { it.id })
        // Out-of-bounds is a no-op
        assertEquals(sorted, com.example.model.reorderMergeItem(sorted, fromIndex = -1, toIndex = 2))
        assertEquals(sorted, com.example.model.reorderMergeItem(sorted, fromIndex = 0, toIndex = 10))

        // File size formatting
        assertEquals("", com.example.model.formatMergeFileSize(0L))
        assertEquals("1 KB", com.example.model.formatMergeFileSize(500L))
        assertEquals("117 KB", com.example.model.formatMergeFileSize(120_000L))
        assertEquals("2.5 MB", com.example.model.formatMergeFileSize(2_600_000L))

        // Merged filename sanitization
        val mergedName = com.example.model.buildMergedDocumentFilename("Barua Accountant! 2026.pdf")
        assertTrue(mergedName.startsWith("Barua_Accountant_2026_Merged_"))
        assertTrue(mergedName.endsWith(".pdf"))
        assertTrue(com.example.model.buildMergedDocumentFilename("").startsWith("Barua_Vyeti_CV_Merged_"))
    }
}
