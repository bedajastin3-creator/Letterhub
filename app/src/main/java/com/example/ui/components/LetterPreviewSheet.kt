package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.LetterParser
import com.example.model.DocumentLayoutConfig
import com.example.model.JobInfo
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.SignatureMode
import com.example.model.TargetLanguage
import com.example.ui.theme.ArialBusinessFamily
import com.example.ui.theme.CaveatSignatureFamily
import java.io.File

@Composable
fun LetterPreviewSheet(
    letterText: String,
    personalInfo: PersonalInfo,
    professionalInfo: ProfessionalInfo,
    regionalStandard: RegionalStandard,
    layoutConfig: DocumentLayoutConfig,
    modifier: Modifier = Modifier,
    jobInfo: JobInfo = JobInfo()
) {
    val parsed = remember(letterText) { LetterParser.parse(letterText) }

    // Proportional A4 layout matching PdfLetterExporter exactly:
    // 8 mm left/right margins (~3.8% width), top applicant name = 16pt bold,
    // body/salutation/closing = 15pt (1.25 line spacing), address/date/contact = 14pt,
    // subject = 14pt bold underlined.
    val topNameSp = 17.5.sp
    val topNameLineHeightSp = 21.9.sp
    val bodySp = 16.4.sp
    val bodyLineHeightSp = 20.5.sp
    val metaSp = 15.3.sp
    val metaLineHeightSp = 19.1.sp

    val paperBlack = Color(0xFF000000)
    val signatureDivider = Color(0xFF94A3B8)

    val signatureBitmap = remember(personalInfo.signatureImagePath) {
        if (personalInfo.signatureImagePath.isNotBlank() && File(personalInfo.signatureImagePath).exists()) {
            BitmapFactory.decodeFile(personalInfo.signatureImagePath)?.asImageBitmap()
        } else {
            null
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        color = Color.White,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val cleanDate = LetterParser.fallbackFormattedDate(parsed.date)
            val employerLines = remember(parsed.employer, jobInfo.companyName, jobInfo.companyAddress) {
                LetterParser.formatEmployerLines(
                    employer = parsed.employer,
                    fallbackCompanyName = jobInfo.companyName,
                    fallbackCompanyAddress = jobInfo.companyAddress
                )
            }
            val rawSubject = LetterParser.stripMarkdownAndHtml(parsed.subject)
            val rawBodyText = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
            val rawClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)
            val isSwahili = rawSubject.startsWith("YAH", ignoreCase = true) ||
                rawClosing.contains("Wako", ignoreCase = true) ||
                rawBodyText.startsWith("Tafadhali rejea", ignoreCase = true)
            val cleanSubject = if (rawSubject.isNotBlank()) {
                LetterParser.formatSubjectHeading(rawSubject, jobInfo.jobTitle)
            } else if (jobInfo.jobTitle.isNotBlank()) {
                if (isSwahili) "YAH: MAOMBI YA NAFASI YA ${jobInfo.jobTitle.trim().uppercase()}"
                else LetterParser.formatSubjectHeading("", jobInfo.jobTitle)
            } else {
                ""
            }
            val cleanBody = if (rawBodyText.isBlank()) {
                LetterParser.buildFallbackBody(
                    personalInfo = personalInfo,
                    professionalInfo = professionalInfo,
                    jobInfo = jobInfo,
                    targetLanguage = if (isSwahili) TargetLanguage.SWAHILI else TargetLanguage.ENGLISH
                )
            } else {
                rawBodyText
            }
            val cleanClosing = rawClosing.ifBlank {
                if (isSwahili) "Wako mwaminifu," else "Yours sincerely,"
            }
            val cleanSalutation = LetterParser.resolveSalutation(
                rawSalutation = parsed.salutation,
                regionalStandard = regionalStandard,
                companyName = jobInfo.companyName,
                jobTitle = jobInfo.jobTitle,
                subject = cleanSubject,
                closing = cleanClosing,
                body = cleanBody
            )

            // 1. Applicant's name (16 pt bold) and return address (13 pt), right-aligned
            // 2. Date (13 pt), right-aligned
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = personalInfo.fullName,
                    fontFamily = ArialBusinessFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = topNameSp,
                    lineHeight = topNameLineHeightSp,
                    color = paperBlack,
                    textAlign = TextAlign.End
                )
                LetterParser.formatCandidateAddressLines(personalInfo.address).forEach { line ->
                    Text(
                        text = line,
                        fontFamily = ArialBusinessFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = metaSp,
                        lineHeight = metaLineHeightSp,
                        color = paperBlack,
                        textAlign = TextAlign.End
                    )
                }
                if (cleanDate.isNotBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = cleanDate,
                        fontFamily = ArialBusinessFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = metaSp,
                        lineHeight = metaLineHeightSp,
                        color = paperBlack,
                        textAlign = TextAlign.End
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 3. Recipient organisation and address (13 pt, company bold), left-aligned
            if (employerLines.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start
                ) {
                    employerLines.forEachIndexed { index, line ->
                        Text(
                            text = line,
                            fontFamily = ArialBusinessFamily,
                            fontWeight = if (index == 0) FontWeight.ExtraBold else FontWeight.Normal,
                            fontSize = metaSp,
                            lineHeight = metaLineHeightSp,
                            color = paperBlack
                        )
                    }
                }
            }

            // 4. Salutation (14 pt), left-aligned
            if (cleanSalutation.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cleanSalutation,
                    fontFamily = ArialBusinessFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = bodySp,
                    lineHeight = bodyLineHeightSp,
                    color = paperBlack
                )
            }

            // 5. Subject heading (13 pt bold underlined), left-aligned
            if (cleanSubject.isNotBlank()) {
                Text(
                    text = cleanSubject.uppercase(),
                    fontFamily = ArialBusinessFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = metaSp,
                    lineHeight = metaLineHeightSp,
                    color = paperBlack,
                    textDecoration = TextDecoration.Underline
                )
            }

            // 6. Main letter paragraphs (14 pt, 1.2 line spacing, no unnecessary indentation)
            val paragraphs = remember(cleanBody) {
                cleanBody.split(Regex("\n\\s*\n"))
                    .map { para -> para.lines().joinToString("\n") { it.trimStart() }.trim() }
                    .filter { it.isNotEmpty() }
            }
            paragraphs.forEach { paragraph ->
                val isRefHeading = LetterParser.isSubjectLine(paragraph) && !paragraph.contains('\n')
                Text(
                    text = paragraph,
                    fontFamily = ArialBusinessFamily,
                    fontWeight = if (isRefHeading) FontWeight.ExtraBold else FontWeight.Normal,
                    fontSize = if (isRefHeading) metaSp else bodySp,
                    lineHeight = if (isRefHeading) metaLineHeightSp else bodyLineHeightSp,
                    color = paperBlack,
                    textDecoration = if (isRefHeading) TextDecoration.Underline else TextDecoration.None
                )
            }

            // 7. Complimentary closing (14 pt), left-aligned
            if (cleanClosing.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cleanClosing,
                    fontFamily = ArialBusinessFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = bodySp,
                    lineHeight = bodyLineHeightSp,
                    color = paperBlack
                )
            }

            // 8. Signature space & 9. Applicant's full name and contact details (13 pt), visible & left-aligned
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                if (layoutConfig.signatureMode == SignatureMode.UPLOADED && signatureBitmap != null) {
                    Image(
                        bitmap = signatureBitmap,
                        contentDescription = "Uploaded handwritten signature",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(120.dp)
                            .height(42.dp)
                    )
                } else if (personalInfo.signatureText.isNotBlank()) {
                    Text(
                        text = personalInfo.signatureText,
                        fontFamily = CaveatSignatureFamily,
                        fontSize = 26.sp,
                        color = paperBlack,
                        modifier = Modifier
                            .rotate(-2f)
                            .padding(vertical = 2.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .padding(top = 18.dp, bottom = 6.dp)
                            .width(140.dp)
                            .height(1.dp)
                            .background(signatureDivider)
                    )
                }

                Text(
                    text = personalInfo.fullName,
                    fontFamily = ArialBusinessFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = metaSp,
                    lineHeight = metaLineHeightSp,
                    color = paperBlack
                )
                if (personalInfo.phone.isNotBlank()) {
                    Text(
                        text = "Phone: ${personalInfo.phone}",
                        fontFamily = ArialBusinessFamily,
                        fontSize = metaSp,
                        lineHeight = metaLineHeightSp,
                        color = paperBlack
                    )
                }
                if (personalInfo.email.isNotBlank()) {
                    Text(
                        text = "Email: ${personalInfo.email}",
                        fontFamily = ArialBusinessFamily,
                        fontSize = metaSp,
                        lineHeight = metaLineHeightSp,
                        color = paperBlack
                    )
                }
                if (personalInfo.phone.isBlank() &&
                    personalInfo.email.isBlank() &&
                    regionalStandard != RegionalStandard.EAST_AFRICAN_FORMAL &&
                    professionalInfo.currentPosition.isNotBlank()
                ) {
                    Text(
                        text = professionalInfo.currentPosition,
                        fontFamily = ArialBusinessFamily,
                        fontSize = metaSp,
                        lineHeight = metaLineHeightSp,
                        color = paperBlack
                    )
                }
            }
        }
    }
}
