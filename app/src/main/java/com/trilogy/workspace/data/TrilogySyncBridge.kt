package com.trilogy.workspace.data

import android.content.Context
import android.content.Intent
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class BridgeSyncStats(
    val added: Int,
    val skipped: Int,
    val autoClosed: Int,
)

data class BacklinkItem(
    val moduleLabel: String,
    val title: String,
    val detail: String,
)

object TrilogySyncBridge {
    private fun fmtRp(amount: Double): String {
        val safe = if (amount.isFinite()) amount else 0.0
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
        return "${if (safe < 0) "-" else ""}Rp ${nf.format(kotlin.math.abs(safe))}"
    }

    /**
     * Sinkronisasi 2 arah idempoten Keuangan <-> Planer (paritas penuh dengan shell/bridge.py PC):
     * - Utang aktif `[RWP-DEBT#sid]` -> buat rencana; jika Lunas -> otomatis Done.
     * - Target tabungan `[RWP-GOAL#sid]` -> buat rencana; jika tercapai -> otomatis Done.
     * - Pemasukan tidak tetap `[RWP-INCOME#sid]` -> buat rencana; jika cair -> otomatis Done.
     */
    fun syncFinanceToPlaner(repo: LocalRepository): BridgeSyncStats {
        val debts = repo.list("keuangan", "debts")
        val goals = repo.list("keuangan", "savings_goals")
        val incomes = repo.list("keuangan", "planned_incomes")
        val plans = repo.list("planer", "plans")
        val nowIso = Instant.now().toString()
        val nowDisp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

        var added = 0
        var skipped = 0
        var closed = 0

        fun findPlanByTag(tag: String): LocalRecord? =
            plans.firstOrNull { it.data.optString("notes", "").contains(tag) }

        fun closePlan(rec: LocalRecord) {
            if (rec.data.optString("status", "") != "Done") {
                val next = JSONObject(rec.data.toString())
                    .put("status", "Done")
                    .put("updated_at", nowIso)
                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                closed++
            }
        }

        // 1. Debts
        debts.forEach { dRec ->
            val d = dRec.data
            val tag = "[RWP-DEBT#${dRec.syncId}]"
            val existing = findPlanByTag(tag)
            val status = d.optString("status", "Aktif")
            if (status != "Aktif") {
                if (existing != null) closePlan(existing)
                return@forEach
            }
            if (existing != null) {
                skipped++
                return@forEach
            }
            val src = d.optString("source_name", "Utang")
            val due = d.optString("next_due_date", "").take(10)
            val inst = d.optDouble("installment_amount", 0.0)
            val planData = JSONObject()
                .put("name", "Bayar cicilan $src")
                .put("description", "Sinkron otomatis dari Keuangan (${fmtRp(inst)})")
                .put("status", "Belum")
                .put("plan_type", if (due.length == 10) "Bertenggat" else "Tanpa Tenggat")
                .put("target_datetime", if (due.length == 10) "$due 09:00" else "")
                .put("notes", "$tag Sumber: $src · Cicilan: ${fmtRp(inst)}")
                .put("priority_weight", 3)
                .put("created_at", nowDisp)
                .put("updated_at", nowIso)
            repo.upsertLocalEdit("planer", "plans", "plan-debt-${dRec.syncId.take(12)}", planData)
            added++
        }

        // 2. Savings Goals
        goals.forEach { gRec ->
            val g = gRec.data
            val tag = "[RWP-GOAL#${gRec.syncId}]"
            val existing = findPlanByTag(tag)
            val active = g.optInt("is_active", 1) != 0
            val saved = g.optDouble("current_saved", 0.0)
            val tgt = g.optDouble("target_amount", 0.0)
            val reached = tgt > 0.0 && saved >= tgt
            if (!active || reached) {
                if (existing != null) closePlan(existing)
                return@forEach
            }
            if (existing != null) {
                skipped++
                return@forEach
            }
            val name = g.optString("name", "Target Tabungan")
            val due = g.optString("target_date", "").take(10)
            val rem = (tgt - saved).coerceAtLeast(0.0)
            val planData = JSONObject()
                .put("name", "Target tabungan: $name")
                .put("description", "Sisa target: ${fmtRp(rem)}")
                .put("status", "Belum")
                .put("plan_type", if (due.length == 10) "Bertenggat" else "Tanpa Tenggat")
                .put("target_datetime", if (due.length == 10) "$due 09:00" else "")
                .put("notes", "$tag Target: $name · Sisa: ${fmtRp(rem)}")
                .put("priority_weight", 2)
                .put("created_at", nowDisp)
                .put("updated_at", nowIso)
            repo.upsertLocalEdit("planer", "plans", "plan-goal-${gRec.syncId.take(12)}", planData)
            added++
        }

        // 3. Planned Incomes
        incomes.forEach { iRec ->
            val inc = iRec.data
            val tag = "[RWP-INCOME#${iRec.syncId}]"
            val existing = findPlanByTag(tag)
            val st = inc.optString("status", "pending").lowercase()
            if (st !in listOf("pending", "aktif", "")) {
                if (existing != null) closePlan(existing)
                return@forEach
            }
            if (existing != null) {
                skipped++
                return@forEach
            }
            val src = inc.optString("source_name", inc.optString("title", "Pemasukan"))
            val due = inc.optString("expected_date", "").take(10)
            val est = inc.optDouble("estimated_amount", inc.optDouble("amount", 0.0))
            val planData = JSONObject()
                .put("name", "Follow-up pemasukan: $src")
                .put("description", "Estimasi cair: ${if (est > 0) fmtRp(est) else "Belum ditentukan"}")
                .put("status", "Belum")
                .put("plan_type", if (due.length == 10) "Bertenggat" else "Tanpa Tenggat")
                .put("target_datetime", if (due.length == 10) "$due 09:00" else "")
                .put("notes", "$tag Sumber: $src")
                .put("priority_weight", 2)
                .put("created_at", nowDisp)
                .put("updated_at", nowIso)
            repo.upsertLocalEdit("planer", "plans", "plan-inc-${iRec.syncId.take(12)}", planData)
            added++
        }

        return BridgeSyncStats(added = added, skipped = skipped, autoClosed = closed)
    }

    /**
     * Backlinks lintas modul: mencari tugas Planer & target/transaksi Keuangan
     * yang menautkan halaman Catatan (`catatan://<nb>/<pg>` atau syncId halaman).
     */
    fun getCatatanBacklinks(repo: LocalRepository, pageSyncId: String): List<BacklinkItem> {
        if (pageSyncId.isBlank()) return emptyList()
        val out = mutableListOf<BacklinkItem>()

        repo.list("planer", "plans").forEach { r ->
            val notes = r.data.optString("notes", "")
            val att = r.data.optString("attachment", "")
            if (notes.contains(pageSyncId) || att.contains(pageSyncId)) {
                out.add(
                    BacklinkItem(
                        moduleLabel = "Planer",
                        title = r.data.optString("name", "Tugas"),
                        detail = r.data.optString("status", "Belum"),
                    )
                )
            }
        }
        repo.list("keuangan", "savings_goals").forEach { r ->
            if (r.data.optString("notes", "").contains(pageSyncId)) {
                out.add(
                    BacklinkItem(
                        moduleLabel = "Tabungan",
                        title = r.data.optString("name", "Goal"),
                        detail = "${fmtRp(r.data.optDouble("current_saved", 0.0))} / ${fmtRp(r.data.optDouble("target_amount", 0.0))}",
                    )
                )
            }
        }
        repo.list("keuangan", "transactions").forEach { r ->
            if (r.data.optString("notes", "").contains(pageSyncId)) {
                out.add(
                    BacklinkItem(
                        moduleLabel = "Transaksi",
                        title = r.data.optString("item_name", r.data.optString("description", "Transaksi")),
                        detail = fmtRp(r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))),
                    )
                )
            }
        }
        return out
    }

    /**
     * Laporan Bulanan HTML (disimpan ke folder dokumen app & dibagikan ringkasannya lewat Share Sheet).
     */
    fun exportAndShareMonthlyReport(context: Context, repo: LocalRepository) {
        val month = LocalDate.now().toString().take(7)
        val accounts = repo.list("keuangan", "accounts")
        val txs = repo.list("keuangan", "transactions")
        val debts = repo.list("keuangan", "debts").filter { it.data.optString("status", "Aktif") == "Aktif" }
        val goals = repo.list("keuangan", "savings_goals").filter { it.data.optInt("is_active", 1) != 0 }

        val initBal = accounts.sumOf { it.data.optDouble("initial_balance", 0.0) }
        val incAll = txs.filter { it.data.optString("tx_type", it.data.optString("type")) == "income" }
            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val expAll = txs.filter { it.data.optString("tx_type", it.data.optString("type")) == "expense" }
            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val balance = initBal + incAll - expAll

        val incMonth = txs.filter {
            it.data.optString("tx_type", it.data.optString("type")) == "income" &&
                it.data.optString("occurred_at", it.updatedAt).startsWith(month)
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val expMonth = txs.filter {
            it.data.optString("tx_type", it.data.optString("type")) == "expense" &&
                it.data.optString("occurred_at", it.updatedAt).startsWith(month)
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }

        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val debtRows = if (debts.isEmpty()) "<tr><td colspan='3'>Tidak ada utang aktif.</td></tr>"
        else debts.joinToString("") {
            "<tr><td>${esc(it.data.optString("source_name", "Utang"))}</td>" +
                "<td>${esc(it.data.optString("next_due_date", "-").take(10))}</td>" +
                "<td style='text-align:right'>${fmtRp(it.data.optDouble("installment_amount", 0.0))}</td></tr>"
        }
        val goalRows = if (goals.isEmpty()) "<tr><td colspan='3'>Tidak ada target tabungan aktif.</td></tr>"
        else goals.joinToString("") {
            "<tr><td>${esc(it.data.optString("name", "Target"))}</td>" +
                "<td>${esc(it.data.optString("target_date", "-").take(10))}</td>" +
                "<td style='text-align:right'>${fmtRp(it.data.optDouble("current_saved", 0.0))} / ${fmtRp(it.data.optDouble("target_amount", 0.0))}</td></tr>"
        }

        val html = """<!DOCTYPE html>
<html lang="id"><head><meta charset="utf-8"><title>Laporan Keuangan $month</title>
<style>
body{font-family:system-ui,sans-serif;background:#0c0a0d;color:#f4eef1;margin:0;padding:24px;}
.kpis{display:flex;gap:12px;flex-wrap:wrap;margin:16px 0;}
.kpi{background:#151117;border:1px solid rgba(255,255,255,.1);border-radius:12px;padding:14px;flex:1;min-width:140px;}
table{width:100%;border-collapse:collapse;background:#151117;border-radius:10px;overflow:hidden;margin-bottom:18px;}
th,td{padding:10px;border-bottom:1px solid rgba(255,255,255,.08);text-align:left;font-size:13px;}
th{background:#26141c;color:#d9b99b;}
</style></head><body>
<h1>Laporan Keuangan — $month</h1>
<p>Rise with Purpose · Trilogy Workspace Android</p>
<div class="kpis">
  <div class="kpi"><small>Saldo Saat Ini</small><h2>${fmtRp(balance)}</h2></div>
  <div class="kpi"><small>Masuk Bulan Ini</small><h2 style="color:#5dd39e">${fmtRp(incMonth)}</h2></div>
  <div class="kpi"><small>Keluar Bulan Ini</small><h2 style="color:#f06c7a">${fmtRp(expMonth)}</h2></div>
</div>
<h3>Utang Aktif</h3><table><thead><tr><th>Sumber</th><th>Jatuh Tempo</th><th style='text-align:right'>Cicilan</th></tr></thead><tbody>$debtRows</tbody></table>
<h3>Target Tabungan</h3><table><thead><tr><th>Target</th><th>Tenggat</th><th style='text-align:right'>Progres</th></tr></thead><tbody>$goalRows</tbody></table>
</body></html>"""

        try {
            val outFile = File(context.getExternalFilesDir(null), "Laporan_Keuangan_${month}.html")
            outFile.writeText(html, Charsets.UTF_8)
            Toast.makeText(context, "Laporan disimpan: ${outFile.name}", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
        }

        val summary = buildString {
            appendLine("Laporan Keuangan $month — Rise with Purpose")
            appendLine("Saldo Saat Ini: ${fmtRp(balance)}")
            appendLine("Pemasukan Bulan Ini: ${fmtRp(incMonth)}")
            appendLine("Pengeluaran Bulan Ini: ${fmtRp(expMonth)}")
            appendLine("Utang Aktif: ${debts.size} · Target Tabungan: ${goals.size}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan $month")
            putExtra(Intent.EXTRA_TEXT, summary)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Laporan Keuangan $month"))
    }
}
