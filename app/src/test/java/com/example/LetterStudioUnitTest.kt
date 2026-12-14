package com.example

import com.example.data.ai.LetterParser
import com.example.data.remote.JOBSREPORT_BASE_URL
import com.example.model.RegionalStandard
import com.example.model.TargetCountry
import org.junit.Assert.assertEquals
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
}
