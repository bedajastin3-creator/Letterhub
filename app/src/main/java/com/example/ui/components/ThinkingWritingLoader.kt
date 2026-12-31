package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueDark
import kotlin.math.sin

/**
 * Animated loading overlay shown while generating letters: displays a thoughtful human face
 * with drifting thought bubbles alongside a fountain pen actively writing lines onto a sheet.
 */
@Composable
fun ThinkingWritingLoaderOverlay(
    stageText: String,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "thinking_writing_loader")

    // Continuous 0f -> 4f cycle representing 4 lines being written one by one
    val writeCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 4.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "write_cycle"
    )

    // Subtle thinking bob/nod for the head
    val headBob by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "head_bob"
    )

    // Periodic blink trigger (0f -> 1f)
    val blinkPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink_phase"
    )

    // Animated thinking bubbles pulse
    val bubblePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bubble_phase"
    )

    // Animated dots for title
    val dotPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_phase"
    )
    val dots = ".".repeat(dotPhase.toInt().coerceIn(0, 3))

    val paperBg = Color.White
    val paperBorder = Color(0xFFCBD5E1)
    val paperLineInactive = Color(0xFFE2E8F0)
    val skinColor = Color(0xFFF3C69F)
    val skinShadow = Color(0xFFD9A276)
    val hairColor = Color(0xFF1E293B)
    val shirtColor = RoyalBlue
    val eyeColor = Color(0xFF0F172A)
    val goldAccent = Color(0xFFD97706)
    val auraColor = RoyalBlueContainer.copy(alpha = 0.72f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .testTag("loader_thinking_writing"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val scale = (minOf(w / 280f, h / 140f)).coerceAtLeast(0.6f)

                    // ---- LEFT: THINKING HUMAN FACE ----
                    val faceCenterX = w * 0.25f
                    val faceCenterY = h * 0.44f + headBob * 3.5f * scale

                    // Soft radial aura behind the thinker
                    drawCircle(
                        color = auraColor,
                        radius = (42f + headBob * 2.5f) * scale,
                        center = Offset(faceCenterX, faceCenterY + 6f * scale)
                    )

                    // Shoulders / torso
                    val shouldersPath = Path().apply {
                        moveTo(faceCenterX - 34f * scale, h * 0.94f)
                        quadraticTo(
                            faceCenterX - 30f * scale, faceCenterY + 34f * scale,
                            faceCenterX, faceCenterY + 34f * scale
                        )
                        quadraticTo(
                            faceCenterX + 30f * scale, faceCenterY + 34f * scale,
                            faceCenterX + 34f * scale, h * 0.94f
                        )
                        close()
                    }
                    drawPath(shouldersPath, color = shirtColor)

                    // Neck
                    drawRoundRect(
                        color = skinShadow,
                        topLeft = Offset(faceCenterX - 8f * scale, faceCenterY + 20f * scale),
                        size = Size(16f * scale, 18f * scale),
                        cornerRadius = CornerRadius(4f * scale, 4f * scale)
                    )

                    // Ears
                    drawCircle(
                        color = skinShadow,
                        radius = 5.5f * scale,
                        center = Offset(faceCenterX - 24f * scale, faceCenterY + 2f * scale)
                    )
                    drawCircle(
                        color = skinShadow,
                        radius = 5.5f * scale,
                        center = Offset(faceCenterX + 24f * scale, faceCenterY + 2f * scale)
                    )

                    // Head oval
                    drawOval(
                        color = skinColor,
                        topLeft = Offset(faceCenterX - 23f * scale, faceCenterY - 26f * scale),
                        size = Size(46f * scale, 54f * scale)
                    )

                    // Hair cap
                    val hairPath = Path().apply {
                        moveTo(faceCenterX - 24f * scale, faceCenterY - 3f * scale)
                        cubicTo(
                            faceCenterX - 26f * scale, faceCenterY - 31f * scale,
                            faceCenterX + 26f * scale, faceCenterY - 33f * scale,
                            faceCenterX + 24f * scale, faceCenterY - 3f * scale
                        )
                        quadraticTo(
                            faceCenterX + 10f * scale, faceCenterY - 19f * scale,
                            faceCenterX - 6f * scale, faceCenterY - 16f * scale
                        )
                        quadraticTo(
                            faceCenterX - 18f * scale, faceCenterY - 14f * scale,
                            faceCenterX - 24f * scale, faceCenterY - 3f * scale
                        )
                        close()
                    }
                    drawPath(hairPath, color = hairColor)

                    // Eyes (looking slightly up-right toward the paper while thinking, periodic blink)
                    val isBlinking = blinkPhase in 0.90f..0.95f
                    val gazeShiftX = 1.8f * scale
                    val gazeShiftY = (-1.1f + headBob * 0.4f) * scale
                    val leftEyeX = faceCenterX - 8.5f * scale
                    val rightEyeX = faceCenterX + 8.5f * scale
                    val eyeY = faceCenterY - 1f * scale

                    // Eyebrows (slightly raised on the right for thoughtful look)
                    drawLine(
                        color = hairColor,
                        start = Offset(leftEyeX - 5f * scale, eyeY - 7f * scale),
                        end = Offset(leftEyeX + 5f * scale, eyeY - 6f * scale),
                        strokeWidth = 2.2f * scale,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = hairColor,
                        start = Offset(rightEyeX - 5f * scale, eyeY - 6.5f * scale),
                        end = Offset(rightEyeX + 5.5f * scale, eyeY - 9.5f * scale),
                        strokeWidth = 2.2f * scale,
                        cap = StrokeCap.Round
                    )

                    if (isBlinking) {
                        drawLine(
                            color = eyeColor,
                            start = Offset(leftEyeX - 3.8f * scale, eyeY),
                            end = Offset(leftEyeX + 3.8f * scale, eyeY),
                            strokeWidth = 2f * scale,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = eyeColor,
                            start = Offset(rightEyeX - 3.8f * scale, eyeY),
                            end = Offset(rightEyeX + 3.8f * scale, eyeY),
                            strokeWidth = 2f * scale,
                            cap = StrokeCap.Round
                        )
                    } else {
                        drawCircle(eyeColor, radius = 3.2f * scale, center = Offset(leftEyeX + gazeShiftX, eyeY + gazeShiftY))
                        drawCircle(eyeColor, radius = 3.2f * scale, center = Offset(rightEyeX + gazeShiftX, eyeY + gazeShiftY))
                        drawCircle(Color.White, radius = 1.0f * scale, center = Offset(leftEyeX + gazeShiftX - 0.8f * scale, eyeY + gazeShiftY - 1.0f * scale))
                        drawCircle(Color.White, radius = 1.0f * scale, center = Offset(rightEyeX + gazeShiftX - 0.8f * scale, eyeY + gazeShiftY - 1.0f * scale))
                    }

                    // Thoughtful slight side smile
                    val mouthPath = Path().apply {
                        moveTo(faceCenterX - 5.5f * scale, faceCenterY + 13f * scale)
                        quadraticTo(
                            faceCenterX + 1.5f * scale, faceCenterY + 15.5f * scale,
                            faceCenterX + 7.5f * scale, faceCenterY + 12f * scale
                        )
                    }
                    drawPath(
                        path = mouthPath,
                        color = eyeColor.copy(alpha = 0.72f),
                        style = Stroke(width = 1.9f * scale, cap = StrokeCap.Round)
                    )

                    // Hand resting thoughtfully against chin
                    drawRoundRect(
                        color = skinColor,
                        topLeft = Offset(faceCenterX + 6f * scale, faceCenterY + 20f * scale),
                        size = Size(14f * scale, 10f * scale),
                        cornerRadius = CornerRadius(5f * scale, 5f * scale)
                    )
                    drawLine(
                        color = skinShadow,
                        start = Offset(faceCenterX + 10f * scale, faceCenterY + 24f * scale),
                        end = Offset(faceCenterX + 18f * scale, faceCenterY + 24f * scale),
                        strokeWidth = 1.2f * scale,
                        cap = StrokeCap.Round
                    )

                    // Floating animated thinking bubbles arching from head to paper
                    val bubbleBaseX = faceCenterX + 30f * scale
                    val bubbleBaseY = faceCenterY - 22f * scale
                    val bubbleDefs = listOf(
                        Triple(0f, 0f, 3.6f),
                        Triple(13f, -10f, 5.2f),
                        Triple(30f, -18f, 6.8f)
                    )
                    bubbleDefs.forEachIndexed { idx, (dx, dy, rad) ->
                        val pulse = 0.55f + 0.45f * sin((bubblePhase * 2f * Math.PI + idx * 1.4).toDouble()).toFloat()
                        val floatY = sin((bubblePhase * 2f * Math.PI + idx * 1.1).toDouble()).toFloat() * 2.5f * scale
                        drawCircle(
                            color = RoyalBlue.copy(alpha = 0.25f + 0.55f * pulse),
                            radius = rad * scale * (0.9f + 0.14f * pulse),
                            center = Offset(bubbleBaseX + dx * scale, bubbleBaseY + dy * scale + floatY)
                        )
                    }

                    // Sparkle / idea star above top bubble
                    val starAlpha = 0.4f + 0.6f * ((sin(bubblePhase * 2f * Math.PI) + 1.0) / 2.0).toFloat()
                    val starCenter = Offset(bubbleBaseX + 43f * scale, bubbleBaseY - 25f * scale)
                    drawLine(
                        color = AmberGold.copy(alpha = starAlpha),
                        start = Offset(starCenter.x - 4.5f * scale, starCenter.y),
                        end = Offset(starCenter.x + 4.5f * scale, starCenter.y),
                        strokeWidth = 2f * scale,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = AmberGold.copy(alpha = starAlpha),
                        start = Offset(starCenter.x, starCenter.y - 4.5f * scale),
                        end = Offset(starCenter.x, starCenter.y + 4.5f * scale),
                        strokeWidth = 2f * scale,
                        cap = StrokeCap.Round
                    )

                    // ---- RIGHT: PAPER & ANIMATED WRITING PEN ----
                    val paperW = 88f * scale
                    val paperH = 108f * scale
                    val paperLeft = w * 0.56f
                    val paperTop = h * 0.14f

                    // Paper drop shadow
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.08f),
                        topLeft = Offset(paperLeft + 3f * scale, paperTop + 4f * scale),
                        size = Size(paperW, paperH),
                        cornerRadius = CornerRadius(8f * scale, 8f * scale)
                    )
                    // Paper sheet
                    drawRoundRect(
                        color = paperBg,
                        topLeft = Offset(paperLeft, paperTop),
                        size = Size(paperW, paperH),
                        cornerRadius = CornerRadius(8f * scale, 8f * scale)
                    )
                    drawRoundRect(
                        color = paperBorder,
                        topLeft = Offset(paperLeft, paperTop),
                        size = Size(paperW, paperH),
                        cornerRadius = CornerRadius(8f * scale, 8f * scale),
                        style = Stroke(width = 1.4f * scale)
                    )
                    // Mini header accent on paper
                    drawRoundRect(
                        color = RoyalBlue,
                        topLeft = Offset(paperLeft + 10f * scale, paperTop + 12f * scale),
                        size = Size(32f * scale, 5f * scale),
                        cornerRadius = CornerRadius(2.5f * scale, 2.5f * scale)
                    )
                    drawRoundRect(
                        color = paperLineInactive,
                        topLeft = Offset(paperLeft + 10f * scale, paperTop + 21f * scale),
                        size = Size(48f * scale, 3f * scale),
                        cornerRadius = CornerRadius(1.5f * scale, 1.5f * scale)
                    )

                    // 4 animated ink lines being written by the moving nib
                    val lineStartX = paperLeft + 10f * scale
                    val lineLengths = listOf(66f, 62f, 68f, 44f)
                    val firstLineY = paperTop + 38f * scale
                    val lineSpacingY = 15f * scale

                    val activeLineIndex = writeCycle.toInt().coerceIn(0, 3)
                    val activeLineProgress = if (writeCycle >= 4f) 1f else (writeCycle - activeLineIndex).coerceIn(0f, 1f)

                    var nibX = lineStartX + lineLengths[activeLineIndex] * scale * activeLineProgress
                    var nibY = firstLineY + activeLineIndex * lineSpacingY

                    lineLengths.forEachIndexed { idx, lenDp ->
                        val ly = firstLineY + idx * lineSpacingY
                        val fullW = lenDp * scale
                        // Faint guide rule
                        drawLine(
                            color = paperLineInactive,
                            start = Offset(lineStartX, ly),
                            end = Offset(lineStartX + fullW, ly),
                            strokeWidth = 2.6f * scale,
                            cap = StrokeCap.Round
                        )
                        val progress = when {
                            idx < activeLineIndex || writeCycle >= 4f -> 1f
                            idx == activeLineIndex -> activeLineProgress
                            else -> 0f
                        }
                        if (progress > 0f) {
                            drawLine(
                                color = if (idx == activeLineIndex) RoyalBlueDark else eyeColor.copy(alpha = 0.72f),
                                start = Offset(lineStartX, ly),
                                end = Offset(lineStartX + fullW * progress, ly),
                                strokeWidth = 2.8f * scale,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Gentle handwriting bob on active stroke
                    val writingJitterY = if (writeCycle < 4f) sin((writeCycle * 22f).toDouble()).toFloat() * 1.6f * scale else 0f
                    nibY += writingJitterY

                    // Subtle glowing ink dot right at nib tip
                    drawCircle(
                        color = RoyalBlue.copy(alpha = 0.35f),
                        radius = 4.6f * scale,
                        center = Offset(nibX, nibY)
                    )
                    drawCircle(
                        color = RoyalBlue,
                        radius = 2.0f * scale,
                        center = Offset(nibX, nibY)
                    )

                    // Tilted fountain pen positioned with nib tip anchored at (nibX, nibY)
                    rotate(degrees = 38f, pivot = Offset(nibX, nibY)) {
                        // Gold nib tip
                        val nibPath = Path().apply {
                            moveTo(nibX, nibY)
                            lineTo(nibX - 4.5f * scale, nibY - 12f * scale)
                            lineTo(nibX + 4.5f * scale, nibY - 12f * scale)
                            close()
                        }
                        drawPath(nibPath, color = goldAccent)
                        // Nib center slit
                        drawLine(
                            color = eyeColor,
                            start = Offset(nibX, nibY),
                            end = Offset(nibX, nibY - 8f * scale),
                            strokeWidth = 0.9f * scale
                        )
                        // Pen ferrule ring
                        drawRect(
                            color = Color(0xFFFBBF24),
                            topLeft = Offset(nibX - 4.8f * scale, nibY - 15f * scale),
                            size = Size(9.6f * scale, 3f * scale)
                        )
                        // Pen barrel
                        drawRoundRect(
                            color = RoyalBlue,
                            topLeft = Offset(nibX - 5f * scale, nibY - 56f * scale),
                            size = Size(10f * scale, 41f * scale),
                            cornerRadius = CornerRadius(4f * scale, 4f * scale)
                        )
                        // Metallic clip highlight
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(nibX - 2f * scale, nibY - 51f * scale),
                            end = Offset(nibX - 2f * scale, nibY - 21f * scale),
                            strokeWidth = 1.6f * scale,
                            cap = StrokeCap.Round
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Crafting Your Letter$dots",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Analyzing details & writing cleanly for A4 PDF",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                LinearProgressIndicator(
                    color = RoyalBlue,
                    trackColor = RoyalBlueContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stageText.ifBlank { "Writing your professional letter..." },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
