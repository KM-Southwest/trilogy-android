package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONArray
import org.json.JSONObject

/**
 * Mode Baca / Slideshow layar penuh ala PC `reader_mode.py`.
 * Mendukung navigasi antar halaman, pengaturan ukuran font, toggle checklist ☐ / ☑
 * (tanpa mengubah format token tersimpan), serta render preview tabel & ink.
 */
@Composable
fun ReaderModeDialog(
    pages: List<LocalRecord>,
    blocksByPage: Map<String, List<LocalRecord>>,
    startIndex: Int = 0,
    onToggleChecklist: (LocalRecord, String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (pages.isEmpty()) {
        onDismiss()
        return
    }
    var idx by remember(pages.size, startIndex) { mutableIntStateOf(startIndex.coerceIn(0, pages.lastIndex)) }
    var fontSp by remember { mutableFloatStateOf(14f) }
    val page = pages[idx]
    val pageBlocks = blocksByPage[page.syncId].orEmpty()
    val title = page.data.optString("title", "Halaman")
    val body = remember(page.syncId, page.updatedAt, pageBlocks.size) {
        CatatanBlockAdapter.extractPageBody(page, pageBlocks)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TrilogyColors.BgRoot
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TrilogyColors.BgSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Mode Baca · ${idx + 1} / ${pages.size}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.CatatanYellow
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(12f to "S", 14f to "M", 17f to "L").forEach { (sz, lbl) ->
                            FilterChip(
                                selected = fontSp == sz,
                                onClick = { fontSp = sz },
                                label = { Text(lbl, fontSize = 10.sp) }
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = TrilogyColors.TextPrimary)
                        }
                    }
                }

                // Body Scroll (with swipe left/right to flip pages)
                val swipeAccum = remember { mutableFloatStateOf(0f) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(pages.size, idx) {
                            detectHorizontalDragGestures(
                                onDragStart = { swipeAccum.floatValue = 0f },
                                onHorizontalDrag = { _, dragAmount -> swipeAccum.floatValue += dragAmount },
                                onDragEnd = {
                                    if (swipeAccum.floatValue < -120f && idx < pages.lastIndex) idx++
                                    else if (swipeAccum.floatValue > 120f && idx > 0) idx--
                                    swipeAccum.floatValue = 0f
                                }
                            )
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        title.ifBlank { "(Tanpa judul)" },
                        fontSize = (fontSp + 6).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TrilogyColors.TextPrimary
                    )
                    val lines = body.split("\n")
                    lines.forEachIndexed { lineIdx, line ->
                        val trimmed = line.trimStart()
                        when {
                            trimmed.startsWith("☐ ") || trimmed.startsWith("☑ ") -> {
                                val checked = trimmed.startsWith("☑ ")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = lines.toMutableList()
                                            updated[lineIdx] = if (checked) line.replaceFirst("☑ ", "☐ ") else line.replaceFirst("☐ ", "☑ ")
                                            onToggleChecklist(page, updated.joinToString("\n"))
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (checked) "☑" else "☐", fontSize = (fontSp + 2).sp, color = if (checked) TrilogyColors.Ok else TrilogyColors.Secondary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        trimmed.removePrefix("☐ ").removePrefix("☑ "),
                                        fontSize = fontSp.sp,
                                        color = if (checked) TrilogyColors.TextMuted else TrilogyColors.TextPrimary
                                    )
                                }
                            }
                            trimmed.startsWith("# ") -> {
                                Text(
                                    trimmed.removePrefix("# "),
                                    fontSize = (fontSp + 3).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrilogyColors.Secondary
                                )
                            }
                            trimmed.isBlank() -> Spacer(Modifier.height(4.dp))
                            else -> Text(trimmed, fontSize = fontSp.sp, color = TrilogyColors.TextPrimary, lineHeight = (fontSp + 7).sp)
                        }
                    }

                    // Embedded blocks (dukung skema PC content_json & Android content)
                    pageBlocks.forEach { b ->
                        val (kind, raw) = remember(b.syncId, b.updatedAt) {
                            CatatanBlockAdapter.extractBlockEffectiveTypeAndContent(b.data)
                        }
                        when (kind) {
                            "table" -> ReaderTablePreview(raw)
                            "ink", "pdf_ink" -> ReaderInkPreview(raw)
                            "pdf_note" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TrilogyColors.BgSurface)
                                        .padding(12.dp)
                                ) {
                                    Text(raw, fontSize = (fontSp - 1).sp, color = TrilogyColors.Secondary)
                                }
                            }
                            "callout" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TrilogyColors.Accent.copy(alpha = 0.22f))
                                        .border(1.dp, TrilogyColors.CatatanYellow.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(raw, fontSize = fontSp.sp, color = TrilogyColors.TextPrimary)
                                }
                            }
                            "code" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0E0B10))
                                        .border(1.dp, TrilogyColors.BgCard, RoundedCornerShape(10.dp))
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp)
                                ) {
                                    Text(raw, fontSize = (fontSp - 2).sp, fontFamily = FontFamily.Monospace, color = TrilogyColors.Ok)
                                }
                            }
                        }
                    }
                }

                // Bottom Navigation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TrilogyColors.BgSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(enabled = idx > 0, onClick = { idx-- }) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = "Sebelumnya",
                            tint = if (idx > 0) TrilogyColors.TextPrimary else TrilogyColors.TextMuted
                        )
                    }
                    Text(
                        "${idx + 1} / ${pages.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.TextMuted
                    )
                    IconButton(enabled = idx < pages.lastIndex, onClick = { idx++ }) {
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = "Berikutnya",
                            tint = if (idx < pages.lastIndex) TrilogyColors.TextPrimary else TrilogyColors.TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderTablePreview(jsonStr: String) {
    val parsed = remember(jsonStr) { try { JSONObject(jsonStr) } catch (_: Exception) { null } }
    val cells = parsed?.optJSONArray("cells") ?: return
    val grid = remember(cells) {
        val out = mutableListOf<List<String>>()
        for (r in 0 until cells.length()) {
            val row = cells.optJSONArray(r) ?: continue
            val cols = mutableListOf<String>()
            for (c in 0 until row.length()) cols.add(row.optString(c, ""))
            out.add(cols)
        }
        out
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
    ) {
        grid.forEachIndexed { r, row ->
            Row {
                row.forEach { cell ->
                    val disp = if (cell.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(cell, grid) else cell
                    Box(
                        modifier = Modifier
                            .width(90.dp)
                            .background(if (r == 0) TrilogyColors.Accent.copy(alpha = 0.35f) else TrilogyColors.BgSurface)
                            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.25f))
                            .padding(6.dp)
                    ) {
                        Text(disp, fontSize = 11.sp, fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal, color = TrilogyColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderInkPreview(jsonStr: String) {
    val strokes = remember(jsonStr) {
        val out = mutableListOf<Triple<Color, Float, List<Offset>>>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ptsArr = o.optJSONArray("points") ?: continue
                val pts = mutableListOf<Offset>()
                for (j in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONArray(j) ?: continue
                    pts.add(Offset(p.optDouble(0).toFloat(), p.optDouble(1).toFloat()))
                }
                val colHex = o.optString("color", "#FACC15")
                val parsedCol = try { Color(android.graphics.Color.parseColor(colHex)) } catch (_: Exception) { TrilogyColors.CatatanYellow }
                val alpha = o.optDouble("alpha", 1.0).toFloat()
                val w = o.optDouble("width", 4.0).toFloat()
                if (pts.isNotEmpty()) out.add(Triple(parsedCol.copy(alpha = alpha), w, pts))
            }
        } catch (_: Exception) {
        }
        out
    }
    if (strokes.isEmpty()) return
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF100D12))
    ) {
        val allPts = strokes.flatMap { it.third }
        val maxX = (allPts.maxOfOrNull { it.x } ?: 1f).coerceAtLeast(1f)
        val maxY = (allPts.maxOfOrNull { it.y } ?: 1f).coerceAtLeast(1f)
        val scale = minOf(size.width / maxX, size.height / maxY) * 0.9f
        strokes.forEach { (col, w, pts) ->
            if (pts.size < 2) {
                pts.firstOrNull()?.let { drawCircle(col, (w * scale).coerceAtLeast(2f), Offset(it.x * scale, it.y * scale)) }
            } else {
                val path = Path().apply {
                    moveTo(pts.first().x * scale, pts.first().y * scale)
                    for (i in 1 until pts.size) lineTo(pts[i].x * scale, pts[i].y * scale)
                }
                drawPath(path, col, style = Stroke(width = (w * scale).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
