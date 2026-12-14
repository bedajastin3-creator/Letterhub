package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.model.MarginSize
import com.example.model.PersonalInfo
import com.example.model.ProfessionalInfo
import com.example.model.RegionalStandard
import com.example.model.SignatureMode
import com.example.ui.theme.CaveatSignatureFamily
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PlusJakartaSansFamily
import java.io.File

@Composable
fun LetterPreviewSheet(
    letterText: String,
    personalInfo: PersonalInfo,
    professionalInfo: ProfessionalInfo,
    regionalStandard: RegionalStandard,
    layoutConfig: DocumentLayoutConfig,
    modifier: Modifier = Modifier
) {
    val parsed = remember(letterText) { LetterParser.parse(letterText) }
    val horizontalPad = when (layoutConfig.marginSize) {
        MarginSize.COMPACT -> 18.dp
        MarginSize.STANDARD -> 24.dp
        MarginSize.WIDE -> 30.dp
    }
    val verticalPad = when (layoutConfig.marginSize) {
        MarginSize.COMPACT -> 18.dp
        MarginSize.STANDARD -> 24.dp
        MarginSize.WIDE -> 28.dp
    }
    val bodySp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 13.sp
        FontScale.MEDIUM -> 14.5.sp
        FontScale.LARGE -> 16.sp
    }
    val metaSp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 12.sp
        FontScale.MEDIUM -> 13.sp
        FontScale.LARGE -> 14.sp
    }
    val nameSp = when (layoutConfig.fontScale) {
        FontScale.SMALL -> 17.sp
        FontScale.MEDIUM -> 19.sp
        FontScale.LARGE -> 21.sp
    }
    val lineHeightSp = (bodySp.value * 1.55f).sp
    val accentColor = Color(layoutConfig.accentPalette.hex)

    val paperInk = Color(0xFF0F172A)
    val paperBody = Color(0xFF1E293B)
    val paperMuted = Color(0xFF475569)
    val paperDivider = Color(0xFFE2E8F0)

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
                    .height(5.dp)
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = verticalPad),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val cleanDate = LetterParser.stripMarkdownAndHtml(parsed.date)
                val cleanEmployer = LetterParser.stripMarkdownAndHtml(parsed.employer)
                val cleanSubject = LetterParser.stripMarkdownAndHtml(parsed.subject)
                val cleanSalutation = LetterParser.stripMarkdownAndHtml(parsed.salutation)
                val cleanBody = LetterParser.stripMarkdownAndHtml(if (parsed.isParsed) parsed.body else letterText)
                val cleanClosing = LetterParser.stripMarkdownAndHtml(parsed.closing)

                if (!parsed.isParsed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = personalInfo.fullName,
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = nameSp,
                                color = paperInk
                            )
                            Text(
                                text = professionalInfo.currentPosition,
                                fontFamily = InterFamily,
                                fontSize = metaSp,
                                color = paperMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(personalInfo.phone, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                            Text(personalInfo.email, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                            Text(
                                text = personalInfo.address,
                                fontFamily = InterFamily,
                                fontSize = metaSp,
                                color = paperMuted,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                    HorizontalDivider(color = paperDivider)
                } else {
                    when (regionalStandard) {
                        RegionalStandard.EAST_AFRICAN_FORMAL -> {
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
                                LetterParser.formatAddressLines(personalInfo.address).forEach { line ->
                                    Text(
                                        text = line,
                                        fontFamily = InterFamily,
                                        fontSize = metaSp,
                                        color = paperBody,
                                        textAlign = TextAlign.End
                                    )
                                }
                                if (cleanDate.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = cleanDate,
                                        fontFamily = InterFamily,
                                        fontSize = metaSp,
                                        color = paperMuted,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            if (cleanEmployer.isNotBlank()) {
                                Text(
                                    text = cleanEmployer,
                                    fontFamily = InterFamily,
                                    fontSize = metaSp,
                                    lineHeight = (metaSp.value * 1.4f).sp,
                                    color = paperBody
                                )
                            }
                            if (cleanSubject.isNotBlank()) {
                                Text(
                                    text = cleanSubject.uppercase(),
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = bodySp,
                                    color = paperInk,
                                    textDecoration = TextDecoration.Underline
                                )
                            }
                        }

                        RegionalStandard.NORTH_AMERICAN_ATS -> {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = personalInfo.fullName.uppercase(),
                                    fontFamily = PlusJakartaSansFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = nameSp,
                                    color = paperInk
                                )
                                Text(
                                    text = professionalInfo.currentPosition,
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = metaSp,
                                    color = paperBody
                                )
                                Text(
                                    text = listOf(personalInfo.address, personalInfo.phone, personalInfo.email)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    fontFamily = InterFamily,
                                    fontSize = metaSp,
                                    color = paperMuted
                                )
                            }
                            HorizontalDivider(color = paperDivider)
                            if (cleanDate.isNotBlank()) {
                                Text(cleanDate, fontFamily = InterFamily, fontSize = metaSp, color = paperMuted)
                            }
                            if (cleanEmployer.isNotBlank()) {
                                Text(cleanEmployer, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                            }
                        }

                        RegionalStandard.GULF_PROFESSIONAL -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = personalInfo.fullName,
                                        fontFamily = PlusJakartaSansFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = nameSp,
                                        color = paperInk
                                    )
                                    Text(
                                        text = professionalInfo.currentPosition.uppercase(),
                                        fontFamily = InterFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (metaSp.value - 1f).sp,
                                        color = paperMuted
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(personalInfo.phone, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                                    Text(personalInfo.email, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                                    Text(personalInfo.address, fontFamily = InterFamily, fontSize = metaSp, color = paperMuted, textAlign = TextAlign.End)
                                }
                            }
                            HorizontalDivider(thickness = 1.5.dp, color = paperInk)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = cleanEmployer,
                                    fontFamily = InterFamily,
                                    fontSize = metaSp,
                                    color = paperBody,
                                    modifier = Modifier.weight(1f)
                                )
                                if (cleanDate.isNotBlank()) {
                                    Text(
                                        text = cleanDate,
                                        fontFamily = InterFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = metaSp,
                                        color = paperMuted
                                    )
                                }
                            }
                            if (cleanSubject.isNotBlank()) {
                                HorizontalDivider(color = paperDivider)
                                Text(
                                    text = cleanSubject.uppercase(),
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = metaSp,
                                    color = paperInk
                                )
                                HorizontalDivider(color = paperDivider)
                            }
                        }

                        RegionalStandard.UK_PROFESSIONAL,
                        RegionalStandard.EUROPEAN_CORPORATE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = personalInfo.fullName,
                                        fontFamily = PlusJakartaSansFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = nameSp,
                                        color = paperInk
                                    )
                                    Text(
                                        text = professionalInfo.currentPosition,
                                        fontFamily = if (regionalStandard == RegionalStandard.EUROPEAN_CORPORATE) JetBrainsMonoFamily else InterFamily,
                                        fontSize = metaSp,
                                        color = paperMuted
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${personalInfo.phone} | ${personalInfo.email}", fontFamily = InterFamily, fontSize = metaSp, color = paperBody, textAlign = TextAlign.End)
                                    Text(personalInfo.address, fontFamily = InterFamily, fontSize = metaSp, color = paperMuted, textAlign = TextAlign.End)
                                }
                            }
                            HorizontalDivider(color = paperDivider)
                            if (cleanDate.isNotBlank()) {
                                Text(
                                    text = cleanDate.uppercase(),
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (metaSp.value - 0.5f).sp,
                                    color = paperMuted
                                )
                            }
                            if (cleanEmployer.isNotBlank()) {
                                Text(cleanEmployer, fontFamily = InterFamily, fontSize = metaSp, color = paperBody)
                            }
                        }
                    }
                }

                if (cleanSalutation.isNotBlank()) {
                    Text(
                        text = cleanSalutation,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = bodySp,
                        color = paperInk
                    )
                }

                Text(
                    text = cleanBody,
                    fontFamily = InterFamily,
                    fontSize = bodySp,
                    lineHeight = lineHeightSp,
                    color = paperBody
                )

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
                    if (regionalStandard == RegionalStandard.EAST_AFRICAN_FORMAL) {
                        Text(
                            text = "Phone: ${personalInfo.phone}\nEmail: ${personalInfo.email}",
                            fontFamily = InterFamily,
                            fontSize = metaSp,
                            lineHeight = (metaSp.value * 1.35f).sp,
                            color = paperMuted
                        )
                    } else {
                        Text(
                            text = "APPLICANT PROFILE",
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (metaSp.value - 1.5f).sp,
                            color = paperMuted
                        )
                    }
                }
            }
        }
    }
}
