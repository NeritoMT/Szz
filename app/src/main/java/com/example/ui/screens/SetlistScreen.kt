package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ChartFormat
import com.example.model.Difficulty
import com.example.model.GameSettings
import com.example.model.PlayMode
import com.example.model.SongBestRecord
import com.example.model.SongEntry
import com.example.ui.components.CheatsDialog
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FretGreen
import com.example.ui.theme.FretOrange
import com.example.ui.theme.FretRed
import com.example.ui.theme.FretYellow
import com.example.ui.theme.LocalVisualTheme
import com.example.ui.theme.NeonGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.roundToInt

@Composable
fun SetlistScreen(
    songs: List<SongEntry>,
    selectedSong: SongEntry?,
    selectedDifficulty: Difficulty,
    playMode: PlayMode,
    settings: GameSettings,
    bestRecordLookup: (String, Difficulty) -> SongBestRecord?,
    onBack: () -> Unit,
    onSelectSong: (SongEntry) -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onSelectMode: (PlayMode) -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onImportZip: () -> Unit,
    onImportFolder: () -> Unit,
    onDeleteSong: (SongEntry) -> Unit,
    onStartSong: () -> Unit
) {
    val palette = LocalVisualTheme.current
    var searchQuery by remember { mutableStateOf("") }
    var showImportOptions by remember { mutableStateOf(false) }
    var showCheats by remember { mutableStateOf(false) }

    val filteredSongs = remember(songs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) songs
        else songs.filter {
            it.name.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.charter.lowercase().contains(q)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(palette.surfaceHigh.copy(alpha = 0.72f), palette.background))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("setlist_back_btn")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextPrimary
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.setlist_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "${songs.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val cheatsActive = settings.cheats.hasAnyActive
                    IconButton(
                        onClick = { showCheats = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (cheatsActive) NeonGold.copy(alpha = 0.22f) else palette.surface)
                            .testTag("setlist_cheats_btn")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_awesome),
                            contentDescription = stringResource(R.string.cd_cheats),
                            tint = if (cheatsActive) NeonGold else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = { showImportOptions = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .testTag("setlist_import_options_btn")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tune),
                            contentDescription = stringResource(R.string.cd_import_options),
                            tint = palette.accent
                        )
                    }
                    OutlinedButton(
                        onClick = onImportFolder,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.surfaceBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(48.dp).testTag("setlist_import_folder_btn")
                    ) {
                        Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (settings.scanSubfolders) "Carpeta+" else "Carpeta",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = onImportZip,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.accentSecondary.copy(alpha = 0.8f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(48.dp).testTag("setlist_import_zip_btn")
                    ) {
                        Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar .zip", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 2-pane adaptive landscape layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left Pane: Search + Song list
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (songs.size > 4 || searchQuery.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_songs_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.surfaceBorder,
                                focusedContainerColor = palette.surface,
                                unfocusedContainerColor = palette.surface.copy(alpha = 0.8f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = palette.accent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setlist_search_input")
                        )
                    }

                    if (filteredSongs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sin resultados para \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(filteredSongs, key = { it.id }) { song ->
                                val isSelected = song.id == selectedSong?.id
                                val best = bestRecordLookup(song.id, selectedDifficulty)
                                    ?: song.availableDifficulties.mapNotNull { bestRecordLookup(song.id, it) }.maxByOrNull { it.highScore }
                                SongListRow(
                                    song = song,
                                    isSelected = isSelected,
                                    bestRecord = best,
                                    onClick = { onSelectSong(song) }
                                )
                            }
                        }
                    }
                }

                // Right Pane: Song details & Launch controls
                Surface(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = palette.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, palette.surfaceBorder)
                ) {
                    if (selectedSong == null) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.setlist_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextSecondary
                            )
                        }
                    } else {
                        SelectedSongDetailPane(
                            song = selectedSong,
                            selectedDifficulty = selectedDifficulty,
                            playMode = playMode,
                            bestRecord = bestRecordLookup(selectedSong.id, selectedDifficulty),
                            onSelectDifficulty = onSelectDifficulty,
                            onSelectMode = onSelectMode,
                            onDeleteSong = { onDeleteSong(selectedSong) },
                            onStartSong = onStartSong
                        )
                    }
                }
            }
        }

        if (showImportOptions) {
            ImportOptionsDialog(
                settings = settings,
                onDismiss = { showImportOptions = false },
                onUpdateSettings = onUpdateSettings,
                onChooseFolder = {
                    showImportOptions = false
                    onImportFolder()
                },
                onChooseZip = {
                    showImportOptions = false
                    onImportZip()
                }
            )
        }

        if (showCheats) {
            CheatsDialog(
                settings = settings,
                onDismiss = { showCheats = false },
                onUpdateSettings = onUpdateSettings
            )
        }
    }
}

@Composable
private fun ImportOptionsDialog(
    settings: GameSettings,
    onDismiss: () -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onChooseFolder: () -> Unit,
    onChooseZip: () -> Unit
) {
    val palette = LocalVisualTheme.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.accent,
        textContentColor = TextPrimary,
        title = {
            Text(
                text = stringResource(R.string.dialog_import_title),
                style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.sp)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.dialog_import_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                ImportToggleRow(
                    title = stringResource(R.string.label_scan_subfolders),
                    subtitle = stringResource(R.string.desc_scan_subfolders),
                    checked = settings.scanSubfolders,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(scanSubfolders = c) } }
                )
                ImportToggleRow(
                    title = stringResource(R.string.label_skip_duplicates),
                    subtitle = stringResource(R.string.desc_skip_duplicates),
                    checked = settings.skipDuplicates,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(skipDuplicates = c) } }
                )
                ImportToggleRow(
                    title = stringResource(R.string.label_import_covers),
                    subtitle = stringResource(R.string.desc_import_covers),
                    checked = settings.importCovers,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(importCovers = c) } }
                )
                if (settings.scanSubfolders) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.label_max_depth),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "${settings.maxSubfolderDepth} niveles",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                        }
                        Slider(
                            value = settings.maxSubfolderDepth.toFloat(),
                            onValueChange = { v -> onUpdateSettings { it.copy(maxSubfolderDepth = v.roundToInt().coerceIn(1, 8)) } },
                            valueRange = 1f..8f,
                            steps = 6,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = palette.surfaceBorder
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onChooseFolder,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dialog_choose_folder_btn")
                    ) {
                        Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_choose_folder), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onChooseZip,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.accentSecondary.copy(alpha = 0.8f)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dialog_choose_zip_btn")
                    ) {
                        Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_choose_zip), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.btn_close), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ImportToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SongListRow(
    song: SongEntry,
    isSelected: Boolean,
    bestRecord: SongBestRecord?,
    onClick: () -> Unit
) {
    val palette = LocalVisualTheme.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("song_row_${song.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) palette.surfaceHigh else palette.surface.copy(alpha = 0.72f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) palette.accent else palette.surfaceBorder.copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongCoverThumb(
                song = song,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = song.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) palette.accent else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (song.format == ChartFormat.CHART) palette.accent.copy(alpha = 0.16f) else palette.accentSecondary.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = if (song.format == ChartFormat.CHART) ".CHART" else ".MID",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (song.format == ChartFormat.CHART) palette.accent else palette.accentSecondary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${song.bpm.roundToInt()} BPM · ${formatDuration(song.durationSec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    if (bestRecord != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            repeat(bestRecord.stars.coerceIn(0, 5)) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = NeonGold, modifier = Modifier.size(12.dp))
                            }
                            if (bestRecord.fullCombo) {
                                Text(
                                    text = " FC",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NeonGold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedSongDetailPane(
    song: SongEntry,
    selectedDifficulty: Difficulty,
    playMode: PlayMode,
    bestRecord: SongBestRecord?,
    onSelectDifficulty: (Difficulty) -> Unit,
    onSelectMode: (PlayMode) -> Unit,
    onDeleteSong: () -> Unit,
    onStartSong: () -> Unit
) {
    val palette = LocalVisualTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header with cover art + metadata
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongCoverThumb(
                song = song,
                modifier = Modifier
                    .size(86.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Charter: ${song.charter}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Pistas: ${song.audioStems.keys.joinToString(", ").ifEmpty { "Sin audio" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!song.isBuiltIn) {
                IconButton(onClick = onDeleteSong, modifier = Modifier.testTag("delete_song_btn")) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_outline),
                        contentDescription = stringResource(R.string.label_delete_song),
                        tint = FretRed
                    )
                }
            }
        }

        // Difficulty selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "DIFICULTAD",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Difficulty.entries.forEach { diff ->
                    val available = diff in song.availableDifficulties
                    val selected = diff == selectedDifficulty && available
                    val accent = when (diff) {
                        Difficulty.EASY -> FretGreen
                        Difficulty.MEDIUM -> FretYellow
                        Difficulty.HARD -> FretOrange
                        Difficulty.EXPERT -> FretRed
                    }
                    Surface(
                        onClick = { if (available) onSelectDifficulty(diff) },
                        enabled = available,
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            selected -> accent.copy(alpha = 0.24f)
                            available -> palette.surfaceHigh
                            else -> palette.surface.copy(alpha = 0.4f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accent else palette.surfaceBorder.copy(alpha = if (available) 1f else 0.3f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("diff_chip_${diff.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = diff.shortCode,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) accent else if (available) TextPrimary else TextMuted
                            )
                            Text(
                                text = if (available) "${song.noteCounts[diff] ?: 0} notas" else "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Play mode toggle + best score summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PlayMode.entries.forEach { mode ->
                    val active = mode == playMode
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceHigh,
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.surfaceBorder),
                        modifier = Modifier.height(48.dp).testTag("mode_chip_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.labelEs,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) palette.accent else TextSecondary
                            )
                        }
                    }
                }
            }

            if (bestRecord != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${bestRecord.highScore} pts",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonGold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        repeat(5) { idx ->
                            if (idx < bestRecord.stars) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = NeonGold,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_star_outline),
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Sin récord aún",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // Start song CTA
        Button(
            onClick = onStartSong,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.background
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_song_button")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.btn_start_song),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, letterSpacing = 1.6.sp)
            )
        }
    }
}

@Composable
private fun SongCoverThumb(song: SongEntry, modifier: Modifier) {
    val coverModel: Any? = when {
        song.coverResId != null -> song.coverResId
        song.coverFilePath != null -> File(song.coverFilePath)
        else -> null
    }
    if (coverModel != null) {
        val preview = if (LocalInspectionMode.current && song.coverResId != null) {
            painterResource(song.coverResId)
        } else null
        AsyncImage(
            model = coverModel,
            contentDescription = stringResource(R.string.cd_album_cover),
            placeholder = preview,
            error = preview,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF1F2A56), Color(0xFF2E1242)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = stringResource(R.string.cd_album_cover),
                tint = LocalVisualTheme.current.accent,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

private fun formatDuration(sec: Double): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}
