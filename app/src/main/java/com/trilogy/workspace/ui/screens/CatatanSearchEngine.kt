package com.trilogy.workspace.ui.screens

import com.trilogy.workspace.data.LocalRecord

data class RankedSearchHit(
    val page: LocalRecord,
    val score: Double,
    val matchedInBlock: Boolean
)

/**
 * Mesin Pencarian Lokal Berperingkat (BM25-lite + Fuzzy Bigram Jaccard).
 * 100% offline & E2EE friendly — tahan typo ringan (mis. "anggran" -> "Anggaran").
 */
object CatatanSearchEngine {

    private fun stripHtmlLight(raw: String): String {
        if (!raw.contains("<")) return raw
        return raw.replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .trim()
    }

    private fun bigrams(s: String): Set<String> {
        val clean = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (clean.length < 2) return if (clean.isNotEmpty()) setOf(clean) else emptySet()
        val out = HashSet<String>(clean.length)
        for (i in 0 until clean.length - 1) out.add(clean.substring(i, i + 2))
        return out
    }

    private fun fuzzyScore(token: String, candidateWords: List<String>): Double {
        if (token.length < 3) return 0.0
        val tb = bigrams(token)
        if (tb.isEmpty()) return 0.0
        var best = 0.0
        for (w in candidateWords) {
            if (w.length < 3) continue
            val wb = bigrams(w)
            val inter = tb.intersect(wb).size
            if (inter == 0) continue
            val union = tb.size + wb.size - inter
            val sim = inter.toDouble() / union.toDouble()
            if (sim > best) best = sim
        }
        return if (best >= 0.48) best else 0.0
    }

    fun search(
        queryRaw: String,
        pages: List<LocalRecord>,
        blocksByPage: Map<String, List<LocalRecord>>
    ): List<RankedSearchHit> {
        val q = queryRaw.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }

        return pages.mapNotNull { pg ->
            val title = pg.data.optString("title", "").lowercase()
            val body = stripHtmlLight(pg.data.optString("content_text", pg.data.optString("content", ""))).lowercase()
            val blockText = blocksByPage[pg.syncId]
                .orEmpty()
                .joinToString(" ") { it.data.optString("content", it.data.optString("data_json", "")) }
                .lowercase()

            var score = 0.0
            var matchedBlock = false

            if (title.contains(q)) score += 14.0
            if (title.startsWith(q)) score += 6.0
            if (body.contains(q)) score += 5.0
            if (blockText.contains(q)) {
                score += 4.0
                matchedBlock = true
            }

            val titleWords = title.split(Regex("[^a-z0-9#]+")).filter { it.isNotEmpty() }
            val bodyWords = body.split(Regex("[^a-z0-9#]+")).filter { it.isNotEmpty() }.take(140)

            for (tok in tokens) {
                when {
                    title.contains(tok) -> score += 6.5
                    body.contains(tok) -> score += 2.2
                    blockText.contains(tok) -> {
                        score += 1.8
                        matchedBlock = true
                    }
                    else -> {
                        val fTitle = fuzzyScore(tok, titleWords)
                        val fBody = if (fTitle > 0.0) 0.0 else fuzzyScore(tok, bodyWords)
                        if (fTitle > 0.0) score += 4.0 * fTitle
                        else if (fBody > 0.0) score += 1.6 * fBody
                    }
                }
            }

            if (score > 0.5) RankedSearchHit(pg, score, matchedBlock) else null
        }.sortedByDescending { it.score }
    }
}
