package com.example.data.ai

import com.example.model.ParsedLetter

object LetterParser {
    private val commentRegex = Regex("<!--[\\s\\S]*?-->")
    private val boldAsteriskRegex = Regex("\\*\\*+")
    private val boldUnderscoreRegex = Regex("__+")
    private val singleAsteriskRegex = Regex("\\*+")
    private val htmlTagRegex = Regex("</?[a-zA-Z0-9\\s=\"'-]*>")
    private val subjectRegex = Regex("^(REF:|RE:|SUBJECT:|YAH:|KUT:|MAOMBI YA)", RegexOption.IGNORE_CASE)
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

    fun formatAddressLines(address: String): List<String> {
        if (address.isBlank()) return emptyList()
        val lines = address.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size > 1) return lines
        return address.split(",").map { it.trim() }.filter { it.isNotEmpty() }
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

        for (i in 0 until minOf(lines.size, 12)) {
            val clean = lines[i].replace(Regex("[*_\\[\\]]"), "").trim()
            if (subjectRegex.containsMatchIn(clean)) {
                subjectIdx = i
                subject = lines[i]
                break
            }
        }

        var salutationIdx = -1
        var salutation = ""
        for (i in 0 until minOf(lines.size, 15)) {
            val clean = lines[i].replace(Regex("[*_\\[\\]]"), "").trim()
            val upper = clean.uppercase()
            if (salutationPrefixes.any { upper.startsWith(it) } || (clean.endsWith(",") && i < 10 && i != subjectIdx)) {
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

        val employer = if (salutationIdx != -1) {
            val employerEnd = if (subjectIdx != -1) minOf(subjectIdx, salutationIdx) else salutationIdx
            val start = maxOf(0, employerEnd - 3)
            lines.subList(start, employerEnd).filter { it.isNotEmpty() }.joinToString("\n")
        } else ""

        val dateMatch = dateRegex.find(text)?.value
            ?: lines.take(6).firstOrNull { it.contains(Regex("\\d{4}")) }.orEmpty()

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
}
