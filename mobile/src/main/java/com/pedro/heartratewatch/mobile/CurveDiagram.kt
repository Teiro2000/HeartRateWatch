package com.pedro.heartratewatch.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sin

private val BreatheColor = Color(0xFF42A5F5)
private val BraceColor = Color(0xFFFFA726)

// Where things sit down the drawing, as fractions of the spine's length: the upper curve ends here.
private const val UPPER_END = 0.65f
private const val VERTEBRAE = 17

/**
 * How far the spine sits from the middle at [t] (0 at the neck, 1 at the pelvis), as a fraction of the
 * drawing's height; negative is towards the left. A bend peaks halfway down its half of the back.
 */
internal fun spineOffset(curve: Curve, t: Float): Float {
    fun direction(side: Side?) = when (side) {
        Side.LEFT -> -1f
        Side.RIGHT -> 1f
        null -> 0f
    }
    return if (t <= UPPER_END) direction(curve.upper) * 0.08f * sin(PI.toFloat() * t / UPPER_END)
    else direction(curve.lower) * 0.065f * sin(PI.toFloat() * (t - UPPER_END) / (1f - UPPER_END))
}

/**
 * The back seen from behind (so your left is on the left): the spine bent the way [curve] says, with
 * the sides to breathe into and to brace shaded. [highlight] picks out one of the two while a
 * breathing timer runs; with no curve entered both sides are shaded for it.
 */
@Composable
internal fun CurveDiagram(curve: Curve, highlight: Breath? = null, height: Dp = 300.dp) {
    val outline = MaterialTheme.colorScheme.primary
    val page = MaterialTheme.colorScheme.surface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Your left", style = MaterialTheme.typography.labelMedium)
            Text("Seen from behind", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Your right", style = MaterialTheme.typography.labelMedium)
        }
        Canvas(
            modifier = Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = "Your back seen from behind. ${curve.describe()}" }
        ) {
            val h = size.height
            val middle = size.width / 2
            // Solid behind the drawing, so the wallpaper grid doesn't run through it.
            drawRect(page)

            // Head, then the outline of the torso down to the hips.
            drawCircle(outline.copy(alpha = 0.6f), radius = h * 0.06f, center = Offset(middle, h * 0.07f), style = Stroke(2.dp.toPx()))
            val torso = Path().apply {
                moveTo(middle - h * 0.05f, h * 0.14f)
                quadraticTo(middle - h * 0.27f, h * 0.17f, middle - h * 0.31f, h * 0.27f)
                cubicTo(middle - h * 0.27f, h * 0.45f, middle - h * 0.18f, h * 0.56f, middle - h * 0.19f, h * 0.68f)
                cubicTo(middle - h * 0.20f, h * 0.78f, middle - h * 0.27f, h * 0.84f, middle - h * 0.25f, h * 0.97f)
                lineTo(middle + h * 0.25f, h * 0.97f)
                cubicTo(middle + h * 0.27f, h * 0.84f, middle + h * 0.20f, h * 0.78f, middle + h * 0.19f, h * 0.68f)
                cubicTo(middle + h * 0.18f, h * 0.56f, middle + h * 0.27f, h * 0.45f, middle + h * 0.31f, h * 0.27f)
                quadraticTo(middle + h * 0.27f, h * 0.17f, middle + h * 0.05f, h * 0.14f)
            }
            drawPath(torso, outline.copy(alpha = 0.6f), style = Stroke(2.dp.toPx()))

            val top = h * 0.16f
            val length = h * 0.72f
            fun x(t: Float) = middle + spineOffset(curve, t) * h
            fun y(t: Float) = top + length * t

            // The shaded sides, one pair for each half of the back.
            fun patch(t: Float, side: Side, color: Color, alpha: Float, width: Float, tall: Float) {
                val gap = h * 0.028f
                val left = if (side == Side.RIGHT) x(t) + gap else x(t) - gap - width
                drawOval(color.copy(alpha = alpha), topLeft = Offset(left, y(t) - tall / 2), size = Size(width, tall))
            }
            val breatheAlpha = if (highlight == Breath.OUT) 0.15f else if (highlight == Breath.IN) 0.95f else 0.6f
            val braceAlpha = if (highlight == Breath.IN) 0.15f else if (highlight == Breath.OUT) 0.95f else 0.6f
            listOf(
                Triple(curve.upper, UPPER_END / 2, h * 0.12f to h * 0.24f),
                Triple(curve.lower, (1f + UPPER_END) / 2, h * 0.085f to h * 0.15f)
            ).forEach { (convex, t, shape) ->
                val (width, tall) = shape
                if (convex != null) {
                    patch(t, convex.other, BreatheColor, breatheAlpha, width, tall)
                    patch(t, convex, BraceColor, braceAlpha, width, tall)
                } else if (!curve.isSet && highlight != null) {
                    val color = if (highlight == Breath.IN) BreatheColor else BraceColor
                    Side.entries.forEach { patch(t, it, color, 0.8f, width, tall) }
                }
            }

            // The spine: a stack of vertebrae, each tilted to follow the bend.
            val step = 1f / (VERTEBRAE - 1)
            for (i in 0 until VERTEBRAE) {
                val t = i * step
                val above = (t - step / 2).coerceAtLeast(0f)
                val below = (t + step / 2).coerceAtMost(1f)
                val tilt = -Math.toDegrees(atan2((x(below) - x(above)).toDouble(), (y(below) - y(above)).toDouble())).toFloat()
                val width = h * (0.045f + 0.025f * t)
                val tall = length * step * 0.7f
                val center = Offset(x(t), y(t))
                rotate(tilt, center) {
                    drawRoundRect(
                        outline,
                        topLeft = Offset(center.x - width / 2, center.y - tall / 2),
                        size = Size(width, tall),
                        cornerRadius = CornerRadius(tall / 3)
                    )
                }
            }
        }
        if (curve.isSet) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(BreatheColor, "Breathe into")
                LegendDot(BraceColor, "Gently brace")
            }
        }
    }
}
