package com.trilogy.workspace.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class OrbitNode(
    val key: String,
    val color: Color,
    val phase: Float
)

/**
 * Widget Trio Orbit 3D animasi 60fps menggunakan Jetpack Compose Canvas.
 * Planer = Merah (#E53935), Keuangan = Oren (#F97316), Catatan = Kuning (#FACC15), Transfer = Emerald (#34D399).
 */
@Composable
fun TrioOrbit3D(
    onSelectModule: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "trio_orbit")
    val angleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    var manualYaw by remember { mutableFloatStateOf(0f) }
    var manualTilt by remember { mutableFloatStateOf(1f) }

    val nodes = listOf(
        OrbitNode("planer", TrilogyColors.PlanerRed, 0f),
        OrbitNode("keuangan", TrilogyColors.KeuanganOrange, (0.5 * PI).toFloat()),
        OrbitNode("catatan", TrilogyColors.CatatanYellow, PI.toFloat()),
        OrbitNode("transfer", Color(0xFF34D399), (1.5 * PI).toFloat()),
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    manualYaw += dragAmount.x * 0.012f
                    manualTilt = (manualTilt + dragAmount.y * 0.004f).coerceIn(0.45f, 1.85f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val angle = angleState.value + manualYaw
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rx = (size.width * 0.34f).coerceAtMost(240f)
                    val ry = ((size.height * 0.28f) * manualTilt).coerceAtMost(95f)
                    val hit = nodes.firstOrNull { n ->
                        val a = angle + n.phase
                        val x = cx + cos(a) * rx
                        val y = cy + sin(a) * ry
                        val dx = tap.x - x
                        val dy = tap.y - y
                        dx * dx + dy * dy <= 70f * 70f
                    }
                    if (hit != null) onSelectModule(if (hit.key == "transfer") "settings" else hit.key)
                }
            }
    ) {
        val angle = angleState.value + manualYaw
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = (size.width * 0.34f).coerceAtMost(240f)
        val ry = ((size.height * 0.28f) * manualTilt).coerceAtMost(95f)

        // Ambient maroon glow
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(TrilogyColors.Accent.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(cx, cy),
                radius = rx * 1.35f
            )
        )

        // Orbital ground shadow ellipse for stronger 3D depth
        drawOval(
            color = Color.Black.copy(alpha = 0.38f),
            topLeft = Offset(cx - rx * 0.72f, cy + ry + 12f - (ry * 0.18f)),
            size = Size(rx * 1.44f, (ry * 0.36f).coerceAtLeast(8f))
        )

        // Outer & dashed inner orbital rings
        drawOval(
            color = TrilogyColors.Secondary.copy(alpha = 0.32f),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 2f)
        )
        drawOval(
            color = TrilogyColors.AccentBright.copy(alpha = 0.35f),
            topLeft = Offset(cx - rx * 0.68f, cy - ry * 0.68f),
            size = Size(rx * 1.36f, ry * 1.36f),
            style = Stroke(width = 1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        )

        // Central 3D crystal diamond core
        val diamond = Path().apply {
            moveTo(cx, cy - 24f)
            lineTo(cx + 24f, cy)
            lineTo(cx, cy + 24f)
            lineTo(cx - 24f, cy)
            close()
        }
        drawPath(
            path = diamond,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.85f), TrilogyColors.Secondary, TrilogyColors.Accent, TrilogyColors.BgRoot),
                startY = cy - 24f,
                endY = cy + 24f
            )
        )
        drawPath(diamond, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = 1.6f))

        // Depth-sorted 3D spheres
        val projected = nodes.map { n ->
            val a = angle + n.phase
            val x = cx + cos(a) * rx
            val y = cy + sin(a) * ry
            val depth = (sin(a) + 1f) / 2f
            val r = 24f * (0.70f + 0.46f * depth)
            Triple(depth, n, Offset(x, y) to r)
        }.sortedBy { it.first }

        for ((depth, node, posR) in projected) {
            val (center, r) = posR
            drawLine(
                color = node.color.copy(alpha = 0.20f + 0.35f * depth),
                start = Offset(cx, cy),
                end = center,
                strokeWidth = 2f
            )
            // Outer glow scaled by depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(node.color.copy(alpha = 0.18f + 0.34f * depth), Color.Transparent),
                    center = center,
                    radius = r * 2.0f
                ),
                radius = r * 2.0f,
                center = center
            )
            // 3D sphere shading with depth dimming (back softer, front crisper)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f + 0.32f * depth),
                        node.color.copy(alpha = 0.72f + 0.28f * depth),
                        Color(0xFF120A0E)
                    ),
                    center = Offset(center.x - r * 0.32f, center.y - r * 0.32f),
                    radius = r * 1.35f
                ),
                radius = r,
                center = center
            )
            // Glossy specular glass highlight dot
            drawCircle(
                color = Color.White.copy(alpha = 0.45f + 0.45f * depth),
                radius = r * 0.18f,
                center = Offset(center.x - r * 0.34f, center.y - r * 0.34f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.28f + 0.30f * depth),
                radius = r,
                center = center,
                style = Stroke(width = 1.4f)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun TrioOrbit3DPreview() {
    TrilogyTheme {
        TrioOrbit3D(onSelectModule = {})
    }
}
