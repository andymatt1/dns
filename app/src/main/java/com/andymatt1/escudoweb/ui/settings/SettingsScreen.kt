package com.andymatt1.escudoweb.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.MainViewModel
import com.andymatt1.escudoweb.ui.theme.AccentCyan
import com.andymatt1.escudoweb.ui.theme.BgCard
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.DangerRed
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val listState by viewModel.blocklistState.collectAsState()
    val whitelist by viewModel.whitelist.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val autoUpdate by viewModel.autoUpdateLists.collectAsState()
    val privateDns by viewModel.privateDnsActive.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Ajustes",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        // ---------------- Licencia ----------------
        com.andymatt1.escudoweb.ui.common.ActivationCard()

        // ---------------- Listas de bloqueo ----------------
        SectionCard(title = "Listas de bloqueo") {
            Text(
                "${formatCount(listState.size)} dominios · " +
                    if (listState.lastUpdate > 0) "act. ${formatDate(listState.lastUpdate)}"
                    else "sin actualizar aún",
                color = TextSecondary,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Actualización automática", color = TextPrimary, fontSize = 14.sp)
                    Text(
                        "Cada 24 h, al abrir la app",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = autoUpdate,
                    onCheckedChange = { viewModel.setAutoUpdateLists(it) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = ShieldGreen,
                        checkedThumbColor = TextPrimary
                    )
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.updateLists() },
                enabled = !listState.updating,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen)
            ) {
                if (listState.updating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Actualizando…", color = TextPrimary)
                } else {
                    Text("Actualizar listas ahora", color = TextPrimary)
                }
            }
            listState.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = DangerRed, fontSize = 12.sp)
            }
        }

        // ---------------- Aviso DNS privado ----------------
        if (privateDns) {
            SectionCard(title = "⚠ DNS privado detectado", titleColor = DangerRed) {
                Text(
                    "Si usas \"DNS privado\" con un hostname (AdGuard DNS, NextDNS…), " +
                        "esas consultas no pasan por EscudoWeb. Ve a Ajustes de red → " +
                        "DNS privado y selecciónalo como Desconectado.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        // ---------------- Lista blanca ----------------
        WhitelistCard(
            whitelist = whitelist,
            onAdd = { viewModel.addWhitelistedDomain(it) },
            onRemove = { viewModel.removeWhitelistedDomain(it) }
        )

        // ---------------- Actualizaciones de la app ----------------
        UpdateCard(viewModel = viewModel, context = context)

        // ---------------- Acerca de ----------------
        SectionCard(title = "Acerca de") {
            Text(
                "EscudoWeb v${appVersion(context)} · Todo el procesamiento es " +
                    "local: tu tráfico y tus consultas nunca salen del teléfono " +
                    "(solo se reenvían las consultas DNS permitidas a 1.1.1.1 / 8.8.8.8).",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { viewModel.resetCounter() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de bloqueos", color = TextSecondary, fontSize = 13.sp)
            }
        }

        // ---------------- Guía YouTube sin patrocinios ----------------
        YouTubeGuideCard()

        // ---------------- Creador ----------------
        CreatorCard()

        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Crédito del creador, compacto y moderno: canal de Telegram del proyecto.
 * (El contacto de venta @NebulosaModpro se mantiene en la tarjeta de licencia.)
 */
@Composable
private fun CreatorCard() {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF8B5CF6), AccentCyan)),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "NM",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Creado por Nebulosa Mod",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Canal oficial: novedades y actualizaciones",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://t.me/NebulosaMod")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    Icons.Rounded.Public, null, tint = AccentCyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Canal", color = AccentCyan, fontSize = 12.5.sp)
            }
        }
    }
}

/**
 * Guía para ver YouTube sin anuncios ni patrocinios. Los patrocinios
 * llegan desde el mismo servidor que los vídeos (por DNS no se pueden
 * quitar sin romper YouTube): la solución real es usar un reproductor
 * que sí los elimine. Estas dos opciones son gratuitas y de código
 * abierto.
 */
@Composable
private fun YouTubeGuideCard() {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(Color(0xFFFF5F5F).copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("▶", color = Color(0xFFFF5F5F), fontSize = 15.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "YouTube sin patrocinios",
                        color = TextPrimary, fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Los patrocinios vienen del mismo servidor que los vídeos: " +
                            "ningún bloqueador DNS los quita. Con estas apps sí:",
                        color = TextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        openUrl(context, "https://newpipe.net")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "📱 NewPipe\n(sin anuncios + salta patrocinios)",
                        color = TextPrimary, fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                OutlinedButton(
                    onClick = {
                        openUrl(context, "https://revanced.app")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "🎬 ReVanced\n(YouTube parcheado)",
                        color = TextPrimary, fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    titleColor: androidx.compose.ui.graphics.Color = TextPrimary,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun WhitelistCard(
    whitelist: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }

    SectionCard(title = "Permitidos (no bloquear)") {
        Text(
            "Dominios que siempre pasarán (ej. un sitio que se rompió).",
            color = TextSecondary,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("ejemplo.com", color = TextSecondary, fontSize = 14.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = ShieldGreen,
                    unfocusedBorderColor = BgCard
                )
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val domain = input.trim()
                    if (domain.isNotEmpty()) {
                        onAdd(domain)
                        input = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
            ) {
                Text("Añadir", color = TextPrimary)
            }
        }

        if (whitelist.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            whitelist.sorted().forEach { domain ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        Icons.Rounded.Public,
                        contentDescription = null,
                        tint = ShieldGreen,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        domain,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onRemove(domain) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Quitar",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateCard(viewModel: MainViewModel, context: Context) {
    val updateState by viewModel.updateState.collectAsState()

    SectionCard(title = "Actualizaciones de la app") {
        Text(
            "Versión actual: ${appVersion(context)}",
            color = TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))

        if (updateState.isDownloading) {
            LinearProgressIndicator(
                progress = { updateState.progress },
                modifier = Modifier.fillMaxWidth(),
                color = ShieldGreen,
                trackColor = BgCard
            )
            Spacer(Modifier.height(8.dp))
        }

        updateState.message?.let {
            Text(it, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(8.dp))
        }

        if (updateState.updateAvailable && updateState.info?.apkUrl?.isNotBlank() == true) {
            updateState.info?.changelog?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = { viewModel.downloadUpdate() },
                enabled = !updateState.isDownloading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen)
            ) {
                Icon(
                    Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text("Descargar e instalar", color = TextPrimary)
            }
        } else {
            OutlinedButton(
                onClick = { viewModel.checkForUpdates() },
                enabled = !updateState.isChecking,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (updateState.isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ShieldGreen
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (updateState.isChecking) "Buscando…" else "Buscar actualizaciones",
                    color = TextPrimary,
                    fontSize = 14.sp
                )
            }
        }
    }
}

private fun appVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: "?"

private fun formatCount(value: Int): String = when {
    value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
    value >= 1_000 -> "%.1fk".format(value / 1_000.0)
    else -> value.toString()
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(timestamp))
