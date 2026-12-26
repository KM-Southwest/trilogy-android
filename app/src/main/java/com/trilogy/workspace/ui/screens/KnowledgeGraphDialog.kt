package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Knowledge Graph Native (Compose Canvas) untuk memvisualisasikan
 * relasi antar halaman Catatan via sintaks `[[Judul Halaman]]`.
 */
@Composable
fun KnowledgeGraphDialog(
    pages: List<LocalRecord>,
    onDismiss: () -> Unit,
    onSelectPage: (LocalRecord) -> Unit,
) {
    val visiblePages = remember(pages) { pages.take(18) }
    val edges = remember(visiblePages) {
        val linkRegex = Regex("\\[\\[([^\\]]+)]]")
        val idxByTitle = visiblePages.mapIndexedNotNull { idx, rec ->
            val t = rec.data.optString("title", "").trim().lowercase()
            if (t.isNotEmpty()) t to idx else null
        }.toMap()
        val list = mutableListOf<Pair<Int, Int>>()
        visiblePages.forEachIndexed { i, rec ->
            val body = rec.data.optString("content_text", rec.data.optString("content", ""))
            linkRegex.findAll(body).forEach { m ->
                val target = idxByTitle[m.groupValues[1].trim().lowercase()]
                if (target != null && target != i) list.add(i to target)
            }
        }
        list.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                "Knowledge Graph (${visiblePages.size} node · ${edges.size} relasi)",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TrilogyColors.BgInput)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val n = visiblePages.size
                        if (n == 0) return@Canvas
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val rx = (size.width * 0.36f).coerceAtLeast(40f)
                        val ry = (size.height * 0.36f).coerceAtLeast(40f)
                        val pts = List(n) { i ->
                            val angle = (2.0 * Math.PI * i) / n - Math.PI / 2.0
                            Offset((cx + rx * cos(angle)).toFloat(), (cy + ry * sin(angle)).toFloat())
                        }
                        edges.forEach { (a, b) ->
                            drawLine(
                                color = TrilogyColors.CatatanYellow.copy(alpha = 0.55f),
                                start = pts[a],
                                end = pts[b],
                                strokeWidth = 2.5f
                            )
                        }
                        pts.forEachIndexed { idx, p ->
                            val linked = edges.any { it.first == idx || it.second == idx }
                            drawCircle(
                                color = if (linked) TrilogyColors.CatatanYellow else TrilogyColors.Secondary,
                                radius = if (linked) 11f else 8f,
                                center = p
                            )
                        }
                    }
                }
                Text(
                    "Gunakan [[Judul Halaman]] di isi catatan untuk membuat tautan antar node.",
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    visiblePages.take(6).forEach { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TrilogyColors.BgCard)
                                .clickable { onSelectPage(rec); onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                rec.data.optString("title", "Halaman"),
                                fontSize = 12.sp,
                                color = TrilogyColors.TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
