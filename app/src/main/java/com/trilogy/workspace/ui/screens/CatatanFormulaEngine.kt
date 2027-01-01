package com.trilogy.workspace.ui.screens

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Subset ringan formula_engine.py untuk tabel interaktif Android.
 * Mendukung: SUM, AVG/AVERAGE, MIN, MAX, COUNT, COUNTA, COUNTIF, IF, ROUND, ABS, CONCAT,
 * referensi sel (A1, B2, $A$1), range (A1:C3), aritmatika (+ - * /), serta
 * evaluasi read-only token checklist (☐ = 0, ☑ = 1) TANPA mengubah token tersimpan.
 */
object CatatanFormulaEngine {

    private val colRefRegex = Regex("^\\$?([A-Za-z]+)\\$?(\\d+)$")

    fun colIndexToLetters(colIdx: Int): String {
        var n = colIdx
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    fun colLettersToIndex(letters: String): Int {
        var idx = 0
        for (ch in letters.uppercase()) {
            idx = idx * 26 + (ch.code - 'A'.code + 1)
        }
        return idx - 1
    }

    fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = colRefRegex.matchEntire(ref.trim()) ?: return null
        val col = colLettersToIndex(m.groupValues[1])
        val row = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        return if (row >= 0 && col >= 0) row to col else null
    }

    fun evaluateCellDisplay(raw: String, grid: List<List<String>>, visited: Set<String> = emptySet()): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("=")) return raw
        val expr = trimmed.substring(1).trim()
        if (expr.isEmpty()) return ""
        return try {
            val result = evalExpr(expr, grid, visited)
            formatResult(result)
        } catch (e: FormulaErr) {
            e.code
        } catch (_: Exception) {
            "#ERR"
        }
    }

    private class FormulaErr(val code: String) : Exception(code)

    private fun formatResult(v: Any?): String = when (v) {
        null -> ""
        is Boolean -> if (v) "TRUE" else "FALSE"
        is Double -> {
            if (v.isNaN() || v.isInfinite()) "#NUM!"
            else if (v == v.toLong().toDouble()) v.toLong().toString()
            else "%.2f".format(v).trimEnd('0').trimEnd('.')
        }
        else -> v.toString()
    }

    /**
     * Parser angka cerdas yang mendukung format ribuan Indonesia (1.500 / 1.500,50)
     * maupun desimal titik standar (12.5 / 0.75) tanpa kesalahan 10x.
     */
    fun parseSmartNumber(raw: String): Double? {
        var s = raw.replace("Rp", "", ignoreCase = true)
            .replace(" ", "")
            .trim()
        if (s.isEmpty()) return null
        val hasComma = "," in s
        val hasDot = "." in s
        s = when {
            hasComma && hasDot -> {
                if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                    // Format ID: 1.234,56
                    s.replace(".", "").replace(",", ".")
                } else {
                    // Format US: 1,234.56
                    s.replace(",", "")
                }
            }
            hasComma -> {
                // Jika 3 digit tepat setelah koma (1,500) -> ribuan; selain itu desimal
                if (Regex("^[-+]?\\d{1,3}(,\\d{3})+$").matches(s)) s.replace(",", "")
                else s.replace(",", ".")
            }
            hasDot -> {
                // Jika pola ribuan ID murni (1.500 atau 1.250.000) -> hapus titik
                if (Regex("^[-+]?\\d{1,3}(\\.\\d{3})+$").matches(s)) s.replace(".", "")
                else s
            }
            else -> s
        }
        return s.toDoubleOrNull()
    }

    private fun toNumber(v: Any?): Double {
        if (v == null) return 0.0
        if (v is Double) return v
        if (v is Number) return v.toDouble()
        if (v is Boolean) return if (v) 1.0 else 0.0
        val s = v.toString().trim()
        if (s.isEmpty()) return 0.0
        if (s == "☑" || s.equals("true", true)) return 1.0
        if (s == "☐" || s.equals("false", true)) return 0.0
        if (s.startsWith("☑")) return 1.0
        if (s.startsWith("☐")) return 0.0
        return parseSmartNumber(s) ?: throw FormulaErr("#VALUE!")
    }

    private fun tryNumber(v: Any?): Double? = try {
        val s = v?.toString()?.trim() ?: ""
        if (s.isEmpty()) null else toNumber(v)
    } catch (_: Exception) {
        null
    }

    private fun toBool(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        else -> {
            val s = v.toString().trim()
            when {
                s.startsWith("☑") -> true
                s.startsWith("☐") -> false
                s.equals("true", true) -> true
                s.equals("false", true) || s.isEmpty() -> false
                else -> (tryNumber(s) ?: 1.0) != 0.0
            }
        }
    }

    private fun evalCellRef(ref: String, grid: List<List<String>>, visited: Set<String>): Any {
        val (r, c) = parseCellRef(ref) ?: throw FormulaErr("#REF!")
        val key = "$r,$c"
        if (key in visited) throw FormulaErr("#CIRC!")
        val raw = grid.getOrNull(r)?.getOrNull(c) ?: return ""
        return if (raw.trim().startsWith("=")) {
            evalExpr(raw.trim().substring(1).trim(), grid, visited + key)
        } else raw
    }

    private fun expandRange(rangeStr: String, grid: List<List<String>>, visited: Set<String>): List<Any> {
        val parts = rangeStr.split(":")
        if (parts.size != 2) return listOf(evalExpr(rangeStr, grid, visited))
        val a = parseCellRef(parts[0]) ?: throw FormulaErr("#REF!")
        val b = parseCellRef(parts[1]) ?: throw FormulaErr("#REF!")
        val rMin = minOf(a.first, b.first)
        val rMax = maxOf(a.first, b.first)
        val cMin = minOf(a.second, b.second)
        val cMax = maxOf(a.second, b.second)
        val out = mutableListOf<Any>()
        for (r in rMin..rMax) {
            for (c in cMin..cMax) {
                val key = "$r,$c"
                if (key in visited) throw FormulaErr("#CIRC!")
                val raw = grid.getOrNull(r)?.getOrNull(c) ?: ""
                out.add(
                    if (raw.trim().startsWith("=")) evalExpr(raw.trim().substring(1).trim(), grid, visited + key)
                    else raw
                )
            }
        }
        return out
    }

    private fun splitTopLevelArgs(argStr: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inStr = false
        var start = 0
        for (i in argStr.indices) {
            val ch = argStr[i]
            if (ch == '"' && (i == 0 || argStr[i - 1] != '\\')) inStr = !inStr
            else if (!inStr) {
                when (ch) {
                    '(' -> depth++
                    ')' -> depth--
                    ',', ';' -> if (depth == 0) {
                        out.add(argStr.substring(start, i).trim())
                        start = i + 1
                    }
                }
            }
        }
        val last = argStr.substring(start).trim()
        if (last.isNotEmpty() || out.isNotEmpty()) out.add(last)
        return out
    }

    private fun evalExpr(rawExpr: String, grid: List<List<String>>, visited: Set<String>): Any {
        val expr = rawExpr.trim()
        if (expr.isEmpty()) return ""
        if (expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2) {
            return expr.substring(1, expr.length - 1)
        }
        // Comparisons at top level
        val cmpOps = listOf(">=", "<=", "<>", "!=", "=", ">", "<")
        for (op in cmpOps) {
            val idx = findTopLevelOp(expr, op)
            if (idx > 0) {
                val left = evalExpr(expr.substring(0, idx), grid, visited)
                val right = evalExpr(expr.substring(idx + op.length), grid, visited)
                return compareValues(left, right, op)
            }
        }
        // Addition / subtraction (right-most top level)
        val addIdx = findLastTopLevelAddSub(expr)
        if (addIdx > 0) {
            val op = expr[addIdx]
            val l = toNumber(evalExpr(expr.substring(0, addIdx), grid, visited))
            val r = toNumber(evalExpr(expr.substring(addIdx + 1), grid, visited))
            return if (op == '+') l + r else l - r
        }
        // Multiplication / division (right-most top level)
        val mulIdx = findLastTopLevelMulDiv(expr)
        if (mulIdx > 0) {
            val op = expr[mulIdx]
            val l = toNumber(evalExpr(expr.substring(0, mulIdx), grid, visited))
            val r = toNumber(evalExpr(expr.substring(mulIdx + 1), grid, visited))
            if (op == '/') {
                if (r == 0.0) throw FormulaErr("#DIV/0!")
                return l / r
            }
            return l * r
        }
        // Unary minus
        if (expr.startsWith("-")) {
            return -toNumber(evalExpr(expr.substring(1), grid, visited))
        }
        // Parentheses
        if (expr.startsWith("(") && expr.endsWith(")") && matchingOuterParen(expr)) {
            return evalExpr(expr.substring(1, expr.length - 1), grid, visited)
        }
        // Function call
        val fnIdx = expr.indexOf('(')
        if (fnIdx > 0 && expr.endsWith(")")) {
            val fnName = expr.substring(0, fnIdx).trim().uppercase()
            val argsStr = expr.substring(fnIdx + 1, expr.length - 1)
            val args = splitTopLevelArgs(argsStr)
            return evalFunc(fnName, args, grid, visited)
        }
        // Literal number / bool / cell ref
        expr.toDoubleOrNull()?.let { return it }
        if (expr.equals("TRUE", true)) return true
        if (expr.equals("FALSE", true)) return false
        if (colRefRegex.matches(expr)) return evalCellRef(expr, grid, visited)
        return expr
    }

    private fun evalFunc(name: String, args: List<String>, grid: List<List<String>>, visited: Set<String>): Any {
        fun collectNums(): List<Double> {
            val out = mutableListOf<Double>()
            args.forEach { a ->
                val vals = if (":" in a && !a.startsWith("\"")) expandRange(a, grid, visited) else listOf(evalExpr(a, grid, visited))
                vals.forEach { tryNumber(it)?.let(out::add) }
            }
            return out
        }
        return when (name) {
            "SUM" -> collectNums().sum()
            "AVG", "AVERAGE" -> {
                val nums = collectNums()
                if (nums.isEmpty()) 0.0 else nums.average()
            }
            "MIN" -> collectNums().minOrNull() ?: 0.0
            "MAX" -> collectNums().maxOrNull() ?: 0.0
            "COUNT" -> collectNums().size.toDouble()
            "COUNTA" -> {
                var cnt = 0
                args.forEach { a ->
                    val vals = if (":" in a && !a.startsWith("\"")) expandRange(a, grid, visited) else listOf(evalExpr(a, grid, visited))
                    cnt += vals.count { it.toString().isNotBlank() }
                }
                cnt.toDouble()
            }
            "COUNTIF" -> {
                if (args.size < 2) throw FormulaErr("#ARG!")
                val vals = if (":" in args[0]) expandRange(args[0], grid, visited) else listOf(evalExpr(args[0], grid, visited))
                val crit = evalExpr(args[1], grid, visited).toString().trim()
                vals.count { v ->
                    val s = v.toString().trim()
                    when {
                        crit == "☑" -> s.startsWith("☑")
                        crit == "☐" -> s.startsWith("☐")
                        crit.startsWith(">=") -> (tryNumber(v) ?: Double.NaN) >= (parseSmartNumber(crit.drop(2)) ?: Double.POSITIVE_INFINITY)
                        crit.startsWith("<=") -> (tryNumber(v) ?: Double.NaN) <= (parseSmartNumber(crit.drop(2)) ?: Double.NEGATIVE_INFINITY)
                        crit.startsWith(">") -> (tryNumber(v) ?: Double.NaN) > (parseSmartNumber(crit.drop(1)) ?: Double.POSITIVE_INFINITY)
                        crit.startsWith("<") -> (tryNumber(v) ?: Double.NaN) < (parseSmartNumber(crit.drop(1)) ?: Double.NEGATIVE_INFINITY)
                        else -> s.equals(crit, ignoreCase = true)
                    }
                }.toDouble()
            }
            "IF" -> {
                if (args.size < 2) throw FormulaErr("#ARG!")
                val cond = toBool(evalExpr(args[0], grid, visited))
                if (cond) evalExpr(args[1], grid, visited)
                else if (args.size >= 3) evalExpr(args[2], grid, visited) else false
            }
            "ROUND" -> {
                if (args.isEmpty()) throw FormulaErr("#ARG!")
                val num = toNumber(evalExpr(args[0], grid, visited))
                val digits = if (args.size >= 2) toNumber(evalExpr(args[1], grid, visited)).toInt().coerceIn(-10, 10) else 0
                if (num.isNaN() || num.isInfinite()) throw FormulaErr("#NUM!")
                val factor = Math.pow(10.0, digits.toDouble())
                val scaled = num * factor
                if (scaled.isNaN() || scaled.isInfinite()) throw FormulaErr("#NUM!")
                scaled.roundToLong() / factor
            }
            "ABS" -> abs(toNumber(evalExpr(args.firstOrNull() ?: "0", grid, visited)))
            "CONCAT", "CONCATENATE" -> args.joinToString("") { evalExpr(it, grid, visited).toString() }
            else -> throw FormulaErr("#NAME?")
        }
    }

    private fun compareValues(left: Any, right: Any, op: String): Boolean {
        val ln = tryNumber(left)
        val rn = tryNumber(right)
        if (ln != null && rn != null) {
            return when (op) {
                "=" -> ln == rn
                "<>", "!=" -> ln != rn
                ">" -> ln > rn
                "<" -> ln < rn
                ">=" -> ln >= rn
                "<=" -> ln <= rn
                else -> false
            }
        }
        val ls = left.toString().trim()
        val rs = right.toString().trim()
        return when (op) {
            "=" -> ls.equals(rs, ignoreCase = true)
            "<>", "!=" -> !ls.equals(rs, ignoreCase = true)
            ">" -> ls.compareTo(rs, ignoreCase = true) > 0
            "<" -> ls.compareTo(rs, ignoreCase = true) < 0
            ">=" -> ls.compareTo(rs, ignoreCase = true) >= 0
            "<=" -> ls.compareTo(rs, ignoreCase = true) <= 0
            else -> false
        }
    }

    private fun findTopLevelOp(expr: String, op: String): Int {
        var depth = 0
        var inStr = false
        for (i in 0..(expr.length - op.length)) {
            val ch = expr[i]
            if (ch == '"' && (i == 0 || expr[i - 1] != '\\')) inStr = !inStr
            else if (!inStr) {
                if (ch == '(') depth++
                else if (ch == ')') depth--
                else if (depth == 0 && expr.startsWith(op, i)) return i
            }
        }
        return -1
    }

    private fun findLastTopLevelAddSub(expr: String): Int {
        var depth = 0
        var inStr = false
        for (i in expr.lastIndex downTo 1) {
            val ch = expr[i]
            if (ch == '"' && expr[i - 1] != '\\') inStr = !inStr
            else if (!inStr) {
                if (ch == ')') depth++
                else if (ch == '(') depth--
                else if (depth == 0 && (ch == '+' || ch == '-')) {
                    val prev = expr[i - 1]
                    if (prev != '+' && prev != '-' && prev != '*' && prev != '/' && prev != '(' && prev != ',' && prev != ';' && prev != '=' && prev != '<' && prev != '>') {
                        return i
                    }
                }
            }
        }
        return -1
    }

    private fun findLastTopLevelMulDiv(expr: String): Int {
        var depth = 0
        var inStr = false
        for (i in expr.lastIndex downTo 1) {
            val ch = expr[i]
            if (ch == '"' && expr[i - 1] != '\\') inStr = !inStr
            else if (!inStr) {
                if (ch == ')') depth++
                else if (ch == '(') depth--
                else if (depth == 0 && (ch == '*' || ch == '/')) return i
            }
        }
        return -1
    }

    private fun matchingOuterParen(expr: String): Boolean {
        var depth = 0
        for (i in expr.indices) {
            if (expr[i] == '(') depth++
            else if (expr[i] == ')') depth--
            if (depth == 0 && i < expr.lastIndex) return false
        }
        return depth == 0
    }
}
