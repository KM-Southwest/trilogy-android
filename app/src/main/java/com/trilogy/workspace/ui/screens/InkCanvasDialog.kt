package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONArray
import org.json.JSONObject

private data class InkStroke(
    val color: Color,
    val width: Float,
    val points: List<Offset>
)

/**
 * Dialog Ink Canvas native berbasis Jetpack Compose Canvas.
 * Menyimpan coretan sebagai JSON array ke `page_blocks` (`block_type = "ink"`).
 */
@Composable
fun InkCanvasDialog(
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
    val strokes = remember { mutableStateListOf<InkStroke>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ink Canvas", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row {
                    IconButton(
                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                        modifier = Modifier.size(32.dp)
                    ) { Icon(Icons.Filled.Undo, contentDescription = "Undo", tint = TrilogyColors.Secondary) }
                    IconButton(
                        onClick = { strokes.clear(); currentPoints = emptyList() },
                        modifier = Modifier.size(32.dp)
                    ) { Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = TrilogyColors.Danger) }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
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
                        listOf(3f to "S", 6f to "M", 11f to "L").forEach { (w, lbl) ->
                            FilterChip(
                                selected = brushWidth == w,
                                onClick = { brushWidth = w },
                                label = { Text(lbl, fontSize = 10.sp) }
                            )
                        }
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
                            .pointerInput(selectedColor, brushWidth) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        currentPoints = listOf(offset)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentPoints = currentPoints + change.position
                                    },
                                    onDragEnd = {
                                        if (currentPoints.isNotEmpty()) {
                                            strokes.add(InkStroke(selectedColor, brushWidth, currentPoints))
                                            currentPoints = emptyList()
                                        }
                                    },
                                    onDragCancel = {
                                        currentPoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        fun drawStroke(pts: List<Offset>, color: Color, width: Float) {
                            if (pts.size < 2) {
                                pts.firstOrNull()?.let { drawCircle(color, width / 2f, it) }
                                return
                            }
                            val p = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                            }
                            drawPath(
                                path = p,
                                color = color,
                                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        strokes.forEach { s -> drawStroke(s.points, s.color, s.width) }
                        if (currentPoints.isNotEmpty()) drawStroke(currentPoints, selectedColor, brushWidth)
                    }
                }
                Text(
                    "${strokes.size} goresan siap disimpan ke halaman.",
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
                                .put("color", "#%08X".format(s.color.toArgb()))
                                .put("width", s.width)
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
