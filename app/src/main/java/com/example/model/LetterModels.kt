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
        label = "English Standard",
        subtitle = "Ideal for UK, North America, Gulf & multinational employers",
        flag = "\uD83C\uDDEC\uD83C\uDDE7"
    ),
    SWAHILI(
        label = "Kiswahili cha Kiofisi",
        subtitle = "Sanifu kwa Tanzania na jumuiya ya Afrika Mashariki",
        flag = "\uD83C\uDDF9\uD83C\uDDFF"
    )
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

data class ProfessionalInfo(
    val highestEducation: String = "Bachelor's Degree",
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
    val previousCompany: String = "",
    val relatedPosition: String = ""
)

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
    COMPACT("Narrow (1.5 cm)"),
    STANDARD("Standard Word (1.5 cm)"),
    WIDE("Balanced (1.8 cm)")
}

enum class FontScale(val label: String) {
    SMALL("Arial 14 pt"),
    MEDIUM("Arial 14 pt (Standard)"),
    LARGE("Arial 14 pt (Clear)")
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
        lastFreeLetterDate != todayKey

    fun canCreateLetterToday(todayKey: String = currentLocalDayKey()): Boolean =
        hasFreeLetterAvailableToday(todayKey) || balanceTsh >= LETTER_COST_TSH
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
