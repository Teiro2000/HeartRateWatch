package com.pedro.heartratewatch.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** How long each side of an arrowhead is, in sheet units, and how far it opens from the shaft. */
private const val ARROWHEAD = 4f
private const val ARROW_SPREAD = 0.6f

/** A stretch's drawing: its frames side by side with a caption under each. */
@Composable
internal fun StretchPictureView(picture: StretchPicture, name: String, bothSides: Boolean) {
    val body = MaterialTheme.colorScheme.onSurface
    val prop = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val page = MaterialTheme.colorScheme.surface
    // A deeper orange and blue on the light theme, where the bright ones wash out.
    val light = page.luminance() > 0.5f
    val move = if (light) Color(0xFFD65F00) else Color(0xFFFFA726)
    val breath = if (light) Color(0xFF1565C0) else Color(0xFF42A5F5)
    fun colorOf(ink: Ink) = when (ink) {
        Ink.BODY -> body
        Ink.FAR -> body.copy(alpha = 0.4f)
        Ink.PROP -> prop
        Ink.MOVE -> move
        Ink.BREATH -> breath
        Ink.GLOW -> move.copy(alpha = 0.35f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            picture.view + if (bothSides) ". One side shown; do both." else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            picture.frames.forEach { frame ->
                // A frame on its own is a bit bigger than one of a pair, without filling the card.
                val width = if (picture.frames.size == 1) Modifier.fillMaxWidth(0.7f) else Modifier.weight(1f)
                Column(modifier = width, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val shape = RoundedCornerShape(8.dp)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(StretchPictures.WIDTH / StretchPictures.HEIGHT)
                            .clip(shape)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            .semantics { contentDescription = "$name drawing: ${frame.caption}" }
                    ) {
                        // Solid behind the drawing, so the wallpaper grid doesn't run through it.
                        drawRect(page)
                        frame.marks.forEach { drawMark(it, colorOf(it.ink), page) }
                    }
                    Text(
                        frame.caption,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawMark(mark: Mark, color: Color, page: Color) {
    val unit = size.width / StretchPictures.WIDTH
    fun at(p: Pt) = Offset(p.x * unit, p.y * unit)
    when (mark) {
        is Mark.Oval -> drawOval(
            color,
            topLeft = at(Pt(mark.center.x - mark.rx, mark.center.y - mark.ry)),
            size = Size(mark.rx * 2 * unit, mark.ry * 2 * unit)
        )
        is Mark.Eye -> drawCircle(page, radius = 1.1f * unit, center = at(mark.center))
        is Mark.Path -> {
            val path = Path()
            mark.points.forEachIndexed { i, point ->
                val o = at(point)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            if (mark.arrow) {
                val tip = mark.points.last()
                val before = mark.points[mark.points.size - 2]
                // Both sides of the head point back along the last stretch of the shaft.
                val back = atan2(tip.y - before.y, tip.x - before.x) + PI.toFloat()
                listOf(ARROW_SPREAD, -ARROW_SPREAD).forEach { turn ->
                    val end = Pt(tip.x + cos(back + turn) * ARROWHEAD, tip.y + sin(back + turn) * ARROWHEAD)
                    path.moveTo(at(tip).x, at(tip).y)
                    path.lineTo(at(end).x, at(end).y)
                }
            }
            drawPath(path, color, style = Stroke(mark.width * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
