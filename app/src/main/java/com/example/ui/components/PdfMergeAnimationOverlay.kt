package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MergeProgressState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDark
import kotlin.math.roundToInt

/**
 * Full-screen animated progress overlay depicting multiple documents (Barua, Vyeti, CV)
 * smoothly sliding together and fusing into one unified PDF document.
 */
@Composable
fun PdfMergeAnimationOverlay(
    progress: MergeProgressState,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "pdf_merge_anim")

    // 0f -> 0.58f: documents slide inward from fan positions; 0.58f -> 0.85f: fuse into 1 PDF; 0.85f -> 1f: hold & shimmer
    val cycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "merge_cycle"
    )

    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    val mergeProgressRaw = ((cycle - 0.08f) / 0.52f).coerceIn(0f, 1f)
    val easedMerge = FastOutSlowInEasing.transform(mergeProgressRaw)
    val fusedVisibility = ((cycle - 0.52f) / 0.18f).coerceIn(0f, 1f) *
        (1f - ((cycle - 0.90f) / 0.10f).coerceIn(0f, 1f))
    val sourcesAlpha = (1f - ((cycle - 0.55f) / 0.14f).coerceIn(0f, 1f)).coerceIn(0f, 1f)

    val animatedFraction by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0.06f, 1f),
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "merge_bar_fraction"
    )
    val percent = (animatedFraction * 100f).roundToInt().coerceIn(1, 100)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xD9061A3A))
            .testTag("pdf_merge_progress_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Visual stage: 3 documents gliding into 1 glowing PDF
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Ambient radial glow behind the merging center
                    Box(
                        modifier = Modifier
                            .size(118.dp)
                            .scale(pulse)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        RoyalBlue.copy(alpha = 0.24f),
                                        Color(0xFF0F6466).copy(alpha = 0.10f),
                                        Color.Transparent
                                    )
                                ),
                                CircleShape
                            )
                    )

                    // Left card: Barua (Letter)
                    FloatingDocMiniCard(
                        label = "Barua",
                        accentColor = RoyalBlue,
                        modifier = Modifier
                            .offset {
                                val x = (-92f * (1f - easedMerge)).roundToInt()
                                val y = (-12f * (1f - easedMerge)).roundToInt()
                                IntOffset(x.dp.roundToPx(), y.dp.roundToPx())
                            }
                            .rotate(-14f * (1f - easedMerge))
                            .scale(1f - 0.16f * easedMerge)
                            .alpha(sourcesAlpha)
                    )

                    // Right card: CV
                    FloatingDocMiniCard(
                        label = "CV",
                        accentColor = AmberGold,
                        modifier = Modifier
                            .offset {
                                val x = (92f * (1f - easedMerge)).roundToInt()
                                val y = (-12f * (1f - easedMerge)).roundToInt()
                                IntOffset(x.dp.roundToPx(), y.dp.roundToPx())
                            }
                            .rotate(14f * (1f - easedMerge))
                            .scale(1f - 0.16f * easedMerge)
                            .alpha(sourcesAlpha)
                    )

                    // Center card: Vyeti (Certificates)
                    FloatingDocMiniCard(
                        label = "Vyeti",
                        accentColor = Color(0xFF0F6466),
                        modifier = Modifier
                            .offset {
                                val y = (22f * (1f - easedMerge)).roundToInt()
                                IntOffset(0, y.dp.roundToPx())
                            }
                            .scale(1f - 0.10f * easedMerge)
                            .alpha(sourcesAlpha)
                    )

                    // Resulting single unified PDF card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RoyalBlue,
                        shadowElevation = 10.dp,
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier
                            .size(width = 76.dp, height = 98.dp)
                            .scale(0.68f + 0.36f * fusedVisibility)
                            .alpha(fusedVisibility)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(RoyalBlueDark, RoyalBlue, Color(0xFF0F6466))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureAsPdf,
                                    contentDescription = "PDF moja",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "1 PDF",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp
                                    ),
                                    color = Color.White
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Inaunganisha Document...",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = progress.stageText.ifBlank { "Inachanganya Barua, Vyeti na CV kuwa PDF moja" },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (progress.currentFileName.isNotBlank()) {
                        Text(
                            text = progress.currentFileName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = RoyalBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { animatedFraction },
                        color = EmeraldGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (progress.totalPages > 0) {
                                "Ukurasa ${progress.currentPageGlobal} / ${progress.totalPages}"
                            } else {
                                "Inaandaa..."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = RoyalBlue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingDocMiniCard(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.7f)),
        shadowElevation = 6.dp,
        modifier = modifier.size(width = 62.dp, height = 80.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(accentColor, RoundedCornerShape(3.dp))
            )
            Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                ),
                color = accentColor,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(1.dp))
        }
    }
}
