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
import com.example.model.FontScale
import com.example.model.JobInfo
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.SignatureMode
import com.example.ui.theme.CaveatSignatureFamily
import com.example.ui.theme.InterFamily
import com.example.ui.theme.PlusJakartaSansFamily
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
    val horizontalPad = when (layoutConfig.marginSize) {
        MarginSize.COMPACT -> 16.dp
        MarginSize.STANDARD -> 20.dp
        MarginSize.WIDE -> 24.dp
    }
    val verticalPad = when (layoutConfig.marginSize) {
        MarginSize.COMPACT -> 16.dp
        MarginSize.STANDARD -> 20.dp
        MarginSize.WIDE -> 24.dp
    }
    val bodySp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 14.5.sp
        FontScale.MEDIUM -> 16.sp
        FontScale.LARGE -> 17.5.sp
    }
    val metaSp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 13.5.sp
        FontScale.MEDIUM -> 14.5.sp
        FontScale.LARGE -> 16.sp
    }
    val nameSp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 14.sp
        FontScale.MEDIUM -> 15.5.sp
        FontScale.LARGE -> 17.sp
    }
    val lineHeightSp = (bodySp.value * 1.48f).sp
    val accentColor = Color(layoutConfig.accentPalette.hex)

    val paperInk = Color(0xFF000000)
    val paperBody = Color(0xFF0A0A0A)
    val paperMuted = Color(0xFF141414)
    val paperDivider = Color(0xFFCBD5E1)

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
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = verticalPad),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                val cleanSubject = if (rawSubject.isNotBlank()) {
                    LetterParser.formatSubjectHeading(rawSubject, jobInfo.jobTitle)
                } else {
                    ""
                }
                val cleanBody = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
                val cleanClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)
                val cleanSalutation = LetterParser.resolveSalutation(
                    rawSalutation = parsed.salutation,
                    regionalStandard = regionalStandard,
                    companyName = jobInfo.companyName,
                    jobTitle = jobInfo.jobTitle,
                    subject = cleanSubject,
                    closing = cleanClosing,
                    body = cleanBody
                )

                // Top right: Candidate name, postal address (no location), and date
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = personalInfo.fullName,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = nameSp,
                        color = paperInk,
                        textAlign = TextAlign.End
                    )
                    LetterParser.formatCandidateAddressLines(personalInfo.address).forEach { line ->
                        Text(
                            text = line,
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = metaSp,
                            lineHeight = (metaSp.value * 1.35f).sp,
                            color = paperBody,
                            textAlign = TextAlign.End
                        )
                    }
                    if (cleanDate.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cleanDate,
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = metaSp,
                            color = paperMuted,
                            textAlign = TextAlign.End
                        )
                    }
                }

                // Left: Company / institution address only
                if (employerLines.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    ) {
                        employerLines.forEachIndexed { index, line ->
                            Text(
                                text = line,
                                fontFamily = InterFamily,
                                fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                fontSize = metaSp,
                                lineHeight = (metaSp.value * 1.35f).sp,
                                color = if (index == 0) paperInk else paperBody
                            )
                        }
                    }
                }

                // Salutation above REF: subject line
                if (cleanSalutation.isNotBlank()) {
                    Text(
                        text = cleanSalutation,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = bodySp,
                        color = paperInk
                    )
                }

                if (cleanSubject.isNotBlank()) {
                    Text(
                        text = cleanSubject.uppercase(),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = bodySp,
                        letterSpacing = 0.3.sp,
                        color = paperInk,
                        textDecoration = TextDecoration.Underline
                    )
                }

                val paragraphs = remember(cleanBody) {
                    cleanBody.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
                }
                paragraphs.forEach { paragraph ->
                    val isRefHeading = LetterParser.isSubjectLine(paragraph) && !paragraph.contains('\n')
                    Text(
                        text = paragraph,
                        fontFamily = InterFamily,
                        fontWeight = if (isRefHeading) FontWeight.Bold else FontWeight.Normal,
                        fontSize = bodySp,
                        lineHeight = lineHeightSp,
                        color = if (isRefHeading) paperInk else paperBody,
                        textDecoration = if (isRefHeading) TextDecoration.Underline else TextDecoration.None
                    )
                }

                if (cleanClosing.isNotBlank()) {
                    Text(
                        text = cleanClosing,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = bodySp,
                        color = paperInk
                    )
                }

                // Bottom signature block
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    if (layoutConfig.signatureMode == SignatureMode.UPLOADED && signatureBitmap != null) {
                        Image(
                            bitmap = signatureBitmap,
                            contentDescription = "Uploaded handwritten signature",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(130.dp)
                                .height(46.dp)
                        )
                    } else if (personalInfo.signatureText.isNotBlank()) {
                        Text(
                            text = personalInfo.signatureText,
                            fontFamily = CaveatSignatureFamily,
                            fontSize = 30.sp,
                            color = Color(0xFF1E3A8A),
                            modifier = Modifier
                                .rotate(-2f)
                                .padding(vertical = 2.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(top = 12.dp, bottom = 4.dp)
                                .width(120.dp)
                                .height(1.dp)
                                .background(paperDivider)
                        )
                    }

                    Text(
                        text = personalInfo.fullName,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = bodySp,
                        color = paperInk
                    )
                    if (personalInfo.phone.isNotBlank() || personalInfo.email.isNotBlank()) {
                        val contactLines = buildList {
                            if (personalInfo.phone.isNotBlank()) add("Phone: ${personalInfo.phone}")
                            if (personalInfo.email.isNotBlank()) add("Email: ${personalInfo.email}")
                        }.joinToString("\n")
                        Text(
                            text = contactLines,
                            fontFamily = InterFamily,
                            fontSize = metaSp,
                            lineHeight = (metaSp.value * 1.35f).sp,
                            color = paperMuted
                        )
                    } else if (regionalStandard != RegionalStandard.EAST_AFRICAN_FORMAL && professionalInfo.currentPosition.isNotBlank()) {
                        Text(
                            text = professionalInfo.currentPosition,
                            fontFamily = InterFamily,
                            fontSize = metaSp,
                            color = paperMuted
                        )
                    }
                }
            }
        }
    }
}
