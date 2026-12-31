package com.trilogy.workspace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mini Segmented Donut Ring (Planer: Selesai / Berjalan / Belum)
 */
@Composable
fun MiniSegmentedRing(
    doneCount: Int,
    inProgressCount: Int,
    todoCount: Int,
    modifier: Modifier = Modifier,
) {
    val total = (doneCount + inProgressCount + todoCount).coerceAtLeast(1)
    val pct = ((doneCount * 100f) / total).toInt()
    val emerald = Color(0xFF5DD39E)
    val amber = Color(0xFFF5C542)
    val muted = Color(0xFF6B7280)

    Box(modifier = modifier.size(66.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f + 2f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Track
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val sumReal = doneCount + inProgressCount + todoCount
            if (sumReal > 0) {
                var start = -90f
                val gap = if (listOf(doneCount, inProgressCount, todoCount).count { it > 0 } > 1) 4f else 0f
                val segs = listOf(doneCount to emerald, inProgressCount to amber, todoCount to muted)
                segs.forEach { (v, col) ->
                    if (v > 0) {
                        val sweep = (v.toFloat() / sumReal.toFloat()) * 360f
                        val drawSweep = (sweep - gap).coerceAtLeast(1f)
                        drawArc(
                            color = col,
                            startAngle = start + gap / 2f,
                            sweepAngle = drawSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                        )
                        start += sweep
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$pct%", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.TextPrimary)
            Text("selesai", fontSize = 8.sp, color = TrilogyColors.TextMuted)
        }
    }
}

/**
 * Mini Semicircle Cashflow Gauge (Keuangan: Masuk vs Keluar bulan ini)
 */
@Composable
fun MiniCashflowGauge(
    income: Double,
    expense: Double,
    goalsCount: Int,
    modifier: Modifier = Modifier,
) {
    val total = income + expense
    val incCol = Color(0xFF5DD39E)
    val expCol = Color(0xFFF06C7A)

    Box(modifier = modifier.width(86.dp).height(62.dp), contentAlignment = Alignment.BottomCenter) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val arcD = minOf(size.width - stroke - 4f, (size.height - 14f) * 1.95f)
            val left = (size.width - arcD) / 2f
            val top = 4f
            val arcSize = Size(arcD, arcD)
            val tl = Offset(left, top)

            drawArc(
                color = Color.White.copy(alpha = 0.09f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = tl,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (total > 0.0) {
                val incSweep = (income / total).toFloat() * 180f
                val expSweep = 180f - incSweep
                if (incSweep > 1f) {
                    drawArc(
                        color = incCol,
                        startAngle = 180f,
                        sweepAngle = incSweep,
                        useCenter = false,
                        topLeft = tl,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = if (expSweep < 1f) StrokeCap.Round else StrokeCap.Butt),
                    )
                }
                if (expSweep > 1f) {
                    drawArc(
                        color = expCol,
                        startAngle = 180f + incSweep,
                        sweepAngle = expSweep,
                        useCenter = false,
                        topLeft = tl,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = if (incSweep < 1f) StrokeCap.Round else StrokeCap.Butt),
                    )
                }
                val rad = Math.toRadians((180.0 + incSweep.toDouble()))
                val cx = left + arcD / 2f + (arcD / 2f) * cos(rad).toFloat()
                val cy = top + arcD / 2f + (arcD / 2f) * sin(rad).toFloat()
                drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (total > 0.0) "${((income / total) * 100).toInt()}%" else if (goalsCount > 0) "$goalsCount" else "Rp 0",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TrilogyColors.TextPrimary,
            )
            Text(
                if (total > 0.0) "masuk" else if (goalsCount > 0) "goal aktif" else "bln ini",
                fontSize = 8.sp,
                color = TrilogyColors.TextMuted,
            )
        }
    }
}

/**
 * Mini 7-Day Activity Sparkline (Catatan)
 */
@Composable
fun MiniActivitySparkline(
    counts: List<Int>,
    accent: Color = TrilogyColors.CatatanYellow,
    modifier: Modifier = Modifier,
) {
    val safe = if (counts.size >= 2) counts else listOf(0, 0, 0, 0, 0, 0, counts.firstOrNull() ?: 0)
    val total = safe.sum()
    val maxV = safe.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(
        modifier = modifier.width(86.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text("$total ubah", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
        Canvas(modifier = Modifier.width(84.dp).height(34.dp)) {
            val gw = size.width - 8f
            val gh = size.height - 6f
            val stepX = gw / (safe.size - 1).coerceAtLeast(1)
            val pts = safe.mapIndexed { i, v ->
                Offset(4f + i * stepX, 3f + gh - (v.toFloat() / maxV.toFloat()) * (gh - 2f))
            }
            val line = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val midX = (prev.x + cur.x) / 2f
                    cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(pts.last().x, size.height)
                lineTo(pts.first().x, size.height)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent)),
            )
            drawPath(
                path = line,
                color = accent,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(color = accent.copy(alpha = 0.45f), radius = 5.dp.toPx(), center = pts.last())
            drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = pts.last())
        }
        Text("7 hari terakhir", fontSize = 7.5.sp, color = TrilogyColors.TextMuted)
    }
}
