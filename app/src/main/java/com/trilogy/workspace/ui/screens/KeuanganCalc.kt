package com.trilogy.workspace.ui.screens

import com.trilogy.workspace.data.LocalRepository
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/**
 * Single Source of Truth (DRY) untuk seluruh perhitungan finansial Keuangan Android.
 * Menghindari duplikasi logika saldo, Net Worth, dan format Rp di banyak file.
 */
object KeuanganCalc {
    fun formatRp(amount: Double, privacy: Boolean = false, signed: Boolean = false): String {
        if (privacy) return "Rp ••••••"
        val safe = if (amount.isFinite()) amount else 0.0
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
        val prefix = when {
            safe < 0 -> "−"
            signed && safe > 0 -> "+"
            else -> ""
        }
        return "${prefix}Rp ${nf.format(abs(safe))}"
    }

    fun computeAccountBalances(repo: LocalRepository): Map<String, Double> {
        val accounts = repo.list("keuangan", "accounts")
        val byId = mutableMapOf<Int, String>()
        val map = linkedMapOf<String, Double>()
        accounts.forEach { rec ->
            val nm = rec.data.optString("name", "").trim()
            if (nm.isNotEmpty()) {
                val id = rec.data.optInt("id", -1)
                if (id >= 0) byId[id] = nm
                map[nm] = rec.data.optDouble("initial_balance", 0.0)
            }
        }
        repo.list("keuangan", "transactions").forEach { rec ->
            val d = rec.data
            val amt = txAmountIdr(d)
            val src = d.optString("account_name", "").trim()
                .ifEmpty { byId[d.optInt("account_id", -1)] ?: "Belum Ditentukan" }
            val dst = d.optString("target_account_name", "").trim()
                .ifEmpty { byId[d.optInt("target_account_id", -1)] ?: "" }
            val t = txTypeOf(d)
            map[src] = (map[src] ?: 0.0) + when (t) {
                "income" -> amt
                "expense", "transfer" -> -amt
                else -> 0.0
            }
            if (t == "transfer") {
                val fee = d.optDouble("admin_fee", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                map[src] = (map[src] ?: 0.0) - fee
                if (dst.isNotEmpty()) map[dst] = (map[dst] ?: 0.0) + amt
            }
        }
        return map
    }

    data class LiquiditySnapshot(
        val liquidAssets: Double,
        val investments: Double,
        val activeReceivables: Double,
        val activeDebts: Double,
        val netWorth: Double,
        val monthIncome: Double,
        val monthExpense: Double,
        val todayExpense: Double,
    )

    fun computeLiquiditySnapshot(repo: LocalRepository): LiquiditySnapshot {
        val today = LocalDate.now()
        val todayStr = today.toString()
        val ym = todayStr.take(7)

        val liquid = computeLiquidBalance(repo)
        var monthInc = 0.0
        var monthExp = 0.0
        var todayExp = 0.0
        repo.list("keuangan", "transactions").forEach { rec ->
            val d = rec.data
            val amt = txAmountIdr(d)
            val dt = d.optString("occurred_at", rec.updatedAt)
            when (txTypeOf(d)) {
                "income" -> if (dt.startsWith(ym)) monthInc += amt
                "expense" -> {
                    if (dt.startsWith(ym)) monthExp += amt
                    if (dt.startsWith(todayStr)) todayExp += amt
                }
            }
        }
        val inv = repo.list("keuangan", "investments").sumOf {
            it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0)
        }
        val recv = repo.list("keuangan", "receivables")
            .filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { recvRemainingOf(it.data) }
        val debt = repo.list("keuangan", "debts")
            .filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { debtRemainingOf(it.data) }
        return LiquiditySnapshot(
            liquidAssets = liquid,
            investments = inv,
            activeReceivables = recv,
            activeDebts = debt,
            netWorth = (liquid + inv + recv) - debt,
            monthIncome = monthInc,
            monthExpense = monthExp,
            todayExpense = todayExp,
        )
    }

    fun sanitizeName(d: JSONObject, vararg keys: String, fallback: String = "-"): String {
        for (k in keys) {
            val v = d.optString(k, "").trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return fallback
    }
}
