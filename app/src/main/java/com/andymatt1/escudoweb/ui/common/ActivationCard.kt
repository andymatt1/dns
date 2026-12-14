package com.andymatt1.escudoweb.ui.common

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.license.LicenseManager
import com.andymatt1.escudoweb.ui.theme.BgCard
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.DangerRed
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextPrimary
import com.andymatt1.escudoweb.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private val TrialCyan = Color(0xFF38BDF8)
private val WarnYellow = Color(0xFFFFD93D)

/** Usuario de soporte / venta por Telegram. */
private const val TELEGRAM_USER = "NebulosaModpro"

/**
 * Tarjeta de licencia con tres estados:
 *  1. Premium activado
 *  2. Prueba gratis vigente (contador regresivo de 1 hora)
 *  3. Prueba agotada → contacto por Telegram + formulario de código
 */
@Composable
fun ActivationCard(modifier: Modifier = Modifier) {
    val activated by LicenseManager.activated.collectAsState()
    val trialActive by LicenseManager.trialActive.collectAsState()
    val trialRemaining by LicenseManager.trialRemaining.collectAsState()
    val savedCode by LicenseManager.code.collectAsState()
    val devices by LicenseManager.devices.collectAsState()
    val maxDevices by LicenseManager.maxDevices.collectAsState()

    when {
        activated -> ActivatedCard(modifier, savedCode, devices, maxDevices)
        trialActive -> TrialCard(modifier, trialRemaining)
        else -> ExpiredCard(modifier)
    }
}

// ------------------------------------------------------------ 1) Premium

@Composable
private fun ActivatedCard(
    modifier: Modifier,
    code: String,
    devices: Int,
    max: Int
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ShieldGreen.copy(alpha = 0.14f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Verified, null, tint = ShieldGreen, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "EscudoWeb Premium activado",
                    color = ShieldGreen, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Código ${code.takeLast(9)} · $devices/$max dispositivos",
                    color = TextSecondary, fontSize = 12.sp
                )
            }
        }
    }
}

// ------------------------------------------------- 2) Prueba de 1 hora

@Composable
private fun TrialCard(modifier: Modifier, remainingMs: Long) {
    var showForm by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = TrialCyan.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, null, tint = TrialCyan, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Prueba gratis",
                    color = TrialCyan, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    LicenseManager.formatRemaining(remainingMs),
                    color = WarnYellow,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Tu prueba completa termina en el contador de arriba. " +
                    "Después activa tu licencia para seguir protegido sin límites.",
                color = TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(12.dp))
            PlanButtons()
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showForm = !showForm },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Code, null, tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ya tengo código", color = TextPrimary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            PlanButtons()
            AnimatedVisibility(visible = showForm) {
                CodeForm()
            }
        }
    }
}

// ------------------------------------------------- plan mensual / anual

/**
 * Opciones de licencia. El precio lo define el vendedor por Telegram:
 * aquí solo se elige el plan y se abre el chat con el mensaje listo.
 */
@Composable
private fun PlanButtons() {
    val context = LocalContext.current

    Column {
        Text(
            "Elige tu licencia (el precio te lo confirmo al instante):",
            color = TextSecondary, fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { openTelegram(context, "Quiero la licencia MENSUAL de EscudoWeb") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("📅 Mensual", color = TextPrimary, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { openTelegram(context, "Quiero la licencia ANUAL de EscudoWeb") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("🗓 Anual", color = TextPrimary, fontSize = 13.sp)
            }
        }
    }
}

private fun openTelegram(context: android.content.Context, message: String) {
    runCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://t.me/$TELEGRAM_USER?text=${Uri.encode(message)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

// --------------------------------------------------- 3) Prueba agotada

@Composable
private fun ExpiredCard(modifier: Modifier) {
    val context = LocalContext.current
    var showForm by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = WarnYellow, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Tu prueba gratis terminó",
                    color = WarnYellow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Consigue tu licencia Premium escribiéndome por Telegram. " +
                    "Te entrego tu código de activación al instante.",
                color = TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://t.me/$TELEGRAM_USER")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TrialCyan)
            ) {
                Text(
                    "Escribir en Telegram  @$TELEGRAM_USER",
                    color = Color(0xFF04121B), fontWeight = FontWeight.Bold, fontSize = 14.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            PlanButtons()
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showForm = !showForm },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Rounded.Code, null, tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Ya tengo mi código de activación", color = TextPrimary, fontSize = 13.sp)
            }
            AnimatedVisibility(visible = showForm) {
                CodeForm()
            }
        }
    }
}

// --------------------------------------------------------- formulario

@Composable
private fun CodeForm() {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column {
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.uppercase() },
            placeholder = {
                Text("ESCUDO-XXXX-XXXX-XXXX", color = TextSecondary, fontSize = 14.sp)
            },
            singleLine = true,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedBorderColor = ShieldGreen,
                unfocusedBorderColor = BgCard
            )
        )

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = DangerRed, fontSize = 12.5.sp, lineHeight = 17.sp)
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (loading) return@Button
                loading = true
                error = null
                scope.launch {
                    val result = LicenseManager.activate(context, input)
                    loading = false
                    when (result) {
                        is LicenseManager.ActivationResult.Success -> input = ""
                        is LicenseManager.ActivationResult.Error -> error = result.message
                    }
                }
            },
            enabled = !loading && input.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text("Verificando…", color = TextPrimary)
            } else {
                Text("ACTIVAR", color = Color(0xFF04121B), fontWeight = FontWeight.Bold)
            }
        }
    }
}
