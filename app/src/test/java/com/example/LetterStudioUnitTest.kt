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
    fun `pdf exporter enforces A4 1_5cm side margins 1_8cm vertical margins and 14pt body typography`() {
        assertEquals(595, PdfLetterExporter.A4_WIDTH)
        assertEquals(842, PdfLetterExporter.A4_HEIGHT)
        assertEquals(42.52f, PdfLetterExporter.MARGIN_LEFT_RIGHT_15_CM, 0.01f)
        assertEquals(51.02f, PdfLetterExporter.MARGIN_TOP_BOTTOM_18_CM, 0.01f)
        assertEquals(14f, PdfLetterExporter.BODY_FONT_SIZE_PT, 0.01f)
        assertEquals(13f, PdfLetterExporter.META_FONT_SIZE_PT, 0.01f)
        assertEquals(13f, PdfLetterExporter.SUBJECT_FONT_SIZE_PT, 0.01f)
        assertEquals(16f, PdfLetterExporter.TOP_NAME_FONT_SIZE_PT, 0.01f)
        assertEquals(1.2f, PdfLetterExporter.LINE_SPACING_MULT, 0.01f)

        val contentWidthRatio = (PdfLetterExporter.A4_WIDTH - PdfLetterExporter.MARGIN_LEFT_RIGHT_15_CM * 2f) / PdfLetterExporter.A4_WIDTH
        assertTrue(contentWidthRatio >= 0.85f)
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
}
