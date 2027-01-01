package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class InkTool(val key: String, val label: String) {
    PEN("pen", "Pena"),
    HIGHLIGHTER("highlighter", "Stabilo"),
    LINE("line", "Garis"),
    RECT("rect", "Kotak"),
    CIRCLE("circle", "Bulat"),
    ARROW("arrow", "Panah"),
    ERASER("eraser", "Hapus"),
}

private data class InkStroke(
    val tool: String,
    val color: Color,
    val width: Float,
    val alpha: Float,
    val points: List<Offset>
)

private fun parseInkStrokesJson(jsonStr: String?): List<InkStroke> {
    if (jsonStr.isNullOrBlank()) return emptyList()
    val out = mutableListOf<InkStroke>()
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
            if (pts.isEmpty()) continue
            val colHex = o.optString("color", "#F4EEF1")
            val parsedCol = try { Color(android.graphics.Color.parseColor(colHex)) } catch (_: Exception) { Color.White }
            val w = o.optDouble("width", 5.0).toFloat()
            val tool = o.optString("tool", "pen")
            val alpha = o.optDouble("alpha", if (tool == "highlighter") 0.38 else 1.0).toFloat()
            out.add(InkStroke(tool, parsedCol, w, alpha, pts))
        }
    } catch (_: Exception) {
    }
    return out
}

private fun DrawScope.drawInkStroke(stroke: InkStroke, scale: Float = 1f) {
    val pts = stroke.points.map { Offset(it.x * scale, it.y * scale) }
    val col = stroke.color.copy(alpha = stroke.alpha)
    val w = (stroke.width * scale).coerceAtLeast(1.5f)
    if (pts.isEmpty()) return
    when (stroke.tool) {
        "line" -> {
            if (pts.size >= 2) drawLine(col, pts.first(), pts.last(), strokeWidth = w, cap = StrokeCap.Round)
        }
        "rect" -> {
            if (pts.size >= 2) {
                val a = pts.first(); val b = pts.last()
                val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
                val sz = Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y))
                drawRect(col, topLeft = tl, size = sz, style = Stroke(width = w, join = StrokeJoin.Round))
            }
        }
        "circle" -> {
            if (pts.size >= 2) {
                val a = pts.first(); val b = pts.last()
                val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
                val sz = Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y))
                drawOval(col, topLeft = tl, size = sz, style = Stroke(width = w))
            }
        }
        "arrow" -> {
            if (pts.size >= 2) {
                val a = pts.first(); val b = pts.last()
                drawLine(col, a, b, strokeWidth = w, cap = StrokeCap.Round)
                val angle = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                val headLen = (16f * scale).coerceAtLeast(8f)
                val p1 = Offset((b.x - headLen * cos(angle - 0.5)).toFloat(), (b.y - headLen * sin(angle - 0.5)).toFloat())
                val p2 = Offset((b.x - headLen * cos(angle + 0.5)).toFloat(), (b.y - headLen * sin(angle + 0.5)).toFloat())
                drawLine(col, b, p1, strokeWidth = w, cap = StrokeCap.Round)
                drawLine(col, b, p2, strokeWidth = w, cap = StrokeCap.Round)
            }
        }
        else -> {
            if (pts.size < 2) {
                drawCircle(col, w / 2f, pts.first())
            } else {
                val p = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                }
                drawPath(
                    path = p,
                    color = col,
                    style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

private fun strokeHit(stroke: InkStroke, target: Offset, threshold: Float): Boolean {
    return stroke.points.any { hypot((it.x - target.x).toDouble(), (it.y - target.y).toDouble()) <= threshold }
}

/**
 * Dialog Ink Canvas native berbasis Jetpack Compose Canvas.
 * Mendukung mode edit ulang (`initialJson`), shape snap (garis, kotak, bulat, panah),
 * stabilo transparan, penghapus stroke, serta undo/redo bertingkat.
 */
@Composable
fun InkCanvasDialog(
    initialJson: String? = null,
    onDismiss: () -> Unit,
    onSave: (inkJson: String) -> Unit
) {
    val palette = listOf(
        TrilogyColors.TextPrimary,
        TrilogyColors.CatatanYellow,
        TrilogyColors.PlanerRed,
        TrilogyColors.KeuanganOrange,
        TrilogyColors.Ok
    )
    var selectedColor by remember { mutableStateOf(palette[0]) }
    var brushWidth by remember { mutableFloatStateOf(5f) }
    var activeTool by remember { mutableStateOf(InkTool.PEN) }
    var canvasBg by remember { mutableStateOf("Polos") }
    val strokes = remember(initialJson) { mutableStateListOf<InkStroke>().apply { addAll(parseInkStrokesJson(initialJson)) } }
    val redoStack = remember(initialJson) { mutableStateListOf<InkStroke>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var currentPressureWidth by remember { mutableFloatStateOf(5f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (initialJson != null) "Edit Ink Canvas" else "Ink Canvas", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row {
                    IconButton(
                        enabled = strokes.isNotEmpty(),
                        onClick = {
                            if (strokes.isNotEmpty()) {
                                redoStack.add(strokes.removeAt(strokes.lastIndex))
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) { Icon(Icons.Filled.Undo, contentDescription = "Undo", tint = if (strokes.isNotEmpty()) TrilogyColors.Secondary else TrilogyColors.TextMuted) }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                strokes.add(redoStack.removeAt(redoStack.lastIndex))
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) { Icon(Icons.Filled.Redo, contentDescription = "Redo", tint = if (redoStack.isNotEmpty()) TrilogyColors.Secondary else TrilogyColors.TextMuted) }
                    IconButton(
                        onClick = { strokes.clear(); redoStack.clear(); currentPoints = emptyList() },
                        modifier = Modifier.size(30.dp)
                    ) { Icon(Icons.Filled.Delete, contentDescription = "Hapus semua", tint = TrilogyColors.Danger) }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    InkTool.entries.forEach { t ->
                        FilterChip(
                            selected = activeTool == t,
                            onClick = { activeTool = t },
                            label = { Text(t.label, fontSize = 10.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (c == selectedColor) 2.5.dp else 1.dp,
                                        color = if (c == selectedColor) TrilogyColors.AccentBright else TrilogyColors.TextMuted.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = c }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(3f to "S", 6f to "M", 12f to "L").forEach { (w, lbl) ->
                            FilterChip(
                                selected = brushWidth == w,
                                onClick = { brushWidth = w },
                                label = { Text(lbl, fontSize = 10.sp) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kertas:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    listOf("Polos", "Garis", "Grid", "Titik").forEach { bg ->
                        FilterChip(
                            selected = canvasBg == bg,
                            onClick = { canvasBg = bg },
                            label = { Text(bg, fontSize = 10.sp) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF100D12))
                        .border(1.dp, TrilogyColors.BgCard, RoundedCornerShape(12.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .pointerInput(selectedColor, brushWidth, activeTool) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        if (activeTool == InkTool.ERASER) {
                                            strokes.removeAll { strokeHit(it, offset, 26f) }
                                        } else {
                                            currentPoints = listOf(offset)
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (activeTool == InkTool.ERASER) {
                                            strokes.removeAll { strokeHit(it, change.position, 26f) }
                                        } else if (activeTool in setOf(InkTool.LINE, InkTool.RECT, InkTool.CIRCLE, InkTool.ARROW)) {
                                            currentPoints = listOf(currentPoints.firstOrNull() ?: change.position, change.position)
                                            currentPressureWidth = brushWidth
                                        } else {
                                            currentPoints = currentPoints + change.position
                                            currentPressureWidth = if (activeTool == InkTool.PEN && change.pressure > 0.05f) {
                                                (brushWidth * (0.6f + change.pressure.coerceIn(0f, 1.5f) * 0.8f))
                                            } else {
                                                brushWidth
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (activeTool != InkTool.ERASER && currentPoints.isNotEmpty()) {
                                            val isHl = activeTool == InkTool.HIGHLIGHTER
                                            strokes.add(
                                                InkStroke(
                                                    tool = activeTool.key,
                                                    color = selectedColor,
                                                    width = if (isHl) brushWidth * 2.6f else currentPressureWidth,
                                                    alpha = if (isHl) 0.38f else 1f,
                                                    points = currentPoints
                                                )
                                            )
                                            redoStack.clear()
                                            currentPoints = emptyList()
                                        }
                                    },
                                    onDragCancel = { currentPoints = emptyList() }
                                )
                            }
                    ) {
                        // Template background kertas (Polos / Garis / Grid / Titik)
                        val guideColor = Color(0xFF2D2632)
                        val step = 36f
                        when (canvasBg) {
                            "Garis" -> {
                                var yLine = step
                                while (yLine < size.height) {
                                    drawLine(guideColor, Offset(0f, yLine), Offset(size.width, yLine), strokeWidth = 1f)
                                    yLine += step
                                }
                            }
                            "Grid" -> {
                                var xLine = step
                                while (xLine < size.width) {
                                    drawLine(guideColor, Offset(xLine, 0f), Offset(xLine, size.height), strokeWidth = 1f)
                                    xLine += step
                                }
                                var yLine = step
                                while (yLine < size.height) {
                                    drawLine(guideColor, Offset(0f, yLine), Offset(size.width, yLine), strokeWidth = 1f)
                                    yLine += step
                                }
                            }
                            "Titik" -> {
                                var yDot = step
                                while (yDot < size.height) {
                                    var xDot = step
                                    while (xDot < size.width) {
                                        drawCircle(guideColor, 2f, Offset(xDot, yDot))
                                        xDot += step
                                    }
                                    yDot += step
                                }
                            }
                        }
                        strokes.forEach { s -> drawInkStroke(s) }
                        if (currentPoints.isNotEmpty() && activeTool != InkTool.ERASER) {
                            val isHl = activeTool == InkTool.HIGHLIGHTER
                            drawInkStroke(
                                InkStroke(
                                    tool = activeTool.key,
                                    color = selectedColor,
                                    width = if (isHl) brushWidth * 2.6f else brushWidth,
                                    alpha = if (isHl) 0.38f else 1f,
                                    points = currentPoints
                                )
                            )
                        }
                    }
                }
                Text(
                    "${strokes.size} goresan · Tool: ${activeTool.label}",
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted
                )
            }
        },
        confirmButton = {
            Button(
                enabled = strokes.isNotEmpty(),
                onClick = {
                    val arr = JSONArray()
                    strokes.forEach { s ->
                        val ptsArr = JSONArray()
                        s.points.forEach { pt ->
                            ptsArr.put(JSONArray().put(pt.x).put(pt.y))
                        }
                        arr.put(
                            JSONObject()
                                .put("tool", s.tool)
                                .put("color", "#%08X".format(s.color.toArgb()))
                                .put("width", s.width)
                                .put("alpha", s.alpha)
                                .put("points", ptsArr)
                        )
                    }
                    onSave(arr.toString())
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Simpan", fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
