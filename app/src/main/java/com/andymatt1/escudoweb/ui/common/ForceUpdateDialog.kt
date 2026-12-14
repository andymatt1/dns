package com.andymatt1.escudoweb.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.andymatt1.escudoweb.ui.theme.AccentCyan
import com.andymatt1.escudoweb.ui.theme.BgDeep
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary
import com.andymatt1.escudoweb.updater.UpdateManager

/**
 * Actualización obligatoria: diálogo a pantalla completa que NO se puede
 * cerrar (ni con atrás ni tocando fuera) hasta instalar la versión nueva.
 *
 * Solo aparece si el `version.json` trae `"forceUpdate": true` y la versión
 * publicada es mayor que la instalada.
 */
@Composable
fun ForceUpdateDialog() {
    val state by UpdateManager.state.collectAsState()
    val context = LocalContext.current
    val info = state.info

    if (!state.updateAvailable || info?.forceUpdate != true) return

    Dialog(
        onDismissRequest = { /* sin salida: es obligatoria */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            color = BgSurface,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                // Compacto en pantallas grandes (tablet / TV): ancho máximo.
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(ShieldGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = ShieldGreen,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    "Actualización obligatoria",
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    info.forceMessage.ifBlank {
                        "Hay una versión nueva con correcciones importantes. " +
                            "Actualiza para seguir usando EscudoWeb."
                    },
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        "v${info.latestVersion}",
                        color = AccentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (info.changelog.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "· ${info.changelog}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                if (state.isDownloading) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = ShieldGreen,
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        state.message ?: "Descargando…",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Button(
                        onClick = { UpdateManager.downloadAndInstall(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen)
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdate, null,
                            tint = BgDeep, modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "ACTUALIZAR AHORA",
                            color = BgDeep,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val statusMessage = state.message
                    if (statusMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            statusMessage,
                            color = AccentCyan,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { UpdateManager.checkForUpdates(context) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Ya la tengo instalada, verificar de nuevo",
                            color = TextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "Si el instalador dice «conflicto de paquete»: desinstala " +
                        "EscudoWeb e instala la versión nueva desde el enlace de " +
                        "descarga. Es una sola vez.",
                    color = TextSecondary.copy(alpha = 0.8f),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
