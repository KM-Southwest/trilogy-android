package com.trilogy.workspace.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONArray
import org.json.JSONObject

/**
 * PDF Viewer & Quick Annotator native Android berbasis `PdfRenderer`.
 */
@Composable
fun PdfViewerDialog(
    initialNote: String = "",
    onDismiss: () -> Unit,
    onSaveAnnotation: (pdfName: String, pageIndex: Int, note: String, inkJson: String) -> Unit
) {
    val context = LocalContext.current
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf("") }
    var annotationNote by remember(initialNote) { mutableStateOf(initialNote) }

    var pfdHolder by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var rendererHolder by remember { mutableStateOf<PdfRenderer?>(null) }
    val strokesByPage = remember { mutableStateMapOf<Int, List<List<Offset>>>() }
    val overlayStrokes = remember { mutableStateListOf<List<Offset>>() }
    val redoStrokes = remember { mutableStateListOf<List<Offset>>() }
    var bookmarkedPages by remember { mutableStateOf(setOf<Int>()) }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var drawMode by remember { mutableStateOf(false) }

    fun renderPage(idx: Int) {
        val r = rendererHolder ?: return
        if (idx < 0 || idx >= r.pageCount) return
        try {
            // Simpan goresan halaman lama & muat goresan halaman tujuan agar tidak bocor antar halaman
            if (renderedBitmap != null) {
                strokesByPage[pageIndex] = overlayStrokes.toList()
            }
            val page = r.openPage(idx)
            val width = 1080
            val height = (page.height * (width.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            val oldBmp = renderedBitmap
            renderedBitmap = bmp
            if (oldBmp != null && oldBmp !== bmp && !oldBmp.isRecycled) {
                oldBmp.recycle()
            }
            overlayStrokes.clear()
            strokesByPage[idx]?.let { overlayStrokes.addAll(it) }
            redoStrokes.clear()
            activeStroke = emptyList()
            pageIndex = idx
            errorMsg = ""
        } catch (e: Exception) {
            errorMsg = "Gagal render halaman: ${e.message}"
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                rendererHolder?.close()
                pfdHolder?.close()
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    val renderer = PdfRenderer(pfd)
                    pfdHolder = pfd
                    rendererHolder = renderer
                    pdfUri = uri
                    pageCount = renderer.pageCount
                    // Reset state anotasi & bookmark dari dokumen PDF sebelumnya
                    strokesByPage.clear()
                    overlayStrokes.clear()
                    redoStrokes.clear()
                    activeStroke = emptyList()
                    bookmarkedPages = emptySet()
                    renderPage(0)
                }
            } catch (e: Exception) {
                errorMsg = "Gagal membuka PDF: ${e.message}"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                renderedBitmap?.let { if (!it.isRecycled) it.recycle() }
                renderedBitmap = null
                rendererHolder?.close()
                pfdHolder?.close()
            } catch (_: Exception) {
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = TrilogyColors.PlanerRed)
                Spacer(Modifier.width(8.dp))
                Text("PDF Annotator", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pdfUri == null) {
                    Text(
                        "Pilih file PDF dari penyimpanan HP untuk dibuka & diberi catatan per halaman.",
                        fontSize = 12.sp,
                        color = TrilogyColors.TextMuted
                    )
                    Button(
                        onClick = { launcher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                    ) { Text("Pilih File PDF") }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            enabled = pageIndex > 0,
                            onClick = { renderPage(pageIndex - 1) }
                        ) { Icon(Icons.Filled.ChevronLeft, contentDescription = "Sebelumnya") }
                        Text(
                            "Hal ${pageIndex + 1} / $pageCount",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.Secondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                bookmarkedPages = if (pageIndex in bookmarkedPages) {
                                    bookmarkedPages - pageIndex
                                } else {
                                    bookmarkedPages + pageIndex
                                }
                            }) {
                                Text(
                                    if (pageIndex in bookmarkedPages) "★" else "☆",
                                    fontSize = 16.sp,
                                    color = if (pageIndex in bookmarkedPages) TrilogyColors.CatatanYellow else TrilogyColors.TextMuted
                                )
                            }
                            IconButton(
                                enabled = pageIndex < pageCount - 1,
                                onClick = { renderPage(pageIndex + 1) }
                            ) { Icon(Icons.Filled.ChevronRight, contentDescription = "Berikutnya") }
                        }
                    }

                    if (bookmarkedPages.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Bookmark:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                            bookmarkedPages.sorted().forEach { bmIdx ->
                                TextButton(onClick = { renderPage(bmIdx) }) {
                                    Text(
                                        "★${bmIdx + 1}",
                                        fontSize = 10.sp,
                                        color = if (bmIdx == pageIndex) TrilogyColors.CatatanYellow else TrilogyColors.Secondary
                                    )
                                }
                            }
                        }
                    }

                    renderedBitmap?.let { bmp ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { drawMode = !drawMode }) {
                                Text(if (drawMode) "Stabilo Aktif ✎" else "Coret di PDF", fontSize = 11.sp)
                            }
                            if (overlayStrokes.isNotEmpty()) {
                                OutlinedButton(onClick = {
                                    redoStrokes.add(overlayStrokes.removeAt(overlayStrokes.lastIndex))
                                }) {
                                    Text("Undo", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { overlayStrokes.clear(); redoStrokes.clear() }) {
                                    Text("Bersihkan", fontSize = 11.sp)
                                }
                            }
                            if (redoStrokes.isNotEmpty()) {
                                OutlinedButton(onClick = {
                                    overlayStrokes.add(redoStrokes.removeAt(redoStrokes.lastIndex))
                                }) {
                                    Text("Redo", fontSize = 11.sp)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Halaman PDF ${pageIndex + 1}",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                            Canvas(
                                modifier = Modifier
                                    .matchParentSize()
                                    .then(
                                        if (drawMode) {
                                            Modifier.pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragStart = { activeStroke = listOf(it) },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        activeStroke = activeStroke + change.position
                                                    },
                                                    onDragEnd = {
                                                        if (activeStroke.size > 1) {
                                                            overlayStrokes.add(activeStroke)
                                                            redoStrokes.clear()
                                                        }
                                                        activeStroke = emptyList()
                                                    },
                                                    onDragCancel = { activeStroke = emptyList() }
                                                )
                                            }
                                        } else Modifier
                                    )
                            ) {
                                fun drawPts(pts: List<Offset>) {
                                    if (pts.size < 2) return
                                    val p = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                                    }
                                    drawPath(
                                        path = p,
                                        color = Color(0x88FACC15),
                                        style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                                overlayStrokes.forEach { drawPts(it) }
                                if (activeStroke.size > 1) drawPts(activeStroke)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = annotationNote,
                        onValueChange = { annotationNote = it },
                        label = { Text("Anotasi / Catatan Hal ${pageIndex + 1}") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { launcher.launch(arrayOf("application/pdf")) }) {
                            Text("Ganti PDF", fontSize = 11.sp)
                        }
                        Button(
                            enabled = annotationNote.isNotBlank() || overlayStrokes.isNotEmpty(),
                            onClick = {
                                val name = pdfUri?.lastPathSegment?.substringAfterLast('/') ?: "Dokumen.pdf"
                                val inkArr = JSONArray()
                                overlayStrokes.forEach { stroke ->
                                    val sArr = JSONArray()
                                    stroke.forEach { pt -> sArr.put(JSONArray().put(pt.x).put(pt.y)) }
                                    inkArr.put(
                                        JSONObject()
                                            .put("page", pageIndex + 1)
                                            .put("tool", "highlighter")
                                            .put("color", "#FACC15")
                                            .put("width", 18.0)
                                            .put("alpha", 0.53)
                                            .put("points", sArr)
                                    )
                                }
                                onSaveAnnotation(
                                    name,
                                    pageIndex + 1,
                                    annotationNote.trim().ifEmpty { "(Coretan stabilo)" },
                                    if (overlayStrokes.isNotEmpty()) inkArr.toString() else ""
                                )
                                annotationNote = ""
                                overlayStrokes.clear()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                        ) { Text("Simpan Anotasi", fontSize = 11.sp) }
                    }
                }
                if (errorMsg.isNotEmpty()) {
                    Text(errorMsg, fontSize = 11.sp, color = TrilogyColors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
