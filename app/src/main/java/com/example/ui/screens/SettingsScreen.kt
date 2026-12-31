package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.RhythmAudioEngine
import com.example.model.GameSettings
import com.example.model.PlayMode
import com.example.model.defaultKeyBindings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FretRed
import com.example.ui.theme.LaneColors
import com.example.ui.theme.NeonGold
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StageSurface
import com.example.ui.theme.StageSurfaceBorder
import com.example.ui.theme.StageSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GameSettings,
    importedSongCount: Int,
    initialTab: Int,
    onBack: () -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onApplyFullscreen: (Boolean) -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit,
    onClearImported: () -> Unit
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val tabs = listOf("Juego", "Hitbox", "Audio", "Teclado", "Biblioteca")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A0D1A), ObsidianBg)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Top bar + tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = TextPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEachIndexed { idx, label ->
                        val active = idx == tab
                        Surface(
                            onClick = { tab = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) ElectricCyan.copy(alpha = 0.22f) else StageSurface,
                            border = BorderStroke(1.dp, if (active) ElectricCyan else StageSurfaceBorder),
                            modifier = Modifier.height(48.dp).testTag("settings_tab_$idx")
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) ElectricCyan else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Main content panel
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = StageSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, StageSurfaceBorder)
            ) {
                when (tab) {
                    0 -> GameplaySettingsTab(settings, onUpdateSettings, onApplyFullscreen)
                    1 -> HitboxSettingsTab(settings, onUpdateSettings)
                    2 -> CalibrationAndAudioTab(settings, onUpdateSettings)
                    3 -> KeyboardBindingsTab(settings, onUpdateSettings)
                    else -> LibrarySettingsTab(settings, importedSongCount, onUpdateSettings, onImportFolder, onImportZip, onClearImported)
                }
            }
        }
    }
}

@Composable
private fun GameplaySettingsTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onApplyFullscreen: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Modo de control", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("Táctil: pulsa el carril. Clásico: trastes + zona de rasgueo.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayMode.entries.forEach { mode ->
                    val active = settings.playMode == mode
                    Surface(
                        onClick = { onUpdateSettings { it.copy(playMode = mode) } },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) ElectricCyan.copy(alpha = 0.22f) else StageSurfaceHigh,
                        border = BorderStroke(1.dp, if (active) ElectricCyan else StageSurfaceBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                            Text(mode.labelEs, style = MaterialTheme.typography.labelLarge, color = if (active) ElectricCyan else TextSecondary)
                        }
                    }
                }
            }
        }

        LabeledSlider(
            label = stringResource(R.string.label_speed),
            valueText = "%.2f×".format(settings.highwaySpeed),
            value = settings.highwaySpeed,
            range = 0.8f..2.5f,
            onChange = { v -> onUpdateSettings { it.copy(highwaySpeed = v) } }
        )

        ToggleRow(
            title = stringResource(R.string.label_no_fail),
            subtitle = "Evita perder la canción aunque el medidor de rock llegue a cero.",
            checked = settings.noFail,
            onCheckedChange = { c -> onUpdateSettings { it.copy(noFail = c) } }
        )

        ToggleRow(
            title = "Modo inmersivo pantalla completa",
            subtitle = "Oculta barra de estado y barra de navegación en Android.",
            checked = settings.immersiveFullscreen,
            onCheckedChange = { c ->
                onUpdateSettings { it.copy(immersiveFullscreen = c) }
                onApplyFullscreen(c)
            }
        )
    }
}

@Composable
private fun HitboxSettingsTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(
            modifier = Modifier.weight(0.55f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LabeledSlider(
                label = stringResource(R.string.label_hitbox_height),
                valueText = "${(settings.hitboxHeightFraction * 100).roundToInt()}%",
                value = settings.hitboxHeightFraction,
                range = 0.18f..0.48f,
                onChange = { v -> onUpdateSettings { it.copy(hitboxHeightFraction = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_hitbox_size),
                valueText = "${(settings.hitboxSizeScale * 100).roundToInt()}%",
                value = settings.hitboxSizeScale,
                range = 0.75f..1.30f,
                onChange = { v -> onUpdateSettings { it.copy(hitboxSizeScale = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_hitbox_opacity),
                valueText = "${(settings.hitboxOpacity * 100).roundToInt()}%",
                value = settings.hitboxOpacity,
                range = 0f..0.85f,
                onChange = { v -> onUpdateSettings { it.copy(hitboxOpacity = v) } }
            )
            ToggleRow(
                title = stringResource(R.string.label_hitbox_borders),
                subtitle = "Dibuja contornos brillantes en las 5 zonas táctiles.",
                checked = settings.showHitboxBorders,
                onCheckedChange = { c -> onUpdateSettings { it.copy(showHitboxBorders = c) } }
            )
        }

        // Live interactive hitbox preview
        Box(
            modifier = Modifier
                .weight(0.45f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianBg)
                .border(1.dp, StageSurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Text(
                text = "VISTA PREVIA DE HITBOX",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(settings.hitboxHeightFraction.coerceIn(0.18f, 0.48f))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LaneColors.forEachIndexed { i, col ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(col.copy(alpha = settings.hitboxOpacity.coerceIn(0f, 0.85f)))
                            .then(
                                if (settings.showHitboxBorders) {
                                    Modifier.border(1.5.dp, col.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${i + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalibrationAndAudioTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    var calibrating by remember { mutableStateOf(false) }
    var lastBeatMs by remember { mutableLongStateOf(0L) }
    var beatPulse by remember { mutableStateOf(false) }
    val samples = remember { mutableStateListOf<Long>() }

    LaunchedEffect(calibrating) {
        if (!calibrating) return@LaunchedEffect
        var beatNum = 0
        while (calibrating) {
            lastBeatMs = System.currentTimeMillis()
            beatPulse = true
            RhythmAudioEngine.playCalibrationTick(isAccent = beatNum % 4 == 0)
            beatNum++
            delay(100)
            beatPulse = false
            delay(400) // 120 BPM
        }
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Left: Audio offset + Interactive metronome calibrator
        Column(
            modifier = Modifier.weight(0.5f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LabeledSlider(
                label = stringResource(R.string.label_offset),
                valueText = "${settings.audioOffsetMs} ms",
                value = settings.audioOffsetMs.toFloat(),
                range = -300f..300f,
                onChange = { v -> onUpdateSettings { it.copy(audioOffsetMs = v.roundToInt()) } }
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StageSurfaceHigh,
                border = BorderStroke(1.dp, if (beatPulse) ElectricCyan else StageSurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("CALIBRADOR POR TOQUE (120 BPM)", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Text(
                        text = if (samples.isEmpty()) "Pulsa INICIAR y toca al ritmo del clic."
                        else "Promedio medido: ${samples.average().roundToInt()} ms (${samples.size}/8)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (!calibrating) samples.clear()
                                calibrating = !calibrating
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (calibrating) NeonGold else ElectricCyan, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(if (calibrating) "DETENER" else "INICIAR", style = MaterialTheme.typography.labelLarge)
                        }
                        if (calibrating) {
                            Button(
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    val diff = now - lastBeatMs
                                    val signed = if (diff > 250L) diff - 500L else diff
                                    samples.add(signed.coerceIn(-250L, 250L))
                                    if (samples.size >= 8) {
                                        val avg = samples.average().roundToInt().coerceIn(-300, 300)
                                        onUpdateSettings { it.copy(audioOffsetMs = avg) }
                                        calibrating = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("calibration_tap_btn")
                            ) {
                                Icon(Icons.Default.TouchApp, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("TOCAR", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Right: Stem volumes
        Column(
            modifier = Modifier.weight(0.5f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("VOLUMEN POR PISTAS", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            LabeledSlider("Volumen maestro", "${(settings.masterVolume * 100).roundToInt()}%", settings.masterVolume, 0f..1f) { v ->
                onUpdateSettings { it.copy(masterVolume = v) }
            }
            LabeledSlider("Pista base (song)", "${(settings.songStemVolume * 100).roundToInt()}%", settings.songStemVolume, 0f..1f) { v ->
                onUpdateSettings { it.copy(songStemVolume = v) }
            }
            LabeledSlider("Guitarra (guitar)", "${(settings.guitarStemVolume * 100).roundToInt()}%", settings.guitarStemVolume, 0f..1f) { v ->
                onUpdateSettings { it.copy(guitarStemVolume = v) }
            }
            LabeledSlider("Batería / Bajo (drums/bass)", "${(settings.drumsStemVolume * 100).roundToInt()}%", settings.drumsStemVolume, 0f..1f) { v ->
                onUpdateSettings { it.copy(drumsStemVolume = v) }
            }
        }
    }
}

@Composable
private fun KeyboardBindingsTab(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    var waitingFor by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(waitingFor) {
        if (waitingFor != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { ev ->
                val target = waitingFor ?: return@onKeyEvent false
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                val code = ev.nativeKeyEvent.keyCode
                if (code == KeyEvent.KEYCODE_UNKNOWN) return@onKeyEvent false
                onUpdateSettings { s ->
                    val kb = s.keyBindings
                    val updated = when (target) {
                        "fret0", "fret1", "fret2", "fret3", "fret4" -> {
                            val idx = target.last().digitToInt()
                            kb.copy(fretCodes = kb.fretCodes.toMutableList().apply { this[idx] = code })
                        }
                        "strumUp" -> kb.copy(strumUpCode = code)
                        "strumDown" -> kb.copy(strumDownCode = code)
                        "star" -> kb.copy(starPowerCode = code)
                        "pause" -> kb.copy(pauseCode = code)
                        else -> kb
                    }
                    s.copy(keyBindings = updated)
                }
                waitingFor = null
                true
            }
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (waitingFor != null) "Pulsa cualquier tecla física para asignar..." else "Toca un botón para reasignar una tecla del teclado externo.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (waitingFor != null) ElectricCyan else TextSecondary
            )
            OutlinedButton(
                onClick = { onUpdateSettings { it.copy(keyBindings = defaultKeyBindings()) } },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Restablecer", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            }
        }

        val items = listOf(
            Triple("fret0", "Traste 1 (Verde)", settings.keyBindings.fretCodes[0]),
            Triple("fret1", "Traste 2 (Rojo)", settings.keyBindings.fretCodes[1]),
            Triple("fret2", "Traste 3 (Amarillo)", settings.keyBindings.fretCodes[2]),
            Triple("fret3", "Traste 4 (Azul)", settings.keyBindings.fretCodes[3]),
            Triple("fret4", "Traste 5 (Naranja)", settings.keyBindings.fretCodes[4]),
            Triple("strumUp", "Rasgueo arriba", settings.keyBindings.strumUpCode),
            Triple("strumDown", "Rasgueo abajo", settings.keyBindings.strumDownCode),
            Triple("star", "Poder Estrella", settings.keyBindings.starPowerCode),
            Triple("pause", "Pausa", settings.keyBindings.pauseCode)
        )

        items.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowItems.forEach { (id, label, keyCode) ->
                    val listening = waitingFor == id
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clickable { waitingFor = if (listening) null else id },
                        shape = RoundedCornerShape(12.dp),
                        color = if (listening) ElectricCyan.copy(alpha = 0.2f) else StageSurfaceHigh,
                        border = BorderStroke(1.dp, if (listening) ElectricCyan else StageSurfaceBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(
                                text = if (listening) "..." else KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (listening) ElectricCyan else TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = StageSurfaceBorder
            )
        )
    }
}

@Composable
private fun ToggleRow(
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
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LibrarySettingsTab(
    settings: GameSettings,
    importedSongCount: Int,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit,
    onClearImported: () -> Unit
) {
    var showConfirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ToggleRow(
            title = stringResource(R.string.label_scan_subfolders),
            subtitle = stringResource(R.string.desc_scan_subfolders),
            checked = settings.scanSubfolders,
            onCheckedChange = { c -> onUpdateSettings { it.copy(scanSubfolders = c) } }
        )
        ToggleRow(
            title = stringResource(R.string.label_skip_duplicates),
            subtitle = stringResource(R.string.desc_skip_duplicates),
            checked = settings.skipDuplicates,
            onCheckedChange = { c -> onUpdateSettings { it.copy(skipDuplicates = c) } }
        )
        ToggleRow(
            title = stringResource(R.string.label_import_covers),
            subtitle = stringResource(R.string.desc_import_covers),
            checked = settings.importCovers,
            onCheckedChange = { c -> onUpdateSettings { it.copy(importCovers = c) } }
        )
        if (settings.scanSubfolders) {
            LabeledSlider(
                label = stringResource(R.string.label_max_depth),
                valueText = "${settings.maxSubfolderDepth} niveles",
                value = settings.maxSubfolderDepth.toFloat(),
                range = 1f..8f,
                onChange = { v -> onUpdateSettings { it.copy(maxSubfolderDepth = v.roundToInt().coerceIn(1, 8)) } }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onImportFolder,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                modifier = Modifier.height(48.dp).testTag("library_import_folder_btn")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.btn_choose_folder), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onImportZip,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.8f)),
                modifier = Modifier.height(48.dp).testTag("library_import_zip_btn")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.btn_choose_zip), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Importadas: $importedSongCount",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            OutlinedButton(
                onClick = { showConfirmClear = true },
                enabled = importedSongCount > 0,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (importedSongCount > 0) FretRed.copy(alpha = 0.7f) else StageSurfaceBorder),
                modifier = Modifier.height(48.dp).testTag("library_clear_btn")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = if (importedSongCount > 0) FretRed else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.btn_clear_library),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (importedSongCount > 0) FretRed else TextMuted
                )
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            containerColor = StageSurface,
            titleContentColor = FretRed,
            textContentColor = TextPrimary,
            title = { Text(stringResource(R.string.confirm_clear_title)) },
            text = { Text(stringResource(R.string.confirm_clear_body), color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClear = false
                        onClearImported()
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.btn_clear_library), color = FretRed, style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmClear = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.btn_cancel), color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}
