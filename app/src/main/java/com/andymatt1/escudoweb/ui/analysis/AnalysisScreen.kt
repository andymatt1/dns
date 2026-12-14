package com.andymatt1.escudoweb.ui.analysis

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.analysis.Analyzer
import com.andymatt1.escudoweb.license.LicenseManager
import com.andymatt1.escudoweb.ui.common.ActivationCard
import com.andymatt1.escudoweb.ui.theme.AccentCyan
import com.andymatt1.escudoweb.ui.theme.BgCard
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.DangerRed
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary

private val WarnOrange = Color(0xFFFF9F43)
private val WarnYellow = Color(0xFFFFD93D)

@Composable
fun AnalysisScreen() {
    val state by Analyzer.state.collectAsState()
    val context = LocalContext.current
    val hasStorage = remember { mutableStateOf(hasStorageAccess(context)) }
    val activated by LicenseManager.activated.collectAsState()

    val allFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasStorage.value = hasStorageAccess(context)
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStorage.value = granted
    }

    fun requestStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            allFilesLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            storagePermLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Analytics, null, tint = ShieldGreen, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Analizar ahora",
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ---------- Licencia ----------
        if (!activated) {
            ActivationCard()
        }

        // ---------- Acceso a archivos (opcional pero recomendado) ----------
        if (!hasStorage.value) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BgCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Acceso a archivos: no concedido",
                        color = WarnYellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Sin este permiso solo se analizan las apps instaladas. " +
                            "Para buscar basura, duplicados y APKs, dale acceso.",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { requestStorage() },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Dar acceso a archivos", color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        // ---------- Botón analizar ----------
        Button(
            onClick = {
                when {
                    state.running -> Analyzer.cancel()
                    activated -> Analyzer.start(context)
                    // Sin licencia: la tarjeta de activación está arriba.
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.running) DangerRed else ShieldGreen
            )
        ) {
            if (state.running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = TextPrimary
                )
                Spacer(Modifier.width(10.dp))
                Text("DETENER", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Rounded.Security, null, tint = Color(0xFF04121B))
                Spacer(Modifier.width(10.dp))
                Text(
                    "ANALIZAR AHORA",
                    color = Color(0xFF04121B),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // ---------- Progreso ----------
        if (state.running) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BgSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        state.phase.label,
                        color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.phaseProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = ShieldGreen,
                        trackColor = BgCard
                    )
                    if (state.currentFile.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.currentFile,
                            color = TextSecondary, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.scannedApps > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${state.scannedApps} apps · ${state.scannedFiles} archivos revisados",
                            color = TextSecondary, fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // ---------- Resultados ----------
        if (!state.running && state.findings.isNotEmpty()) {
            // Resumen
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard(
                    value = state.count(Analyzer.Severity.HIGH).toString(),
                    label = "Peligros",
                    color = DangerRed,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = state.count(Analyzer.Severity.MED).toString(),
                    label = "Riesgos",
                    color = WarnOrange,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = formatBytes(state.junkBytes),
                    label = "Basura",
                    color = AccentCyan,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = formatBytes(state.dupeBytes),
                    label = "Duplicados",
                    color = Color(0xFFB06CFF),
                    modifier = Modifier.weight(1f)
                )
            }

            // Malware
            val malware = state.findings.filter { it.section == Analyzer.Section.MALWARE }
            if (malware.isNotEmpty()) {
                SectionCard(title = "Malware y apps de riesgo", icon = Icons.Rounded.Warning) {
                    malware.forEach { FindingRow(it) }
                }
            }

            // Basura
            val junkFindings = state.findings.filter { it.section == Analyzer.Section.JUNK }
            if (state.junkItems.isNotEmpty() || junkFindings.isNotEmpty()) {
                SectionCard(title = "Archivos basura", icon = Icons.Rounded.CleaningServices) {
                    if (state.junkItems.isNotEmpty()) {
                        Text(
                            "${state.junkItems.size} elementos · ${formatBytes(state.junkBytes)}",
                            color = TextSecondary, fontSize = 13.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        state.junkItems.take(8).forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                            ) {
                                Text(
                                    item.label,
                                    color = TextPrimary, fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    formatBytes(item.bytes),
                                    color = TextSecondary, fontSize = 12.sp
                                )
                            }
                        }
                        if (state.junkItems.size > 8) {
                            Text(
                                "…y ${state.junkItems.size - 8} más",
                                color = TextSecondary, fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { Analyzer.cleanJunk(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteSweep, null,
                                tint = Color(0xFF04121B), modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Limpiar ${formatBytes(state.junkBytes)}",
                                color = Color(0xFF04121B), fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    junkFindings.forEach { FindingRow(it) }
                }
            }

            // Duplicados
            if (state.dupeGroups.isNotEmpty()) {
                SectionCard(title = "Archivos duplicados", icon = Icons.Rounded.Analytics) {
                    Text(
                        "${state.dupeGroups.size} grupos · ${formatBytes(state.dupeBytes)} recuperables",
                        color = TextSecondary, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    state.dupeGroups.take(15).forEach { group ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    group.paths.first().substringAfterLast('/'),
                                    color = TextPrimary, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${group.paths.size} copias · ${formatBytes(group.size)} c/u",
                                    color = TextSecondary, fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { Analyzer.deleteDupeCopies(group) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Borrar copias", color = DangerRed, fontSize = 12.sp)
                            }
                        }
                    }
                    if (state.dupeGroups.size > 15) {
                        Text(
                            "…y ${state.dupeGroups.size - 15} grupos más",
                            color = TextSecondary, fontSize = 12.sp
                        )
                    }
                }
            }

            // Seguridad
            val security = state.findings.filter { it.section == Analyzer.Section.SECURITY }
            if (security.isNotEmpty()) {
                SectionCard(title = "Permisos y seguridad", icon = Icons.Rounded.Security) {
                    security.forEach { FindingRow(it) }
                }
            }

            OutlinedButton(
                onClick = { Analyzer.reset() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Limpiar resultados", color = TextSecondary, fontSize = 13.sp)
            }
        }

        // ---------- Estado inicial ----------
        if (!state.running && state.findings.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BgSurface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.Info, null, tint = AccentCyan,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Sin análisis todavía",
                        color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Revisa tus apps, busca archivos basura y duplicados, " +
                            "y comprueba permisos peligrosos. Todo se analiza " +
                            "en tu teléfono, sin enviar nada a internet.",
                        color = TextSecondary, fontSize = 13.sp,
                        lineHeight = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SummaryCard(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(label, color = TextSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = ShieldGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun FindingRow(finding: Analyzer.Finding) {
    val color = when (finding.severity) {
        Analyzer.Severity.HIGH -> DangerRed
        Analyzer.Severity.MED -> WarnOrange
        Analyzer.Severity.LOW -> WarnYellow
        Analyzer.Severity.OK -> ShieldGreen
        Analyzer.Severity.INFO -> TextSecondary
    }
    val symbol = when (finding.severity) {
        Analyzer.Severity.HIGH -> "●"
        Analyzer.Severity.MED -> "●"
        Analyzer.Severity.LOW -> "●"
        Analyzer.Severity.OK -> "✓"
        Analyzer.Severity.INFO -> "○"
    }
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Text(symbol, color = color, fontSize = 13.sp, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(finding.title, color = color, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            if (finding.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    finding.detail,
                    color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp
                )
            }
        }
    }
}

private fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
