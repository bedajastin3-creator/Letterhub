package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.TargetCountry
import com.example.model.TargetLanguage
import com.example.ui.theme.CaveatSignatureFamily
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.RoyalBlue
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun HeroStudioBanner(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(142.dp)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero_1797186991418),
            contentDescription = "Professional career letter studio workspace",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEB0B1B3B),
                            Color(0xB80B3B8C),
                            Color(0x330B5ED7)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.brand_subtitle).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                ),
                color = Color.White.copy(alpha = 0.92f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Craft ATS-Ready Job Letters",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp,
                    lineHeight = 26.sp
                ),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Regional formatting for East Africa, UK, North America, Gulf & Europe with instant A4 PDF export.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                ),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WizardStepperBar(
    activeStep: Int,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val steps = listOf(
        stringResource(R.string.step_profile),
        stringResource(R.string.step_background),
        stringResource(R.string.step_job),
        stringResource(R.string.step_market)
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEachIndexed { index, label ->
                val isCompleted = index < activeStep
                val isCurrent = index == activeStep
                val badgeColor = when {
                    isCompleted -> EmeraldGreen
                    isCurrent -> RoyalBlue
                    else -> MaterialTheme.colorScheme.background
                }
                val badgeTextColor = if (isCompleted || isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectStep(index) }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                        .testTag("wizard_step_$index")
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp
                                ),
                                color = badgeTextColor
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            letterSpacing = 0.2.sp
                        ),
                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun studioTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f),
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberKeyboardVisibilityTrigger(
    isFocused: Boolean,
    textLength: Int,
    requester: BringIntoViewRequester,
    fieldSize: IntSize
) {
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val extraBottomPx = with(density) { 28.dp.toPx() }
    val prevImeBottom = remember { mutableIntStateOf(0) }

    LaunchedEffect(isFocused, imeBottom, textLength) {
        if (isFocused) {
            // Wait briefly when keyboard animates open so scroll viewport finishes shrinking above keyboard
            if (imeBottom > 0 || prevImeBottom.intValue != imeBottom) {
                delay(75)
            }
            val targetRect = if (fieldSize.width > 0 && fieldSize.height > 0) {
                Rect(
                    left = 0f,
                    top = 0f,
                    right = fieldSize.width.toFloat(),
                    bottom = fieldSize.height.toFloat() + extraBottomPx
                )
            } else {
                null
            }
            requester.bringIntoView(targetRect)
        }
        prevImeBottom.intValue = imeBottom
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    isRequired: Boolean = false,
    errorMessage: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    rememberKeyboardVisibilityTrigger(
        isFocused = isFocused,
        textLength = value.length,
        requester = bringIntoViewRequester,
        fieldSize = containerSize
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { containerSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = (-0.15).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isRequired) {
                Text(
                    text = " *",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.5.sp
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            colors = studioTextFieldColors(),
            isError = !errorMessage.isNullOrBlank(),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = KeyboardOptions(
                imeAction = if (singleLine) ImeAction.Next else ImeAction.Default
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .testTag(testTag)
        )
        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SignatureSectionCard(
    signatureText: String,
    signatureImagePath: String,
    onSignatureTextChange: (String) -> Unit,
    onPickSignatureImage: () -> Unit,
    onClearSignatureImage: () -> Unit
) {
    val signatureBitmap = remember(signatureImagePath) {
        if (signatureImagePath.isNotBlank() && File(signatureImagePath).exists()) {
            BitmapFactory.decodeFile(signatureImagePath)?.asImageBitmap()
        } else {
            null
        }
    }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    rememberKeyboardVisibilityTrigger(
        isFocused = isFocused,
        textLength = signatureText.length,
        requester = bringIntoViewRequester,
        fieldSize = containerSize
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { containerSize = it }
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Text(
            text = "Letter Signature (Optional)",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )

        OutlinedTextField(
            value = signatureText,
            onValueChange = onSignatureTextChange,
            placeholder = {
                Text(
                    text = "e.g. J. Beda",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            colors = studioTextFieldColors(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .testTag("signature_text_input")
        )

        if (signatureText.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "HANDDRAWN PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = signatureText,
                    fontFamily = CaveatSignatureFamily,
                    fontSize = 30.sp,
                    color = Color(0xFF1E3A8A),
                    modifier = Modifier.rotate(-2f)
                )
            }
        }

        OutlinedButton(
            onClick = onPickSignatureImage,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_signature_button")
        ) {
            Icon(
                imageVector = Icons.Filled.UploadFile,
                contentDescription = "Pick signature image",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (signatureBitmap == null) "Upload Signature Scan" else "Replace Signature Scan",
                style = MaterialTheme.typography.labelLarge
            )
        }

        if (signatureBitmap != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        bitmap = signatureBitmap,
                        contentDescription = "Uploaded signature preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(110.dp)
                            .height(42.dp)
                            .background(Color.White, RoundedCornerShape(6.dp))
                            .padding(4.dp)
                    )
                    Text(
                        text = "Scan Ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldGreen
                    )
                }
                IconButton(
                    onClick = onClearSignatureImage,
                    modifier = Modifier.testTag("clear_signature_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove uploaded signature",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CountryGridSelector(
    selectedCountry: TargetCountry,
    onSelectCountry: (TargetCountry) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 3
    ) {
        TargetCountry.entries.forEach { country ->
            val selected = country == selectedCountry
            Column(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.background
                    )
                    .clickable { onSelectCountry(country) }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("country_card_${country.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = country.flag, fontSize = 22.sp)
                Text(
                    text = country.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RecruitmentCoachCard(country: TargetCountry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = "Regional rules",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "${country.displayName} • ${country.standard.label}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        CoachRow(label = "RECOMMENDED SALUTATION", value = country.salutationStyle)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        CoachRow(label = "WRITING TONE", value = country.tone)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        CoachRow(label = "SECTOR FOCUS", value = country.focusArea)
    }
}

@Composable
private fun CoachRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun LanguageSelectorRow(
    selectedLanguage: TargetLanguage,
    onSelectLanguage: (TargetLanguage) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TargetLanguage.entries.forEachIndexed { index, language ->
            val selected = language == selectedLanguage
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.surface
                    )
                    .clickable { onSelectLanguage(language) }
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("language_${language.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = language.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected language",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = language.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = language.flag, fontSize = 24.sp)
            }
            if (index < TargetLanguage.entries.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillChipsPreview(skillsText: String) {
    val tags = remember(skillsText) {
        skillsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }
    if (tags.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tags.forEach { tag ->
            AssistChip(
                onClick = {},
                label = { Text(tag, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

/**
 * All 31 official regions of Tanzania (26 Mainland + 5 Zanzibar).
 */
val TANZANIA_REGIONS: List<String> = listOf(
    "Arusha",
    "Dar es Salaam",
    "Dodoma",
    "Geita",
    "Iringa",
    "Kagera",
    "Katavi",
    "Kigoma",
    "Kilimanjaro",
    "Lindi",
    "Manyara",
    "Mara",
    "Mbeya",
    "Morogoro",
    "Mtwara",
    "Mwanza",
    "Njombe",
    "Pwani",
    "Rukwa",
    "Ruvuma",
    "Shinyanga",
    "Simiyu",
    "Singida",
    "Songwe",
    "Tabora",
    "Tanga",
    "Kaskazini Pemba",
    "Kusini Pemba",
    "Kaskazini Unguja",
    "Kusini Unguja",
    "Mjini Magharibi"
)

private val TANZANIA_REGION_ALIASES: Map<String, String> = mapOf(
    "Pwani" to "Coast Pwani",
    "Kaskazini Pemba" to "Pemba North Kaskazini Pemba",
    "Kusini Pemba" to "Pemba South Kusini Pemba",
    "Kaskazini Unguja" to "Unguja North Kaskazini Unguja Zanzibar",
    "Kusini Unguja" to "Unguja South Kusini Unguja Zanzibar",
    "Mjini Magharibi" to "Zanzibar Urban West Mjini Magharibi"
)

/**
 * Splits a stored companyAddress string into (poBox, region) when it contains a Tanzania region.
 */
fun splitCompanyAddress(rawAddress: String): Pair<String, String> {
    val trimmed = rawAddress.trim()
    if (trimmed.isBlank()) return "" to ""
    val normalized = trimmed.replace(Regex(",?\\s*Tanzania\\s*$", RegexOption.IGNORE_CASE), "").trim()
    val matchedRegion = TANZANIA_REGIONS.firstOrNull { region ->
        Regex("(^|,\\s*)${Regex.escape(region)}(\\s*,|$)", RegexOption.IGNORE_CASE)
            .containsMatchIn(normalized)
    }
    if (matchedRegion == null) {
        return normalized to ""
    }
    val poBox = normalized
        .replace(Regex(",?\\s*${Regex.escape(matchedRegion)}\\s*,?", RegexOption.IGNORE_CASE), " ")
        .trim()
        .trim(',')
        .trim()
    return poBox to matchedRegion
}

fun combineCompanyAddress(poBox: String, region: String): String {
    val cleanBox = poBox.trim().trim(',')
    val cleanRegion = region.trim().trim(',')
    return when {
        cleanBox.isNotBlank() && cleanRegion.isNotBlank() -> "$cleanBox, $cleanRegion"
        cleanBox.isNotBlank() -> cleanBox
        cleanRegion.isNotBlank() -> cleanRegion
        else -> ""
    }
}

@Composable
fun SearchableTanzaniaRegionField(
    label: String,
    selectedRegion: String,
    placeholder: String,
    onRegionSelected: (String) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                letterSpacing = (-0.15).sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(7.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (selectedRegion.isNotBlank()) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
            },
            border = BorderStroke(
                width = if (selectedRegion.isNotBlank()) 1.5.dp else 1.dp,
                color = if (selectedRegion.isNotBlank()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = if (selectedRegion.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = selectedRegion.ifBlank { placeholder },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (selectedRegion.isNotBlank()) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 15.sp
                        ),
                        color = if (selectedRegion.isNotBlank()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Select Tanzania region",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (showPicker) {
        TanzaniaRegionPickerDialog(
            selectedRegion = selectedRegion,
            onDismiss = { showPicker = false },
            onSelectRegion = { region ->
                onRegionSelected(region)
                showPicker = false
            }
        )
    }
}

@Composable
private fun TanzaniaRegionPickerDialog(
    selectedRegion: String,
    onDismiss: () -> Unit,
    onSelectRegion: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredRegions = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            TANZANIA_REGIONS
        } else {
            TANZANIA_REGIONS.filter { region ->
                val alias = TANZANIA_REGION_ALIASES[region].orEmpty()
                region.lowercase().contains(q) || alias.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_tanzania_regions"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Chagua Mkoa / Select Region",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    )
                )
                Text(
                    text = "Mikoa yote 31 ya Tanzania",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Tafuta mkoa... (Search region)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search regions"
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_search_region")
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filteredRegions.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Hakuna mkoa uliofanana na \"$searchQuery\"",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (searchQuery.isNotBlank()) {
                                    TextButton(
                                        onClick = { onSelectRegion(searchQuery.trim()) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = "Tumia \"${searchQuery.trim()}\"",
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredRegions, key = { it }) { region ->
                            val isSelected = region.equals(selectedRegion, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectRegion(region) }
                                    .testTag("region_option_${region.replace(" ", "_").lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = region,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (selectedRegion.isNotBlank()) {
                TextButton(
                    onClick = { onSelectRegion("") },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}

