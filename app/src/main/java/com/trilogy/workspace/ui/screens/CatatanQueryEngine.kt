package com.trilogy.workspace.ui.screens

import com.trilogy.workspace.data.LocalRecord

data class QueryRowResult(
    val page: LocalRecord,
    val primaryText: String,
    val metaText: String
)

data class QueryOutput(
    val mode: String, // "LIST" | "TASK" | "TABLE"
    val rows: List<QueryRowResult>,
    val error: String? = null
)

/**
 * Dataview-Lite Query Engine lokal untuk blok `query` di Catatan.
 * Contoh sintaks:
 * - `LIST WHERE status = "Draft" AND #proyek`
 * - `TASK WHERE open` (membaca token ☐ secara read-only)
 * - `TABLE WHERE has_todo SORT updated DESC`
 */
object CatatanQueryEngine {

    private fun stripHtmlLight(raw: String): String {
        if (!raw.contains("<")) return raw
        return raw.replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>|</div>|</li>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .trim()
    }

    fun execute(queryRaw: String, pages: List<LocalRecord>): QueryOutput {
        val q = queryRaw.trim().replace("\n", " ")
        if (q.isEmpty()) return QueryOutput("LIST", emptyList(), "Query kosong.")
        val upper = q.uppercase()
        val mode = when {
            upper.startsWith("TASK") -> "TASK"
            upper.startsWith("TABLE") -> "TABLE"
            upper.startsWith("LIST") -> "LIST"
            else -> "LIST"
        }

        val wherePart = Regex("(?i)\\bWHERE\\b(.*?)(?:\\bSORT\\b|$)").find(q)?.groupValues?.get(1)?.trim().orEmpty()
        val sortPart = Regex("(?i)\\bSORT\\b(.*)$").find(q)?.groupValues?.get(1)?.trim().orEmpty()

        val conditions = if (wherePart.isEmpty()) emptyList() else {
            wherePart.split(Regex("(?i)\\s+AND\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        }

        val filteredPages = pages.filter { pg ->
            val title = pg.data.optString("title", "")
            val body = stripHtmlLight(pg.data.optString("content_text", pg.data.optString("content", "")))
            val status = pg.data.optString("status", "Draft").ifBlank { "Draft" }
            val pinned = pg.data.opt("is_pinned").let { it == true || it == 1 || it == "1" || it.toString().equals("true", true) }
            val openTodo = body.count { it == '☐' }
            val doneTodo = body.count { it == '☑' }
            val fullLower = "$title $body".lowercase()

            conditions.all { cond ->
                val cLower = cond.lowercase()
                when {
                    cLower.startsWith("#") -> fullLower.contains(cLower)
                    cLower == "pinned" -> pinned
                    cLower == "has_todo" -> (openTodo + doneTodo) > 0
                    cLower == "open" -> openTodo > 0
                    cLower == "done" -> doneTodo > 0 && openTodo == 0
                    cLower.startsWith("status") && "!=" in cond -> {
                        val valStr = cond.substringAfter("!=").trim().trim('"', '\'')
                        !status.equals(valStr, ignoreCase = true)
                    }
                    cLower.startsWith("status") && "=" in cond -> {
                        val valStr = cond.substringAfter("=").trim().trim('"', '\'')
                        status.equals(valStr, ignoreCase = true)
                    }
                    cLower.startsWith("text") && "=" in cond -> {
                        val valStr = cond.substringAfter("=").trim().trim('"', '\'').lowercase()
                        fullLower.contains(valStr)
                    }
                    else -> fullLower.contains(cLower)
                }
            }
        }

        val sortedPages = when {
            sortPart.uppercase().startsWith("TITLE") -> {
                val desc = sortPart.uppercase().contains("DESC")
                if (desc) filteredPages.sortedByDescending { it.data.optString("title", "").lowercase() }
                else filteredPages.sortedBy { it.data.optString("title", "").lowercase() }
            }
            sortPart.uppercase().startsWith("UPDATED") -> {
                val asc = sortPart.uppercase().contains("ASC")
                if (asc) filteredPages.sortedBy { it.updatedAt }
                else filteredPages.sortedByDescending { it.updatedAt }
            }
            else -> filteredPages.sortedByDescending { it.updatedAt }
        }

        if (mode == "TASK") {
            val onlyDone = wherePart.lowercase().contains("done") && !wherePart.lowercase().contains("open")
            val token = if (onlyDone) "☑ " else "☐ "
            val rows = mutableListOf<QueryRowResult>()
            sortedPages.forEach { pg ->
                val body = stripHtmlLight(pg.data.optString("content_text", pg.data.optString("content", "")))
                val pTitle = pg.data.optString("title", "Halaman")
                body.lines().forEach { ln ->
                    val t = ln.trim()
                    if (t.startsWith(token)) {
                        rows.add(QueryRowResult(pg, t, pTitle))
                    }
                }
            }
            return QueryOutput("TASK", rows.take(25))
        }

        val rows = sortedPages.take(20).map { pg ->
            val pTitle = pg.data.optString("title", "(Tanpa judul)")
            val status = pg.data.optString("status", "Draft").ifBlank { "Draft" }
            val body = stripHtmlLight(pg.data.optString("content_text", pg.data.optString("content", "")))
            val openTodo = body.count { it == '☐' }
            val doneTodo = body.count { it == '☑' }
            val todoMeta = if (openTodo + doneTodo > 0) " · $doneTodo/${openTodo + doneTodo} ☑" else ""
            val meta = if (mode == "TABLE") "$status$todoMeta · ${pg.updatedAt.take(10)}" else status
            QueryRowResult(pg, pTitle, meta)
        }
        return QueryOutput(mode, rows)
    }
}
