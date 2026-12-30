package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject

/**
 * Grafik tersemat (Bar / Line / Pie) dari data blok tabel Catatan — paritas `chart_widget.py` PC.
 */
@Composable
fun TableChartDialog(
    tableJson: String,
    onDismiss: () -> Unit
) {
    var chartType by remember { mutableStateOf("Bar") }
    val series = remember(tableJson) { extractChartSeries(tableJson) }
    val palette = listOf(
        TrilogyColors.CatatanYellow,
        TrilogyColors.AccentBright,
        TrilogyColors.Ok,
        TrilogyColors.KeuanganOrange,
        TrilogyColors.Secondary,
        TrilogyColors.PlanerRed
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text("Grafik dari Tabel", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Bar", "Line", "Pie").forEach { t ->
                        FilterChip(selected = chartType == t, onClick = { chartType = t }, label = { Text(t, fontSize = 11.sp) })
                    }
                }
                if (series.isEmpty()) {
                    Text(
                        "Belum ada kolom angka yang bisa diplot. Pastikan baris ke-2 dst memiliki angka di kolom 2 (atau rumus =SUM/=AVG).",
                        fontSize = 12.sp,
                        color = TrilogyColors.TextMuted
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TrilogyColors.BgInput)
                            .padding(14.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(182.dp)) {
                            val maxVal = (series.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
                            when (chartType) {
                                "Bar" -> {
                                    val barW = (size.width / series.size.coerceAtLeast(1)) * 0.62f
                                    val step = size.width / series.size.coerceAtLeast(1)
                                    series.forEachIndexed { idx, (_, v) ->
                                        val h = ((v / maxVal) * size.height * 0.9f).toFloat().coerceAtLeast(4f)
                                        val x = idx * step + (step - barW) / 2f
                                        drawRect(
                                            color = palette[idx % palette.size],
                                            topLeft = Offset(x, size.height - h),
                                            size = Size(barW, h)
                                        )
                                    }
                                }
                                "Line" -> {
                                    if (series.size >= 2) {
                                        val step = size.width / (series.size - 1).coerceAtLeast(1)
                                        val path = Path()
                                        series.forEachIndexed { idx, (_, v) ->
                                            val x = idx * step
                                            val y = size.height - ((v / maxVal) * size.height * 0.9f).toFloat()
                                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            drawCircle(palette[idx % palette.size], 6f, Offset(x, y))
                                        }
                                        drawPath(path, TrilogyColors.CatatanYellow, style = Stroke(width = 3.5f))
                                    } else {
                                        val y = size.height / 2f
                                        drawCircle(TrilogyColors.CatatanYellow, 8f, Offset(size.width / 2f, y))
                                    }
                                }
                                "Pie" -> {
                                    val total = series.sumOf { it.second.coerceAtLeast(0.0) }.coerceAtLeast(1.0)
                                    val diam = minOf(size.width, size.height) * 0.9f
                                    val tl = Offset((size.width - diam) / 2f, (size.height - diam) / 2f)
                                    var start = -90f
                                    series.forEachIndexed { idx, (_, v) ->
                                        val sweep = ((v.coerceAtLeast(0.0) / total) * 360.0).toFloat()
                                        drawArc(
                                            color = palette[idx % palette.size],
                                            startAngle = start,
                                            sweepAngle = sweep,
                                            useCenter = true,
                                            topLeft = tl,
                                            size = Size(diam, diam)
                                        )
                                        start += sweep
                                    }
                                }
                            }
                        }
                    }
                    // Legend
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        series.take(6).forEachIndexed { idx, (label, valNum) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(palette[idx % palette.size])
                                            .padding(horizontal = 5.dp)
                                    )
                                    Text(label.ifBlank { "Item ${idx + 1}" }, fontSize = 11.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    if (valNum == valNum.toLong().toDouble()) valNum.toLong().toString() else "%.2f".format(valNum),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrilogyColors.Secondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

private fun extractChartSeries(tableJson: String): List<Pair<String, Double>> {
    val parsed = try { JSONObject(tableJson) } catch (_: Exception) { return emptyList() }
    val cells = parsed.optJSONArray("cells") ?: return emptyList()
    if (cells.length() < 2) return emptyList()
    val grid = mutableListOf<List<String>>()
    for (r in 0 until cells.length()) {
        val row = cells.optJSONArray(r) ?: continue
        val cols = mutableListOf<String>()
        for (c in 0 until row.length()) cols.add(row.optString(c, ""))
        grid.add(cols)
    }
    val out = mutableListOf<Pair<String, Double>>()
    for (r in 1 until grid.size) {
        val row = grid[r]
        val label = row.getOrNull(0)?.trim() ?: "Baris $r"
        val rawNum = row.drop(1).firstOrNull { it.isNotBlank() } ?: continue
        val evaluated = if (rawNum.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(rawNum, grid) else rawNum
        val cleaned = evaluated.replace("Rp", "", ignoreCase = true).replace(".", "").replace(",", ".").trim()
        val num = cleaned.toDoubleOrNull() ?: continue
        out.add(label to num)
    }
    return out
}
