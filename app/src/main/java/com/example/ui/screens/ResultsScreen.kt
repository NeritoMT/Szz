package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.GameResult
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JudgeGood
import com.example.ui.theme.JudgeMiss
import com.example.ui.theme.JudgeOk
import com.example.ui.theme.JudgePerfect
import com.example.ui.theme.LocalVisualTheme
import com.example.ui.theme.NeonGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ResultsScreen(
    result: GameResult,
    onRetry: () -> Unit,
    onChooseSong: () -> Unit
) {
    val palette = LocalVisualTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        if (result.failed) Color(0xFF3A0C16) else palette.accent.copy(alpha = 0.24f),
                        palette.background
                    ),
                    radius = 900f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 28.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + stars
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (result.failed) stringResource(R.string.failed_title) else stringResource(R.string.results_title),
                    style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 2.sp),
                    color = if (result.failed) JudgeMiss else palette.accent
                )
                Text(
                    text = "${result.song.name} · ${result.difficulty.labelEs} · ${result.playMode.labelEs}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(5) { i ->
                        val filled = i < result.stars
                        if (filled) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = NeonGold,
                                modifier = Modifier.size(34.dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_star_outline),
                                contentDescription = null,
                                tint = Color(0xFF394263),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    if (result.fullCombo) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NeonGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, NeonGold)
                        ) {
                            Text(
                                text = "FULL COMBO",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonGold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (result.cheatsUsed) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NeonGold.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, NeonGold.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = stringResource(R.string.badge_results_cheated),
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonGold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else if (!result.fullCombo && result.isNewHighScore) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.accent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, palette.accent)
                        ) {
                            Text(
                                text = "NUEVO RÉCORD",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Center scoreboard card
            Surface(
                modifier = Modifier.fillMaxWidth(0.88f),
                shape = RoundedCornerShape(20.dp),
                color = palette.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, palette.surfaceBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.label_score), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "%,d".format(result.score),
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.label_accuracy), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = "%.1f%%".format(result.accuracy),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = palette.accent
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.label_combo), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = "${result.maxCombo}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = NeonGold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(110.dp)
                            .background(palette.surfaceBorder)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JudgmentStatRow(stringResource(R.string.label_perfect), result.perfectCount, JudgePerfect)
                        JudgmentStatRow(stringResource(R.string.label_good), result.goodCount, JudgeGood)
                        JudgmentStatRow(stringResource(R.string.label_ok), result.okCount, JudgeOk)
                        JudgmentStatRow(stringResource(R.string.label_miss), result.missCount, JudgeMiss)
                    }
                }
            }

            // Bottom action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.height(52.dp).width(190.dp).testTag("results_retry_btn")
                ) {
                    Icon(painterResource(R.drawable.ic_replay), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_retry), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onChooseSong,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, palette.surfaceBorder),
                    modifier = Modifier.height(52.dp).width(220.dp).testTag("results_setlist_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_choose_song), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun JudgmentStatRow(label: String, count: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, RoundedCornerShape(3.dp))
            )
            Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
    }
}
