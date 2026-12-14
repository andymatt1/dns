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
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
private val PurpleSoft = Color(0xFFB06CFF)

@Composable
fun AnalysisScreen() {
    val state by Analyzer.state.collectAsState()
    val context = LocalContext.current
    var hasStorage by remember { mutableStateOf(hasStorageAccess(context)) }
    val activated by LicenseManager.activated.collectAsState()
    val trialRemaining by LicenseManager.trialRemaining.collectAsState()
    val hasAccess = activated || trialRemaining > 0L

    val allFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasStorage = hasStorageAccess(context)
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStorage = granted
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
        // ------------------------------ encabezado
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(ShieldGreen.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Analytics, null, tint = ShieldGreen,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "Analizar ahora",
                    color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "Apps y archivos · basura · duplicados · permisos",
                    color = TextSecondary, fontSize = 12.sp
                )
            }
        }

        // ------------------------------ licencia / prueba
        if (!hasAccess) {
            ActivationCard()
        }

        // ------------------------------ acceso a archivos
        if (!hasStorage) {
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
                        Icon(
                            Icons.Rounded.FileDownload, null, tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Dar acceso a archivos", color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        // ------------------------------ escaneo en curso
        if (state.running) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BgSurface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0A1733), Color(0xFF0D1530))
                            )
                        )
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CyberScanner(state)
                        Spacer(Modifier.height(18.dp))
                        OutlinedButton(
                            onClick = { Analyzer.cancel() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "DETENER ANÁLISIS",
                                color = DangerRed,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        } else {
            // ------------------------------ botón analizar
            Button(
                onClick = { if (hasAccess) Analyzer.start(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(16.dp),
                enabled = hasAccess,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldGreen,
                    disabledContainerColor = BgCard
                )
            ) {
                Icon(
                    Icons.Rounded.GppGood, null,
                    tint = if (hasAccess) Color(0xFF04121B) else TextSecondary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "ANALIZAR AHORA",
                    color = if (hasAccess) Color(0xFF04121B) else TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // ------------------------------ resultados
        if (!state.running && state.findings.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard(
                    value = (state.count(Analyzer.Severity.HIGH) +
                        state.count(Analyzer.Severity.MED)).toString(),
                    label = "Revisar",
                    icon = Icons.Rounded.Warning,
                    color = WarnOrange,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = state.count(Analyzer.Severity.LOW).toString(),
                    label = "Avisos",
                    icon = Icons.Rounded.Security,
                    color = WarnYellow,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = formatBytes(state.junkBytes),
                    label = "Basura",
                    icon = Icons.Rounded.CleaningServices,
                    color = AccentCyan,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    value = formatBytes(state.dupeBytes),
                    label = "Duplicados",
                    icon = Icons.Rounded.Analytics,
                    color = PurpleSoft,
                    modifier = Modifier.weight(1f)
                )
            }

            val malware = state.findings.filter { it.section == Analyzer.Section.MALWARE }
            if (malware.isNotEmpty()) {
                SectionCard(
                    title = "Apps y archivos para revisar",
                    subtitle = "Señalamos qué comprobar; la decisión es tuya",
                    icon = Icons.Rounded.Warning,
                    accent = WarnOrange,
                    count = malware.size
                ) {
                    malware.forEach { FindingRow(it) }
                }
            }

            val junkFindings = state.findings.filter { it.section == Analyzer.Section.JUNK }
            if (state.junkItems.isNotEmpty() || junkFindings.isNotEmpty()) {
                SectionCard(
                    title = "Archivos basura",
                    subtitle = "Temporales, APKs viejos y caché",
                    icon = Icons.Rounded.CleaningServices,
                    accent = AccentCyan,
                    count = state.junkItems.size
                ) {
                    if (state.junkItems.isNotEmpty()) {
                        Text(
                            "${state.junkItems.size} elementos · ${formatBytes(state.junkBytes)}",
                            color = TextSecondary, fontSize = 13.sp
                        )
                        Spacer(Modifier.height(8.dp))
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

            if (state.dupeGroups.isNotEmpty()) {
                SectionCard(
                    title = "Archivos duplicados",
                    subtitle = "Se conserva siempre la primera copia",
                    icon = Icons.Rounded.Analytics,
                    accent = PurpleSoft,
                    count = state.dupeGroups.size
                ) {
                    Text(
                        "${state.dupeGroups.size} grupos repetidos · " +
                            "${formatBytes(state.dupeBytes)} recuperables",
                        color = TextSecondary, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    state.dupeGroups.take(10).forEach { group ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(PurpleSoft.copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    group.paths.size.toString(),
                                    color = PurpleSoft, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(10.dp))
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
                        }
                    }
                    if (state.dupeGroups.size > 10) {
                        Text(
                            "…y ${state.dupeGroups.size - 10} grupos más",
                            color = TextSecondary, fontSize = 12.sp
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    // Un solo botón: borra todas las copias de una vez.
                    Button(
                        onClick = { Analyzer.deleteAllDupes() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PurpleSoft)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep, null,
                            tint = Color(0xFF04121B), modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Borrar todos · ${formatBytes(state.dupeBytes)}",
                            color = Color(0xFF04121B),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val security = state.findings.filter { it.section == Analyzer.Section.SECURITY }
            if (security.isNotEmpty()) {
                SectionCard(
                    title = "Permisos y seguridad",
                    subtitle = "Auditoría del dispositivo",
                    icon = Icons.Rounded.GppGood,
                    accent = ShieldGreen,
                    count = security.size
                ) {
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

        // ------------------------------ estado inicial
        if (!state.running && state.findings.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BgSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(ShieldGreen.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.GppGood, null, tint = ShieldGreen,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Escaneo profundo del dispositivo",
                        color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Revisa qué apps piden permisos inusuales, encuentra " +
                            "archivos basura, duplicados y permisos llamativos.\n\n" +
                            "Todo se analiza en tu teléfono: nada se envía a internet.",
                        color = TextSecondary, fontSize = 13.sp,
                        lineHeight = 20.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Apps", WarnOrange)
                        Pill("Basura", AccentCyan)
                        Pill("Duplicados", PurpleSoft)
                        Pill("Permisos", ShieldGreen)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun SummaryCard(
    value: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(label, color = TextSecondary, fontSize = 9.5.sp)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    count: Int,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(subtitle, color = TextSecondary, fontSize = 11.sp)
                }
                if (count > 0) {
                    Text(
                        count.toString(),
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun FindingRow(finding: Analyzer.Finding) {
    val context = LocalContext.current
    val color = when (finding.severity) {
        Analyzer.Severity.HIGH -> DangerRed
        Analyzer.Severity.MED -> WarnOrange
        Analyzer.Severity.LOW -> WarnYellow
        Analyzer.Severity.OK -> ShieldGreen
        Analyzer.Severity.INFO -> TextSecondary
    }
    val (symbol, tint) = when (finding.severity) {
        Analyzer.Severity.HIGH -> "!" to DangerRed
        Analyzer.Severity.MED -> "!" to WarnOrange
        Analyzer.Severity.LOW -> "!" to WarnYellow
        Analyzer.Severity.OK -> "✓" to ShieldGreen
        Analyzer.Severity.INFO -> "i" to TextSecondary
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(tint.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                symbol,
                color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                finding.title,
                color = color, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
            )
            if (finding.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    finding.detail,
                    color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp
                )
            }

            // Acción directa: abrir el desinstalador oficial de Android.
            val pkg = finding.packageName
            if (pkg != null && finding.severity != Analyzer.Severity.OK) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { Analyzer.uninstall(context, pkg) },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline, null, tint = DangerRed,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Desinstalar esta app",
                        color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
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
