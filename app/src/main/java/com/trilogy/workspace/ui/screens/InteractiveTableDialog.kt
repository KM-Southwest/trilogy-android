package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONArray
import org.json.JSONObject

private data class TableSnapshot(
    val cells: List<List<String>>,
    val merges: Map<String, Pair<Int, Int>>
)

@Composable
fun InteractiveTableDialog(
    onDismiss: () -> Unit,
    onSave: (tableJson: String) -> Unit
) {
    val rows = remember {
        mutableStateListOf(
            mutableStateListOf("Kolom 1", "Kolom 2", "Kolom 3"),
            mutableStateListOf("", "", ""),
            mutableStateListOf("", "", ""),
        )
    }
    var selR by remember { mutableIntStateOf(0) }
    var selC by remember { mutableIntStateOf(0) }
    var editText by remember { mutableStateOf(rows[0][0]) }
    var merges by remember { mutableStateOf(mapOf<String, Pair<Int, Int>>()) }
    val undoStack = remember { mutableStateListOf<TableSnapshot>() }
    val redoStack = remember { mutableStateListOf<TableSnapshot>() }

    fun pushUndo() {
        undoStack.add(TableSnapshot(rows.map { it.toList() }, merges.toMap()))
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun restore(snap: TableSnapshot) {
        rows.clear()
        snap.cells.forEach { r -> rows.add(mutableStateListOf(*r.toTypedArray())) }
        merges = snap.merges.toMap()
        selR = selR.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        selC = selC.coerceIn(0, ((rows.firstOrNull()?.size ?: 1) - 1).coerceAtLeast(0))
        editText = rows.getOrNull(selR)?.getOrNull(selC) ?: ""
    }

    fun selectCell(r: Int, c: Int) {
        selR = r.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        selC = c.coerceIn(0, ((rows.getOrNull(selR)?.size ?: 1) - 1).coerceAtLeast(0))
        editText = rows.getOrNull(selR)?.getOrNull(selC) ?: ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tabel Interaktif", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = undoStack.isNotEmpty(), onClick = {
                        redoStack.add(TableSnapshot(rows.map { it.toList() }, merges.toMap()))
                        restore(undoStack.removeAt(undoStack.lastIndex))
                    }) { Text("Undo", fontSize = 11.sp) }
                    TextButton(enabled = redoStack.isNotEmpty(), onClick = {
                        undoStack.add(TableSnapshot(rows.map { it.toList() }, merges.toMap()))
                        restore(redoStack.removeAt(redoStack.lastIndex))
                    }) { Text("Redo", fontSize = 11.sp) }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(onClick = {
                        pushUndo()
                        val cols = rows.firstOrNull()?.size ?: 3
                        rows.add((selR + 1).coerceAtMost(rows.size), mutableStateListOf(*Array(cols) { "" }))
                    }) { Text("+Baris", fontSize = 10.sp) }
                    OutlinedButton(enabled = rows.size > 1, onClick = {
                        pushUndo()
                        rows.removeAt(selR.coerceIn(0, rows.lastIndex))
                        selectCell(selR, selC)
                    }) { Text("-Baris", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        pushUndo()
                        val ins = (selC + 1).coerceAtMost(rows.firstOrNull()?.size ?: 0)
                        rows.forEach { it.add(ins, "") }
                    }) { Text("+Kol", fontSize = 10.sp) }
                    OutlinedButton(enabled = (rows.firstOrNull()?.size ?: 1) > 1, onClick = {
                        pushUndo()
                        val del = selC.coerceIn(0, (rows.firstOrNull()?.lastIndex ?: 0))
                        rows.forEach { if (del in it.indices) it.removeAt(del) }
                        selectCell(selR, selC)
                    }) { Text("-Kol", fontSize = 10.sp) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
                        val colCount = rows.firstOrNull()?.size ?: 1
                        if (selC + 1 < colCount) {
                            pushUndo()
                            val (rs, cs) = merges[key] ?: (1 to 1)
                            merges = merges + (key to (rs to (cs + 1).coerceAtMost(colCount - selC)))
                        }
                    }) { Text("Merge \u2192", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
                        if (selR + 1 < rows.size) {
                            pushUndo()
                            val (rs, cs) = merges[key] ?: (1 to 1)
                            merges = merges + (key to ((rs + 1).coerceAtMost(rows.size - selR) to cs))
                        }
                    }) { Text("Merge \u2193", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
                        if (merges.containsKey(key)) {
                            pushUndo()
                            merges = merges - key
                        }
                    }) { Text("Unmerge", fontSize = 10.sp) }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, TrilogyColors.BgCard, RoundedCornerShape(8.dp))
                ) {
                    val hidden = mutableSetOf<String>()
                    merges.forEach { (k, span) ->
                        val p = k.split(",")
                        if (p.size == 2) {
                            val mr = p[0].toInt(); val mc = p[1].toInt()
                            for (dr in 0 until span.first) {
                                for (dc in 0 until span.second) {
                                    if (dr != 0 || dc != 0) hidden.add("${mr + dr},${mc + dc}")
                                }
                            }
                        }
                    }
                    rows.forEachIndexed { r, row ->
                        Row {
                            for (c in row.indices) {
                                if ("$r,$c" in hidden) continue
                                val (rs, cs) = merges["$r,$c"] ?: (1 to 1)
                                val isSel = r == selR && c == selC
                                val cellC = c
                                Box(
                                    modifier = Modifier
                                        .width((84 * cs).dp)
                                        .background(
                                            when {
                                                isSel -> TrilogyColors.Accent.copy(alpha = 0.55f)
                                                r == 0 -> TrilogyColors.BgCard
                                                else -> TrilogyColors.BgInput
                                            }
                                        )
                                        .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.35f))
                                        .clickable { selectCell(r, cellC) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val badge = if (rs > 1 || cs > 1) " [${rs}\u00D7$cs]" else ""
                                    Text(
                                        (row[cellC].ifEmpty { if (r == 0) "Header" else "\u00B7" }) + badge,
                                        fontSize = 11.sp,
                                        fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                                        color = if (row[cellC].isEmpty()) TrilogyColors.TextMuted else TrilogyColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editText,
                    onValueChange = {
                        if (editText != it) pushUndo()
                        editText = it
                        if (selR in rows.indices && selC in rows[selR].indices) rows[selR][selC] = it
                    },
                    label = { Text("Edit Sel [Baris ${selR + 1}, Kolom ${selC + 1}]") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                onClick = {
                    val dataArr = JSONArray()
                    rows.forEach { r ->
                        val rArr = JSONArray()
                        r.forEach { rArr.put(it) }
                        dataArr.put(rArr)
                    }
                    val mergesArr = JSONArray()
                    merges.forEach { (k, span) ->
                        val p = k.split(",")
                        if (p.size == 2) {
                            mergesArr.put(
                                JSONObject().put("row", p[0].toInt()).put("col", p[1].toInt())
                                    .put("rowspan", span.first).put("colspan", span.second)
                            )
                        }
                    }
                    onSave(JSONObject().put("rows", rows.size).put("cols", rows.firstOrNull()?.size ?: 0).put("cells", dataArr).put("merges", mergesArr).toString())
                }
            ) { Text("Simpan Tabel") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
