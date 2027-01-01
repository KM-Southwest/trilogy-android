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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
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
    initialJson: String? = null,
    onDismiss: () -> Unit,
    onSave: (tableJson: String) -> Unit
) {
    val rows = remember(initialJson) {
        val list = mutableStateListOf<androidx.compose.runtime.snapshots.SnapshotStateList<String>>()
        val parsed = initialJson?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        val cellsArr = parsed?.optJSONArray("cells")
        if (cellsArr != null && cellsArr.length() > 0) {
            for (r in 0 until cellsArr.length()) {
                val rArr = cellsArr.optJSONArray(r) ?: continue
                val rowList = mutableStateListOf<String>()
                for (c in 0 until rArr.length()) rowList.add(rArr.optString(c, ""))
                if (rowList.isNotEmpty()) list.add(rowList)
            }
        }
        if (list.isEmpty()) {
            list.add(mutableStateListOf("Kolom 1", "Kolom 2", "Kolom 3"))
            list.add(mutableStateListOf("", "", ""))
            list.add(mutableStateListOf("", "", ""))
        }
        list
    }
    var selR by remember(initialJson) { mutableIntStateOf(0) }
    var selC by remember(initialJson) { mutableIntStateOf(0) }
    var editText by remember(initialJson) { mutableStateOf(rows.firstOrNull()?.firstOrNull() ?: "") }
    var merges by remember(initialJson) {
        val m = mutableMapOf<String, Pair<Int, Int>>()
        val parsed = initialJson?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        val mArr = parsed?.optJSONArray("merges")
        if (mArr != null) {
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i) ?: continue
                m["${o.optInt("row")},${o.optInt("col")}"] =
                    o.optInt("rowspan", 1).coerceAtLeast(1) to o.optInt("colspan", 1).coerceAtLeast(1)
            }
        }
        mutableStateOf(m.toMap())
    }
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

    fun applyText(next: String) {
        if (editText != next) pushUndo()
        editText = next
        if (selR in rows.indices && selC in rows[selR].indices) rows[selR][selC] = next
    }

    val colCount = rows.firstOrNull()?.size ?: 1
    val gridSnapshot = rows.map { it.toList() }
    val selectedRef = "${CatatanFormulaEngine.colIndexToLetters(selC)}${selR + 1}"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (initialJson != null) "Edit Tabel" else "Tabel Interaktif", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(onClick = {
                        pushUndo()
                        val insR = (selR + 1).coerceAtMost(rows.size)
                        val cols = rows.firstOrNull()?.size ?: 3
                        rows.add(insR, mutableStateListOf(*Array(cols) { "" }))
                        merges = merges.mapNotNull { (k, sp) ->
                            val p = k.split(",")
                            if (p.size != 2) null
                            else {
                                val mr = p[0].toInt(); val mc = p[1].toInt()
                                val nr = if (mr >= insR) mr + 1 else mr
                                "$nr,$mc" to sp
                            }
                        }.toMap()
                    }) { Text("+Baris", fontSize = 10.sp) }
                    OutlinedButton(enabled = rows.size > 1, onClick = {
                        pushUndo()
                        val delR = selR.coerceIn(0, rows.lastIndex)
                        rows.removeAt(delR)
                        merges = merges.mapNotNull { (k, sp) ->
                            val p = k.split(",")
                            if (p.size != 2) null
                            else {
                                val mr = p[0].toInt(); val mc = p[1].toInt()
                                when {
                                    mr == delR -> null
                                    mr > delR -> "${mr - 1},$mc" to (sp.first.coerceAtMost(rows.size - (mr - 1)) to sp.second)
                                    else -> k to (sp.first.coerceAtMost(rows.size - mr) to sp.second)
                                }
                            }
                        }.filter { it.second.first >= 1 && it.second.second >= 1 }.toMap()
                        selectCell(selR, selC)
                    }) { Text("-Baris", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        pushUndo()
                        val insC = (selC + 1).coerceAtMost(rows.firstOrNull()?.size ?: 0)
                        rows.forEach { it.add(insC, "") }
                        val newCols = rows.firstOrNull()?.size ?: 1
                        merges = merges.mapNotNull { (k, sp) ->
                            val p = k.split(",")
                            if (p.size != 2) null
                            else {
                                val mr = p[0].toInt(); val mc = p[1].toInt()
                                val nc = if (mc >= insC) mc + 1 else mc
                                "$mr,$nc" to (sp.first to sp.second.coerceAtMost(newCols - nc))
                            }
                        }.toMap()
                    }) { Text("+Kol", fontSize = 10.sp) }
                    OutlinedButton(enabled = (rows.firstOrNull()?.size ?: 1) > 1, onClick = {
                        pushUndo()
                        val delC = selC.coerceIn(0, (rows.firstOrNull()?.lastIndex ?: 0))
                        rows.forEach { if (delC in it.indices) it.removeAt(delC) }
                        val newCols = rows.firstOrNull()?.size ?: 1
                        merges = merges.mapNotNull { (k, sp) ->
                            val p = k.split(",")
                            if (p.size != 2) null
                            else {
                                val mr = p[0].toInt(); val mc = p[1].toInt()
                                when {
                                    mc == delC -> null
                                    mc > delC -> "$mr,${mc - 1}" to (sp.first to sp.second.coerceAtMost(newCols - (mc - 1)))
                                    else -> k to (sp.first to sp.second.coerceAtMost(newCols - mc))
                                }
                            }
                        }.filter { it.second.first >= 1 && it.second.second >= 1 }.toMap()
                        selectCell(selR, selC)
                    }) { Text("-Kol", fontSize = 10.sp) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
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
                    OutlinedButton(enabled = rows.size > 2, onClick = {
                        pushUndo()
                        val header = rows.first()
                        val sortedBody = rows.drop(1).sortedBy { r ->
                            r.getOrNull(selC)?.lowercase().orEmpty()
                        }
                        rows.clear()
                        rows.add(header)
                        sortedBody.forEach { rows.add(it) }
                        merges = merges.filterKeys { it.startsWith("0,") }
                        selectCell(selR, selC)
                    }) { Text("Sort A–Z", fontSize = 10.sp) }
                    OutlinedButton(enabled = rows.size > 2, onClick = {
                        pushUndo()
                        val header = rows.first()
                        val sortedBody = rows.drop(1).sortedByDescending { r ->
                            r.getOrNull(selC)?.lowercase().orEmpty()
                        }
                        rows.clear()
                        rows.add(header)
                        sortedBody.forEach { rows.add(it) }
                        merges = merges.filterKeys { it.startsWith("0,") }
                        selectCell(selR, selC)
                    }) { Text("Sort Z–A", fontSize = 10.sp) }
                }

                // Quick formula & checklist token chips
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val colL = CatatanFormulaEngine.colIndexToLetters(selC)
                    listOf(
                        "SUM" to "=SUM(${colL}2:${colL}${(selR).coerceAtLeast(2)})",
                        "AVG" to "=AVG(${colL}2:${colL}${(selR).coerceAtLeast(2)})",
                        "COUNT" to "=COUNT(${colL}2:${colL}${(selR).coerceAtLeast(2)})",
                        "IF" to "=IF(${colL}2>0,\"Ya\",\"Tidak\")",
                        "☐" to "☐",
                        "☑" to "☑",
                    ).forEach { (label, snip) ->
                        FilterChip(
                            selected = false,
                            onClick = { applyText(snip) },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, TrilogyColors.BgCard, RoundedCornerShape(8.dp))
                ) {
                    // Column letter header
                    Row {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .background(TrilogyColors.BgRoot)
                                .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.25f))
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("#", fontSize = 9.sp, color = TrilogyColors.TextMuted) }
                        for (c in 0 until colCount) {
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .background(TrilogyColors.BgRoot)
                                    .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.25f))
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    CatatanFormulaEngine.colIndexToLetters(c),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (c == selC) TrilogyColors.CatatanYellow else TrilogyColors.TextMuted
                                )
                            }
                        }
                    }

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
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .background(TrilogyColors.BgRoot)
                                    .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.25f))
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${r + 1}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (r == selR) TrilogyColors.CatatanYellow else TrilogyColors.TextMuted
                                )
                            }
                            for (c in row.indices) {
                                if ("$r,$c" in hidden) continue
                                val (rs, cs) = merges["$r,$c"] ?: (1 to 1)
                                val isSel = r == selR && c == selC
                                val rawVal = row[c]
                                val isFormula = rawVal.trim().startsWith("=")
                                val dispVal = if (isFormula) CatatanFormulaEngine.evaluateCellDisplay(rawVal, gridSnapshot) else rawVal
                                val cellC = c
                                Box(
                                    modifier = Modifier
                                        .width((84 * cs).dp)
                                        .background(
                                            when {
                                                isSel -> TrilogyColors.Accent.copy(alpha = 0.55f)
                                                r == 0 -> TrilogyColors.BgCard
                                                isFormula -> TrilogyColors.Ok.copy(alpha = 0.14f)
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
                                        (dispVal.ifEmpty { if (r == 0) "Header" else "\u00B7" }) + badge,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (r == 0 || isFormula) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            dispVal.startsWith("#") && isFormula -> TrilogyColors.Danger
                                            isFormula -> TrilogyColors.Ok
                                            rawVal.isEmpty() -> TrilogyColors.TextMuted
                                            else -> TrilogyColors.TextPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (editText.trim().startsWith("=")) {
                    val computed = CatatanFormulaEngine.evaluateCellDisplay(editText, gridSnapshot)
                    Text(
                        "fx [$selectedRef] → $computed",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (computed.startsWith("#")) TrilogyColors.Danger else TrilogyColors.Ok
                    )
                }

                OutlinedTextField(
                    value = editText,
                    onValueChange = { applyText(it) },
                    label = { Text("Sel $selectedRef (dukung =SUM, =AVG, =IF, ☐/☑)") },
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
