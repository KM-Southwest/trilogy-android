package com.trilogy.workspace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Parser waktu fleksibel (paritas PC `shell/smart_time.py`):
 * - `7` -> (7, 0), `19` -> (19, 0)
 * - `7am` / `7 AM` / `7 am` -> (7, 0), `12am` -> (0, 0)
 * - `7pm` / `7:30pm` -> (19, 0) / (19, 30), `12pm` -> (12, 0)
 * - `700` -> (7, 0), `730` -> (7, 30), `1430` -> (14, 30)
 * - `7.30` / `7:30` / `9:5` -> (7, 30) / (9, 5)
 */
fun parseSmartTime(raw: String): Pair<Int, Int>? {
    var s = raw.trim().lowercase()
    if (s.isEmpty()) return null

    var meridiem: String? = null
    val merRegex = Regex("(\\b(am|pm)\\b$|(?<=\\d)(am|pm)$)")
    val merMatch = merRegex.find(s)
    if (merMatch != null) {
        meridiem = merMatch.value.trim()
        s = s.substring(0, merMatch.range.first).trim()
    }

    val sepMatch = Regex("^(\\d{1,2})\\s*[:.\\s]\\s*(\\d{1,2})$").matchEntire(s)
    var hour: Int
    var minute: Int
    if (sepMatch != null) {
        hour = sepMatch.groupValues[1].toIntOrNull() ?: return null
        minute = sepMatch.groupValues[2].toIntOrNull() ?: return null
    } else if (Regex("^\\d{1,4}$").matches(s)) {
        when (s.length) {
            1, 2 -> { hour = s.toInt(); minute = 0 }
            3 -> { hour = s.substring(0, 1).toInt(); minute = s.substring(1).toInt() }
            else -> { hour = s.substring(0, 2).toInt(); minute = s.substring(2).toInt() }
        }
    } else {
        return null
    }

    if (meridiem != null) {
        if (hour !in 1..12) return null
        hour = if (meridiem == "am") {
            if (hour == 12) 0 else hour
        } else {
            if (hour == 12) 12 else hour + 12
        }
    }

    if (hour !in 0..23 || minute !in 0..59) return null
    return hour to minute
}

fun formatHhMm(hour: Int, minute: Int): String =
    "${hour.coerceIn(0, 23).toString().padStart(2, '0')}:${minute.coerceIn(0, 59).toString().padStart(2, '0')}"

/**
 * Dual-Ring Radial Clock Dial (lingkar luar: Jam 00-23, lingkar dalam: Menit 00-59).
 */
@Composable
fun DualRingClockDial(
    hour: Int,
    minute: Int,
    onTimeChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun handlePointer(offset: Offset, sizePx: Float, snapMin5: Boolean) {
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val dx = offset.x - cx
        val dy = offset.y - cy
        val dist = hypot(dx, dy)
        var ang = atan2(dy, dx) + PI.toFloat() / 2f
        if (ang < 0f) ang += (2.0 * PI).toFloat()

        val rOuter = sizePx * 0.425f
        val rInner = sizePx * 0.275f
        val rSplit = (rOuter + rInner) / 2f

        if (dist >= rSplit && dist <= sizePx * 0.50f) {
            val h = ((ang / (2f * PI.toFloat())) * 24f).roundToInt() % 24
            onTimeChange(h, minute)
        } else if (dist >= sizePx * 0.15f && dist < rSplit) {
            val rawM = ((ang / (2f * PI.toFloat())) * 60f).roundToInt() % 60
            val m = if (snapMin5) (((rawM / 5f).roundToInt() * 5) % 60) else rawM
            onTimeChange(hour, m)
        }
    }

    Box(modifier = modifier.size(276.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .size(276.dp)
                .pointerInput(hour, minute) {
                    detectTapGestures { offset -> handlePointer(offset, size.width.toFloat(), snapMin5 = true) }
                }
                .pointerInput(hour, minute) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        handlePointer(change.position, size.width.toFloat(), snapMin5 = false)
                    }
                }
        ) {
            val w = size.width
            val cx = w / 2f
            val cy = w / 2f
            val center = Offset(cx, cy)
            val rBg = w * 0.485f
            val rOuter = w * 0.425f
            val rInner = w * 0.275f
            val rCore = w * 0.165f

            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF21161D), Color(0xFF120D11)), center = center, radius = rBg),
                radius = rBg,
                center = center,
            )
            drawCircle(
                color = TrilogyColors.Secondary.copy(alpha = 0.22f),
                radius = rBg,
                center = center,
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFF0C090C).copy(alpha = 0.65f),
                radius = (rOuter + rInner) / 2f,
                center = center,
            )

            // Outer hour hand & active bubble
            val hAng = (hour / 24.0) * 2.0 * PI - PI / 2.0
            val hPt = Offset(cx + rOuter * cos(hAng).toFloat(), cy + rOuter * sin(hAng).toFloat())
            drawLine(TrilogyColors.AccentBright, center, hPt, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(TrilogyColors.AccentBright, radius = 12.dp.toPx(), center = hPt)
            drawCircle(TrilogyColors.Secondary, radius = 12.dp.toPx(), center = hPt, style = Stroke(width = 1.2.dp.toPx()))

            // Inner minute hand & active bubble
            val mAng = (minute / 60.0) * 2.0 * PI - PI / 2.0
            val mPt = Offset(cx + rInner * cos(mAng).toFloat(), cy + rInner * sin(mAng).toFloat())
            drawLine(TrilogyColors.Secondary, center, mPt, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(TrilogyColors.Secondary, radius = 10.5.dp.toPx(), center = mPt)

            val textPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 9.5.sp.toPx()
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }

            // Hour labels 00..23
            for (hr in 0..23) {
                val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0
                val x = cx + rOuter * cos(ang).toFloat()
                val y = cy + rOuter * sin(ang).toFloat() + textPaint.textSize * 0.35f
                textPaint.color = when {
                    hr == hour -> android.graphics.Color.WHITE
                    hr % 3 == 0 -> android.graphics.Color.rgb(217, 185, 155)
                    else -> android.graphics.Color.rgb(179, 166, 175)
                }
                drawContext.canvas.nativeCanvas.drawText(hr.toString().padStart(2, '0'), x, y, textPaint)
            }

            // Minute labels 00, 05..55
            for (m in 0 until 60 step 5) {
                val ang = (m / 60.0) * 2.0 * PI - PI / 2.0
                val x = cx + rInner * cos(ang).toFloat()
                val y = cy + rInner * sin(ang).toFloat() + textPaint.textSize * 0.35f
                textPaint.color = if (m == minute) android.graphics.Color.rgb(20, 13, 17) else android.graphics.Color.rgb(216, 205, 212)
                drawContext.canvas.nativeCanvas.drawText(m.toString().padStart(2, '0'), x, y, textPaint)
            }

            // Center core circle
            drawCircle(Color(0xFF181015), radius = rCore, center = center)
            drawCircle(TrilogyColors.Secondary.copy(alpha = 0.35f), radius = rCore, center = center, style = Stroke(1.3.dp.toPx()))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatHhMm(hour, minute), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.TextPrimary)
            Text("JAM · MENIT", fontSize = 7.sp, color = TrilogyColors.TextMuted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualRingClockSheet(
    initialTime: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val initPair = remember(initialTime) {
        parseSmartTime(initialTime) ?: LocalTime.now().let { it.hour to it.minute }
    }
    var hour by remember { mutableIntStateOf(initPair.first) }
    var minute by remember { mutableIntStateOf(initPair.second) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Pilih Jam (Dual-Ring)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
            Text("Lingkar luar: Jam (00–23) • Dalam: Menit (00–59)", fontSize = 11.sp, color = TrilogyColors.TextMuted)

            DualRingClockDial(hour = hour, minute = minute, onTimeChange = { h, m -> hour = h; minute = m })

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Skrg" to null, "07:00" to (7 to 0), "09:00" to (9 to 0), "12:00" to (12 to 0), "19:00" to (19 to 0)).forEach { (lbl, hm) ->
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        onClick = {
                            if (hm == null) {
                                val now = LocalTime.now()
                                hour = now.hour; minute = now.minute
                            } else {
                                hour = hm.first; minute = hm.second
                            }
                        },
                    ) { Text(lbl, fontSize = 10.sp, color = TrilogyColors.TextPrimary, maxLines = 1) }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = onDismiss) {
                    Text("Batal", color = TrilogyColors.TextPrimary)
                }
                Button(
                    modifier = Modifier.weight(1.4f),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = { onSelect(formatHhMm(hour, minute)) },
                ) { Text("✓ Pilih ${formatHhMm(hour, minute)}") }
            }
        }
    }
}

@Composable
fun SmartTimeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Jam (7, 7am, 1430)",
    modifier: Modifier = Modifier,
) {
    var showClock by remember { mutableStateOf(false) }
    val parsed = parseSmartTime(value)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.weight(1f),
            supportingText = if (value.isNotBlank() && parsed != null && value.trim() != formatHhMm(parsed.first, parsed.second)) {
                { Text("→ ${formatHhMm(parsed.first, parsed.second)}", fontSize = 10.sp, color = TrilogyColors.Ok) }
            } else null,
        )
        OutlinedButton(
            onClick = { showClock = true },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            shape = RoundedCornerShape(10.dp),
        ) {
            Text("🕒", fontSize = 16.sp)
        }
    }
    if (showClock) {
        DualRingClockSheet(
            initialTime = value,
            onDismiss = { showClock = false },
            onSelect = { hhmm ->
                onValueChange(hhmm)
                showClock = false
            },
        )
    }
}
