package com.trilogy.workspace.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.time.LocalDate

data class FlashcardItem(
    val prompt: String,
    val answer: String,
    val kind: String // "Q&A" or "Cloze"
)

private data class Sm2State(
    val reps: Int,
    val intervalDays: Int,
    val ease: Double,
    val dueDate: String
)

private object Sm2Store {
    private const val PREFS = "catatan_flashcard_sm2"

    private fun keyFor(pageKey: String, prompt: String): String =
        "card_${pageKey.hashCode()}_${prompt.trim().lowercase().hashCode()}"

    fun get(ctx: Context, pageKey: String, prompt: String): Sm2State {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(keyFor(pageKey, prompt), null)
            ?: return Sm2State(0, 0, 2.5, LocalDate.now().toString())
        return try {
            val o = JSONObject(raw)
            Sm2State(
                reps = o.optInt("reps", 0),
                intervalDays = o.optInt("interval", 0),
                ease = o.optDouble("ease", 2.5),
                dueDate = o.optString("due", LocalDate.now().toString())
            )
        } catch (_: Exception) {
            Sm2State(0, 0, 2.5, LocalDate.now().toString())
        }
    }

    /** quality: 1 = Lupa, 3 = Ragu, 5 = Hafal */
    fun grade(ctx: Context, pageKey: String, prompt: String, quality: Int): Sm2State {
        val cur = get(ctx, pageKey, prompt)
        val (newReps, newInterval, newEase) = when {
            quality < 3 -> Triple(0, 1, (cur.ease - 0.2).coerceAtLeast(1.3))
            quality == 3 -> {
                val nextI = if (cur.intervalDays <= 1) 2 else (cur.intervalDays * 1.2).toInt().coerceAtLeast(2)
                Triple(cur.reps + 1, nextI, (cur.ease - 0.05).coerceAtLeast(1.3))
            }
            else -> {
                val nextI = when (cur.reps) {
                    0 -> 1
                    1 -> 3
                    2 -> 7
                    else -> (cur.intervalDays * cur.ease).toInt().coerceAtLeast(cur.intervalDays + 2)
                }
                Triple(cur.reps + 1, nextI, (cur.ease + 0.1).coerceAtMost(3.2))
            }
        }
        val nextDue = LocalDate.now().plusDays(newInterval.toLong()).toString()
        val updated = Sm2State(newReps, newInterval, newEase, nextDue)
        val json = JSONObject()
            .put("reps", updated.reps)
            .put("interval", updated.intervalDays)
            .put("ease", updated.ease)
            .put("due", updated.dueDate)
            .toString()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(keyFor(pageKey, prompt), json).apply()
        return updated
    }
}

/**
 * Ekstraksi kartu Active Recall / Flashcard dari isi halaman catatan:
 * - Pola Q&A: `Pertanyaan :: Jawaban`
 * - Pola Cloze dari sorotan stabilo existing: `teks ==kata kunci== teks`
 */
fun extractFlashcards(body: String): List<FlashcardItem> {
    val out = mutableListOf<FlashcardItem>()
    val clozeRegex = Regex("==([^=\\n]+)==")
    body.lines().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@forEach
        if ("::" in line) {
            val parts = line.split("::", limit = 2)
            val q = parts[0].trim()
            val a = parts[1].trim()
            if (q.isNotEmpty() && a.isNotEmpty()) {
                out.add(FlashcardItem(q, a, "Q&A"))
                return@forEach
            }
        }
        clozeRegex.findAll(line).forEach { m ->
            val hidden = m.groupValues[1].trim()
            if (hidden.isNotEmpty()) {
                val masked = line.replace(m.value, "[ ... ]")
                    .replace("==", "")
                out.add(FlashcardItem(masked, hidden, "Cloze"))
            }
        }
    }
    return out
}

@Composable
fun FlashcardReviewDialog(
    title: String,
    body: String,
    pageKey: String = "",
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val resolvedKey = pageKey.ifBlank { title }
    val cards = remember(body) { extractFlashcards(body) }
    var idx by remember(cards.size) { mutableIntStateOf(0) }
    var revealed by remember(idx) { mutableStateOf(false) }
    var lastScheduleMsg by remember { mutableStateOf("") }
    var againCount by remember { mutableIntStateOf(0) }
    var hardCount by remember { mutableIntStateOf(0) }
    var goodCount by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    val todayStr = LocalDate.now().toString()
    val dueTotal = remember(cards, finished, resolvedKey) {
        cards.count { Sm2Store.get(ctx, resolvedKey, it.prompt).dueDate <= todayStr }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                if (cards.isEmpty()) "Review Flashcard (SM-2)"
                else if (finished) "Sesi Selesai!"
                else "Flashcard (${idx + 1}/${cards.size}) · ${cards[idx].kind} · Due: $dueTotal",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        },
        text = {
            when {
                cards.isEmpty() -> {
                    Text(
                        "Belum ada kartu di halaman '$title'. Gunakan format:\n• Pertanyaan :: Jawaban\n• atau stabilo ==kata kunci== untuk Cloze.",
                        fontSize = 12.sp,
                        color = TrilogyColors.TextMuted
                    )
                }
                finished -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Hebat! ${cards.size} kartu dari '$title' sudah dijadwalkan ulang otomatis (SM-2 lokal).",
                            fontSize = 13.sp,
                            color = TrilogyColors.TextPrimary
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Text("Lupa: $againCount", fontSize = 12.sp, color = TrilogyColors.Danger, fontWeight = FontWeight.Bold)
                            Text("Ragu: $hardCount", fontSize = 12.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
                            Text("Hafal: $goodCount", fontSize = 12.sp, color = TrilogyColors.Ok, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    val card = cards[idx]
                    val state = Sm2Store.get(ctx, resolvedKey, card.prompt)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (state.dueDate <= todayStr) "● Jatuh tempo hari ini" else "Review berikutnya: ${state.dueDate} (${state.intervalDays}h)",
                            fontSize = 10.sp,
                            color = if (state.dueDate <= todayStr) TrilogyColors.CatatanYellow else TrilogyColors.TextMuted
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TrilogyColors.BgInput)
                                .border(1.dp, TrilogyColors.CatatanYellow.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .clickable { revealed = !revealed }
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    card.prompt,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TrilogyColors.TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                if (revealed) {
                                    Text(
                                        card.answer,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TrilogyColors.Ok,
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Text(
                                        "Ketuk kartu untuk lihat jawaban",
                                        fontSize = 11.sp,
                                        color = TrilogyColors.TextMuted
                                    )
                                }
                            }
                        }
                        if (lastScheduleMsg.isNotEmpty()) {
                            Text(lastScheduleMsg, fontSize = 10.sp, color = TrilogyColors.Secondary)
                        }
                        if (revealed) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val s = Sm2Store.grade(ctx, resolvedKey, card.prompt, 1)
                                        lastScheduleMsg = "Dijadwalkan ulang: ${s.intervalDays} hari lagi (${s.dueDate})"
                                        againCount++
                                        if (idx < cards.lastIndex) idx++ else finished = true
                                    }
                                ) { Text("Lupa", fontSize = 11.sp, color = TrilogyColors.Danger) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val s = Sm2Store.grade(ctx, resolvedKey, card.prompt, 3)
                                        lastScheduleMsg = "Dijadwalkan ulang: ${s.intervalDays} hari lagi (${s.dueDate})"
                                        hardCount++
                                        if (idx < cards.lastIndex) idx++ else finished = true
                                    }
                                ) { Text("Ragu", fontSize = 11.sp, color = TrilogyColors.Warn) }
                                Button(
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Ok),
                                    onClick = {
                                        val s = Sm2Store.grade(ctx, resolvedKey, card.prompt, 5)
                                        lastScheduleMsg = "Hafal! Ulangi ${s.intervalDays} hari lagi (${s.dueDate})"
                                        goodCount++
                                        if (idx < cards.lastIndex) idx++ else finished = true
                                    }
                                ) { Text("Hafal", fontSize = 11.sp, color = TrilogyColors.BgRoot) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (finished) {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                    onClick = {
                        idx = 0; revealed = false; finished = false
                        againCount = 0; hardCount = 0; goodCount = 0; lastScheduleMsg = ""
                    }
                ) { Text("Ulangi") }
            }
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
