package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.GameplaySession
import com.example.model.NoteType
import com.example.model.PlayMode
import com.example.ui.theme.LocalVisualTheme
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Canvas 60+ FPS perspective 5-lane highway renderer.
 * Draws fretboard deck (with optional Clone Hero / GHLarp perspective-scrolling textures),
 * SP highway swap, custom sidebars/rails, beat/measure lines, sustains, chords,
 * custom or procedural gems/HOPOs/taps/open bars, custom or procedural frets/receptors,
 * custom or procedural hit flames, and hit particles.
 */
@Composable
fun HighwayCanvas(
    session: GameplaySession,
    modifier: Modifier = Modifier
) {
    val palette = LocalVisualTheme.current
    val bitmaps = rememberThemeBitmaps(palette)

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read frameTick so ONLY this draw scope invalidates at 60-120Hz
        @Suppress("UNUSED_VARIABLE")
        val tick = session.frameTick.longValue

        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val settings = session.settings
        val isClassic = settings.playMode == PlayMode.CLASSIC

        // Reserve space on the right for the strum pad in Classic mode
        val boardAreaW = if (isClassic) w * 0.74f else w
        val centerX = boardAreaW * 0.50f

        val horizonY = h * 0.09f
        val hitY = h * (1f - (settings.hitboxHeightFraction * 0.62f)).coerceIn(0.64f, 0.85f)
        val bottomY = h

        val topHalfW = (boardAreaW * 0.115f).coerceAtLeast(62f)
        val hitHalfW = (boardAreaW * 0.42f * settings.hitboxSizeScale.coerceIn(0.8f, 1.15f))
            .coerceAtMost(boardAreaW * 0.47f)

        // Perspective mapping: p in [0 (horizon) .. 1 (hit line) .. >1 (past hit line)]
        fun projectY(p: Float): Float {
            return horizonY + (hitY - horizonY) * p
        }

        fun timeToProgress(timeUntilSec: Double): Float {
            val leadTimeSec = (1.65 / settings.highwaySpeed.coerceIn(0.8f, 2.5f))
            val norm = (timeUntilSec / leadTimeSec).toFloat()
            val inv = (1f - norm).coerceIn(-0.1f, 1.32f)
            return if (inv <= 0f) 0f else inv.pow(2.15f)
        }

        fun halfWidthAtY(y: Float): Float {
            val t = ((y - horizonY) / (hitY - horizonY)).coerceAtLeast(0f)
            return topHalfW + (hitHalfW - topHalfW) * t
        }

        fun laneCenterX(lane: Int, y: Float): Float {
            val hw = halfWidthAtY(y)
            val laneW = (hw * 2f) / 5f
            return centerX - hw + laneW * (lane + 0.5f)
        }

        val spActive = session.isStarPowerActive

        // 1. Fretboard trapezoid surface (backing + perspective-scrolling Clone Hero / GHLarp highway texture)
        val bottomHalfW = halfWidthAtY(bottomY)
        val deckPath = Path().apply {
            moveTo(centerX - topHalfW, horizonY)
            lineTo(centerX + topHalfW, horizonY)
            lineTo(centerX + bottomHalfW, bottomY)
            lineTo(centerX - bottomHalfW, bottomY)
            close()
        }
        val activeHighwayBmp = if (spActive && bitmaps.spHighway != null) bitmaps.spHighway else bitmaps.highway
        if (settings.showHighwayBacking) {
            drawPath(
                path = deckPath,
                brush = Brush.verticalGradient(
                    colors = if (spActive) {
                        listOf(palette.spDeckTop, palette.spDeckMid, palette.spDeckBottom)
                    } else {
                        listOf(palette.deckTop, palette.deckMid, palette.deckBottom)
                    },
                    startY = horizonY,
                    endY = bottomY
                )
            )
            if (activeHighwayBmp != null && activeHighwayBmp.width > 0 && activeHighwayBmp.height > 0) {
                drawPerspectiveHighway(
                    bmp = activeHighwayBmp,
                    deckPath = deckPath,
                    centerX = centerX,
                    topY = horizonY,
                    bottomY = bottomY,
                    halfWidthAtY = ::halfWidthAtY,
                    scrollPhase = ((session.chartTimeSec * settings.highwaySpeed.coerceIn(0.8f, 2.5f) * 1.15) % 1.0).toFloat(),
                    spTint = if (spActive && bitmaps.spHighway == null) palette.starPowerColor else null
                )
            }
        }

        // Subtle lane illumination when held/flashed
        for (lane in 0..4) {
            val flash = session.laneFlash[lane]
            val pressed = session.lanePressed[lane]
            if (pressed || flash > 0.02f) {
                val laneCol = if (spActive) palette.starPowerColor else palette.laneColors[lane]
                val topL = laneCenterX(lane, horizonY) - (topHalfW * 0.2f)
                val topR = laneCenterX(lane, horizonY) + (topHalfW * 0.2f)
                val botL = laneCenterX(lane, bottomY) - (bottomHalfW * 0.2f)
                val botR = laneCenterX(lane, bottomY) + (bottomHalfW * 0.2f)
                val lanePath = Path().apply {
                    moveTo(topL, horizonY)
                    lineTo(topR, horizonY)
                    lineTo(botR, bottomY)
                    lineTo(botL, bottomY)
                    close()
                }
                val alpha = (if (pressed) 0.16f else 0f) + flash * 0.28f
                drawPath(
                    path = lanePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, laneCol.copy(alpha = alpha)),
                        startY = horizonY + (hitY - horizonY) * 0.25f,
                        endY = hitY + 30f
                    )
                )
            }
        }

        // Open note flash across full deck
        if (session.openFlash > 0.02f) {
            drawPath(
                path = deckPath,
                color = (if (spActive) palette.starPowerColor else palette.openNoteColor).copy(alpha = session.openFlash * 0.22f)
            )
        }

        // 2. Lane dividers (strings) & custom sidebars or chrome metallic outer rails
        if (settings.showHighwayBacking) {
            for (i in 1..4) {
                val topX = centerX - topHalfW + (topHalfW * 2f) * (i / 5f)
                val botX = centerX - bottomHalfW + (bottomHalfW * 2f) * (i / 5f)
                drawLine(
                    color = Color.White.copy(alpha = if (spActive) 0.24f else 0.17f),
                    start = Offset(topX, horizonY),
                    end = Offset(botX, bottomY),
                    strokeWidth = 1.6f
                )
            }
        }
        if (settings.showHighwayRails) {
            drawHighwayRails(
                centerX = centerX,
                topHalfW = topHalfW,
                bottomHalfW = bottomHalfW,
                topY = horizonY,
                bottomY = bottomY,
                railColor = if (spActive) palette.starPowerColor else palette.railColor,
                leftBmp = bitmaps.sidebarLeft,
                rightBmp = bitmaps.sidebarRight
            )
        }

        // 3. Beat / Measure lines from TempoMap
        val leadTimeSec = 1.65 / settings.highwaySpeed.coerceIn(0.8f, 2.5f)
        val nowSec = session.chartTimeSec
        if (settings.showBeatLines) {
            for (beat in session.beatLines) {
                val dt = beat.timeSec - nowSec
                if (dt < -0.18) continue
                if (dt > leadTimeSec) break
                val p = timeToProgress(dt)
                val y = projectY(p)
                if (y < horizonY || y > bottomY) continue
                val hw = halfWidthAtY(y)
                drawLine(
                    color = Color.White.copy(alpha = if (beat.isMeasure) 0.36f else 0.13f),
                    start = Offset(centerX - hw, y),
                    end = Offset(centerX + hw, y),
                    strokeWidth = if (beat.isMeasure) 2.8f else 1.2f
                )
            }
        }

        // 4. Strikeline Receptor Bar (uses custom fret PNGs when provided by the active theme)
        val hitLaneW = (hitHalfW * 2f) / 5f
        drawLine(
            color = (if (spActive) palette.starPowerColor else Color.White).copy(alpha = 0.28f),
            start = Offset(centerX - hitHalfW, hitY),
            end = Offset(centerX + hitHalfW, hitY),
            strokeWidth = 4f
        )
        val receptorScale = settings.hitboxSizeScale.coerceIn(0.8f, 1.25f)
        for (lane in 0..4) {
            val rx = laneCenterX(lane, hitY)
            val pressed = session.lanePressed[lane]
            val flash = session.laneFlash[lane]
            val col = if (spActive) palette.starPowerColor else palette.laneColors[lane]
            val radX = (hitLaneW * 0.36f * receptorScale).coerceAtMost(hitLaneW * 0.46f)
            val radY = (radX * 0.42f).coerceAtLeast(11f)

            val customFret = if (pressed || flash > 0.15f) {
                bitmaps.fretsPressed.getOrNull(lane) ?: bitmaps.frets.getOrNull(lane)
            } else {
                bitmaps.frets.getOrNull(lane)
            }
            if (customFret != null) {
                val drawW = (radX * 2.35f).roundToInt().coerceAtLeast(2)
                val drawH = (drawW * (customFret.height.toFloat() / customFret.width.coerceAtLeast(1))).roundToInt().coerceAtLeast(2)
                drawImage(
                    image = customFret,
                    dstOffset = IntOffset((rx - drawW * 0.5f).roundToInt(), (hitY - drawH * 0.5f).roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = if (pressed || flash > 0.1f) 1f else 0.92f
                )
            } else {
                drawOval(
                    color = col.copy(alpha = if (pressed) 0.98f else 0.62f),
                    topLeft = Offset(rx - radX, hitY - radY),
                    size = Size(radX * 2f, radY * 2f),
                    style = Stroke(width = if (pressed) 6f else 4f)
                )
                drawOval(
                    color = if (pressed || flash > 0.1f) col.copy(alpha = 0.45f + flash * 0.45f) else Color(0xCC0D1020),
                    topLeft = Offset(rx - radX * 0.8f, hitY - radY * 0.8f),
                    size = Size(radX * 1.6f, radY * 1.6f)
                )
            }
            if (flash > 0.05f) {
                val expand = 1f + (1f - flash) * 0.55f
                drawOval(
                    color = Color.White.copy(alpha = flash * 0.85f),
                    topLeft = Offset(rx - radX * expand, hitY - radY * expand),
                    size = Size(radX * 2f * expand, radY * 2f * expand),
                    style = Stroke(width = 3.5f)
                )
            }
        }

        // 5. Render Sustain tails first (behind note heads)
        val startIdx = session.firstVisibleNoteIndex(0.35)
        if (settings.showSustains) {
            for (i in startIdx until session.notes.size) {
                val note = session.notes[i]
                val dt = note.timeSec - nowSec
                if (dt > leadTimeSec) break
                if (!note.hasSustain) continue
                val state = session.noteStates[i]
                if (state == GameplaySession.NOTE_STATE_MISSED || session.noteSustainFinished[i]) continue

                val endDt = (note.timeSec + note.durationSec) - nowSec
                if (endDt < -0.05) continue

                val headDt = if (session.noteHeld[i]) 0.0 else dt
                val pHead = timeToProgress(headDt)
                val pTail = timeToProgress(endDt.coerceAtMost(leadTimeSec))
                val yHead = projectY(pHead).coerceAtMost(bottomY)
                val yTail = projectY(pTail).coerceAtLeast(horizonY)
                if (yHead <= yTail + 2f) continue

                val isSpNote = spActive || note.starPowerPhraseIndex >= 0
                val pulse = if (session.noteHeld[i]) (0.78f + 0.22f * sin(nowSec * 36.0).toFloat()) else 0.72f

                if (note.isOpen) {
                    val col = if (isSpNote) palette.starPowerColor else palette.openNoteColor
                    val wH = halfWidthAtY(yHead) * 0.34f
                    val wT = halfWidthAtY(yTail) * 0.34f
                    val path = Path().apply {
                        moveTo(centerX - wT, yTail)
                        lineTo(centerX + wT, yTail)
                        lineTo(centerX + wH, yHead)
                        lineTo(centerX - wH, yHead)
                        close()
                    }
                    drawPath(path, color = col.copy(alpha = 0.55f * pulse))
                } else {
                    for (lane in 0..4) {
                        if (!note.hasLane(lane)) continue
                        val laneDur = note.laneDurationsSec[lane].toDouble().takeIf { it > 0.04 } ?: note.durationSec
                        val lEndDt = (note.timeSec + laneDur) - nowSec
                        val lTailY = projectY(timeToProgress(lEndDt.coerceAtMost(leadTimeSec))).coerceAtLeast(horizonY)
                        if (yHead <= lTailY + 2f) continue

                        val col = if (isSpNote) palette.starPowerColor else palette.sustainColors[lane]
                        val xH = laneCenterX(lane, yHead)
                        val xT = laneCenterX(lane, lTailY)
                        val wH = ((halfWidthAtY(yHead) * 2f) / 5f) * 0.14f
                        val wT = ((halfWidthAtY(lTailY) * 2f) / 5f) * 0.14f

                        val tailPath = Path().apply {
                            moveTo(xT - wT, lTailY)
                            lineTo(xT + wT, lTailY)
                            lineTo(xH + wH, yHead)
                            lineTo(xH - wH, yHead)
                            close()
                        }
                        drawPath(tailPath, color = col.copy(alpha = 0.65f * pulse))
                        drawLine(
                            color = Color.White.copy(alpha = if (session.noteHeld[i]) 0.9f else 0.45f),
                            start = Offset(xT, lTailY),
                            end = Offset(xH, yHead),
                            strokeWidth = if (session.noteHeld[i]) 5.5f else 2.5f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // 6. Render Note Heads (back-to-front so closer notes sit cleanly on top)
        val visibleIndices = mutableListOf<Int>()
        for (i in startIdx until session.notes.size) {
            val n = session.notes[i]
            val dt = n.timeSec - nowSec
            if (dt > leadTimeSec) break
            if (session.noteStates[i] == GameplaySession.NOTE_STATE_PENDING && dt >= -GameplaySession.MISS_AFTER_SEC) {
                visibleIndices.add(i)
            }
        }
        for (vi in visibleIndices.lastIndex downTo 0) {
            val note = session.notes[visibleIndices[vi]]
            val dt = note.timeSec - nowSec
            val p = timeToProgress(dt)
            val y = projectY(p)
            if (y < horizonY - 4f || y > bottomY + 30f) continue

            val hw = halfWidthAtY(y)
            val laneW = (hw * 2f) / 5f
            val scale = (y - horizonY) / (hitY - horizonY)
            val isSpNote = spActive || note.starPowerPhraseIndex >= 0

            if (note.isOpen) {
                val barCol = if (isSpNote) palette.starPowerColor else palette.openNoteColor
                val barH = (16f * scale + 5f).coerceAtLeast(6f)
                val openBmp = bitmaps.openNote
                if (openBmp != null) {
                    val drawW = (hw * 1.92f).roundToInt().coerceAtLeast(2)
                    val drawH = (barH * 1.9f).roundToInt().coerceAtLeast(6)
                    drawImage(
                        image = openBmp,
                        dstOffset = IntOffset((centerX - drawW * 0.5f).roundToInt(), (y - drawH * 0.5f).roundToInt()),
                        dstSize = IntSize(drawW, drawH),
                        colorFilter = if (isSpNote) ColorFilter.tint(palette.starPowerColor, BlendMode.SrcAtop) else null
                    )
                } else {
                    drawRoundRect(
                        color = barCol.copy(alpha = 0.35f),
                        topLeft = Offset(centerX - hw * 0.96f, y - barH * 0.85f),
                        size = Size(hw * 1.92f, barH * 1.7f),
                        cornerRadius = CornerRadius(barH, barH)
                    )
                    drawRoundRect(
                        color = barCol,
                        topLeft = Offset(centerX - hw * 0.94f, y - barH * 0.5f),
                        size = Size(hw * 1.88f, barH),
                        cornerRadius = CornerRadius(barH * 0.6f, barH * 0.6f)
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(centerX - hw * 0.86f, y),
                        end = Offset(centerX + hw * 0.86f, y),
                        strokeWidth = (3.5f * scale + 1f)
                    )
                }
            } else {
                if (note.isChord) {
                    var minL = 5
                    var maxL = -1
                    for (l in 0..4) {
                        if (note.hasLane(l)) {
                            if (l < minL) minL = l
                            if (l > maxL) maxL = l
                        }
                    }
                    if (maxL > minL) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.6f),
                            start = Offset(laneCenterX(minL, y), y),
                            end = Offset(laneCenterX(maxL, y), y),
                            strokeWidth = (5f * scale + 1.5f)
                        )
                    }
                }

                for (lane in 0..4) {
                    if (!note.hasLane(lane)) continue
                    val x = laneCenterX(lane, y)
                    val col = if (isSpNote) palette.starPowerColor else palette.laneColors[lane]
                    val rx = (laneW * 0.34f * receptorScale).coerceAtLeast(5f)
                    val ry = (rx * 0.44f).coerceAtLeast(3.5f)

                    val spGem = if (isSpNote) {
                        when (note.type) {
                            NoteType.HOPO -> bitmaps.spHopoNotes.getOrNull(lane) ?: bitmaps.spNotes.getOrNull(lane)
                            NoteType.TAP -> bitmaps.spTapNotes.getOrNull(lane) ?: bitmaps.spNotes.getOrNull(lane)
                            NoteType.STRUM -> bitmaps.spNotes.getOrNull(lane)
                        }
                    } else null
                    val regularGem = when (note.type) {
                        NoteType.HOPO -> bitmaps.hopoNotes.getOrNull(lane) ?: bitmaps.notes.getOrNull(lane)
                        NoteType.TAP -> bitmaps.tapNotes.getOrNull(lane) ?: bitmaps.notes.getOrNull(lane)
                        NoteType.STRUM -> bitmaps.notes.getOrNull(lane)
                    }
                    val customGem = spGem ?: regularGem
                    val usingDedicatedSpSprite = spGem != null
                    if (customGem != null) {
                        val drawW = (rx * 2.28f).roundToInt().coerceAtLeast(4)
                        val aspect = customGem.height.toFloat() / customGem.width.coerceAtLeast(1)
                        val drawH = (drawW * aspect).roundToInt().coerceIn((ry * 1.9f).roundToInt().coerceAtLeast(4), (drawW * 1.25f).roundToInt())
                        drawImage(
                            image = customGem,
                            dstOffset = IntOffset((x - drawW * 0.5f).roundToInt(), (y - drawH * 0.52f).roundToInt()),
                            dstSize = IntSize(drawW, drawH),
                            colorFilter = if (isSpNote && !usingDedicatedSpSprite) {
                                ColorFilter.tint(palette.starPowerColor.copy(alpha = 0.72f), BlendMode.Modulate)
                            } else null
                        )
                        if (isSpNote && !usingDedicatedSpSprite && note.starPowerPhraseIndex >= 0) {
                            drawOval(
                                color = palette.starPowerColor.copy(alpha = 0.85f),
                                topLeft = Offset(x - rx * 1.15f, y - ry * 1.2f),
                                size = Size(rx * 2.3f, ry * 2.4f),
                                style = Stroke(width = 2.6f)
                            )
                        }
                    } else {
                        drawStyledGem(
                            style = settings.gemStyle,
                            center = Offset(x, y),
                            rx = rx,
                            ry = ry,
                            color = col,
                            type = note.type,
                            isStarPhrase = isSpNote && note.starPowerPhraseIndex >= 0,
                            accentColor = palette.accent
                        )
                    }
                }
            }
        }

        // 7. Hit flames erupting from receptors (uses custom flame.png when available!)
        if (settings.showHitFlames) {
            val baseFlameCol = if (spActive) palette.starPowerColor else palette.flameColor
            for (lane in 0..4) {
                val flash = session.laneFlash[lane]
                if (flash > 0.05f) {
                    val rx = laneCenterX(lane, hitY)
                    val radX = (hitLaneW * 0.36f * receptorScale).coerceAtMost(hitLaneW * 0.46f)
                    val wobble = sin(nowSec * 42.0 + lane * 1.7).toFloat()
                    drawThemeFlame(
                        customBmp = bitmaps.flame,
                        centerX = rx,
                        baseY = hitY + 4f,
                        radiusX = radX * 1.15f,
                        height = (radX * 2.1f) * (0.65f + 0.5f * flash),
                        intensity = flash.coerceIn(0f, 1f),
                        wobble = wobble,
                        outerColor = baseFlameCol
                    )
                }
            }
        }

        // 8. Particles (fixed pre-allocated pool — zero allocations, immune to CME)
        for (i in session.particles.indices) {
            val p = session.particles[i]
            if (!p.active || p.maxLife <= 0f) continue
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val rad = (p.radius * (0.4f + 0.6f * alpha)).coerceAtLeast(0.5f)
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = rad,
                center = Offset(p.x, p.y)
            )
        }

        // Subtle horizon fade cap
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.horizonFade, Color.Transparent),
                startY = (horizonY - 8f).coerceAtLeast(0f),
                endY = horizonY + 48f
            ),
            topLeft = Offset(centerX - topHalfW * 2f, 0f),
            size = Size(topHalfW * 4f, horizonY + 48f)
        )
    }
}

/**
 * Draws a highway bitmap clipped cleanly to the trapezoid deck using smooth, seamless
 * vertical aspect-ratio tiling (avoiding horizontal slice accordion/seam artifacts).
 */
fun DrawScope.drawPerspectiveHighway(
    bmp: ImageBitmap,
    deckPath: Path,
    centerX: Float,
    topY: Float,
    bottomY: Float,
    halfWidthAtY: (Float) -> Float,
    scrollPhase: Float,
    spTint: Color? = null
) {
    val bottomHalfW = halfWidthAtY(bottomY)
    val deckW = (bottomHalfW * 2f).coerceAtLeast(1f)
    val aspect = (bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()).coerceIn(0.4f, 4f)
    val tileH = (deckW * aspect).coerceAtLeast(120f)
    val phase = ((scrollPhase % 1f) + 1f) % 1f
    val offsetPx = phase * tileH
    val left = (centerX - bottomHalfW).roundToInt()
    val width = deckW.roundToInt().coerceAtLeast(1)
    val drawTileH = tileH.roundToInt().coerceAtLeast(1) + 1

    clipPath(deckPath) {
        var yTile = bottomY - tileH + offsetPx
        while (yTile > topY - tileH) {
            yTile -= tileH
        }
        // Shift one tile down so we start right above topY and tile seamlessly past bottomY
        var curY = yTile
        var safety = 0
        while (curY < bottomY && safety < 16) {
            drawImage(
                image = bmp,
                dstOffset = IntOffset(left, curY.roundToInt()),
                dstSize = IntSize(width, drawTileH),
                alpha = 0.94f,
                colorFilter = spTint?.let { ColorFilter.tint(it.copy(alpha = 0.55f), BlendMode.Modulate) }
            )
            curY += tileH
            safety++
        }
        // Subtle horizon fade & contrast vignette so gems stay razor-sharp
        drawPath(
            path = deckPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.45f),
                    Color.Black.copy(alpha = 0.14f),
                    Color.Black.copy(alpha = 0.06f)
                ),
                startY = topY,
                endY = bottomY
            )
        )
    }
}

/**
 * Draws custom left/right sidebar images angled along the highway trapezoid edges,
 * or falls back to beveled chrome metallic double rails.
 */
fun DrawScope.drawHighwayRails(
    centerX: Float,
    topHalfW: Float,
    bottomHalfW: Float,
    topY: Float,
    bottomY: Float,
    railColor: Color,
    leftBmp: ImageBitmap?,
    rightBmp: ImageBitmap?
) {
    fun drawCustomRail(bmp: ImageBitmap, xTop: Float, xBot: Float, isRight: Boolean) {
        val dx = xBot - xTop
        val dy = bottomY - topY
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val angleDeg = (atan2(dx.toDouble(), dy.toDouble()) * -180.0 / Math.PI).toFloat()
        val railW = (bmp.width.coerceAtMost(28)).toFloat().coerceAtLeast(14f)
        withTransform({
            translate(left = xTop, top = topY)
            rotate(degrees = angleDeg, pivot = Offset.Zero)
            if (isRight) scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawImage(
                image = bmp,
                dstOffset = IntOffset((-railW * 0.65f).roundToInt(), 0),
                dstSize = IntSize(railW.roundToInt(), len.roundToInt()),
                alpha = 0.96f
            )
        }
    }

    if (leftBmp != null) {
        drawCustomRail(leftBmp, centerX - topHalfW, centerX - bottomHalfW, isRight = false)
        drawCustomRail(rightBmp ?: leftBmp, centerX + topHalfW, centerX + bottomHalfW, isRight = true)
    } else {
        drawLine(Color.Black.copy(alpha = 0.72f), Offset(centerX - topHalfW, topY), Offset(centerX - bottomHalfW, bottomY), strokeWidth = 11f)
        drawLine(Color.Black.copy(alpha = 0.72f), Offset(centerX + topHalfW, topY), Offset(centerX + bottomHalfW, bottomY), strokeWidth = 11f)
        drawLine(railColor.copy(alpha = 0.92f), Offset(centerX - topHalfW, topY), Offset(centerX - bottomHalfW, bottomY), strokeWidth = 6f)
        drawLine(railColor.copy(alpha = 0.92f), Offset(centerX + topHalfW, topY), Offset(centerX + bottomHalfW, bottomY), strokeWidth = 6f)
        drawLine(Color.White.copy(alpha = 0.55f), Offset(centerX - topHalfW + 1.5f, topY), Offset(centerX - bottomHalfW + 1.5f, bottomY), strokeWidth = 1.8f)
        drawLine(Color.White.copy(alpha = 0.55f), Offset(centerX + topHalfW - 1.5f, topY), Offset(centerX + bottomHalfW - 1.5f, bottomY), strokeWidth = 1.8f)
    }
}

fun DrawScope.drawThemeFlame(
    customBmp: ImageBitmap?,
    centerX: Float,
    baseY: Float,
    radiusX: Float,
    height: Float,
    intensity: Float,
    wobble: Float,
    outerColor: Color
) {
    // Only render custom flame bitmap directly if its aspect ratio looks like a single flame
    // (never slap a multi-frame sprite sheet grid across the receptor)
    val aspectOk = customBmp != null && customBmp.width > 0 && customBmp.height > 0 &&
        (customBmp.height.toFloat() / customBmp.width.toFloat()) in 0.45f..1.85f
    if (customBmp != null && aspectOk) {
        val w = (radiusX * 2.2f).roundToInt().coerceAtLeast(8)
        val h = (height * 1.15f).roundToInt().coerceAtLeast(10)
        drawImage(
            image = customBmp,
            dstOffset = IntOffset((centerX - w * 0.5f + wobble * 3f).roundToInt(), (baseY - h).roundToInt()),
            dstSize = IntSize(w, h),
            alpha = intensity.coerceIn(0f, 1f),
            blendMode = BlendMode.Screen
        )
    } else {
        drawHitFlame(centerX, baseY, radiusX, height, intensity, wobble, outerColor)
    }
}

/**
 * Shared animated fiery hit-flame renderer used in both gameplay and Estilo live preview.
 */
fun DrawScope.drawHitFlame(
    centerX: Float,
    baseY: Float,
    radiusX: Float,
    height: Float,
    intensity: Float,
    wobble: Float,
    outerColor: Color
) {
    if (radiusX <= 1f || height <= 2f || intensity <= 0.02f) return
    val a = intensity.coerceIn(0f, 1f)

    drawOval(
        color = outerColor.copy(alpha = 0.34f * a),
        topLeft = Offset(centerX - radiusX * 1.15f, baseY - height * 0.32f),
        size = Size(radiusX * 2.3f, height * 0.56f)
    )
    val outer = Path().apply {
        moveTo(centerX - radiusX * 0.85f, baseY)
        cubicTo(
            centerX - radiusX * 0.9f, baseY - height * 0.45f,
            centerX - radiusX * 0.25f + wobble * 5f, baseY - height * 0.72f,
            centerX + wobble * 8f, baseY - height
        )
        cubicTo(
            centerX + radiusX * 0.3f + wobble * 5f, baseY - height * 0.7f,
            centerX + radiusX * 0.92f, baseY - height * 0.45f,
            centerX + radiusX * 0.85f, baseY
        )
        close()
    }
    drawPath(
        path = outer,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, outerColor.copy(alpha = 0.82f * a), outerColor.copy(alpha = 0.95f * a)),
            startY = baseY - height,
            endY = baseY
        )
    )
    val innerH = height * 0.68f
    val inner = Path().apply {
        moveTo(centerX - radiusX * 0.48f, baseY)
        cubicTo(
            centerX - radiusX * 0.42f, baseY - innerH * 0.45f,
            centerX - radiusX * 0.1f - wobble * 4f, baseY - innerH * 0.78f,
            centerX - wobble * 4f, baseY - innerH
        )
        cubicTo(
            centerX + radiusX * 0.12f - wobble * 4f, baseY - innerH * 0.78f,
            centerX + radiusX * 0.44f, baseY - innerH * 0.45f,
            centerX + radiusX * 0.48f, baseY
        )
        close()
    }
    drawPath(
        path = inner,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0xFFFFE57F).copy(alpha = 0.92f * a), Color.White.copy(alpha = 0.95f * a)),
            startY = baseY - innerH,
            endY = baseY
        )
    )
}
