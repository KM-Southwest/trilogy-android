package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

/**
 * Interactive Table Dialog dengan dukungan Edit Sel, + Baris, + Kolom,
 * serta Merge & Unmerge horizontal/sel (kompatibel dengan format `merges` PC).
 */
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
    // Merge map: "r,c" -> Pair(rowSpan, colSpan)
    var merges by remember { mutableStateOf(mapOf<String, Pair<Int, Int>>()) }

    fun selectCell(r: Int, c: Int) {
        selR = r.coerceIn(0, rows.lastIndex)
        selC = c.coerceIn(0, (rows[selR].lastIndex).coerceAtLeast(0))
        editText = rows[selR][selC]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                "Tabel Interaktif (Merge / Unmerge)",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        val cols = rows.firstOrNull()?.size ?: 3
                        val newRow = mutableStateListOf<String>()
                        repeat(cols) { newRow.add("") }
                        rows.add(newRow)
                    }) { Text("+ Baris", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        rows.forEach { it.add("") }
                    }) { Text("+ Kolom", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
                        val currentCols = rows.firstOrNull()?.size ?: 1
                        if (selC + 1 < currentCols) {
                            val (rs, cs) = merges[key] ?: (1 to 1)
                            val nextCs = (cs + 1).coerceAtMost(currentCols - selC)
                            merges = merges + (key to (rs to nextCs))
                        }
                    }) { Text("⊞ Merge →", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        val key = "$selR,$selC"
                        merges = merges - key
                    }) { Text("Unmerge", fontSize = 10.sp) }
                }

                // Editable grid
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, TrilogyColors.BgCard, RoundedCornerShape(8.dp))
                ) {
                    rows.forEachIndexed { r, row ->
                        Row {
                            var c = 0
                            while (c < row.size) {
                                val span = merges["$r,$c"]?.second ?: 1
                                val isSelected = r == selR && c == selC
                                val cellC = c
                                Box(
                                    modifier = Modifier
                                        .width((88 * span).dp)
                                        .background(
                                            when {
                                                isSelected -> TrilogyColors.Accent.copy(alpha = 0.55f)
                                                r == 0 -> TrilogyColors.BgCard
                                                else -> TrilogyColors.BgInput
                                            }
                                        )
                                        .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.35f))
                                        .clickable { selectCell(r, cellC) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        row[cellC].ifEmpty { if (r == 0) "Header" else "·" },
                                        fontSize = 11.sp,
                                        fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                                        color = if (row[cellC].isEmpty()) TrilogyColors.TextMuted else TrilogyColors.TextPrimary
                                    )
                                }
                                c += span
                            }
                        }
                    }
                }

                Spacer(Modifier.padding(top = 2.dp))
                OutlinedTextField(
                    value = editText,
                    onValueChange = {
                        editText = it
                        if (selR in rows.indices && selC in rows[selR].indices) {
                            rows[selR][selC] = it
                        }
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
                        val parts = k.split(",")
                        if (parts.size == 2) {
                            mergesArr.put(
                                JSONObject()
                                    .put("row", parts[0].toInt())
                                    .put("col", parts[1].toInt())
                                    .put("rowspan", span.first)
                                    .put("colspan", span.second)
                            )
                        }
                    }
                    val out = JSONObject()
                        .put("rows", rows.size)
                        .put("cols", rows.firstOrNull()?.size ?: 0)
                        .put("cells", dataArr)
                        .put("merges", mergesArr)
                    onSave(out.toString())
                }
            ) { Text("Simpan Tabel") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
