package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors

private fun safeStr(obj: org.json.JSONObject, key: String, fallback: String = ""): String {
    if (obj.isNull(key)) return fallback
    val v = obj.optString(key, fallback).trim()
    return if (v.isBlank() || v == "null") fallback else v
}

private data class GlobalHit(
    val moduleKey: String,
    val badge: String,
    val color: Color,
    val title: String,
    val subtitle: String,
)

/**
 * Pencarian Lintas Modul (setara Ctrl+K pada Mode Dalam di PC).
 */
@Composable
fun GlobalSearchDialog(
    repo: LocalRepository,
    revision: Int,
    onDismiss: () -> Unit,
    onSelectModule: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }

    val hits = remember(query, revision) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else buildList {
            repo.list("planer", "plans").forEach { r ->
                val name = r.data.optString("name", "")
                val desc = r.data.optString("description", "")
                if (name.lowercase().contains(q) || desc.lowercase().contains(q)) {
                    add(
                        GlobalHit(
                            "planer", "PLANER", TrilogyColors.PlanerRed,
                            name.ifBlank { "Rencana" },
                            safeStr(r.data, "target_datetime", safeStr(r.data, "status", ""))
                        )
                    )
                }
            }
            repo.list("keuangan", "transactions").forEach { r ->
                val notes = safeStr(r.data, "notes", "")
                val cat = safeStr(r.data, "category_name", "")
                val party = safeStr(r.data, "party", "")
                if (notes.lowercase().contains(q) || cat.lowercase().contains(q) || party.lowercase().contains(q)) {
                    add(
                        GlobalHit(
                            "keuangan", "UANG", TrilogyColors.KeuanganOrange,
                            notes.ifBlank { party.ifBlank { cat.ifBlank { "Transaksi" } } },
                            "${safeStr(r.data, "account_name", "Belum Ditentukan")} · Rp ${r.data.optLong("amount_idr", r.data.optLong("amount", 0L))}"
                        )
                    )
                }
            }
            repo.list("catatan", "pages").forEach { r ->
                val locked = r.data.opt("notebook_is_locked")
                val isLocked = when (locked) {
                    is Boolean -> locked
                    is Number -> locked.toInt() != 0
                    is String -> locked == "1" || locked.equals("true", ignoreCase = true)
                    else -> false
                }
                if (!isLocked) {
                    val title = r.data.optString("title", "")
                    val body = r.data.optString("content_text", r.data.optString("content", ""))
                    if (title.lowercase().contains(q) || body.lowercase().contains(q)) {
                        add(
                            GlobalHit(
                                "catatan", "NOTE", TrilogyColors.CatatanYellow,
                                title.ifBlank { "Halaman" },
                                "Diubah: ${r.updatedAt.take(10)}"
                            )
                        )
                    }
                }
            }
        }.take(25)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = { Text("Cari Lintas Modul", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Ketik rencana, transaksi, atau catatan…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when {
                        query.isBlank() -> Text("Cari apa saja di Planer, Keuangan, dan Catatan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                        hits.isEmpty() -> Text("Tidak ada hasil untuk \"$query\".", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                        else -> hits.forEach { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable {
                                        onSelectModule(hit.moduleKey)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    hit.badge,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = hit.color
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(hit.subtitle, fontSize = 10.sp, color = TrilogyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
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
