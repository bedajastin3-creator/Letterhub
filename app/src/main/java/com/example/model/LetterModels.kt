package com.example.model

enum class RegionalStandard(val label: String) {
    EAST_AFRICAN_FORMAL("East African Formal"),
    UK_PROFESSIONAL("UK Professional"),
    NORTH_AMERICAN_ATS("North American ATS"),
    GULF_PROFESSIONAL("Gulf Professional"),
    EUROPEAN_CORPORATE("European Corporate")
}

enum class TargetLanguage(val label: String, val subtitle: String, val flag: String) {
    ENGLISH(
        label = "Kingereza",
        subtitle = "English Standard — UK, North America, Gulf & international",
        flag = "\uD83C\uDDEC\uD83C\uDDE7"
    ),
    SWAHILI(
        label = "Kiswahili",
        subtitle = "Kiswahili cha Kiofisi — Tanzania na Afrika Mashariki",
        flag = "\uD83C\uDDF9\uD83C\uDDFF"
    )
}

private val PO_BOX_TO_SLP_REGEX = Regex(
    pattern = "\\bP\\s*\\.?\\s*O\\s*\\.?\\s*BOX\\b|\\bP\\s*\\.\\s*BOX\\b",
    options = setOf(RegexOption.IGNORE_CASE)
)

fun formatPoBoxForLanguage(text: String, targetLanguage: TargetLanguage): String {
    if (targetLanguage != TargetLanguage.SWAHILI || text.isBlank()) return text
    return PO_BOX_TO_SLP_REGEX.replace(text, "S.L.P")
}

/**
 * Extracts only the numeric digits from any P.O. Box / S.L.P value (e.g. "P.O. Box: 3535" -> "3535").
 */
fun extractPoBoxDigits(raw: String): String = raw.filter { it.isDigit() }

/**
 * Formats postal box digits with the appropriate automatic prefix ("P.O. Box: 3535" or "S.L.P: 3535").
 */
fun formatPoBoxWithPrefix(
    digitsOrRaw: String,
    isSwahili: Boolean = false
): String {
    val digits = extractPoBoxDigits(digitsOrRaw)
    if (digits.isBlank()) return ""
    val prefix = if (isSwahili) "S.L.P:" else "P.O. Box:"
    return "$prefix $digits"
}

fun localizePersonalInfoForLanguage(
    personalInfo: PersonalInfo,
    targetLanguage: TargetLanguage
): PersonalInfo {
    if (targetLanguage != TargetLanguage.SWAHILI) return personalInfo
    return personalInfo.copy(address = formatPoBoxForLanguage(personalInfo.address, targetLanguage))
}

fun localizeJobInfoForLanguage(
    jobInfo: JobInfo,
    targetLanguage: TargetLanguage
): JobInfo {
    if (targetLanguage != TargetLanguage.SWAHILI) return jobInfo
    return jobInfo.copy(companyAddress = formatPoBoxForLanguage(jobInfo.companyAddress, targetLanguage))
}

private val COMMON_SWAHILI_JOB_TITLES: List<Pair<String, String>> = listOf(
    "software engineer" to "Mhandisi wa Programu",
    "software developer" to "Msanidi Programu",
    "human resources manager" to "Meneja wa Rasilimali Watu",
    "human resources officer" to "Afisa Rasilimali Watu",
    "hr manager" to "Meneja wa Rasilimali Watu",
    "hr officer" to "Afisa Rasilimali Watu",
    "sales manager" to "Meneja wa Mauzo",
    "sales representative" to "Afisa Mauzo",
    "sales officer" to "Afisa Mauzo",
    "marketing manager" to "Meneja wa Masoko",
    "marketing officer" to "Afisa Masoko",
    "customer care officer" to "Afisa Huduma kwa Wateja",
    "customer service" to "Afisa Huduma kwa Wateja",
    "project manager" to "Meneja wa Mradi",
    "project officer" to "Afisa Mradi",
    "procurement officer" to "Afisa Manunuzi",
    "store keeper" to "Mtunza Stoo",
    "storekeeper" to "Mtunza Stoo",
    "office assistant" to "Msaidizi wa Ofisi",
    "administrative officer" to "Afisa Utawala",
    "admin officer" to "Afisa Utawala",
    "operations manager" to "Meneja wa Uendeshaji",
    "branch manager" to "Meneja wa Tawi",
    "general manager" to "Meneja Mkuu",
    "finance officer" to "Afisa Fedha",
    "finance manager" to "Meneja wa Fedha",
    "bank teller" to "Karani wa Benki",
    "credit officer" to "Afisa Mikopo",
    "loan officer" to "Afisa Mikopo",
    "it officer" to "Afisa TEHAMA",
    "ict officer" to "Afisa TEHAMA",
    "data analyst" to "Mchambuzi wa Takwimu",
    "accountant" to "Mhasibu",
    "auditor" to "Mkaguzi wa Hesabu",
    "cashier" to "Mshika Fedha",
    "teacher" to "Mwalimu",
    "lecturer" to "Mhadhiri",
    "tutor" to "Mkufunzi",
    "nurse" to "Muuguzi",
    "doctor" to "Daktari",
    "pharmacist" to "Mfamasia",
    "clinical officer" to "Tabibu Msaidizi",
    "driver" to "Dereva",
    "secretary" to "Katibu Muhtasi",
    "receptionist" to "Mpokezi",
    "messenger" to "Mjumbe wa Ofisi",
    "cleaner" to "Mfanyakazi wa Usafi",
    "security guard" to "Mlinzi",
    "watchman" to "Mlinzi",
    "engineer" to "Mhandisi",
    "technician" to "Fundi Sanifu",
    "electrician" to "Fundi Umeme",
    "mechanic" to "Fundi Mitambo",
    "plumber" to "Fundi Bomba",
    "mason" to "Mwashi",
    "carpenter" to "Seremala",
    "chef" to "Mpishi Mkuu",
    "cook" to "Mpishi",
    "waiter" to "Mhudumu",
    "waitress" to "Mhudumu",
    "lawyer" to "Wakili",
    "journalist" to "Mwandishi wa Habari",
    "librarian" to "Mkutubi",
    "clerk" to "Karani",
    "manager" to "Meneja",
    "supervisor" to "Msimamizi",
    "intern" to "Mwanafunzi wa Mafunzo kwa Vitendo",
    "volunteer" to "Mfanyakazi wa Kujitolea"
)

fun suggestSwahiliJobTitle(rawTitle: String): String? {
    val clean = rawTitle.trim().lowercase()
    if (clean.isBlank()) return null
    val exact = COMMON_SWAHILI_JOB_TITLES.firstOrNull { (en, _) -> en == clean }
    if (exact != null) return exact.second
    // Check if the user entered a short English title containing a known phrase
    val partial = COMMON_SWAHILI_JOB_TITLES.firstOrNull { (en, sw) ->
        clean.contains(en) && !clean.contains(sw.lowercase())
    }
    return partial?.second
}

enum class TargetCountry(
    val displayName: String,
    val flag: String,
    val standard: RegionalStandard,
    val salutationStyle: String,
    val tone: String,
    val focusArea: String
) {
    TANZANIA(
        displayName = "Tanzania",
        flag = "\uD83C\uDDF9\uD83C\uDDFF",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Sir/Madam, / Dear Human Resources Manager,",
        tone = "Respectful, structured, formal business English or official Kiswahili with clear subject line (REF:/YAH:).",
        focusArea = "Academic credentials, compliance with advertised requirements, and commitment to organizational growth."
    ),
    KENYA(
        displayName = "Kenya",
        flag = "\uD83C\uDDF0\uD83C\uDDEA",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Hiring Manager, / Dear Human Resources Officer,",
        tone = "Formal yet achievement-driven East African corporate style with clear REF: subject heading.",
        focusArea = "Measurable impact, technical certifications, and teamwork in fast-paced regional markets."
    ),
    UGANDA(
        displayName = "Uganda",
        flag = "\uD83C\uDDFA\uD83C\uDDEC",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Sir/Madam, / Dear Recruitment Manager,",
        tone = "Courteous, formal East African business correspondence with structured qualifications.",
        focusArea = "Academic background, relevant field experience, and reliability."
    ),
    RWANDA(
        displayName = "Rwanda",
        flag = "\uD83C\uDDF7\uD83C\uDDFC",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Hiring Manager, / Dear Director of Human Resources,",
        tone = "Crisp, forward-looking, formal professional English aligned with East African standards.",
        focusArea = "Digital fluency, operational efficiency, and measurable project outcomes."
    ),
    ZAMBIA(
        displayName = "Zambia",
        flag = "\uD83C\uDDFF\uD83C\uDDF2",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Sir/Madam, / Dear Human Resources Manager,",
        tone = "Formal Commonwealth business register with clear subject reference and concise paragraphs.",
        focusArea = "Statutory qualifications, ethical integrity, and sector-specific achievements."
    ),
    MALAWI(
        displayName = "Malawi",
        flag = "\uD83C\uDDF2\uD83C\uDDFC",
        standard = RegionalStandard.EAST_AFRICAN_FORMAL,
        salutationStyle = "Dear Sir/Madam, / Dear Human Resources Director,",
        tone = "Respectful, direct formal letter structure highlighting academic and practical readiness.",
        focusArea = "Community impact, technical competency, and adaptability."
    ),
    UNITED_KINGDOM(
        displayName = "United Kingdom",
        flag = "\uD83C\uDDEC\uD83C\uDDE7",
        standard = RegionalStandard.UK_PROFESSIONAL,
        salutationStyle = "Dear Hiring Manager, (Yours faithfully / Yours sincerely)",
        tone = "Polite, understated British business English; crisp, evidence-led, zero hyperbole.",
        focusArea = "Transferable competencies, concise STAR examples, and cultural alignment."
    ),
    UNITED_STATES(
        displayName = "United States",
        flag = "\uD83C\uDDFA\uD83C\uDDF8",
        standard = RegionalStandard.NORTH_AMERICAN_ATS,
        salutationStyle = "Dear Hiring Team, / Dear [Name],",
        tone = "Confident, action-verb driven, metric-focused, optimized for ATS keyword parsing.",
        focusArea = "Quantified ROI, revenue/efficiency gains, and immediate value proposition."
    ),
    CANADA(
        displayName = "Canada",
        flag = "\uD83C\uDDE8\uD83C\uDDE6",
        standard = RegionalStandard.NORTH_AMERICAN_ATS,
        salutationStyle = "Dear Hiring Manager,",
        tone = "Warm, collaborative North American professional tone with ATS-friendly formatting.",
        focusArea = "Cross-functional collaboration, measurable achievements, and inclusive leadership."
    ),
    UAE(
        displayName = "United Arab Emirates",
        flag = "\uD83C\uDDE6\uD83C\uDDEA",
        standard = RegionalStandard.GULF_PROFESSIONAL,
        salutationStyle = "Dear Talent Acquisition Team, / Dear Hiring Manager,",
        tone = "Executive, high-trust Gulf corporate tone with clear subject banner and polished credentials.",
        focusArea = "Multicultural adaptability, enterprise scale delivery, and strategic execution."
    ),
    AUSTRALIA(
        displayName = "Australia",
        flag = "\uD83C\uDDE6\uD83C\uDDFA",
        standard = RegionalStandard.UK_PROFESSIONAL,
        salutationStyle = "Dear Hiring Manager,",
        tone = "Direct, authentic, capability-focused without excessive formality.",
        focusArea = "Practical outcomes, team collaboration, and alignment with selection criteria."
    ),
    GERMANY(
        displayName = "Germany",
        flag = "\uD83C\uDDE9\uD83C\uDDEA",
        standard = RegionalStandard.EUROPEAN_CORPORATE,
        salutationStyle = "Dear Hiring Manager, / Dear Recruitment Team,",
        tone = "Precise, structured, factual European corporate style with zero fluff.",
        focusArea = "Verified qualifications, systematic problem-solving, and technical rigor."
    );

    companion object {
        fun fromNameOrDefault(name: String): TargetCountry =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true) }
                ?: TANZANIA
    }
}

data class PersonalInfo(
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val signatureText: String = "",
    val signatureImagePath: String = ""
)

enum class ExperienceMatchType(val label: String) {
    YES("Yes"),
    RELATED("Related"),
    NO("No")
}

enum class ExperienceDurationUnit(
    val labelEn: String,
    val labelSw: String,
    val minValue: Int,
    val maxValue: Int
) {
    WEEKS("Weeks", "Wiki", 1, 3),
    MONTHS("Months", "Miezi", 1, 11),
    YEARS("Years", "Miaka", 1, 20);

    val allowedValues: List<Int>
        get() = (minValue..maxValue).toList()

    fun displayLabel(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn

    fun clamp(value: Int): Int = value.coerceIn(minValue, maxValue)
}

fun formatExperienceDuration(
    amount: Int,
    unit: ExperienceDurationUnit,
    isSwahili: Boolean = false
): String {
    val clamped = unit.clamp(amount)
    return if (isSwahili) {
        when (unit) {
            ExperienceDurationUnit.WEEKS -> "wiki $clamped"
            ExperienceDurationUnit.MONTHS -> if (clamped == 1) "mwezi 1" else "miezi $clamped"
            ExperienceDurationUnit.YEARS -> if (clamped == 1) "mwaka 1" else "miaka $clamped"
        }
    } else {
        when (unit) {
            ExperienceDurationUnit.WEEKS -> if (clamped == 1) "1 week" else "$clamped weeks"
            ExperienceDurationUnit.MONTHS -> if (clamped == 1) "1 month" else "$clamped months"
            ExperienceDurationUnit.YEARS -> if (clamped == 1) "1 year" else "$clamped years"
        }
    }
}

fun formatExperienceDurationSentence(
    amount: Int,
    unit: ExperienceDurationUnit,
    isSwahili: Boolean = false
): String {
    val phrase = formatExperienceDuration(amount, unit, isSwahili)
    return if (isSwahili) {
        "${phrase.replaceFirstChar { it.uppercase() }} ya uzoefu"
    } else {
        "$phrase of experience"
    }
}

data class ProfessionalInfo(
    val highestEducation: String = "",
    val university: String = "",
    val fieldOfStudy: String = "",
    val yearsOfExperience: Int = 0,
    val keySkills: String = "",
    val currentPosition: String = ""
)

data class JobInfo(
    val jobTitle: String = "",
    val companyName: String = "",
    val companyAddress: String = "",
    val jobDescription: String = "",
    val jobUrl: String = "",
    val experienceType: ExperienceMatchType = ExperienceMatchType.NO,
    val experienceYears: Int = 1,
    val experienceUnit: ExperienceDurationUnit = ExperienceDurationUnit.YEARS,
    val previousCompany: String = "",
    val relatedPosition: String = "",
    val includeEducationInLetter: Boolean? = null
)

private val secondaryOrBasicEducationTokens = listOf(
    "form 4",
    "form iv",
    "form 6",
    "form vi",
    "darasa la 7",
    "primary",
    "secondary",
    "o-level",
    "o level",
    "a-level",
    "a level",
    "kidato"
)

/**
 * Determines the default answer for whether education details should appear on the letter:
 * - Unfilled background education -> false (Hapana)
 * - Form 4, Form 6, or primary/secondary levels -> false (Hapana)
 * - Professional / higher education filled or selected -> true (Ndio)
 */
fun shouldIncludeEducationByDefault(info: ProfessionalInfo): Boolean {
    val level = info.highestEducation.trim()
    val university = info.university.trim()
    val field = info.fieldOfStudy.trim()
    if (level.isBlank() && university.isBlank() && field.isBlank()) {
        return false
    }
    val normalizedLevel = level.lowercase()
    if (secondaryOrBasicEducationTokens.any { token -> normalizedLevel.contains(token) }) {
        return false
    }
    return true
}

/**
 * Returns the effective education-visibility setting: explicit user choice if picked,
 * otherwise the computed default from [shouldIncludeEducationByDefault].
 */
fun resolveIncludeEducation(jobInfo: JobInfo, info: ProfessionalInfo): Boolean {
    return jobInfo.includeEducationInLetter ?: shouldIncludeEducationByDefault(info)
}

data class AtsAnalysis(
    val matchScore: Int,
    val matchingSkills: List<String>,
    val missingSkills: List<String>,
    val recommendations: List<String>,
    val cvImprovements: List<String>
)

data class ParsedLetter(
    val applicant: String = "",
    val date: String = "",
    val employer: String = "",
    val subject: String = "",
    val salutation: String = "",
    val body: String = "",
    val closing: String = "",
    val signature: String = "",
    val isParsed: Boolean = false
)

enum class MarginSize(val label: String) {
    COMPACT("Compact (8 mm)"),
    STANDARD("Standard A4 (8 mm)"),
    WIDE("Balanced (8 mm)")
}

enum class FontScale(val label: String) {
    SMALL("Arial 15 pt"),
    MEDIUM("Arial 15 pt (Standard)"),
    LARGE("Arial 15 pt (Clear)")
}

enum class AccentPalette(val label: String, val hex: Long) {
    ROYAL_BLUE("Classic Word Black", 0xFF000000),
    CLASSIC_SLATE("Classic Slate", 0xFF111827),
    EMERALD("Emerald Success", 0xFF198754),
    DEEP_GOLD("Deep Gold", 0xFFB45309)
}

enum class SignatureMode {
    TYPED,
    UPLOADED
}

data class DocumentLayoutConfig(
    val marginSize: MarginSize = MarginSize.STANDARD,
    val fontScale: FontScale = FontScale.MEDIUM,
    val signatureMode: SignatureMode = SignatureMode.TYPED,
    val accentPalette: AccentPalette = AccentPalette.ROYAL_BLUE
)

data class EditableLetterFields(
    val employer: String = "",
    val salutation: String = "",
    val subject: String = "",
    val body: String = "",
    val closing: String = ""
)

data class GeneratedLetterPackage(
    val id: String,
    val createdAtMillis: Long,
    val personalInfo: PersonalInfo,
    val professionalInfo: ProfessionalInfo,
    val jobInfo: JobInfo,
    val targetCountry: TargetCountry,
    val targetLanguage: TargetLanguage,
    val applicationLetter: String,
    val coverLetter: String,
    val originalApplicationLetter: String,
    val originalCoverLetter: String,
    val atsAnalysis: AtsAnalysis,
    val regionalStandard: RegionalStandard
)

data class CuratedJobOpportunity(
    val id: String,
    val jobInfo: JobInfo,
    val suggestedCountry: TargetCountry,
    val tag: String
)

const val HALOTEL_PAYMENT_NUMBER = "0616069692"
const val HALOTEL_PAYMENT_NAME = "Jastin Beda"
const val HALOTEL_NETWORK_NAME = "Halotel"
const val MIN_TOPUP_AMOUNT_TSH = 500L
const val MAX_TOPUP_AMOUNT_TSH = 10_000_000L
const val LETTER_COST_TSH = 500L
const val QUICK_EDIT_WINDOW_MS = 60L * 60L * 1000L

fun isQuickEditAllowed(
    createdAtMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): Boolean = (nowMillis - createdAtMillis) < QUICK_EDIT_WINDOW_MS

fun currentLocalDayKey(timeMillis: Long = System.currentTimeMillis()): String {
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    return formatter.format(java.util.Date(timeMillis))
}

data class TopUpPlan(
    val amountTsh: Long,
    val title: String,
    val subtitle: String,
    val isPopular: Boolean = false
)

val DEFAULT_TOPUP_PLANS = listOf(
    TopUpPlan(amountTsh = 500L, title = "Starter", subtitle = "TSh 500 • Quick top-up"),
    TopUpPlan(amountTsh = 1_000L, title = "Basic", subtitle = "TSh 1,000 • Standard plan"),
    TopUpPlan(amountTsh = 2_000L, title = "Plus", subtitle = "TSh 2,000 • Popular", isPopular = true),
    TopUpPlan(amountTsh = 5_000L, title = "Pro", subtitle = "TSh 5,000 • Best value"),
    TopUpPlan(amountTsh = 10_000L, title = "Business", subtitle = "TSh 10,000 • Heavy use")
)

enum class PaymentRequestStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromStored(value: String): PaymentRequestStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
    }
}

data class PaymentRequest(
    val id: String,
    val userMobile: String,
    val userFullName: String,
    val userRemoteId: String = "",
    val amountTsh: Long,
    val payerName: String,
    val senderPhoneOrAgent: String,
    val paymentMethod: String = HALOTEL_NETWORK_NAME,
    val status: PaymentRequestStatus = PaymentRequestStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val reviewedAtMillis: Long? = null,
    val reviewedBy: String = "",
    val reviewNote: String = "",
    val serverSynced: Boolean = false
)

fun isDatabaseAdmin(role: String, serverIsAdmin: Boolean): Boolean {
    if (serverIsAdmin) return true
    val normalizedRole = role.trim().lowercase(java.util.Locale.US)
    return normalizedRole == "admin" ||
        normalizedRole == "superadmin" ||
        normalizedRole == "super_admin" ||
        normalizedRole == "platform_admin" ||
        normalizedRole == "owner"
}

data class UserAccount(
    val mobileNumber: String,
    val fullName: String,
    val balanceTsh: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val remoteUserId: String = "",
    val authToken: String = "",
    val role: String = "user",
    val isAdmin: Boolean = false,
    val lastFreeLetterDate: String = ""
) {
    fun hasFreeLetterAvailableToday(todayKey: String = currentLocalDayKey()): Boolean =
        lastFreeLetterDate.trim() < todayKey.trim()

    fun canCreateLetterToday(todayKey: String = currentLocalDayKey()): Boolean =
        hasFreeLetterAvailableToday(todayKey) || balanceTsh >= LETTER_COST_TSH
}

fun resolveEffectiveFreeLetterDate(accountDate: String, deviceDate: String): String {
    val a = accountDate.trim()
    val d = deviceDate.trim()
    return when {
        a.isBlank() -> d
        d.isBlank() -> a
        d > a -> d
        else -> a
    }
}

fun hasFreeLetterAvailable(
    accountDate: String,
    deviceDate: String,
    todayKey: String = currentLocalDayKey()
): Boolean {
    val effective = resolveEffectiveFreeLetterDate(accountDate, deviceDate)
    return effective < todayKey
}

data class WalletTransaction(
    val id: String,
    val mobileNumber: String,
    val amountTsh: Long,
    val description: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isDebit: Boolean = amountTsh < 0L
) {
    val displayAmountTsh: Long
        get() = kotlin.math.abs(amountTsh)
}
