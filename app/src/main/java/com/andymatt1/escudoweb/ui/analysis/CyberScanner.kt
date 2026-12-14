package com.andymatt1.escudoweb.ui.analysis

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.analysis.Analyzer
import com.andymatt1.escudoweb.ui.theme.AccentCyan
import com.andymatt1.escudoweb.ui.theme.BgCard
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.sin

private val STEPS = listOf(
    Analyzer.Phase.APPS, Analyzer.Phase.APKS, Analyzer.Phase.JUNK,
    Analyzer.Phase.DUPES, Analyzer.Phase.SECURITY
)

private val STEP_LABELS = listOf("Apps", "APKs", "Basura", "Duplicados", "Permisos")

/**
 * Escáner animado tipo "ciborg": radar con barrido rotatorio, línea de
 * escaneo, nodos de datos parpadeando y el escudo en el centro.
 * Se muestra mientras el análisis corre, con el lema "Un momento por favor".
 */
@Composable
fun CyberScanner(state: Analyzer.State) {
    val transition = rememberInfiniteTransition(label = "scan")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)),
        label = "sweep"
    )
    val beam by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
        label = "beam"
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val blink by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "blink"
    )
    val dots by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "dots"
    )

    val currentIndex = STEPS.indexOf(state.phase).let { if (it < 0) 0 else it }
    val percent = (state.phaseProgress * 100).toInt()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ------------------------------------------------- visual
        Box(
            modifier = Modifier.size(248.dp),
            contentAlignment = Alignment.Center
        ) {
            // Rejilla y anillos estáticos + haz de escaneo vertical.
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f

                // Anillos del radar.
                for (i in 1..3) {
                    drawCircle(
                        color = ShieldGreen.copy(alpha = 0.10f + 0.04f * i),
                        radius = r * i / 3f,
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                // Cruz de puntería.
                val cross = r * 0.94f
                drawLine(
                    color = ShieldGreen.copy(alpha = 0.22f),
                    start = Offset(c.x - cross, c.y), end = Offset(c.x + cross, c.y),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = ShieldGreen.copy(alpha = 0.22f),
                    start = Offset(c.x, c.y - cross), end = Offset(c.x, c.y + cross),
                    strokeWidth = 1.dp.toPx()
                )

                // Nodos de datos (como circuitos) que parpadean.
                val nodes = listOf(
                    0.30f to -0.55f, -0.45f to 0.35f, 0.55f to 0.40f,
                    -0.30f to -0.70f, 0.15f to 0.72f
                )
                nodes.forEachIndexed { i, (nx, ny) ->
                    val pos = Offset(c.x + nx * r, c.y + ny * r)
                    drawCircle(
                        color = AccentCyan.copy(alpha = if (i % 2 == 0) blink else 0.5f),
                        radius = 3.dp.toPx(), center = pos
                    )
                    drawLine(
                        color = AccentCyan.copy(alpha = 0.18f),
                        start = c, end = pos, strokeWidth = 1.dp.toPx()
                    )
                }

                // Haz horizontal que recorre el radar.
                val beamY = c.y - r + (2f * r) * beam
                drawLine(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, ShieldGreen.copy(alpha = 0.85f), Color.Transparent)
                    ),
                    start = Offset(c.x - r, beamY - 10.dp.toPx()),
                    end = Offset(c.x + r, beamY + 10.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Barrido rotatorio (radar).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .rotate(sweep)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension / 2f
                    // Cono de barrido.
                    drawArc(
                        color = ShieldGreen.copy(alpha = 0.16f),
                        startAngle = -90f,
                        sweepAngle = 62f,
                        useCenter = true,
                        topLeft = Offset(c.x - r, c.y - r),
                        size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
                    )
                    // Borde brillante del cono.
                    val ang = Math.toRadians(-90.0)
                    drawLine(
                        color = ShieldGreen.copy(alpha = 0.9f),
                        start = c,
                        end = Offset(
                            c.x + (r * cos(ang)).toFloat(),
                            c.y + (r * sin(ang)).toFloat()
                        ),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Escudo central (el "ciborg" que escanea).
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .scale(1f + pulse * 0.05f)
                    .alpha(0.95f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(ShieldGreen.copy(alpha = 0.35f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(BgCard)
                        .alpha(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = ShieldGreen,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // ------------------------------------------------- texto
        Text(
            "Un momento por favor" + ".".repeat(dots.toInt().coerceIn(0, 3)),
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            state.phase.label,
            color = AccentCyan,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(16.dp))

        // ------------------------------------------------- progreso
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            LinearProgressIndicator(
                progress = { state.phaseProgress },
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = ShieldGreen,
                trackColor = BgCard,
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "$percent%",
                color = ShieldGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(46.dp),
                textAlign = TextAlign.End
            )
        }

        if (state.currentFile.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                state.currentFile,
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(16.dp))

        // ------------------------------------------------- pasos
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            STEP_LABELS.forEachIndexed { i, label ->
                val done = i < currentIndex
                val current = i == currentIndex
                val bg = when {
                    done -> ShieldGreen.copy(alpha = 0.22f)
                    current -> AccentCyan.copy(alpha = 0.25f)
                    else -> BgCard
                }
                val fg = when {
                    done -> ShieldGreen
                    current -> AccentCyan
                    else -> TextSecondary.copy(alpha = 0.6f)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .alpha(if (current) blink else 1f)
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (done) "✓" else "${i + 1}",
                        color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        label,
                        color = fg, fontSize = 9.5.sp,
                        maxLines = 1, textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (state.scannedApps > 0 || state.scannedFiles > 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                "${state.scannedApps} apps · ${state.scannedFiles} archivos revisados",
                color = TextSecondary,
                fontSize = 11.5.sp
            )
        }
    }
}
