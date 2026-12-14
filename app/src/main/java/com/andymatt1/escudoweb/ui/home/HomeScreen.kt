package com.andymatt1.escudoweb.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.MainViewModel
import com.andymatt1.escudoweb.data.StatsStore
import com.andymatt1.escudoweb.license.LicenseManager
import com.andymatt1.escudoweb.ui.common.ActivationCard
import com.andymatt1.escudoweb.ui.theme.AccentCyan
import com.andymatt1.escudoweb.ui.theme.BgCard
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.DangerRed
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary
import com.andymatt1.escudoweb.vpn.DnsTest
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private val WarnYellow = Color(0xFFFFD93D)
private val PurpleSoft = Color(0xFFB06CFF)

@Composable
fun HomeScreen(viewModel: MainViewModel, onToggle: () -> Unit) {
    val running by viewModel.vpnRunning.collectAsState()
    val blockedTotal by viewModel.blockedTotal.collectAsState()
    val recent by viewModel.recentBlocked.collectAsState()
    val listState by viewModel.blocklistState.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val privateDns by viewModel.privateDnsActive.collectAsState()
    val activated by LicenseManager.activated.collectAsState()
    val trialRemaining by LicenseManager.trialRemaining.collectAsState()
    // Reacciona en vivo: cuando la prueba llega a 0, se bloquea al instante.
    // hasAccess() también exige que la APK sea la oficial (anti-parcheo).
    val hasAccess = LicenseManager.hasAccess()
    val tampered = !LicenseManager.isOfficialBuild()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Header(
            checking = updateState.isChecking,
            onRefresh = { viewModel.checkForUpdates() }
        )

        // APK modificada o re-firmada por otra persona.
        if (tampered) {
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.18f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Versión no oficial",
                        color = DangerRed, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Esta APK fue modificada o firmada con otra clave, así que no " +
                            "puede activar licencia ni prueba gratis. Descarga la original " +
                            "desde el enlace oficial.",
                        color = TextPrimary, fontSize = 12.5.sp, lineHeight = 18.sp
                    )
                }
            }
        }

        // Aviso: nueva versión disponible
        if (updateState.updateAvailable && updateState.info != null) {
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = ShieldGreen.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, null, tint = ShieldGreen, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Nueva versión ${updateState.info?.latestVersion} disponible. " +
                            "Ve a Ajustes → Actualizaciones para instalarla.",
                        color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp
                    )
                }
            }
        }

        // Aviso: DNS privado anula el bloqueo
        if (privateDns) {
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, null, tint = DangerRed, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Tienes \"DNS privado\" activo: esas consultas no pasarán por " +
                            "EscudoWeb. Cámbialo a Desconectado en Ajustes de red.",
                        color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // Contador de la prueba gratis (solo mientras dure).
        if (!activated && trialRemaining > 0L) {
            TrialCounter(trialRemaining)
            Spacer(Modifier.height(16.dp))
        }

        PowerButton(
            running = running,
            locked = !hasAccess,
            onToggle = onToggle
        )

        if (!activated) {
            Spacer(Modifier.height(20.dp))
            ActivationCard()
        }

        // Todo se enciende de una sola vez con el escudo.
        if (running) {
            Spacer(Modifier.height(4.dp))
            ProtectionsPanel()
        }

        Spacer(Modifier.height(24.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                title = "Bloqueados",
                value = blockedTotal.toString(),
                accent = ShieldGreen,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "En la lista",
                value = formatCount(listState.size),
                accent = AccentCyan,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "Listas",
                value = if (listState.updating) "…" else formatAge(listState.lastUpdate),
                accent = Color(0xFFB06CFF),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))
        VerifyShieldCard()

        Spacer(Modifier.height(20.dp))

        RecentCard(recent = recent)
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * Prueba en vivo del escudo: le pregunta al motor de bloqueo si un
 * dominio de anuncios real devuelve 0.0.0.0 a través del túnel DNS.
 */
@Composable
private fun VerifyShieldCard() {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DnsTest.Result?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(ShieldGreen.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Verified, null, tint = ShieldGreen,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Comprobar que funciona",
                        color = TextPrimary, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Pregunta real al escudo si bloquea",
                        color = TextSecondary, fontSize = 11.sp
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (checking) return@OutlinedButton
                        checking = true
                        result = null
                        scope.launch {
                            result = DnsTest.run()
                            checking = false
                        }
                    },
                    enabled = !checking,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = ShieldGreen
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Probando…", color = TextSecondary, fontSize = 12.sp)
                    } else {
                        Text("Comprobar", color = ShieldGreen, fontSize = 12.5.sp)
                    }
                }
            }

            val current = result
            if (current != null) {
                Spacer(Modifier.height(10.dp))
                val (icon, color, text) = when (current) {
                    is DnsTest.Result.Ok -> Triple(
                        "✅", ShieldGreen,
                        "El escudo funciona: bloqueó $PROBE_OK antes de que cargara."
                    )
                    is DnsTest.Result.NotBlocked -> Triple(
                        "⚠️", WarnYellow,
                        "El escudo respondió, pero ese anuncio no fue bloqueado. " +
                            "Revisa que las listas estén actualizadas."
                    )
                    is DnsTest.Result.Error -> Triple(
                        "ℹ️", TextSecondary, current.message
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(icon, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text,
                        color = color, fontSize = 12.5.sp, lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

private const val PROBE_OK = "ad.doubleclick.net"

@Composable
private fun Header(checking: Boolean, onRefresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(listOf(ShieldGreen, AccentCyan))
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Shield,
                contentDescription = null,
                tint = Color(0xFF04121B),
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "EscudoWeb",
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Anuncios y rastreadores bloqueados",
                color = TextSecondary,
                fontSize = 12.sp
            )
        }
        IconButton(onClick = onRefresh) {
            if (checking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = ShieldGreen
                )
            } else {
                Icon(
                    Icons.Rounded.Sync,
                    contentDescription = "Buscar actualizaciones",
                    tint = TextSecondary
                )
            }
        }
    }
}

/**
 * Panel que muestra todo lo que se enciende junto con el escudo:
 * anuncios, phishing/malware, rastreo y protección de pagos.
 */
@Composable
private fun ProtectionsPanel() {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Shield, null, tint = ShieldGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Protecciones activas",
                    color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "ON",
                    color = ShieldGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))

            ProtectionRow(
                "Anti-anuncios", "En apps y navegadores", ShieldGreen
            )
            ProtectionRow(
                "Anti-phishing y malware", "Dominios falsos y estafas bloqueados por DNS",
                AccentCyan
            )
            ProtectionRow(
                "Anti-rastreo", "Analíticas y trackers fuera de tu red", PurpleSoft
            )
        }
    }
}

@Composable
private fun ProtectionRow(title: String, subtitle: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(color.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Check, null, tint = color,
                modifier = Modifier.size(13.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun TrialCounter(remainingMs: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF38BDF8).copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Rounded.Timer, null, tint = Color(0xFF38BDF8),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "PRUEBA GRATIS ·",
            color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(6.dp))
        Text(
            LicenseManager.formatRemaining(remainingMs),
            color = Color(0xFFFFD93D),
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun PowerButton(running: Boolean, locked: Boolean, onToggle: () -> Unit) {
    val glow by animateFloatAsState(
        targetValue = when {
            locked -> 0.12f
            running -> 1f
            else -> 0.25f
        },
        animationSpec = tween(600),
        label = "glow"
    )
    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (running && !locked) 1.06f else 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Halo
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .scale(pulseScale)
                    .alpha(glow)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                when {
                                    locked -> Color(0xFF8FA6C9).copy(alpha = 0.20f)
                                    running -> ShieldGreen.copy(alpha = 0.35f)
                                    else -> DangerRed.copy(alpha = 0.18f)
                                },
                                Color.Transparent
                            )
                        )
                    )
            )
            // Botón
            Box(
                modifier = Modifier
                    .size(168.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                if (locked) Color(0xFF16203F)
                                else if (running) ShieldGreen else Color(0xFF2A1730),
                                if (locked) Color(0xFF0E1530)
                                else if (running) ShieldGreenDeep else Color(0xFF160D1C)
                            )
                        )
                    )
                    .border(
                        width = 2.dp,
                        color = when {
                            locked -> Color(0xFF3A4B7A)
                            running -> ShieldGreen.copy(alpha = 0.7f)
                            else -> DangerRed.copy(alpha = 0.55f)
                        },
                        shape = CircleShape
                    )
                    .clickable { if (!locked) onToggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (locked) Icons.Rounded.Lock else Icons.Rounded.PowerSettingsNew,
                    contentDescription = when {
                        locked -> "Requiere licencia"
                        running -> "Desactivar"
                        else -> "Activar"
                    },
                    tint = when {
                        locked -> Color(0xFF8FA6C9)
                        running -> Color(0xFF04121B)
                        else -> DangerRed
                    },
                    modifier = Modifier.size(if (locked) 64.dp else 78.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            when {
                locked -> "VERSIÓN DEMO"
                running -> "PROTEGIDO"
                else -> "SIN PROTECCIÓN"
            },
            color = when {
                locked -> Color(0xFFFFD93D)
                running -> ShieldGreen
                else -> DangerRed
            },
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 3.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                locked -> "Activa tu licencia para usar el escudo"
                running -> "Escudo activo en todo el dispositivo"
                else -> "Toca el escudo para bloquear anuncios"
            },
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}

private val ShieldGreenDeep = Color(0xFF12876C)

@Composable
private fun StatCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(title, color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RecentCard(recent: List<StatsStore.BlockedEntry>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Bloqueados recientemente",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${recent.size}",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(10.dp))

            if (recent.isEmpty()) {
                Text(
                    "Aún no hay bloqueos. Activa el escudo y navega: " +
                        "aquí aparecerán los dominios que se corten.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recent) { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BgCard.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Block,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                entry.domain,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                formatAge(entry.timestamp),
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatCount(value: Int): String = when {
    value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
    value >= 1_000 -> "%.1fk".format(value / 1_000.0)
    else -> value.toString()
}

private fun formatAge(timestamp: Long): String {
    if (timestamp <= 0L) return "nunca"
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < TimeUnit.MINUTES.toMillis(1) -> "ahora"
        diff < TimeUnit.HOURS.toMillis(1) ->
            "${TimeUnit.MILLISECONDS.toMinutes(diff)} min"
        diff < TimeUnit.DAYS.toMillis(1) ->
            "${TimeUnit.MILLISECONDS.toHours(diff)} h"
        else -> "${TimeUnit.MILLISECONDS.toDays(diff)} d"
    }
}
