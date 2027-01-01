package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.RhythmAudioEngine
import com.example.game.GameplaySession
import com.example.game.HudSnapshot
import com.example.model.GameSettings
import com.example.model.Judgment
import com.example.model.PlayMode
import com.example.ui.components.CheatsDialog
import com.example.ui.components.HighwayCanvas
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JudgeGood
import com.example.ui.theme.JudgeMiss
import com.example.ui.theme.JudgeOk
import com.example.ui.theme.JudgePerfect
import com.example.ui.theme.LocalVisualTheme
import com.example.ui.theme.NeonGold
import com.example.ui.theme.RockCaution
import com.example.ui.theme.RockDanger
import com.example.ui.theme.RockSafe
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.abs

@Composable
fun GameplayScreen(
    session: GameplaySession,
    audioEngine: RhythmAudioEngine,
    hud: HudSnapshot,
    settings: GameSettings,
    isPaused: Boolean,
    onUpdateHud: (GameplaySession) -> Unit,
    onFinishSong: (GameplaySession) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExitToSetlist: () -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    val palette = LocalVisualTheme.current
    var showCheats by remember { mutableStateOf(false) }

    // Frame loop strictly synchronized to hardware audio clock (never frame counting!)
    LaunchedEffect(session, isPaused) {
        if (isPaused) return@LaunchedEffect
        var lastFrameNano = 0L
        var lastHudNano = 0L
        var lastJudgmentSeq = -1
        while (!session.isFinished && !session.isFailed && !session.isPaused) {
            withFrameNanos { frameNano ->
                val dtSec = if (lastFrameNano == 0L) 0.016f
                else ((frameNano - lastFrameNano) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
                lastFrameNano = frameNano

                val audioSec = audioEngine.getPositionSeconds()
                session.advance(audioSec, dtSec)
                audioEngine.setGuitarMuted(session.hasGuitarError)

                // Push HUD immediately on new judgments or at ~20 Hz for smooth counters
                val jChanged = session.judgmentSeq != lastJudgmentSeq
                if (jChanged || frameNano - lastHudNano > 48_000_000L) {
                    lastHudNano = frameNano
                    lastJudgmentSeq = session.judgmentSeq
                    onUpdateHud(session)
                }

                if (session.isFailed || audioEngine.isFinished()) {
                    onUpdateHud(session)
                    onFinishSong(session)
                }
            }
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_stage_bg_1798689822554)
    } else null

    val customBgFile = remember(settings.customBackgroundPath, palette.backgroundImagePath) {
        val candidate = palette.backgroundImagePath?.takeIf { it.isNotBlank() } ?: settings.customBackgroundPath?.takeIf { it.isNotBlank() }
        candidate?.let { File(it) }?.takeIf { it.exists() }
    }
    val bgModel: Any = customBgFile ?: R.drawable.img_stage_bg_1798689822554
    val scrimAlpha = settings.backgroundDim.coerceIn(0.2f, 0.92f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val isClassic = settings.playMode == PlayMode.CLASSIC
        val boardAreaW = if (isClassic) widthPx * 0.74f else widthPx
        val centerX = boardAreaW * 0.5f
        val hitY = heightPx * (1f - (settings.hitboxHeightFraction * 0.62f)).coerceIn(0.64f, 0.85f)
        val hitHalfW = (boardAreaW * 0.42f * settings.hitboxSizeScale.coerceIn(0.8f, 1.15f))
            .coerceAtMost(boardAreaW * 0.47f)
        val laneWidthAtHit = (hitHalfW * 2f) / 5f
        session.lastCenterX = centerX
        session.lastHitY = hitY
        session.lastLaneWidthAtHit = laneWidthAtHit

        // 1. Concert stage backdrop or user-picked custom image (dimmed for crisp note contrast)
        AsyncImage(
            model = bgModel,
            contentDescription = stringResource(R.string.cd_stage_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (hud.isStarPowerActive) {
                        palette.spDeckBottom.copy(alpha = (scrimAlpha * 0.96f).coerceIn(0.32f, 0.92f))
                    } else {
                        palette.background.copy(alpha = scrimAlpha)
                    }
                )
        )

        // 2. 60+ FPS Perspective Highway Canvas
        HighwayCanvas(session = session, modifier = Modifier.fillMaxSize())

        // 3. Large Full-Width Multi-Touch Bottom Hitbox Zones (supporting slide across lanes!)
        val hitboxFraction = settings.hitboxHeightFraction.coerceIn(0.18f, 0.48f)
        val fretZoneWidthFraction = if (isClassic) 0.74f else 1.0f

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(fretZoneWidthFraction)
                .fillMaxHeight(hitboxFraction)
                .pointerInput(session, isClassic, centerX, hitY, laneWidthAtHit) {
                    val pointerLanes = mutableMapOf<PointerId, Int>()
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent()
                            val zoneW = size.width.coerceAtLeast(1).toFloat()
                            val activeByLane = IntArray(5)

                            for (change in event.changes) {
                                change.consume()
                                val id = change.id
                                if (change.pressed) {
                                    val newLane = ((change.position.x / zoneW) * 5f).toInt().coerceIn(0, 4)
                                    val prevLane = pointerLanes[id]
                                    if (prevLane != newLane) {
                                        pointerLanes[id] = newLane
                                        // Trigger press/hit immediately on down OR slide into a new lane!
                                        session.onLaneDown(newLane, centerX, hitY, laneWidthAtHit)
                                    }
                                } else {
                                    pointerLanes.remove(id)
                                }
                            }

                            for (lane in pointerLanes.values) {
                                activeByLane[lane]++
                            }
                            for (lane in 0..4) {
                                if (activeByLane[lane] == 0 && session.lanePressed[lane]) {
                                    session.onLaneUp(lane)
                                }
                            }

                            if (event.changes.none { it.pressed }) {
                                pointerLanes.clear()
                                for (lane in 0..4) session.onLaneUp(lane)
                                break
                            }
                        }
                    }
                }
        ) {
            // Visual hitbox overlay obeying opacity & border settings
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = session.frameTick.longValue

                val lw = size.width / 5f
                val h = size.height
                val baseAlpha = settings.hitboxOpacity.coerceIn(0f, 0.85f)
                val showBorders = settings.showHitboxBorders
                val sp = session.isStarPowerActive

                for (lane in 0..4) {
                    val col = if (sp) palette.starPowerColor else palette.laneColors[lane]
                    val pressed = session.lanePressed[lane]
                    val flash = session.laneFlash[lane]
                    val fillAlpha = when {
                        pressed -> (baseAlpha + 0.28f).coerceAtMost(0.75f)
                        flash > 0.05f -> (baseAlpha + flash * 0.30f).coerceAtMost(0.78f)
                        else -> baseAlpha
                    }
                    val left = lw * lane + 3f
                    val boxW = (lw - 6f).coerceAtLeast(1f)
                    val boxH = (h - 8f).coerceAtLeast(1f)
                    if (h <= 1f || size.width <= 1f) return@Canvas

                    if (fillAlpha > 0.01f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, col.copy(alpha = fillAlpha)),
                                startY = 0f,
                                endY = h
                            ),
                            topLeft = Offset(left, 4f),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                    }
                    if (showBorders || pressed) {
                        drawRoundRect(
                            color = col.copy(alpha = if (pressed) 0.95f else 0.45f),
                            topLeft = Offset(left, 4f),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(14f, 14f),
                            style = Stroke(width = if (pressed) 4.5f else 2f)
                        )
                    }
                }
            }
        }

        // Judgment Popup rendered safely as native Compose Text (never inside Canvas DrawScope)
        val popupJudgment = hud.lastJudgment
        if (popupJudgment != null && hud.judgmentAlpha > 0.02f) {
            val jColor = when (popupJudgment) {
                Judgment.PERFECT -> JudgePerfect
                Judgment.GOOD -> JudgeGood
                Judgment.OK -> JudgeOk
                Judgment.MISS -> JudgeMiss
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(fretZoneWidthFraction)
                    .align(Alignment.CenterStart)
                    .padding(bottom = 52.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = popupJudgment.labelEs,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = jColor.copy(alpha = hud.judgmentAlpha.coerceIn(0f, 1f))
                )
            }
        }

        // 4. Dedicated Strum Zone on the right side (Classic Fret + Strum mode)
        if (isClassic) {
            val strumAreaH = (hitboxFraction + 0.20f).coerceAtMost(0.68f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxWidth(0.26f)
                    .fillMaxHeight(strumAreaH)
                    .padding(end = 10.dp, bottom = 10.dp, start = 6.dp)
                    .pointerInput(session, centerX, hitY, laneWidthAtHit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var lastMidSign = down.position.y >= size.height * 0.5f
                            session.onStrum(centerX, hitY, laneWidthAtHit)
                            while (true) {
                                val ev = awaitPointerEvent()
                                var anyPressed = false
                                for (c in ev.changes) {
                                    c.consume()
                                    if (c.pressed) {
                                        anyPressed = true
                                        val nowSign = c.position.y >= size.height * 0.5f
                                        if (nowSign != lastMidSign && abs(c.position.y - size.height * 0.5f) > 12f) {
                                            lastMidSign = nowSign
                                            session.onStrum(centerX, hitY, laneWidthAtHit)
                                        }
                                    }
                                }
                                if (!anyPressed) break
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = session.frameTick.longValue
                    val flash = session.strumFlash
                    val col = if (session.isStarPowerActive) palette.starPowerColor else palette.accent
                    drawRoundRect(
                        color = col.copy(alpha = (settings.hitboxOpacity * 0.7f + flash * 0.35f).coerceIn(0.08f, 0.75f)),
                        cornerRadius = CornerRadius(24f, 24f)
                    )
                    if (settings.showHitboxBorders || flash > 0.05f) {
                        drawRoundRect(
                            color = col.copy(alpha = 0.5f + flash * 0.5f),
                            cornerRadius = CornerRadius(24f, 24f),
                            style = Stroke(width = 3.5f + flash * 3f)
                        )
                    }
                    // Center strum bar line
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f + flash * 0.5f),
                        start = Offset(24f, size.height * 0.5f),
                        end = Offset(size.width - 24f, size.height * 0.5f),
                        strokeWidth = 6f
                    )
                }
                Text(
                    text = stringResource(R.string.btn_strum_zone),
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
                    color = TextPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        // 5. Top HUD (safe from display cutout / notch)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Song info, Progress bar & Rock Meter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = session.song.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (settings.cheats.hasAnyActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = NeonGold.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, NeonGold.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = if (settings.cheats.autoplay) "AUTO" else stringResource(R.string.badge_cheats_active),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NeonGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                // Progress track
                Box(
                    modifier = Modifier
                        .width(170.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(hud.progress.coerceIn(0f, 1f))
                            .background(if (hud.isStarPowerActive) palette.starPowerColor else palette.accent)
                    )
                }
                // Rock Meter bar
                val rockColor = when {
                    hud.rockMeter < 0.28f -> RockDanger
                    hud.rockMeter < 0.52f -> RockCaution
                    else -> RockSafe
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ROCK", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.surface.copy(alpha = 0.9f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hud.rockMeter.coerceIn(0f, 1f))
                                .background(rockColor)
                        )
                    }
                }
                // Star Power meter & activation button
                val spReady = hud.starPower >= 0.5f && !hud.isStarPowerActive
                Surface(
                    onClick = { session.activateStarPower() },
                    enabled = spReady,
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        hud.isStarPowerActive -> palette.starPowerColor.copy(alpha = 0.35f)
                        spReady -> palette.starPowerColor.copy(alpha = 0.22f)
                        else -> palette.surface.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        width = if (spReady || hud.isStarPowerActive) 1.5.dp else 1.dp,
                        color = if (spReady || hud.isStarPowerActive) palette.starPowerColor else palette.surfaceBorder
                    ),
                    modifier = Modifier.height(48.dp).testTag("star_power_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_bolt),
                            contentDescription = stringResource(R.string.btn_star_power),
                            tint = if (spReady || hud.isStarPowerActive) palette.starPowerColor else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = when {
                                    hud.isStarPowerActive -> "¡ACTIVO!"
                                    spReady -> "ACTIVAR"
                                    else -> "ESTRELLAS"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (spReady || hud.isStarPowerActive) palette.starPowerColor else TextSecondary
                            )
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(hud.starPower.coerceIn(0f, 1f))
                                        .background(palette.starPowerColor)
                                )
                            }
                        }
                    }
                }
            }

            // Center section banner (from [Events])
            AnimatedVisibility(visible = hud.showSection, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.surface.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = hud.sectionName.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Right: Score, Multiplier, Combo, Pause button
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "%,d".format(hud.score),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (hud.isStarPowerActive) palette.starPowerColor else when (hud.multiplier) {
                                4 -> NeonGold
                                3 -> palette.accent
                                2 -> Color(0xFF22E568)
                                else -> palette.surface
                            }
                        ) {
                            Text(
                                text = "x${hud.multiplier}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (hud.multiplier > 1 || hud.isStarPowerActive) palette.background else TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${hud.combo} racha",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hud.combo >= 10) NeonGold else TextSecondary
                        )
                    }
                    Text(
                        text = "%.1f%%".format(hud.accuracy),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface.copy(alpha = 0.8f))
                        .testTag("gameplay_pause_btn")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pause),
                        contentDescription = stringResource(R.string.cd_pause),
                        tint = TextPrimary
                    )
                }
            }
        }

        // 6. Pause Overlay
        if (isPaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC205060D)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.width(420.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = palette.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.pause_title),
                            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 2.sp),
                            color = palette.accent
                        )

                        // Quick live tweaks
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Offset de audio", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("${settings.audioOffsetMs} ms", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            }
                            Slider(
                                value = settings.audioOffsetMs.toFloat(),
                                onValueChange = { v -> onUpdateSettings { it.copy(audioOffsetMs = v.toInt()) } },
                                valueRange = -200f..200f,
                                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Velocidad del mástil", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("%.2f×".format(settings.highwaySpeed), style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            }
                            Slider(
                                value = settings.highwaySpeed,
                                onValueChange = { v -> onUpdateSettings { it.copy(highwaySpeed = v) } },
                                valueRange = 0.8f..2.5f,
                                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Mostrar bordes de hitbox", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Switch(
                                    checked = settings.showHitboxBorders,
                                    onCheckedChange = { checked -> onUpdateSettings { it.copy(showHitboxBorders = checked) } }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onResume,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("pause_resume_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = { showCheats = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (settings.cheats.hasAnyActive) NeonGold else palette.surfaceBorder),
                                modifier = Modifier.height(48.dp).testTag("pause_cheats_btn")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_auto_awesome),
                                    contentDescription = stringResource(R.string.cd_cheats),
                                    tint = if (settings.cheats.hasAnyActive) NeonGold else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = onRestart,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.surfaceBorder),
                                modifier = Modifier.height(48.dp).testTag("pause_restart_btn")
                            ) {
                                Icon(painterResource(R.drawable.ic_replay), contentDescription = stringResource(R.string.btn_restart), tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = onExitToSetlist,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.surfaceBorder),
                                modifier = Modifier.height(48.dp).testTag("pause_exit_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = stringResource(R.string.btn_exit_setlist), tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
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
