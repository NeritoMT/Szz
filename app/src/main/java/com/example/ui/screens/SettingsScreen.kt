package com.example.ui.screens

import android.graphics.BitmapFactory
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.RhythmAudioEngine
import com.example.model.CloneHeroTheme
import com.example.model.GameSettings
import com.example.model.GemStyle
import com.example.model.NoteType
import com.example.model.PlayMode
import com.example.model.VisualThemeId
import com.example.model.defaultKeyBindings
import com.example.ui.components.drawHighwayRails
import com.example.ui.components.drawPerspectiveHighway
import com.example.ui.components.drawStyledGem
import com.example.ui.components.drawThemeFlame
import com.example.ui.components.rememberThemeBitmaps
import com.example.ui.theme.FretRed
import com.example.ui.theme.LaneColors
import com.example.ui.theme.LocalVisualTheme
import com.example.ui.theme.NeonGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.visualThemePalette
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GameSettings,
    importedSongCount: Int,
    importedThemes: List<CloneHeroTheme>,
    initialTab: Int,
    onBack: () -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onApplyFullscreen: (Boolean) -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit,
    onClearImported: () -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onImportThemeFile: () -> Unit,
    onImportThemeFolder: () -> Unit,
    onSelectCustomTheme: (String?) -> Unit,
    onDeleteCustomTheme: (String) -> Unit
) {
    val palette = LocalVisualTheme.current
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) }
    val tabs = listOf("Juego", "Estilo", "Hitbox", "Audio", "Teclado", "Biblioteca")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.surfaceHigh.copy(alpha = 0.72f), palette.background)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Top bar + scrollable tabs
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

                Spacer(Modifier.width(12.dp))

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val active = idx == tab
                        Surface(
                            onClick = { tab = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) palette.accent.copy(alpha = 0.22f) else palette.surface,
                            border = BorderStroke(1.dp, if (active) palette.accent else palette.surfaceBorder),
                            modifier = Modifier.height(48.dp).testTag("settings_tab_$idx")
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) palette.accent else TextSecondary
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
                color = palette.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, palette.surfaceBorder)
            ) {
                when (tab) {
                    0 -> GameplaySettingsTab(settings, onUpdateSettings, onApplyFullscreen)
                    1 -> StyleSettingsTab(
                        settings = settings,
                        importedThemes = importedThemes,
                        onUpdateSettings = onUpdateSettings,
                        onPickBackground = onPickBackground,
                        onClearBackground = onClearBackground,
                        onImportThemeFile = onImportThemeFile,
                        onImportThemeFolder = onImportThemeFolder,
                        onSelectCustomTheme = onSelectCustomTheme,
                        onDeleteCustomTheme = onDeleteCustomTheme
                    )
                    2 -> HitboxSettingsTab(settings, onUpdateSettings)
                    3 -> CalibrationAndAudioTab(settings, onUpdateSettings)
                    4 -> KeyboardBindingsTab(settings, onUpdateSettings)
                    else -> LibrarySettingsTab(settings, importedSongCount, onUpdateSettings, onImportFolder, onImportZip, onClearImported)
                }
            }
        }
    }
}

@Composable
private fun StyleSettingsTab(
    settings: GameSettings,
    importedThemes: List<CloneHeroTheme>,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onImportThemeFile: () -> Unit,
    onImportThemeFolder: () -> Unit,
    onSelectCustomTheme: (String?) -> Unit,
    onDeleteCustomTheme: (String) -> Unit
) {
    val palette = LocalVisualTheme.current
    val themeBitmaps = rememberThemeBitmaps(palette)
    val galleryBgPath = settings.customBackgroundPath
    val customBgFile = remember(galleryBgPath, palette.backgroundImagePath) {
        val candidate = palette.backgroundImagePath?.takeIf { it.isNotBlank() } ?: galleryBgPath?.takeIf { it.isNotBlank() }
        candidate?.let { File(it) }?.takeIf { it.exists() }
    }
    val hasGalleryBg = !galleryBgPath.isNullOrBlank() && File(galleryBgPath).exists()
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_stage_bg_1798689822554)
    } else null

    Row(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left: Gem style, Built-in Themes, Clone Hero / GHLarp Theme Importer, Parts, Background
        Column(
            modifier = Modifier.weight(0.59f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Gem styles
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_gem_style).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GemStyle.entries.forEach { style ->
                        val active = settings.gemStyle == style
                        Surface(
                            onClick = { onUpdateSettings { it.copy(gemStyle = style) } },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) palette.accent.copy(alpha = 0.22f) else palette.surfaceHigh,
                            border = BorderStroke(1.dp, if (active) palette.accent else palette.surfaceBorder),
                            modifier = Modifier.height(48.dp).testTag("gem_style_${style.name.lowercase()}")
                        ) {
                            Box(Modifier.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = style.labelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) palette.accent else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 2. Built-in Visual themes
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_visual_theme).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualThemeId.entries.forEach { themeId ->
                        val swatch = visualThemePalette(themeId)
                        val active = settings.activeCustomThemeId == null && settings.visualTheme == themeId
                        Surface(
                            onClick = {
                                onUpdateSettings {
                                    it.copy(visualTheme = themeId, activeCustomThemeId = null)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = swatch.surface,
                            border = BorderStroke(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) swatch.accent else swatch.surfaceBorder
                            ),
                            modifier = Modifier.height(48.dp).testTag("theme_${themeId.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(swatch.accent)
                                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                )
                                Text(
                                    text = themeId.labelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) swatch.accent else TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 3. Clone Hero / GHLarp Theme Compatibility Importer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceHigh.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, palette.surfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.label_ch_themes).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                        if (settings.activeCustomThemeId != null) {
                            TextButton(
                                onClick = { onSelectCustomTheme(null) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_use_builtin_theme),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.desc_ch_themes),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onImportThemeFile,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.background
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("style_import_theme_file_btn")
                        ) {
                            Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.btn_import_theme_file),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onImportThemeFolder,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("style_import_theme_folder_btn")
                        ) {
                            Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.btn_import_theme_folder),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (importedThemes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            importedThemes.forEach { chTheme ->
                                val active = settings.activeCustomThemeId == chTheme.id
                                Surface(
                                    onClick = { onSelectCustomTheme(chTheme.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) palette.accent.copy(alpha = 0.16f) else palette.surface,
                                    border = BorderStroke(1.dp, if (active) palette.accent else palette.surfaceBorder),
                                    modifier = Modifier.fillMaxWidth().testTag("ch_theme_${chTheme.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                chTheme.laneColorsArgb.forEach { argb ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(Color(argb))
                                                    )
                                                }
                                            }
                                            Column {
                                                Text(
                                                    text = chTheme.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (active) palette.accent else TextPrimary
                                                )
                                                val extras = (listOf(chTheme.sourceType) + chTheme.visualFeatureLabelsEs())
                                                    .joinToString(" · ")
                                                Text(
                                                    text = if (chTheme.visualFeatureLabelsEs().isEmpty()) {
                                                        "${chTheme.sourceType} · Sin texturas/colores"
                                                    } else extras,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (chTheme.visualFeatureLabelsEs().isEmpty()) Color(0xFFFFB74D) else TextMuted
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeleteCustomTheme(chTheme.id) },
                                            modifier = Modifier.testTag("delete_ch_theme_${chTheme.id}")
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_delete_outline),
                                                contentDescription = stringResource(R.string.cd_delete_theme),
                                                tint = FretRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. GHLarp visual part toggles
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_ghlarp_parts).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PartToggleChip(
                        label = stringResource(R.string.part_hit_flames),
                        checked = settings.showHitFlames,
                        onToggle = { onUpdateSettings { it.copy(showHitFlames = !it.showHitFlames) } }
                    )
                    PartToggleChip(
                        label = stringResource(R.string.part_highway_rails),
                        checked = settings.showHighwayRails,
                        onToggle = { onUpdateSettings { it.copy(showHighwayRails = !it.showHighwayRails) } }
                    )
                    PartToggleChip(
                        label = stringResource(R.string.part_highway_backing),
                        checked = settings.showHighwayBacking,
                        onToggle = { onUpdateSettings { it.copy(showHighwayBacking = !it.showHighwayBacking) } }
                    )
                    PartToggleChip(
                        label = stringResource(R.string.part_beat_lines),
                        checked = settings.showBeatLines,
                        onToggle = { onUpdateSettings { it.copy(showBeatLines = !it.showBeatLines) } }
                    )
                    PartToggleChip(
                        label = stringResource(R.string.part_sustains),
                        checked = settings.showSustains,
                        onToggle = { onUpdateSettings { it.copy(showSustains = !it.showSustains) } }
                    )
                }
            }

            // 5. Custom background image picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_custom_bg).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPickBackground,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.background
                        ),
                        modifier = Modifier.height(48.dp).testTag("style_pick_bg_btn")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_folder_open),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_pick_bg), style = MaterialTheme.typography.labelLarge)
                    }
                    if (hasGalleryBg) {
                        OutlinedButton(
                            onClick = onClearBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.surfaceBorder),
                            modifier = Modifier.height(48.dp).testTag("style_reset_bg_btn")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_replay),
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_reset_bg), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        }
                    }
                }
            }

            LabeledSlider(
                label = stringResource(R.string.label_bg_dim),
                valueText = "${(settings.backgroundDim * 100).roundToInt()}%",
                value = settings.backgroundDim,
                range = 0.2f..0.92f,
                onChange = { v -> onUpdateSettings { it.copy(backgroundDim = v) } }
            )

            ToggleRow(
                title = stringResource(R.string.label_bg_on_menu),
                subtitle = stringResource(R.string.desc_bg_on_menu),
                checked = settings.applyBgToMenu,
                onCheckedChange = { c -> onUpdateSettings { it.copy(applyBgToMenu = c) } }
            )
        }

        // Right: Live preview of selected background + theme highway + rails + flames + gem style
        Box(
            modifier = Modifier
                .weight(0.41f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.background)
                .border(1.5.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
        ) {
            AsyncImage(
                model = customBgFile ?: R.drawable.img_stage_bg_1798689822554,
                contentDescription = stringResource(R.string.cd_stage_bg),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background.copy(alpha = settings.backgroundDim.coerceIn(0.2f, 0.92f)))
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas
                val cx = w * 0.5f
                val topY = h * 0.14f
                val botY = h
                val topHw = w * 0.18f
                val botHw = w * 0.44f

                val deck = Path().apply {
                    moveTo(cx - topHw, topY)
                    lineTo(cx + topHw, topY)
                    lineTo(cx + botHw, botY)
                    lineTo(cx - botHw, botY)
                    close()
                }
                fun previewHalfWidthAtY(y: Float): Float {
                    val t = ((y - topY) / (botY - topY)).coerceIn(0f, 1f)
                    return topHw + (botHw - topHw) * t
                }
                if (settings.showHighwayBacking) {
                    drawPath(
                        path = deck,
                        brush = Brush.verticalGradient(
                            colors = listOf(palette.deckTop, palette.deckMid, palette.deckBottom),
                            startY = topY,
                            endY = botY
                        )
                    )
                    themeBitmaps.highway?.let { hwBmp ->
                        if (hwBmp.width > 0 && hwBmp.height > 0) {
                            drawPerspectiveHighway(
                                bmp = hwBmp,
                                deckPath = deck,
                                centerX = cx,
                                topY = topY,
                                bottomY = botY,
                                halfWidthAtY = ::previewHalfWidthAtY,
                                scrollPhase = 0.25f
                            )
                        }
                    }
                    for (i in 1..4) {
                        val tx = cx - topHw + topHw * 2f * (i / 5f)
                        val bx = cx - botHw + botHw * 2f * (i / 5f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.16f),
                            start = Offset(tx, topY),
                            end = Offset(bx, botY),
                            strokeWidth = 1.4f
                        )
                    }
                }
                if (settings.showBeatLines) {
                    for (step in listOf(0.30f, 0.50f, 0.72f)) {
                        val y = topY + (botY - topY) * step
                        val hw = previewHalfWidthAtY(y)
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(cx - hw, y),
                            end = Offset(cx + hw, y),
                            strokeWidth = 1.6f
                        )
                    }
                }
                if (settings.showHighwayRails) {
                    drawHighwayRails(
                        centerX = cx,
                        topHalfW = topHw,
                        bottomHalfW = botHw,
                        topY = topY,
                        bottomY = botY,
                        railColor = palette.railColor,
                        leftBmp = themeBitmaps.sidebarLeft,
                        rightBmp = themeBitmaps.sidebarRight
                    )
                }

                fun previewLaneX(lane: Int, y: Float): Float {
                    val hw = previewHalfWidthAtY(y)
                    val lw = (hw * 2f) / 5f
                    return cx - hw + lw * (lane + 0.5f)
                }

                // Back row: Star Power + TAP preview
                val backY = h * 0.36f
                val backRx = w * 0.052f
                val backRy = backRx * 0.48f
                val backSpBmp = themeBitmaps.spNotes.getOrNull(1)
                    ?: themeBitmaps.spNotes.firstOrNull { it != null }
                if (backSpBmp != null) {
                    val dw = (backRx * 2.28f).roundToInt().coerceAtLeast(4)
                    val aspect = backSpBmp.height.toFloat() / backSpBmp.width.coerceAtLeast(1)
                    val dh = (dw * aspect).roundToInt().coerceIn((backRy * 1.9f).roundToInt().coerceAtLeast(4), (dw * 1.25f).roundToInt())
                    drawImage(
                        backSpBmp,
                        dstOffset = IntOffset((previewLaneX(1, backY) - dw * 0.5f).roundToInt(), (backY - dh * 0.52f).roundToInt()),
                        dstSize = IntSize(dw, dh)
                    )
                } else {
                    drawStyledGem(
                        style = settings.gemStyle,
                        center = Offset(previewLaneX(1, backY), backY),
                        rx = backRx,
                        ry = backRy,
                        color = palette.starPowerColor,
                        type = NoteType.STRUM,
                        isStarPhrase = true,
                        accentColor = palette.accent
                    )
                }
                val backTapBmp = themeBitmaps.tapNotes.getOrNull(3) ?: themeBitmaps.notes.getOrNull(3)
                if (backTapBmp != null) {
                    val dw = (backRx * 2.25f).roundToInt().coerceAtLeast(4)
                    val dh = (dw * (backTapBmp.height.toFloat() / backTapBmp.width.coerceAtLeast(1))).roundToInt().coerceIn(4, dw * 2)
                    drawImage(backTapBmp, dstOffset = IntOffset((previewLaneX(3, backY) - dw * 0.5f).roundToInt(), (backY - dh * 0.5f).roundToInt()), dstSize = IntSize(dw, dh))
                } else {
                    drawStyledGem(
                        style = settings.gemStyle,
                        center = Offset(previewLaneX(3, backY), backY),
                        rx = backRx,
                        ry = backRy,
                        color = palette.laneColors[3],
                        type = NoteType.TAP,
                        isStarPhrase = false,
                        accentColor = palette.accent
                    )
                }

                // Front row: all 5 lane colors showcasing custom sprites or selected gem style + flame preview
                val frontY = h * 0.69f
                val frontRx = w * 0.068f
                val frontRy = frontRx * 0.48f
                if (settings.showHitFlames) {
                    drawThemeFlame(
                        customBmp = themeBitmaps.flame,
                        centerX = previewLaneX(2, frontY),
                        baseY = frontY + 4f,
                        radiusX = frontRx * 1.25f,
                        height = frontRx * 2.4f,
                        intensity = 0.92f,
                        wobble = 0.35f,
                        outerColor = palette.flameColor
                    )
                }
                for (lane in 0..4) {
                    val noteType = when (lane) {
                        1 -> NoteType.HOPO
                        3 -> NoteType.TAP
                        else -> NoteType.STRUM
                    }
                    val lx = previewLaneX(lane, frontY)
                    val customFret = themeBitmaps.frets.getOrNull(lane)
                    if (customFret != null) {
                        val fw = (frontRx * 2.35f).roundToInt().coerceAtLeast(4)
                        val fh = (fw * (customFret.height.toFloat() / customFret.width.coerceAtLeast(1))).roundToInt().coerceIn(4, fw * 2)
                        drawImage(customFret, dstOffset = IntOffset((lx - fw * 0.5f).roundToInt(), (frontY - fh * 0.5f).roundToInt()), dstSize = IntSize(fw, fh), alpha = 0.65f)
                    }
                    val customGem = when (noteType) {
                        NoteType.HOPO -> themeBitmaps.hopoNotes.getOrNull(lane) ?: themeBitmaps.notes.getOrNull(lane)
                        NoteType.TAP -> themeBitmaps.tapNotes.getOrNull(lane) ?: themeBitmaps.notes.getOrNull(lane)
                        NoteType.STRUM -> themeBitmaps.notes.getOrNull(lane)
                    }
                    if (customGem != null) {
                        val gw = (frontRx * 2.28f).roundToInt().coerceAtLeast(4)
                        val gh = (gw * (customGem.height.toFloat() / customGem.width.coerceAtLeast(1))).roundToInt().coerceIn((frontRy * 1.9f).roundToInt().coerceAtLeast(4), (gw * 1.25f).roundToInt())
                        drawImage(customGem, dstOffset = IntOffset((lx - gw * 0.5f).roundToInt(), (frontY - gh * 0.52f).roundToInt()), dstSize = IntSize(gw, gh))
                    } else {
                        drawStyledGem(
                            style = settings.gemStyle,
                            center = Offset(lx, frontY),
                            rx = frontRx,
                            ry = frontRy,
                            color = palette.laneColors[lane],
                            type = noteType,
                            isStarPhrase = false,
                            accentColor = palette.accent
                        )
                    }
                }
            }
            Text(
                text = (palette.customThemeName ?: settings.visualTheme.labelEs).uppercase() + " · ${settings.gemStyle.labelEs.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.accent,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
            )
            Text(
                text = "1 Strum · 2 HOPO · 4 Tap · ★ SP",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
            )
        }
    }
}

@Composable
private fun PartToggleChip(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalVisualTheme.current
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(10.dp),
        color = if (checked) palette.accent.copy(alpha = 0.18f) else palette.surface,
        border = BorderStroke(1.dp, if (checked) palette.accent else palette.surfaceBorder),
        modifier = Modifier.height(48.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                text = (if (checked) "✓ " else "") + label,
                style = MaterialTheme.typography.labelMedium,
                color = if (checked) palette.accent else TextMuted
            )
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
                val palette = LocalVisualTheme.current
                PlayMode.entries.forEach { mode ->
                    val active = settings.playMode == mode
                    Surface(
                        onClick = { onUpdateSettings { it.copy(playMode = mode) } },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) palette.accent.copy(alpha = 0.22f) else palette.surfaceHigh,
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.surfaceBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                            Text(mode.labelEs, style = MaterialTheme.typography.labelLarge, color = if (active) palette.accent else TextSecondary)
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
        val palette = LocalVisualTheme.current
        Box(
            modifier = Modifier
                .weight(0.45f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.background)
                .border(1.dp, palette.surfaceBorder, RoundedCornerShape(16.dp))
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
                palette.laneColors.forEachIndexed { i, col ->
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

            val palette = LocalVisualTheme.current
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surfaceHigh,
                border = BorderStroke(1.dp, if (beatPulse) palette.accent else palette.surfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("CALIBRADOR POR TOQUE (120 BPM)", style = MaterialTheme.typography.labelMedium, color = palette.accent)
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
                            colors = ButtonDefaults.buttonColors(containerColor = if (calibrating) NeonGold else palette.accent, contentColor = palette.background),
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
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("calibration_tap_btn")
                            ) {
                                Icon(painterResource(R.drawable.ic_touch_app), contentDescription = null)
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
        val palette = LocalVisualTheme.current
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (waitingFor != null) "Pulsa cualquier tecla física para asignar..." else "Toca un botón para reasignar una tecla del teclado externo.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (waitingFor != null) palette.accent else TextSecondary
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
                        color = if (listening) palette.accent.copy(alpha = 0.2f) else palette.surfaceHigh,
                        border = BorderStroke(1.dp, if (listening) palette.accent else palette.surfaceBorder)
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
                                color = if (listening) palette.accent else TextPrimary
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
    val palette = LocalVisualTheme.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.surfaceBorder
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
    val palette = LocalVisualTheme.current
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
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.height(48.dp).testTag("library_import_folder_btn")
            ) {
                Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.btn_choose_folder), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onImportZip,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.accentSecondary.copy(alpha = 0.8f)),
                modifier = Modifier.height(48.dp).testTag("library_import_zip_btn")
            ) {
                Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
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
                border = BorderStroke(1.dp, if (importedSongCount > 0) FretRed.copy(alpha = 0.7f) else palette.surfaceBorder),
                modifier = Modifier.height(48.dp).testTag("library_clear_btn")
            ) {
                Icon(
                    painterResource(R.drawable.ic_delete_outline),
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
            containerColor = palette.surface,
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
