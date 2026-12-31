package com.example.data.ai

import com.example.model.EditableLetterFields
import com.example.model.ExperienceMatchType
import com.example.model.JobInfo
import com.example.model.ParsedLetter
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.TargetLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object LetterParser {
    private val commentRegex = Regex("<!--[\\s\\S]*?-->")
    private val boldAsteriskRegex = Regex("\\*\\*+")
    private val boldUnderscoreRegex = Regex("__+")
    private val singleAsteriskRegex = Regex("\\*+")
    private val htmlTagRegex = Regex("</?[a-zA-Z0-9\\s=\"'-]*>")
    private val subjectRegex = Regex("^(REF:|RE:|SUBJECT:|YAH:|YAHUSU:|KUT:|SOMO:|MAOMBI YA)", RegexOption.IGNORE_CASE)
    private val poBoxSplitRegex = Regex("((?:P\\.?\\s*O?\\.?\\s*Box|S\\.?\\s*L\\.?\\s*P):?\\s*\\d+)\\s+([A-Z])", RegexOption.IGNORE_CASE)
    private val poBoxLineRegex = Regex("\\b(?:P\\.?\\s*O?\\.?\\s*Box|S\\.?\\s*L\\.?\\s*P)\\b", RegexOption.IGNORE_CASE)
    private val locationPrefixRegex = Regex("^(location|street|ward|area|suburb|mtaa)\\s*:\\s*", RegexOption.IGNORE_CASE)
    private val recipientTitleRegex = Regex(
        "^(to\\s*:?|attn\\s*:?|the\\s+)?(human\\s+resources|hr|hiring|recruitment|talent\\s+acquisition|managing|general)\\s*(manager|director|officer|lead|team|department|head)?[.,:]*$",
        RegexOption.IGNORE_CASE
    )
    private val dateRegex = Regex(
        "\\b\\d{1,2}(st|nd|rd|th)?\\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{4}\\b",
        RegexOption.IGNORE_CASE
    )
    private val salutationPrefixes = listOf(
        "DEAR", "NDUGU", "TO WHOM", "HI ", "HELLO", "MHE.", "MKURUGENZI", "MENEJA", "SALAAM"
    )
    private val closingKeywords = listOf(
        "SINCERELY", "FAITHFULLY", "KIND REGARDS", "BEST REGARDS", "WAKO", "ASANTE", "WAKO KATIKA", "WAKO MWAMINIFU"
    )

    private val sectionMarkerRegex = Regex("<!--\\s*SECTION_([A-Z_]+)\\s*-->", RegexOption.IGNORE_CASE)
    private val placeholderBodyRegex = Regex("\\[(?:WRITE BODY HERE|ANDIKA MWILI WA BARUA HAPA)\\]", RegexOption.IGNORE_CASE)

    private val sectionTags = listOf(
        "applicant" to "<!-- SECTION_APPLICANT -->",
        "date" to "<!-- SECTION_DATE -->",
        "employer" to "<!-- SECTION_EMPLOYER -->",
        "subject" to "<!-- SECTION_SUBJECT -->",
        "salutation" to "<!-- SECTION_SALUTATION -->",
        "body" to "<!-- SECTION_BODY -->",
        "closing" to "<!-- SECTION_CLOSING -->",
        "signature" to "<!-- SECTION_SIGNATURE -->"
    )

    fun stripComments(input: String): String {
        if (input.isBlank()) return ""
        return commentRegex.replace(input, "").trim()
    }

    fun stripMarkdownAndHtml(input: String): String {
        if (input.isBlank()) return ""
        var cleaned = commentRegex.replace(input, "")
        cleaned = boldAsteriskRegex.replace(cleaned, "")
        cleaned = boldUnderscoreRegex.replace(cleaned, "")
        cleaned = singleAsteriskRegex.replace(cleaned, "")
        cleaned = htmlTagRegex.replace(cleaned, "")
        return cleaned.trim()
    }

    fun isSubjectLine(line: String): Boolean {
        val clean = stripMarkdownAndHtml(line).trim()
        return clean.length <= 140 && subjectRegex.containsMatchIn(clean)
    }

    fun formatAddressLines(address: String): List<String> {
        if (address.isBlank()) return emptyList()
        val normalized = poBoxSplitRegex.replace(address.trim(), "$1\n$2")
        val lines = normalized.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size > 1) return lines
        return normalized.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun formatCandidateAddressLines(address: String): List<String> {
        val lines = formatAddressLines(address)
            .map { locationPrefixRegex.replace(it, "").trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val boxIndex = lines.indexOfFirst { poBoxLineRegex.containsMatchIn(it) }
        return if (boxIndex > 0) lines.subList(boxIndex, lines.size) else lines
    }

    fun formatSubjectHeading(rawSubject: String, jobTitle: String = ""): String {
        val clean = stripMarkdownAndHtml(rawSubject).trim()
        if (clean.isBlank()) {
            val cleanRole = jobTitle.trim()
            return if (cleanRole.isNotEmpty()) {
                "REF: APPLICATION FOR THE POSITION OF ${cleanRole.uppercase()}"
            } else {
                ""
            }
        }

        val upper = clean.uppercase()
        if (upper.startsWith("YAH:") || upper.startsWith("YAHUSU:") || upper.startsWith("KUT:") || upper.startsWith("SOMO:")) {
            return upper
        }

        val prefixMatch = Regex("^(REF:|RE:|SUBJECT:)\\s*(.*)$", RegexOption.IGNORE_CASE).find(clean)
        val bodyPart = (prefixMatch?.groupValues?.getOrNull(2) ?: clean).trim()
        val bodyUpper = bodyPart.uppercase()

        if (bodyUpper.contains("POSITION") || bodyUpper.contains("POST OF") || bodyUpper.contains("ROLE OF")) {
            return "REF: $bodyUpper"
        }

        val appForMatch = Regex("^APPLICATION FOR(?:\\s+THE)?\\s+(.+)$", RegexOption.IGNORE_CASE).find(bodyPart)
        if (appForMatch != null) {
            val role = appForMatch.groupValues[1].trim()
            if (role.isNotEmpty()) {
                return "REF: APPLICATION FOR THE POSITION OF ${role.uppercase()}"
            }
        }

        return if (prefixMatch != null) {
            "REF: $bodyUpper"
        } else if (jobTitle.isNotBlank()) {
            "REF: APPLICATION FOR THE POSITION OF ${jobTitle.trim().uppercase()}"
        } else {
            "REF: $bodyUpper"
        }
    }

    fun sanitizeNoExperienceClaims(body: String): String {
        if (body.isBlank()) return body
        val experiencePatterns = listOf(
            Regex("\\b\\d+\\+?\\s+years?\\s+(?:of\\s+)?(?:relevant\\s+|professional\\s+|practical\\s+|work\\s+)?experience\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:no|zero|without|lack(?:ing)?|little|limited)\\s+(?:prior\\s+|previous\\s+|formal\\s+|direct\\s+|practical\\s+|work\\s+|professional\\s+)?experience\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:my|with|through|having|bring(?:ing)?|possess(?:ing)?)\\s+(?:extensive|proven|solid|rich|vast|valuable|prior|previous|formal|hands-on|years\\s+of)\\s+(?:work\\s+|professional\\s+|practical\\s+)?experience\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:in\\s+my\\s+previous\\s+role|previously\\s+worked|prior\\s+employment|track\\s+record\\s+in|work\\s+experience)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:kupitia\\s+uzoefu|uzoefu\\s+wangu|sina\\s+uzoefu|bila\\s+uzoefu|miaka\\s+\\d+\\s+ya\\s+uzoefu)\\b", RegexOption.IGNORE_CASE)
        )

        val paragraphs = body.split(Regex("\n\\s*\n"))
        val cleanedParagraphs = paragraphs.mapNotNull { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val sentences = trimmed.split(Regex("(?<=[.!?])\\s+"))
            val kept = sentences.filterNot { sentence ->
                experiencePatterns.any { it.containsMatchIn(sentence) }
            }
            val joined = kept.joinToString(" ").trim()
            joined.takeIf { it.isNotEmpty() }
        }

        return if (cleanedParagraphs.isNotEmpty()) {
            cleanedParagraphs.joinToString("\n\n")
        } else {
            body
        }
    }

    fun resolveSalutation(
        rawSalutation: String,
        regionalStandard: RegionalStandard,
        companyName: String = "",
        jobTitle: String = "",
        subject: String = "",
        closing: String = "",
        body: String = ""
    ): String {
        val clean = stripMarkdownAndHtml(rawSalutation)
        val isSwahili = subject.trim().startsWith("YAH", ignoreCase = true) ||
            closing.contains("Wako", ignoreCase = true) ||
            body.trim().startsWith("Tafadhali rejea", ignoreCase = true)

        if (isSwahili) {
            return clean
        }

        val isGenericDefault = clean.equals("Dear Hiring Manager,", ignoreCase = true) ||
            clean.equals("Dear Hiring Manager", ignoreCase = true)

        if (clean.isNotBlank() && !isGenericDefault) {
            return clean
        }

        val candidates = when (regionalStandard) {
            RegionalStandard.EAST_AFRICAN_FORMAL -> listOf(
                "Dear Sir/Madam,",
                "Dear Human Resources Manager,",
                "Dear Sir/Madam,",
                "Dear Recruitment Manager,"
            )
            RegionalStandard.UK_PROFESSIONAL -> listOf(
                "Dear Sir/Madam,",
                "Dear Recruitment Manager,",
                "Dear Human Resources Manager,",
                "Dear Hiring Team,"
            )
            RegionalStandard.GULF_PROFESSIONAL -> listOf(
                "Dear Sir/Madam,",
                "Dear Talent Acquisition Team,",
                "Dear Human Resources Director,",
                "Dear Recruitment Manager,"
            )
            RegionalStandard.NORTH_AMERICAN_ATS,
            RegionalStandard.EUROPEAN_CORPORATE -> listOf(
                "Dear Sir/Madam,",
                "Dear Recruitment Team,",
                "Dear Human Resources Team,",
                "Dear Hiring Team,"
            )
        }

        val seed = "${companyName.trim().lowercase()}|${jobTitle.trim().lowercase()}"
        if (seed == "|") return candidates.first()
        val index = abs(seed.hashCode()) % candidates.size
        return candidates[index]
    }

    fun formatEmployerLines(
        employer: String,
        fallbackCompanyName: String = "",
        fallbackCompanyAddress: String = ""
    ): List<String> {
        val cleanEmployer = stripMarkdownAndHtml(employer)
        val rawLines = if (cleanEmployer.isNotBlank()) {
            val normalized = poBoxSplitRegex.replace(cleanEmployer, "$1\n$2")
            val splitLines = normalized.lines().map { it.trim().trimEnd(',') }.filter { it.isNotEmpty() }
            if (splitLines.size > 1) {
                splitLines
            } else {
                normalized.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }
        } else {
            formatAddressLines(fallbackCompanyAddress)
        }

        val filtered = rawLines
            .filterNot { recipientTitleRegex.matches(it) }
            .toMutableList()

        val companyName = fallbackCompanyName.trim()
        if (companyName.isNotEmpty()) {
            val matchIndex = filtered.indexOfFirst { line ->
                line.equals(companyName, ignoreCase = true) ||
                    line.contains(companyName, ignoreCase = true) ||
                    (line.length >= 4 && companyName.contains(line, ignoreCase = true))
            }
            if (matchIndex != -1) {
                if (companyName.length > filtered[matchIndex].length) {
                    filtered[matchIndex] = companyName
                }
            } else if (
                filtered.isEmpty() ||
                poBoxLineRegex.containsMatchIn(filtered.first()) ||
                filtered.size == 1
            ) {
                filtered.add(0, companyName)
            }
        }

        return if (filtered.isNotEmpty()) filtered else rawLines
    }

    fun isBodyMissingOrPlaceholder(rawLetter: String): Boolean {
        if (rawLetter.isBlank()) return true
        val parsed = parse(rawLetter)
        val bodyText = stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetter).trim()
        if (bodyText.isBlank()) return true
        if (placeholderBodyRegex.containsMatchIn(bodyText)) return true
        return countWords(bodyText) < 10
    }

    fun buildFallbackBody(
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        jobInfo: JobInfo,
        targetLanguage: TargetLanguage
    ): String {
        val role = jobInfo.jobTitle.trim().ifBlank { "the advertised position" }
        val company = jobInfo.companyName.trim().ifBlank { "your organization" }
        val includeEducation = com.example.model.resolveIncludeEducation(jobInfo, professionalInfo)
        val education = if (includeEducation) {
            listOf(
                professionalInfo.fieldOfStudy.trim().ifBlank { professionalInfo.highestEducation.trim() },
                professionalInfo.university.trim().takeIf { it.isNotBlank() }?.let { "from $it" }.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" ")
        } else {
            ""
        }
        val skills = professionalInfo.keySkills.trim()

        if (targetLanguage == TargetLanguage.SWAHILI) {
            val eduClause = when {
                !includeEducation -> ""
                education.isNotBlank() -> "Nina elimu ya $education."
                else -> "Nina sifa zinazokidhi mahitaji ya nafasi hii."
            }
            val swDuration = com.example.model.formatExperienceDuration(
                amount = jobInfo.experienceYears,
                unit = jobInfo.experienceUnit,
                isSwahili = true
            )
            val expClause = when (jobInfo.experienceType) {
                ExperienceMatchType.YES ->
                    "Kupitia uzoefu wangu wa $swDuration katika nafasi ya $role ndani ya ${jobInfo.previousCompany.ifBlank { "taasisi ya awali" }}, nimejenga uwezo imara wa utendaji."
                ExperienceMatchType.RELATED ->
                    "Kupitia uzoefu wangu wa $swDuration kama ${jobInfo.relatedPosition.ifBlank { "mtumishi" }} katika ${jobInfo.previousCompany.ifBlank { "taasisi ya awali" }}, nimepata ujuzi unaoendana moja kwa moja na majukumu haya."
                ExperienceMatchType.NO ->
                    "Niko tayari kujifunza kwa haraka na kutumia uwezo wangu kuchangia mafanikio ya taasisi yenu."
            }
            val skillsClause = if (skills.isNotBlank()) "Ujuzi wangu unajumuisha $skills." else ""
            val middlePara = listOf(eduClause, skillsClause, expClause).filter { it.isNotBlank() }.joinToString(" ")
            return listOf(
                "Tafadhali rejea somo tajwa la barua hapo juu. Ninayo furaha kuwasilisha maombi yangu ya nafasi ya $role katika $company.",
                middlePara,
                "Nitaweza kuchangia kwa uadilifu na bidii katika kufikia malengo ya $company, na nimeambatanisha CV yangu kwa uthibitisho. Ninatarajia kupata fursa ya usaili."
            ).joinToString("\n\n")
        }

        val eduSentence = when {
            !includeEducation -> ""
            education.isNotBlank() -> "I hold $education, equipping me with strong foundations for this role."
            else -> "My background and training align closely with the duties of this position."
        }
        val enDuration = com.example.model.formatExperienceDuration(
            amount = jobInfo.experienceYears,
            unit = jobInfo.experienceUnit,
            isSwahili = false
        )
        val expSentence = when (jobInfo.experienceType) {
            ExperienceMatchType.YES ->
                "With $enDuration of hands-on experience as a $role at ${jobInfo.previousCompany.ifBlank { "my previous organization" }}, I have developed dependable execution and strong teamwork."
            ExperienceMatchType.RELATED ->
                "Through $enDuration of related experience as a ${jobInfo.relatedPosition.ifBlank { "specialist" }} at ${jobInfo.previousCompany.ifBlank { "my previous organization" }}, I have built transferable skills well suited to $company."
            ExperienceMatchType.NO ->
                "I bring strong dedication, integrity, and readiness to contribute effectively within $company."
        }
        val skillsSentence = if (skills.isNotBlank()) " Key competencies I bring include $skills." else ""
        val openingPara = listOf("I am writing to apply for the position of $role at $company.", eduSentence)
            .filter { it.isNotBlank() }.joinToString(" ")
        return listOf(
            openingPara,
            "$expSentence$skillsSentence I am committed to maintaining high standards, supporting team objectives, and delivering accurate work.",
            "I have attached my curriculum vitae for your review. Thank you for considering my application, and I welcome the opportunity to discuss how I can contribute to $company."
        ).joinToString("\n\n")
    }

    fun ensureCompleteSections(
        rawLetter: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        jobInfo: JobInfo,
        regionalStandard: RegionalStandard,
        targetLanguage: TargetLanguage
    ): String {
        val parsed = parse(rawLetter)
        val isSwahili = targetLanguage == TargetLanguage.SWAHILI ||
            parsed.subject.trim().startsWith("YAH", ignoreCase = true) ||
            parsed.closing.contains("Wako", ignoreCase = true)

        val applicant = parsed.applicant.ifBlank {
            buildList {
                if (personalInfo.fullName.isNotBlank()) add(personalInfo.fullName.trim())
                addAll(formatCandidateAddressLines(personalInfo.address))
            }.joinToString("\n")
        }
        val date = fallbackFormattedDate(parsed.date)
        val employer = parsed.employer.ifBlank {
            formatEmployerLines("", jobInfo.companyName, jobInfo.companyAddress).joinToString("\n")
        }
        val subject = if (parsed.subject.isNotBlank()) {
            formatSubjectHeading(parsed.subject, jobInfo.jobTitle)
        } else if (isSwahili) {
            "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().ifBlank { "KAZI" }.uppercase()}"
        } else {
            formatSubjectHeading("", jobInfo.jobTitle)
        }
        val cleanedRawBody = placeholderBodyRegex.replace(stripMarkdownAndHtml(parsed.body), "").trim()
        val body = if (cleanedRawBody.isBlank() || countWords(cleanedRawBody) < 10) {
            buildFallbackBody(personalInfo, professionalInfo, jobInfo, targetLanguage)
        } else {
            cleanedRawBody
        }
        val closing = parsed.closing.ifBlank {
            if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
        }
        val salutation = if (isSwahili) {
            parsed.salutation
        } else {
            resolveSalutation(
                rawSalutation = parsed.salutation,
                regionalStandard = regionalStandard,
                companyName = jobInfo.companyName,
                jobTitle = jobInfo.jobTitle,
                subject = subject,
                closing = closing,
                body = body
            )
        }
        val signature = parsed.signature.ifBlank { personalInfo.fullName.trim() }

        return buildMarkedLetter(
            ParsedLetter(
                applicant = applicant,
                date = date,
                employer = employer,
                subject = subject,
                salutation = salutation,
                body = body,
                closing = closing,
                signature = signature,
                isParsed = true
            )
        )
    }

    fun parse(text: String): ParsedLetter {
        if (text.isBlank()) return ParsedLetter(body = text, isParsed = false)

        val matches = sectionMarkerRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            return parseUncommented(text)
        }

        val extracted = mutableMapOf<String, String>()
        for (idx in matches.indices) {
            val match = matches[idx]
            val key = match.groupValues[1].lowercase()
            val contentStart = match.range.last + 1
            val contentEnd = if (idx + 1 < matches.size) matches[idx + 1].range.first else text.length
            if (contentStart <= contentEnd) {
                extracted[key] = text.substring(contentStart, contentEnd).trim()
            }
        }

        val rawBody = extracted["body"].orEmpty()
        val cleanedBody = placeholderBodyRegex.replace(rawBody, "").trim()
        val fallbackUncommented = if (cleanedBody.isBlank() && !extracted.containsKey("body")) {
            parseUncommented(stripComments(text))
        } else {
            null
        }

        return ParsedLetter(
            applicant = extracted["applicant"].orEmpty(),
            date = extracted["date"].orEmpty().ifBlank { fallbackUncommented?.date.orEmpty() },
            employer = extracted["employer"].orEmpty().ifBlank { fallbackUncommented?.employer.orEmpty() },
            subject = extracted["subject"].orEmpty().ifBlank { fallbackUncommented?.subject.orEmpty() },
            salutation = extracted["salutation"].orEmpty().ifBlank { fallbackUncommented?.salutation.orEmpty() },
            body = cleanedBody.ifBlank { fallbackUncommented?.body.orEmpty() },
            closing = extracted["closing"].orEmpty().ifBlank { fallbackUncommented?.closing.orEmpty() },
            signature = extracted["signature"].orEmpty().ifBlank { fallbackUncommented?.signature.orEmpty() },
            isParsed = true
        )
    }

    private fun parseUncommented(text: String): ParsedLetter {
        val lines = text.lines().map { it.trim() }
        var subjectIdx = -1
        var subject = ""

        for (i in 0 until minOf(lines.size, 22)) {
            val clean = lines[i].replace(Regex("[*_\\[\\]]"), "").trim()
            if (subjectRegex.containsMatchIn(clean)) {
                subjectIdx = i
                subject = lines[i]
                break
            }
        }

        var salutationIdx = -1
        var salutation = ""
        for (i in 0 until minOf(lines.size, 24)) {
            val clean = lines[i].replace(Regex("[*_\\[\\]]"), "").trim()
            val upper = clean.uppercase()
            if (salutationPrefixes.any { upper.startsWith(it) }) {
                salutationIdx = i
                salutation = lines[i]
                break
            }
        }

        var closingIdx = -1
        var closing = ""
        val closingSearchStart = maxOf(0, lines.size - 10)
        for (i in (lines.size - 1) downTo closingSearchStart) {
            val clean = lines[i].replace(Regex("[*_\\[\\]]"), "").trim()
            val upper = clean.uppercase()
            if (closingKeywords.any { upper.contains(it) } || (lines[i].endsWith(",") && i > lines.size - 6)) {
                closingIdx = i
                closing = lines[i]
                break
            }
        }

        val dateLineIdx = lines.take(12).indexOfFirst { dateRegex.containsMatchIn(it) }
        val dateMatch = if (dateLineIdx != -1) {
            dateRegex.find(lines[dateLineIdx])?.value.orEmpty()
        } else {
            lines.take(8).firstOrNull { it.contains(Regex("\\d{4}")) }.orEmpty()
        }

        val employerEnd = when {
            subjectIdx != -1 && salutationIdx != -1 -> minOf(subjectIdx, salutationIdx)
            subjectIdx != -1 -> subjectIdx
            salutationIdx != -1 -> salutationIdx
            else -> -1
        }
        val employer = if (employerEnd > 0) {
            val start = if (dateLineIdx in 0 until employerEnd) dateLineIdx + 1 else maxOf(0, employerEnd - 5)
            lines.subList(start, employerEnd)
                .filter { it.isNotEmpty() && !dateRegex.matches(it) }
                .joinToString("\n")
        } else ""

        val bodyStart = maxOf(subjectIdx, salutationIdx) + 1
        val bodyEnd = if (closingIdx != -1) closingIdx else maxOf(bodyStart, lines.size - 2)
        val body = if (bodyStart < bodyEnd && bodyStart < lines.size) {
            lines.subList(bodyStart, minOf(bodyEnd, lines.size)).joinToString("\n").trim()
        } else {
            text
        }

        val signature = if (closingIdx != -1 && closingIdx + 1 < lines.size) {
            lines.subList(closingIdx + 1, lines.size).joinToString("\n").trim()
        } else ""

        return ParsedLetter(
            date = dateMatch,
            employer = employer,
            subject = subject,
            salutation = salutation,
            body = body,
            closing = closing,
            signature = signature,
            isParsed = subject.isNotEmpty() || salutation.isNotEmpty() || closing.isNotEmpty()
        )
    }

    fun fallbackFormattedDate(date: String): String {
        val clean = stripMarkdownAndHtml(date).trim()
        if (clean.isNotBlank()) return clean
        return SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date())
    }

    fun buildMarkedLetter(parsed: ParsedLetter): String {
        return buildString {
            if (parsed.applicant.isNotBlank()) {
                appendLine("<!-- SECTION_APPLICANT -->")
                appendLine(parsed.applicant.trim())
                appendLine()
            }
            if (parsed.date.isNotBlank()) {
                appendLine("<!-- SECTION_DATE -->")
                appendLine(parsed.date.trim())
                appendLine()
            }
            if (parsed.employer.isNotBlank()) {
                appendLine("<!-- SECTION_EMPLOYER -->")
                appendLine(parsed.employer.trim())
                appendLine()
            }
            if (parsed.subject.isNotBlank()) {
                appendLine("<!-- SECTION_SUBJECT -->")
                appendLine(parsed.subject.trim())
                appendLine()
            }
            if (parsed.salutation.isNotBlank()) {
                appendLine("<!-- SECTION_SALUTATION -->")
                appendLine(parsed.salutation.trim())
                appendLine()
            }
            appendLine("<!-- SECTION_BODY -->")
            appendLine(parsed.body.trim())
            appendLine()
            if (parsed.closing.isNotBlank()) {
                appendLine("<!-- SECTION_CLOSING -->")
                appendLine(parsed.closing.trim())
                appendLine()
            }
            if (parsed.signature.isNotBlank()) {
                appendLine("<!-- SECTION_SIGNATURE -->")
                append(parsed.signature.trim())
            }
        }.trim()
    }

    fun extractEditableFields(
        rawLetter: String,
        regionalStandard: RegionalStandard,
        jobInfo: JobInfo
    ): EditableLetterFields {
        val parsed = parse(rawLetter)
        val employerLines = formatEmployerLines(
            employer = parsed.employer,
            fallbackCompanyName = jobInfo.companyName,
            fallbackCompanyAddress = jobInfo.companyAddress
        )
        val rawBody = stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetter)
        val rawClosing = stripMarkdownAndHtml(parsed.closing)
        val rawSubject = stripMarkdownAndHtml(parsed.subject)
        val isSwahili = rawSubject.startsWith("YAH", ignoreCase = true) ||
            rawClosing.contains("Wako", ignoreCase = true) ||
            rawBody.startsWith("Tafadhali rejea", ignoreCase = true)
        val formattedSubject = if (rawSubject.isNotBlank()) {
            formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else if (jobInfo.jobTitle.isNotBlank()) {
            if (isSwahili) "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().uppercase()}"
            else formatSubjectHeading("", jobInfo.jobTitle)
        } else {
            ""
        }
        val safeClosing = rawClosing.ifBlank {
            if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
        }
        val resolvedSalutation = resolveSalutation(
            rawSalutation = parsed.salutation,
            regionalStandard = regionalStandard,
            companyName = jobInfo.companyName,
            jobTitle = jobInfo.jobTitle,
            subject = formattedSubject,
            closing = safeClosing,
            body = rawBody
        )
        return EditableLetterFields(
            employer = employerLines.joinToString("\n"),
            salutation = resolvedSalutation,
            subject = formattedSubject,
            body = rawBody,
            closing = safeClosing
        )
    }

    fun applyEditableFields(
        originalRawLetter: String,
        fields: EditableLetterFields,
        personalInfo: PersonalInfo
    ): String {
        val existing = parse(originalRawLetter)
        val cleanApplicant = existing.applicant.ifBlank {
            buildList {
                if (personalInfo.fullName.isNotBlank()) add(personalInfo.fullName.trim())
                addAll(formatCandidateAddressLines(personalInfo.address))
            }.joinToString("\n")
        }
        val cleanDate = fallbackFormattedDate(existing.date)
        val cleanEmployer = stripMarkdownAndHtml(fields.employer)
        val cleanSubject = stripMarkdownAndHtml(fields.subject)
        val cleanSalutation = stripMarkdownAndHtml(fields.salutation)
        val cleanBody = stripMarkdownAndHtml(fields.body)
        val cleanClosing = stripMarkdownAndHtml(fields.closing)
        val cleanSignature = existing.signature.ifBlank { personalInfo.fullName.trim() }

        return buildMarkedLetter(
            ParsedLetter(
                applicant = cleanApplicant,
                date = cleanDate,
                employer = cleanEmployer,
                subject = cleanSubject,
                salutation = cleanSalutation,
                body = cleanBody,
                closing = cleanClosing,
                signature = cleanSignature,
                isParsed = true
            )
        )
    }

    fun toPlainReadableText(
        rawLetter: String,
        personalInfo: PersonalInfo,
        professionalInfo: ProfessionalInfo,
        regionalStandard: RegionalStandard,
        jobInfo: JobInfo
    ): String {
        val parsed = parse(rawLetter)
        val cleanDate = fallbackFormattedDate(parsed.date)
        val employerLines = formatEmployerLines(
            employer = parsed.employer,
            fallbackCompanyName = jobInfo.companyName,
            fallbackCompanyAddress = jobInfo.companyAddress
        )
        val rawSubject = stripMarkdownAndHtml(parsed.subject)
        val rawBody = stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetter)
        val rawClosing = stripMarkdownAndHtml(parsed.closing)
        val isSwahili = rawSubject.startsWith("YAH", ignoreCase = true) ||
            rawClosing.contains("Wako", ignoreCase = true) ||
            rawBody.startsWith("Tafadhali rejea", ignoreCase = true)
        val cleanSubject = if (rawSubject.isNotBlank()) {
            formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else if (jobInfo.jobTitle.isNotBlank()) {
            if (isSwahili) "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().uppercase()}"
            else formatSubjectHeading("", jobInfo.jobTitle)
        } else {
            ""
        }
        val cleanBody = if (rawBody.isBlank()) {
            buildFallbackBody(
                personalInfo = personalInfo,
                professionalInfo = professionalInfo,
                jobInfo = jobInfo,
                targetLanguage = if (isSwahili) TargetLanguage.SWAHILI else TargetLanguage.ENGLISH
            )
        } else {
            rawBody
        }
        val cleanClosing = rawClosing.ifBlank {
            if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
        }
        val cleanSalutation = resolveSalutation(
            rawSalutation = parsed.salutation,
            regionalStandard = regionalStandard,
            companyName = jobInfo.companyName,
            jobTitle = jobInfo.jobTitle,
            subject = cleanSubject,
            closing = cleanClosing,
            body = cleanBody
        )

        return buildString {
            if (personalInfo.fullName.isNotBlank()) appendLine(personalInfo.fullName)
            formatCandidateAddressLines(personalInfo.address).forEach { appendLine(it) }
            appendLine(cleanDate)
            appendLine()
            if (employerLines.isNotEmpty()) {
                employerLines.forEach { appendLine(it) }
                appendLine()
            }
            if (cleanSalutation.isNotBlank()) {
                appendLine(cleanSalutation)
                appendLine()
            }
            if (cleanSubject.isNotBlank()) {
                appendLine(cleanSubject.uppercase())
                appendLine()
            }
            if (cleanBody.isNotBlank()) {
                appendLine(cleanBody)
                appendLine()
            }
            if (cleanClosing.isNotBlank()) {
                appendLine(cleanClosing)
                appendLine()
            }
            if (personalInfo.fullName.isNotBlank()) appendLine(personalInfo.fullName)
            if (personalInfo.phone.isNotBlank()) appendLine("Phone: ${personalInfo.phone}")
            if (personalInfo.email.isNotBlank()) appendLine("Email: ${personalInfo.email}")
            if (personalInfo.phone.isBlank() && personalInfo.email.isBlank() &&
                regionalStandard != RegionalStandard.EAST_AFRICAN_FORMAL &&
                professionalInfo.currentPosition.isNotBlank()
            ) {
                appendLine(professionalInfo.currentPosition)
            }
        }.trim()
    }

    fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        return text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    fun condenseBodyForOnePage(body: String, maxWords: Int = 205): String {
        if (body.isBlank()) return body

        val phraseReplacements = listOf(
            Regex("\\bI am writing to express my (?:strong |keen |sincere )?interest in applying for\\b", RegexOption.IGNORE_CASE) to "I am applying for",
            Regex("\\bI am writing this letter to apply for\\b", RegexOption.IGNORE_CASE) to "I am applying for",
            Regex("\\bI would like to express my (?:strong |keen )?interest in\\b", RegexOption.IGNORE_CASE) to "I am applying for",
            Regex("\\bPlease find attached herewith\\b", RegexOption.IGNORE_CASE) to "Attached are",
            Regex("\\bPlease find attached my curriculum vitae and copies of my academic certificates[^.]*\\.", RegexOption.IGNORE_CASE) to "My CV and academic certificates are attached for your review.",
            Regex("\\bThank you (?:very much )?in advance for your (?:valuable )?time and (?:kind )?consideration\\.", RegexOption.IGNORE_CASE) to "Thank you for your consideration.",
            Regex("\\bI look forward to hearing from you at your earliest convenience\\.", RegexOption.IGNORE_CASE) to "I look forward to your response.",
            Regex("\\bShould you require any further information,? please do not hesitate to contact me\\.", RegexOption.IGNORE_CASE) to "",
            Regex("\\bPlease do not hesitate to contact me if you need any further information\\.", RegexOption.IGNORE_CASE) to "",
            Regex("\\b(?:Additionally|Furthermore|Moreover), I would like to (?:mention|note|state) that\\s+", RegexOption.IGNORE_CASE) to "",
            Regex("\\bAs a dedicated and highly motivated (?:individual|professional),\\s*", RegexOption.IGNORE_CASE) to "",
            Regex("\\bI am a hardworking and self-motivated (?:individual|candidate) who\\s+", RegexOption.IGNORE_CASE) to "I ",
            // Swahili repetitive filler tightenings
            Regex("\\bTafadhali rejea somo tajwa la barua hapo juu\\.\\s*", RegexOption.IGNORE_CASE) to "Kwa kurejelea kichwa cha habari hapo juu, ",
            Regex("\\bNinaandika barua hii (?:kwa ajili ya )?kuomba\\b", RegexOption.IGNORE_CASE) to "Ninaomba",
            Regex("\\b(?:Pia|Zaidi ya hayo),? ningependa kukufahamisha kuwa\\s+", RegexOption.IGNORE_CASE) to "",
            Regex("\\bEndapo utahitaji maelezo zaidi,? tafadhali usisite kuwasiliana nami\\.?", RegexOption.IGNORE_CASE) to "",
            Regex("\\bAsante sana mapema kwa muda wako na kuzingatia maombi yangu\\.?", RegexOption.IGNORE_CASE) to "Asante kwa kuzingatia maombi yangu.",
            Regex("\\bNimeambatanisha wasifu wangu \\(CV\\) na vivuli vya vyeti vyangu vya kitaaluma kwa ajili ya mapitio na uthibitisho wako\\.?", RegexOption.IGNORE_CASE) to "Nimeambatanisha CV na vivuli vya vyeti vyangu."
        )

        var improved = stripMarkdownAndHtml(body)
        phraseReplacements.forEach { (pattern, replacement) ->
            improved = pattern.replace(improved, replacement)
        }
        improved = improved.replace(Regex(" {2,}"), " ")

        val paragraphs = improved.split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()

        if (countWords(paragraphs.joinToString("\n\n")) <= maxWords) {
            return paragraphs.joinToString("\n\n")
        }

        // Collapse excessive short paragraphs into max 3 cohesive paragraphs
        while (paragraphs.size > 3) {
            val shortestIdx = (1 until paragraphs.lastIndex).minByOrNull { paragraphs[it].length } ?: 1
            paragraphs[shortestIdx] = "${paragraphs[shortestIdx]} ${paragraphs[shortestIdx + 1]}".trim()
            paragraphs.removeAt(shortestIdx + 1)
        }

        // Trim redundant/low-signal sentences from middle/later paragraphs until <= maxWords
        val essentialHintRegex = Regex("\\b(degree|bachelor|master|diploma|certificate|university|college|skills?|years?|experience|worked|elimu|shahada|stashahada|astashahada|chuo|ujuzi|uzoefu|shule|darasa|form|kidato)\\b", RegexOption.IGNORE_CASE)
        var currentText = paragraphs.joinToString("\n\n")
        var guard = 0
        while (countWords(currentText) > maxWords && guard < 12) {
            guard++
            val paragraphSentences = paragraphs.map { p ->
                p.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }.toMutableList()
            }
            var removed = false
            // Prefer trimming from paragraph with the most sentences (>2) and least essential keywords
            val candidateParaIdx = paragraphSentences.indices
                .filter { paragraphSentences[it].size > 1 }
                .maxByOrNull { paragraphSentences[it].size }
            if (candidateParaIdx != null) {
                val sents = paragraphSentences[candidateParaIdx]
                val trimIdx = (sents.lastIndex downTo 1).firstOrNull { !essentialHintRegex.containsMatchIn(sents[it]) }
                    ?: (sents.lastIndex downTo 1).firstOrNull()
                if (trimIdx != null) {
                    sents.removeAt(trimIdx)
                    paragraphs[candidateParaIdx] = sents.joinToString(" ").trim()
                    removed = true
                }
            }
            if (!removed) break
            currentText = paragraphs.filter { it.isNotBlank() }.joinToString("\n\n")
        }

        return currentText.trim()
    }

    fun condenseLetterForOnePage(rawLetter: String, maxWords: Int = 205): String {
        val parsed = parse(rawLetter)
        val condensedBody = condenseBodyForOnePage(
            body = if (parsed.isParsed) parsed.body else rawLetter,
            maxWords = maxWords
        )
        return if (parsed.isParsed) {
            buildMarkedLetter(parsed.copy(body = condensedBody))
        } else {
            condensedBody
        }
    }
}
