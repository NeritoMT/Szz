package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.example.game.GameplaySession
import com.example.model.NoteType
import com.example.model.PlayMode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FretOpen
import com.example.ui.theme.JudgeGood
import com.example.ui.theme.JudgeMiss
import com.example.ui.theme.JudgeOk
import com.example.ui.theme.JudgePerfect
import com.example.ui.theme.LaneColors
import com.example.ui.theme.StarPowerCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Canvas 60+ FPS perspective 5-lane highway renderer.
 * Draws fretboard deck, metallic rails, beat/measure lines, sustains, chords,
 * HOPOs, tap notes, open laser bars, star power gems, glowing receptors,
 * hit particles, and crisp judgment callouts.
 */
@Composable
fun HighwayCanvas(
    session: GameplaySession,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read frameTick so ONLY this draw scope invalidates at 60-120Hz
        @Suppress("UNUSED_VARIABLE")
        val tick = session.frameTick.longValue

        val w = size.width
        val h = size.height
        val settings = session.settings
        val isClassic = settings.playMode == PlayMode.CLASSIC

        // Reserve space on the right for the strum pad in Classic mode
        val boardAreaW = if (isClassic) w * 0.74f else w
        val centerX = if (isClassic) boardAreaW * 0.50f else w * 0.50f

        val horizonY = h * 0.09f
        val hitY = h * (1f - (settings.hitboxHeightFraction * 0.62f)).coerceIn(0.64f, 0.85f)
        val bottomY = h

        val topHalfW = (boardAreaW * 0.115f).coerceAtLeast(62f)
        val hitHalfW = (boardAreaW * 0.42f * settings.hitboxSizeScale.coerceIn(0.8f, 1.15f))
            .coerceAtMost(boardAreaW * 0.47f)

        // Perspective mapping: t in [0 (horizon) .. 1 (hit line) .. >1 (past hit line)]
        fun projectY(p: Float): Float {
            return horizonY + (hitY - horizonY) * p
        }

        // Convert normalized time distance (0 = hit line, 1 = horizon) to perspective p
        fun timeToProgress(timeUntilSec: Double): Float {
            val leadTimeSec = (1.65 / settings.highwaySpeed.coerceIn(0.8f, 2.5f))
            val norm = (timeUntilSec / leadTimeSec).toFloat()
            // Inverted perspective depth curve so notes accelerate cleanly toward the player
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

        // 1. Fretboard trapezoid surface
        val bottomHalfW = halfWidthAtY(bottomY)
        val deckPath = Path().apply {
            moveTo(centerX - topHalfW, horizonY)
            lineTo(centerX + topHalfW, horizonY)
            lineTo(centerX + bottomHalfW, bottomY)
            lineTo(centerX - bottomHalfW, bottomY)
            close()
        }
        drawPath(
            path = deckPath,
            brush = Brush.verticalGradient(
                colors = if (spActive) {
                    listOf(Color(0xD9062436), Color(0xF007182B), Color(0xFA030B17))
                } else {
                    listOf(Color(0xD90D1020), Color(0xF00B0D18), Color(0xFA06070F))
                },
                startY = horizonY,
                endY = bottomY
            )
        )

        // Subtle lane illumination when held/flashed
        for (lane in 0..4) {
            val flash = session.laneFlash[lane]
            val pressed = session.lanePressed[lane]
            if (pressed || flash > 0.02f) {
                val laneCol = if (spActive) StarPowerCyan else LaneColors[lane]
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
                color = (if (spActive) StarPowerCyan else FretOpen).copy(alpha = session.openFlash * 0.22f)
            )
        }

        // 2. Lane dividers & glowing metallic outer rails
        val railColor = if (spActive) StarPowerCyan else Color(0xFF4F608F)
        for (i in 1..4) {
            val topX = centerX - topHalfW + (topHalfW * 2f) * (i / 5f)
            val botX = centerX - bottomHalfW + (bottomHalfW * 2f) * (i / 5f)
            drawLine(
                color = Color.White.copy(alpha = if (spActive) 0.18f else 0.11f),
                start = Offset(topX, horizonY),
                end = Offset(botX, bottomY),
                strokeWidth = 1.6f
            )
        }
        // Left & right rails
        drawLine(
            color = railColor.copy(alpha = 0.85f),
            start = Offset(centerX - topHalfW, horizonY),
            end = Offset(centerX - bottomHalfW, bottomY),
            strokeWidth = 5.5f
        )
        drawLine(
            color = railColor.copy(alpha = 0.85f),
            start = Offset(centerX + topHalfW, horizonY),
            end = Offset(centerX + bottomHalfW, bottomY),
            strokeWidth = 5.5f
        )

        // 3. Beat / Measure lines from TempoMap
        val leadTimeSec = 1.65 / settings.highwaySpeed.coerceIn(0.8f, 2.5f)
        val nowSec = session.chartTimeSec
        for (beat in session.beatLines) {
            val dt = beat.timeSec - nowSec
            if (dt < -0.18) continue
            if (dt > leadTimeSec) break
            val p = timeToProgress(dt)
            val y = projectY(p)
            if (y < horizonY || y > bottomY) continue
            val hw = halfWidthAtY(y)
            drawLine(
                color = Color.White.copy(alpha = if (beat.isMeasure) 0.34f else 0.11f),
                start = Offset(centerX - hw, y),
                end = Offset(centerX + hw, y),
                strokeWidth = if (beat.isMeasure) 2.8f else 1.2f
            )
        }

        // 4. Strikeline Receptor Bar
        val hitLaneW = (hitHalfW * 2f) / 5f
        drawLine(
            color = (if (spActive) StarPowerCyan else Color.White).copy(alpha = 0.28f),
            start = Offset(centerX - hitHalfW, hitY),
            end = Offset(centerX + hitHalfW, hitY),
            strokeWidth = 4f
        )
        val receptorScale = settings.hitboxSizeScale.coerceIn(0.8f, 1.25f)
        for (lane in 0..4) {
            val rx = laneCenterX(lane, hitY)
            val pressed = session.lanePressed[lane]
            val flash = session.laneFlash[lane]
            val col = if (spActive) StarPowerCyan else LaneColors[lane]
            val radX = (hitLaneW * 0.36f * receptorScale).coerceAtMost(hitLaneW * 0.46f)
            val radY = (radX * 0.42f).coerceAtLeast(11f)

            // Outer glowing ring
            drawOval(
                color = col.copy(alpha = if (pressed) 0.98f else 0.62f),
                topLeft = Offset(rx - radX, hitY - radY),
                size = Size(radX * 2f, radY * 2f),
                style = Stroke(width = if (pressed) 6f else 4f)
            )
            // Inner recessed plate
            drawOval(
                color = if (pressed || flash > 0.1f) col.copy(alpha = 0.45f + flash * 0.45f) else Color(0xCC0D1020),
                topLeft = Offset(rx - radX * 0.8f, hitY - radY * 0.8f),
                size = Size(radX * 1.6f, radY * 1.6f)
            )
            // Bright pop ring on hit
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
                val col = if (isSpNote) StarPowerCyan else FretOpen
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

                    val col = if (isSpNote) StarPowerCyan else LaneColors[lane]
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
                    drawPath(tailPath, color = col.copy(alpha = 0.62f * pulse))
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
                // Full-width laser bar for open notes
                val barCol = if (isSpNote) StarPowerCyan else FretOpen
                val barH = (16f * scale + 5f).coerceAtLeast(6f)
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
            } else {
                // Chord connector bar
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
                    val col = if (isSpNote) StarPowerCyan else LaneColors[lane]
                    val rx = (laneW * 0.34f * receptorScale).coerceAtLeast(5f)
                    val ry = (rx * 0.44f).coerceAtLeast(3.5f)

                    if (isSpNote && note.starPowerPhraseIndex >= 0) {
                        drawStarGem(Offset(x, y), rx * 1.15f, ry * 1.35f, col, note.type)
                    } else {
                        drawGem(Offset(x, y), rx, ry, col, note.type)
                    }
                }
            }
        }

        // 7. Particles
        for (p in session.particles) {
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = p.radius * (0.4f + 0.6f * alpha),
                center = Offset(p.x, p.y)
            )
        }

        // 8. Judgment Popup (floating cleanly above the highway center)
        val j = session.lastJudgment
        val jAge = nowSec - session.lastJudgmentTimeSec
        if (j != null && jAge in 0.0..0.55) {
            val alpha = (1f - (jAge / 0.55f).toFloat()).coerceIn(0f, 1f)
            val rise = (jAge * 45.0).toFloat()
            val label = j.labelEs
            val color = judgmentColor(j)
            val style = TextStyle(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                letterSpacing = 1.5.sp,
                color = color.copy(alpha = alpha)
            )
            val measured = textMeasurer.measure(label, style)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    centerX - measured.size.width / 2f,
                    hitY - h * 0.24f - rise
                )
            )
        }

        // Horizon fade cap
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF07080F), Color.Transparent),
                startY = horizonY - 8f,
                endY = horizonY + 55f
            ),
            topLeft = Offset(centerX - topHalfW * 2f, 0f),
            size = Size(topHalfW * 4f, horizonY + 55f)
        )
    }
}

private fun judgmentColor(j: com.example.model.Judgment): Color = when (j) {
    com.example.model.Judgment.PERFECT -> JudgePerfect
    com.example.model.Judgment.GOOD -> JudgeGood
    com.example.model.Judgment.OK -> JudgeOk
    com.example.model.Judgment.MISS -> JudgeMiss
}

private fun DrawScope.drawGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType
) {
    // Dark base shadow rim
    drawOval(
        color = Color.Black.copy(alpha = 0.72f),
        topLeft = Offset(center.x - rx * 1.08f, center.y - ry * 1.02f),
        size = Size(rx * 2.16f, ry * 2.28f)
    )
    // Main colored gem body
    drawOval(
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 1f), color.copy(alpha = 0.72f)),
            startY = center.y - ry,
            endY = center.y + ry
        ),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    // Outer white highlight rim
    drawOval(
        color = if (type == NoteType.TAP) ElectricCyan else Color.White.copy(alpha = 0.82f),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = if (type == NoteType.TAP) 3.4f else 2.2f)
    )

    when (type) {
        NoteType.HOPO -> {
            // Prominent glowing white top cap for HOPO notes
            drawOval(
                color = Color.White,
                topLeft = Offset(center.x - rx * 0.56f, center.y - ry * 0.62f),
                size = Size(rx * 1.12f, ry * 0.9f)
            )
        }
        NoteType.TAP -> {
            // Translucent dark ring + glowing cyan inner core for Tap notes
            drawOval(
                color = Color(0xCC060913),
                topLeft = Offset(center.x - rx * 0.52f, center.y - ry * 0.52f),
                size = Size(rx * 1.04f, ry * 1.04f)
            )
            drawCircle(
                color = Color.White,
                radius = (ry * 0.34f).coerceAtLeast(2f),
                center = center
            )
        }
        NoteType.STRUM -> {
            // Classic solid core highlight
            drawOval(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(center.x - rx * 0.5f, center.y - ry * 0.45f),
                size = Size(rx, ry * 0.72f)
            )
        }
    }
}

private fun DrawScope.drawStarGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType
) {
    val path = Path()
    val spikes = 5
    for (i in 0 until spikes * 2) {
        val angle = -PI / 2.0 + i * (PI / spikes)
        val mult = if (i % 2 == 0) 1.15f else 0.54f
        val px = center.x + (cos(angle) * rx * mult).toFloat()
        val py = center.y + (sin(angle) * ry * mult).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color = color)
    drawPath(path, color = Color.White, style = Stroke(width = 2.4f))
    if (type == NoteType.HOPO || type == NoteType.TAP) {
        drawCircle(
            color = if (type == NoteType.TAP) ElectricCyan else Color.White,
            radius = (ry * 0.35f).coerceAtLeast(2f),
            center = center
        )
    }
}
