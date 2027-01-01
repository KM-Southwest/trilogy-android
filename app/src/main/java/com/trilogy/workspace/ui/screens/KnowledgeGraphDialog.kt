package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Knowledge Graph Native (Compose Canvas) untuk memvisualisasikan
 * relasi antar halaman Catatan via sintaks `[[Judul Halaman]]`.
 * Mendukung filter per Notebook, pinch-to-zoom/pan, serta inspeksi Backlinks.
 */
@Composable
fun KnowledgeGraphDialog(
    pages: List<LocalRecord>,
    notebooks: List<LocalRecord> = emptyList(),
    noteToNbMap: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit,
    onSelectPage: (LocalRecord) -> Unit,
) {
    var selectedNbUid by remember { mutableStateOf("ALL") }
    var focusedPage by remember { mutableStateOf<LocalRecord?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(0.6f, 3.0f)
        panOffset += panChange
    }

    val filteredPages = remember(pages, selectedNbUid, noteToNbMap) {
        if (selectedNbUid == "ALL") pages else pages.filter {
            val rawNb = it.data.optString("notebook_uid", "")
            val resolvedNb = if (rawNb.isNotBlank() && rawNb != "null") rawNb
            else noteToNbMap[it.data.optString("note_uid", "")].orEmpty()
            resolvedNb == selectedNbUid
        }
    }
    val visiblePages = remember(filteredPages) { filteredPages.take(24) }
    val edges = remember(visiblePages) {
        val linkRegex = Regex("\\[\\[([^\\]]+)]]")
        val idxByTitle = visiblePages.mapIndexedNotNull { idx, rec ->
            val t = rec.data.optString("title", "").trim().lowercase()
            if (t.isNotEmpty()) t to idx else null
        }.toMap()
        val list = mutableListOf<Pair<Int, Int>>()
        visiblePages.forEachIndexed { i, rec ->
            val raw = rec.data.optString("content_text", rec.data.optString("content", ""))
            val body = CatatanBlockAdapter.stripHtmlPreserveChecklist(raw)
            linkRegex.findAll(body).forEach { m ->
                val target = idxByTitle[m.groupValues[1].trim().lowercase()]
                if (target != null && target != i) list.add(i to target)
            }
        }
        list.distinct()
    }

    val focusedIdx = focusedPage?.let { fp -> visiblePages.indexOfFirst { it.syncId == fp.syncId } } ?: -1
    val backlinks = if (focusedIdx >= 0) edges.filter { it.second == focusedIdx }.mapNotNull { visiblePages.getOrNull(it.first) } else emptyList()
    val outgoing = if (focusedIdx >= 0) edges.filter { it.first == focusedIdx }.mapNotNull { visiblePages.getOrNull(it.second) } else emptyList()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Graph (${visiblePages.size} node · ${edges.size} relasi)",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                TextButton(onClick = { scale = 1f; panOffset = Offset.Zero }) {
                    Text("Reset", fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (notebooks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedNbUid == "ALL",
                            onClick = { selectedNbUid = "ALL"; focusedPage = null },
                            label = { Text("Semua", fontSize = 10.sp) }
                        )
                        notebooks.forEach { nb ->
                            val nbName = nb.data.optString("title", nb.data.optString("name", "NB"))
                            FilterChip(
                                selected = selectedNbUid == nb.syncId,
                                onClick = { selectedNbUid = nb.syncId; focusedPage = null },
                                label = { Text(nbName.take(14), fontSize = 10.sp) }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TrilogyColors.BgInput)
                        .transformable(transformState)
                ) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = panOffset.x,
                                translationY = panOffset.y
                            )
                    ) {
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
                            val highlighted = focusedIdx >= 0 && (a == focusedIdx || b == focusedIdx)
                            drawLine(
                                color = if (highlighted) TrilogyColors.CatatanYellow else TrilogyColors.CatatanYellow.copy(alpha = 0.40f),
                                start = pts[a],
                                end = pts[b],
                                strokeWidth = if (highlighted) 3.8f else 2f
                            )
                        }
                        pts.forEachIndexed { idx, p ->
                            val isFocus = idx == focusedIdx
                            val linked = edges.any { it.first == idx || it.second == idx }
                            drawCircle(
                                color = when {
                                    isFocus -> TrilogyColors.AccentBright
                                    linked -> TrilogyColors.CatatanYellow
                                    else -> TrilogyColors.Secondary
                                },
                                radius = when {
                                    isFocus -> 15f
                                    linked -> 11f
                                    else -> 8f
                                },
                                center = p
                            )
                        }
                    }
                }
                Text(
                    "Pinch/drag untuk zoom & geser. Gunakan [[Judul Halaman]] untuk menautkan.",
                    fontSize = 10.sp,
                    color = TrilogyColors.TextMuted
                )

                if (focusedPage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TrilogyColors.BgCard)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            focusedPage!!.data.optString("title", "Halaman"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.CatatanYellow
                        )
                        Text(
                            "← Backlinks (${backlinks.size}): ${backlinks.joinToString(", ") { it.data.optString("title", "?") }.ifEmpty { "Belum ada" }}",
                            fontSize = 10.sp,
                            color = TrilogyColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "→ Tautan keluar (${outgoing.size}): ${outgoing.joinToString(", ") { it.data.optString("title", "?") }.ifEmpty { "Belum ada" }}",
                            fontSize = 10.sp,
                            color = TrilogyColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = { onSelectPage(focusedPage!!); onDismiss() }) {
                            Text("Buka Halaman Ini", fontSize = 11.sp, color = TrilogyColors.Ok)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    visiblePages.forEach { rec ->
                        val active = focusedPage?.syncId == rec.syncId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) TrilogyColors.Accent.copy(alpha = 0.45f) else TrilogyColors.BgCard)
                                .clickable {
                                    if (active) {
                                        onSelectPage(rec)
                                        onDismiss()
                                    } else {
                                        focusedPage = rec
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                rec.data.optString("title", "Halaman"),
                                fontSize = 11.sp,
                                color = TrilogyColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(if (active) "Buka" else "Cek", fontSize = 10.sp, color = TrilogyColors.CatatanYellow)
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
