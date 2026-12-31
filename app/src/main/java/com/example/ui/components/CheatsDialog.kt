package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CheatSettings
import com.example.model.GameSettings
import com.example.model.NoteModifier
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonGold
import com.example.ui.theme.StageSurface
import com.example.ui.theme.StageSurfaceBorder
import com.example.ui.theme.StageSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

private val SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)

@Composable
fun CheatsDialog(
    settings: GameSettings,
    onDismiss: () -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    val cheats = settings.cheats

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StageSurface,
        titleContentColor = NeonGold,
        textContentColor = TextPrimary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NeonGold, modifier = Modifier.size(22.dp))
                Text(
                    text = stringResource(R.string.dialog_cheats_title),
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.2.sp)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (cheats.isScoreAssisting) NeonGold.copy(alpha = 0.14f) else StageSurfaceHigh,
                    border = BorderStroke(1.dp, if (cheats.isScoreAssisting) NeonGold.copy(alpha = 0.5f) else StageSurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.cheats_unranked_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cheats.isScoreAssisting) NeonGold else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                CheatToggleRow(
                    title = stringResource(R.string.cheat_autoplay),
                    subtitle = stringResource(R.string.cheat_autoplay_desc),
                    checked = cheats.autoplay,
                    tag = "cheat_toggle_autoplay",
                    onCheckedChange = { c -> onUpdateSettings { it.copy(cheats = it.cheats.copy(autoplay = c)) } }
                )
                CheatToggleRow(
                    title = stringResource(R.string.cheat_infinite_sp),
                    subtitle = stringResource(R.string.cheat_infinite_sp_desc),
                    checked = cheats.infiniteStarPower,
                    tag = "cheat_toggle_inf_sp",
                    onCheckedChange = { c -> onUpdateSettings { it.copy(cheats = it.cheats.copy(infiniteStarPower = c)) } }
                )
                CheatToggleRow(
                    title = stringResource(R.string.cheat_wide_window),
                    subtitle = stringResource(R.string.cheat_wide_window_desc),
                    checked = cheats.wideWindow,
                    tag = "cheat_toggle_wide",
                    onCheckedChange = { c -> onUpdateSettings { it.copy(cheats = it.cheats.copy(wideWindow = c)) } }
                )
                CheatToggleRow(
                    title = stringResource(R.string.cheat_mirror),
                    subtitle = stringResource(R.string.cheat_mirror_desc),
                    checked = cheats.mirrorLanes,
                    tag = "cheat_toggle_mirror",
                    onCheckedChange = { c -> onUpdateSettings { it.copy(cheats = it.cheats.copy(mirrorLanes = c)) } }
                )
                CheatToggleRow(
                    title = stringResource(R.string.label_no_fail),
                    subtitle = "Evita fallar aunque el medidor de rock llegue a cero.",
                    checked = settings.noFail,
                    tag = "cheat_toggle_nofail",
                    onCheckedChange = { c -> onUpdateSettings { it.copy(noFail = c) } }
                )

                // Note modifier selector (mutually exclusive)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.cheat_note_mode).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NoteModifier.entries.forEach { mod ->
                            val active = cheats.noteModifier == mod
                            Surface(
                                onClick = {
                                    onUpdateSettings { it.copy(cheats = it.cheats.copy(noteModifier = mod)) }
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) ElectricCyan.copy(alpha = 0.22f) else StageSurfaceHigh,
                                border = BorderStroke(1.dp, if (active) ElectricCyan else StageSurfaceBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cheat_mod_${mod.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = mod.labelEs,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (active) ElectricCyan else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Song playback speed selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.cheat_song_speed).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SPEED_PRESETS.forEach { rate ->
                            val active = abs(cheats.songSpeed - rate) < 0.01f
                            val label = if (rate == 1.0f) "1×" else "${rate}×"
                            Surface(
                                onClick = {
                                    onUpdateSettings { it.copy(cheats = it.cheats.copy(songSpeed = rate)) }
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) NeonGold.copy(alpha = 0.22f) else StageSurfaceHigh,
                                border = BorderStroke(1.dp, if (active) NeonGold else StageSurfaceBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cheat_speed_${(rate * 100).toInt()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) NeonGold else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (cheats.hasAnyActive) {
                TextButton(
                    onClick = { onUpdateSettings { it.copy(cheats = CheatSettings()) } },
                    modifier = Modifier.height(48.dp).testTag("cheats_reset_btn")
                ) {
                    Text(
                        text = stringResource(R.string.btn_cheats_reset),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonGold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(
                    text = stringResource(R.string.btn_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
            }
        }
    )
}

@Composable
private fun CheatToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
