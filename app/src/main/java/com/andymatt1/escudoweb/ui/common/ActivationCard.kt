package com.andymatt1.escudoweb.ui.common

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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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

/**
 * Tarjeta de activación de licencia. Muestra el estado (activado/pendiente)
 * o el formulario para ingresar el código comprado.
 */
@Composable
fun ActivationCard(modifier: Modifier = Modifier) {
    val activated by LicenseManager.activated.collectAsState()
    val savedCode by LicenseManager.code.collectAsState()
    val devices by LicenseManager.devices.collectAsState()
    val maxDevices by LicenseManager.maxDevices.collectAsState()
    val context = LocalContext.current

    if (activated) {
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
                        "Código ${savedCode.takeLast(9)} · $devices/$maxDevices dispositivos",
                        color = TextSecondary, fontSize = 12.sp
                    )
                }
            }
        }
        return
    }

    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Card(
        colors = CardDefaults.cardColors(containerColor = BgSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = Color(0xFFFFD93D), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Activar EscudoWeb",
                    color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Escudo y análisis son Premium. Ingresa el código que " +
                    "recibiste tras tu compra (válido para 2 dispositivos).",
                color = TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp
            )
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
                            is LicenseManager.ActivationResult.Success -> {
                                input = ""
                            }
                            is LicenseManager.ActivationResult.Error -> {
                                error = result.message
                            }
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
}
