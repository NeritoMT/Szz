package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.GemStyle
import com.example.model.NoteType
import com.example.ui.theme.ElectricCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 60+ FPS gem renderer supporting 4 distinct styles:
 * DISC_3D (glossy sculpted Clone Hero puck), HEXAGON (cyberpunk bevel),
 * DIAMOND (faceted crystal prism), and CLASSIC (smooth oval).
 */
fun DrawScope.drawStyledGem(
    style: GemStyle,
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    isStarPhrase: Boolean,
    accentColor: Color = ElectricCyan
) {
    if (rx <= 0.5f || ry <= 0.5f) return
    if (isStarPhrase) {
        drawStyledStarGem(style, center, rx * 1.15f, ry * 1.32f, color, type, accentColor)
        return
    }
    when (style) {
        GemStyle.DISC_3D -> drawDisc3DGem(center, rx, ry, color, type, accentColor)
        GemStyle.HEXAGON -> drawHexagonGem(center, rx, ry, color, type, accentColor)
        GemStyle.DIAMOND -> drawDiamondGem(center, rx, ry, color, type, accentColor)
        GemStyle.CLASSIC -> drawClassicOvalGem(center, rx, ry, color, type, accentColor)
    }
}

private fun DrawScope.drawDisc3DGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    accentColor: Color
) {
    val rimColor = if (type == NoteType.TAP) accentColor else Color.White.copy(alpha = 0.9f)
    val depth = (ry * 0.42f).coerceAtLeast(3f)

    // Soft outer neon ground aura
    drawOval(
        color = color.copy(alpha = 0.28f),
        topLeft = Offset(center.x - rx * 1.2f, center.y - ry * 0.95f),
        size = Size(rx * 2.4f, ry * 2.35f)
    )
    // Extruded dark metallic puck skirt (3D thickness)
    drawOval(
        color = Color(0xFF0A0D16),
        topLeft = Offset(center.x - rx * 1.04f, center.y - ry + depth * 0.65f),
        size = Size(rx * 2.08f, ry * 2.04f)
    )
    // Colored side wall bevel
    drawOval(
        color = color.copy(alpha = 0.55f),
        topLeft = Offset(center.x - rx, center.y - ry + depth * 0.45f),
        size = Size(rx * 2f, ry * 1.98f)
    )
    // Top sculpted glossy cap
    drawOval(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.92f), color, color.copy(alpha = 0.72f)),
            startY = center.y - ry * 1.1f,
            endY = center.y + ry
        ),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 1.95f)
    )
    // Outer precision chrome/neon ring
    drawOval(
        color = rimColor,
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 1.95f),
        style = Stroke(width = if (type == NoteType.TAP) 3.4f else 2.2f)
    )
    // Inner recessed bevel ring
    drawOval(
        color = Color.Black.copy(alpha = 0.32f),
        topLeft = Offset(center.x - rx * 0.74f, center.y - ry * 0.7f),
        size = Size(rx * 1.48f, ry * 1.38f),
        style = Stroke(width = 1.6f)
    )

    drawNoteTypeCore(center, rx, ry, type, accentColor, is3D = true)
}

private fun DrawScope.drawHexagonGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    accentColor: Color
) {
    fun hexPath(sx: Float, sy: Float, offsetY: Float = 0f): Path = Path().apply {
        moveTo(center.x - rx * sx, center.y + offsetY)
        lineTo(center.x - rx * sx * 0.56f, center.y - ry * sy + offsetY)
        lineTo(center.x + rx * sx * 0.56f, center.y - ry * sy + offsetY)
        lineTo(center.x + rx * sx, center.y + offsetY)
        lineTo(center.x + rx * sx * 0.56f, center.y + ry * sy + offsetY)
        lineTo(center.x - rx * sx * 0.56f, center.y + ry * sy + offsetY)
        close()
    }

    val depth = (ry * 0.38f).coerceAtLeast(3f)
    drawPath(hexPath(1.12f, 1.1f, depth * 0.5f), color = color.copy(alpha = 0.25f))
    drawPath(hexPath(1.03f, 1.03f, depth * 0.65f), color = Color(0xFF0A0D16))
    drawPath(
        path = hexPath(1f, 1f),
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 1f), color.copy(alpha = 0.68f)),
            startY = center.y - ry,
            endY = center.y + ry
        )
    )
    drawPath(
        path = hexPath(1f, 1f),
        color = if (type == NoteType.TAP) accentColor else Color.White.copy(alpha = 0.9f),
        style = Stroke(width = if (type == NoteType.TAP) 3.4f else 2.2f)
    )
    drawPath(
        path = hexPath(0.68f, 0.62f),
        color = Color.White.copy(alpha = 0.36f),
        style = Stroke(width = 1.4f)
    )
    drawNoteTypeCore(center, rx, ry, type, accentColor, is3D = false)
}

private fun DrawScope.drawDiamondGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    accentColor: Color
) {
    val dRy = ry * 1.18f
    fun diamondPath(sx: Float, sy: Float, offsetY: Float = 0f): Path = Path().apply {
        moveTo(center.x, center.y - dRy * sy + offsetY)
        lineTo(center.x + rx * sx * 1.05f, center.y + offsetY)
        lineTo(center.x, center.y + dRy * sy + offsetY)
        lineTo(center.x - rx * sx * 1.05f, center.y + offsetY)
        close()
    }
    // Dark base shadow
    drawPath(diamondPath(1.08f, 1.08f, dRy * 0.25f), color = Color.Black.copy(alpha = 0.72f))
    // Main crystal body
    drawPath(
        path = diamondPath(1f, 1f),
        brush = Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.85f), color, color.copy(alpha = 0.62f)),
            start = Offset(center.x - rx * 0.6f, center.y - dRy),
            end = Offset(center.x + rx * 0.6f, center.y + dRy)
        )
    )
    // Inner top facet highlight
    val topFacet = Path().apply {
        moveTo(center.x, center.y - dRy)
        lineTo(center.x + rx * 1.05f, center.y)
        lineTo(center.x, center.y - dRy * 0.08f)
        lineTo(center.x - rx * 1.05f, center.y)
        close()
    }
    drawPath(topFacet, color = Color.White.copy(alpha = 0.34f))
    drawPath(
        path = diamondPath(1f, 1f),
        color = if (type == NoteType.TAP) accentColor else Color.White.copy(alpha = 0.92f),
        style = Stroke(width = if (type == NoteType.TAP) 3.4f else 2.2f)
    )
    drawNoteTypeCore(center, rx * 0.9f, ry * 0.9f, type, accentColor, is3D = false)
}

private fun DrawScope.drawClassicOvalGem(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    accentColor: Color
) {
    drawOval(
        color = Color.Black.copy(alpha = 0.72f),
        topLeft = Offset(center.x - rx * 1.08f, center.y - ry * 1.02f),
        size = Size(rx * 2.16f, ry * 2.28f)
    )
    drawOval(
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 1f), color.copy(alpha = 0.72f)),
            startY = center.y - ry,
            endY = center.y + ry
        ),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    drawOval(
        color = if (type == NoteType.TAP) accentColor else Color.White.copy(alpha = 0.82f),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = if (type == NoteType.TAP) 3.4f else 2.2f)
    )
    drawNoteTypeCore(center, rx, ry, type, accentColor, is3D = false)
}

private fun DrawScope.drawNoteTypeCore(
    center: Offset,
    rx: Float,
    ry: Float,
    type: NoteType,
    accentColor: Color,
    is3D: Boolean
) {
    when (type) {
        NoteType.HOPO -> {
            drawOval(
                color = Color.White,
                topLeft = Offset(center.x - rx * 0.56f, center.y - ry * 0.56f),
                size = Size(rx * 1.12f, ry * 0.92f)
            )
        }
        NoteType.TAP -> {
            drawOval(
                color = Color(0xD9050811),
                topLeft = Offset(center.x - rx * 0.52f, center.y - ry * 0.5f),
                size = Size(rx * 1.04f, ry * 1.0f)
            )
            drawCircle(
                color = accentColor,
                radius = (ry * 0.42f).coerceAtLeast(2.2f),
                center = center,
                style = Stroke(width = 2.0f)
            )
            drawCircle(
                color = Color.White,
                radius = (ry * 0.24f).coerceAtLeast(1.6f),
                center = center
            )
        }
        NoteType.STRUM -> {
            if (is3D) {
                // Crisp glossy top crescent shine
                drawOval(
                    color = Color.White.copy(alpha = 0.58f),
                    topLeft = Offset(center.x - rx * 0.48f, center.y - ry * 0.62f),
                    size = Size(rx * 0.96f, ry * 0.48f)
                )
            } else {
                drawOval(
                    color = Color.White.copy(alpha = 0.52f),
                    topLeft = Offset(center.x - rx * 0.5f, center.y - ry * 0.45f),
                    size = Size(rx, ry * 0.7f)
                )
            }
        }
    }
}

private fun DrawScope.drawStyledStarGem(
    style: GemStyle,
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    type: NoteType,
    accentColor: Color
) {
    val spikes = if (style == GemStyle.DIAMOND) 4 else 5
    val innerMult = when (style) {
        GemStyle.DISC_3D -> 0.56f
        GemStyle.HEXAGON -> 0.62f
        GemStyle.DIAMOND -> 0.48f
        GemStyle.CLASSIC -> 0.54f
    }

    val shadowPath = Path()
    val path = Path()
    val depth = (ry * 0.28f).coerceAtLeast(2.5f)
    for (i in 0 until spikes * 2) {
        val angle = -PI / 2.0 + i * (PI / spikes)
        val mult = if (i % 2 == 0) 1.15f else innerMult
        val px = center.x + (cos(angle) * rx * mult).toFloat()
        val py = center.y + (sin(angle) * ry * mult).toFloat()
        if (i == 0) {
            path.moveTo(px, py)
            shadowPath.moveTo(px, py + depth)
        } else {
            path.lineTo(px, py)
            shadowPath.lineTo(px, py + depth)
        }
    }
    path.close()
    shadowPath.close()

    drawPath(shadowPath, color = Color.Black.copy(alpha = 0.75f))
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.92f), color, color.copy(alpha = 0.7f)),
            startY = center.y - ry,
            endY = center.y + ry
        )
    )
    drawPath(
        path = path,
        color = if (type == NoteType.TAP) accentColor else Color.White,
        style = Stroke(width = 2.4f)
    )
    if (type == NoteType.HOPO || type == NoteType.TAP) {
        drawCircle(
            color = if (type == NoteType.TAP) Color(0xCC060913) else Color.White,
            radius = (ry * 0.34f).coerceAtLeast(2.2f),
            center = center
        )
        if (type == NoteType.TAP) {
            drawCircle(
                color = accentColor,
                radius = (ry * 0.2f).coerceAtLeast(1.4f),
                center = center
            )
        }
    }
}
