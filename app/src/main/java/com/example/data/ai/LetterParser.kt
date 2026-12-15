package com.example.data.ai

import com.example.model.EditableLetterFields
import com.example.model.JobInfo
import com.example.model.ParsedLetter
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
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
    private val poBoxSplitRegex = Regex("(P\\.?\\s*O?\\.?\\s*Box:?\\s*\\d+)\\s+([A-Z])", RegexOption.IGNORE_CASE)
    private val poBoxLineRegex = Regex("\\bP\\.?\\s*O?\\.?\\s*Box\\b", RegexOption.IGNORE_CASE)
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

    fun parse(text: String): ParsedLetter {
        if (text.isBlank()) return ParsedLetter(body = text, isParsed = false)

        val hasMarkers = text.contains("<!-- SECTION_APPLICANT -->") || text.contains("<!-- SECTION_BODY -->")
        if (!hasMarkers) {
            return parseUncommented(text)
        }

        val extracted = mutableMapOf<String, String>()
        var isParsed = false

        for (i in sectionTags.indices) {
            val (key, tag) = sectionTags[i]
            val startIndex = text.indexOf(tag)
            if (startIndex != -1) {
                var nextIndex = -1
                for (j in (i + 1) until sectionTags.size) {
                    val nextTagIdx = text.indexOf(sectionTags[j].second)
                    if (nextTagIdx != -1 && (nextIndex == -1 || nextTagIdx < nextIndex)) {
                        nextIndex = nextTagIdx
                    }
                }
                val contentStart = startIndex + tag.length
                val raw = if (nextIndex != -1) {
                    text.substring(contentStart, nextIndex)
                } else {
                    text.substring(contentStart)
                }
                extracted[key] = raw.trim()
                isParsed = true
            }
        }

        return ParsedLetter(
            applicant = extracted["applicant"].orEmpty(),
            date = extracted["date"].orEmpty(),
            employer = extracted["employer"].orEmpty(),
            subject = extracted["subject"].orEmpty(),
            salutation = extracted["salutation"].orEmpty(),
            body = extracted["body"] ?: text,
            closing = extracted["closing"].orEmpty(),
            signature = extracted["signature"].orEmpty(),
            isParsed = isParsed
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
        val formattedSubject = if (rawSubject.isNotBlank()) {
            formatSubjectHeading(rawSubject, jobInfo.jobTitle)
        } else {
            ""
        }
        val resolvedSalutation = resolveSalutation(
            rawSalutation = parsed.salutation,
            regionalStandard = regionalStandard,
            companyName = jobInfo.companyName,
            jobTitle = jobInfo.jobTitle,
            subject = formattedSubject,
            closing = rawClosing,
            body = rawBody
        )
        return EditableLetterFields(
            employer = employerLines.joinToString("\n"),
            salutation = resolvedSalutation,
            subject = formattedSubject,
            body = rawBody,
            closing = rawClosing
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
        val cleanSubject = if (rawSubject.isNotBlank()) formatSubjectHeading(rawSubject, jobInfo.jobTitle) else ""
        val cleanBody = stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else rawLetter)
        val cleanClosing = stripMarkdownAndHtml(parsed.closing)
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
            Regex("\\bI am a hardworking and self-motivated (?:individual|candidate) who\\s+", RegexOption.IGNORE_CASE) to "I "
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
        val essentialHintRegex = Regex("\\b(degree|bachelor|master|diploma|certificate|university|college|skills?|years?|experience|worked)\\b", RegexOption.IGNORE_CASE)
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
