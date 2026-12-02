package com.asoc.ping.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.asoc.ping.domain.model.SignalType
import com.asystemofcells.hyle.theme.LocalHyleColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The geometry of a cluster mark, pure so it is deterministic per incident and testable. */
object ClusterGeometry {
    /** Membrane vertices (unit circle, radius 0.78–1.0) seeded by the incident id: same id, same cell. */
    fun membrane(seed: String, n: Int = 7): List<Pair<Float, Float>> {
        var h = seed.fold(1125899906842597L) { acc, ch -> 31 * acc + ch.code }
        return (0 until n).map { i ->
            h = h * 6364136223846793005L + 1442695040888963407L
            val jitter = ((h ushr 33) % 1000) / 1000f
            val r = 0.78f + 0.22f * jitter
            val a = (2 * PI * i / n).toFloat()
            r * cos(a) to r * sin(a)
        }
    }

    /** One segment per source the cluster contains, in a fixed order, sized by its share of signals. */
    fun segments(types: List<SignalType>): List<Pair<SignalType, Float>> {
        val counts = types.groupingBy { it }.eachCount()
        val total = types.size.coerceAtLeast(1).toFloat()
        return SignalType.entries.mapNotNull { t -> counts[t]?.let { t to it / total } }
    }

    fun describe(types: List<SignalType>): String {
        val names = segments(types).joinToString(", ") { (t, _) -> Marks.channel(t).label }
        return "Cluster of ${types.size} signal${if (types.size == 1) "" else "s"}" + if (names.isNotEmpty()) " from $names" else ""
    }
}

/**
 * The cluster mark (04-ROOMS-UX §6): a composed plant cell — an organic membrane with rounded
 * junctions — whose segments are the sources it contains. Segments differ by luminance, never hue,
 * and the source glyphs plus the count sit beside it, so it reads without colour.
 */
@Composable
fun ClusterMark(seed: String, types: List<SignalType>, modifier: Modifier = Modifier) {
    val c = LocalHyleColors.current
    val segments = ClusterGeometry.segments(types)
    val desc = ClusterGeometry.describe(types)
    Row(modifier.clearAndSetSemantics { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(28.dp)) {
            val pts = ClusterGeometry.membrane(seed).map { (x, y) -> Offset(center.x + x * size.width / 2.2f, center.y + y * size.height / 2.2f) }
            val path = Path().apply {
                // Rounded junctions: curve through each vertex's midpoints.
                val mid = { a: Offset, b: Offset -> Offset((a.x + b.x) / 2, (a.y + b.y) / 2) }
                moveTo(mid(pts.last(), pts[0]).x, mid(pts.last(), pts[0]).y)
                pts.indices.forEach { i -> val m = mid(pts[i], pts[(i + 1) % pts.size]); quadraticTo(pts[i].x, pts[i].y, m.x, m.y) }
                close()
            }
            clipPath(path) {
                var start = -90f
                segments.forEachIndexed { i, (_, share) ->
                    val sweep = 360f * share
                    drawArc(c.violet.copy(alpha = 0.85f - 0.2f * (i % 4)), start, sweep, useCenter = true, topLeft = Offset.Zero, size = size)
                    start += sweep
                }
            }
            drawPath(path, c.textHigh.copy(alpha = 0.7f), style = Stroke(width = size.minDimension * 0.06f))
        }
        Spacer(Modifier.width(8.dp))
        Text(segments.joinToString(" ") { (t, _) -> Marks.channel(t).glyph } + "  ${types.size}", style = MaterialTheme.typography.labelLarge, color = c.textHigh)
    }
}
