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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andymatt1.escudoweb.license.LicenseManager
import com.andymatt1.escudoweb.ui.theme.BgSurface
import com.andymatt1.escudoweb.ui.theme.ShieldGreen
import com.andymatt1.escudoweb.ui.theme.TextSecondary

private val TrialAmber = Color(0xFFFFD93D)

/**
 * Barra fina de cuenta regresiva visible en TODAS las pestañas mientras
 * dure la prueba gratis: siempre sabe cuánto tiempo le queda.
 */
@Composable
fun TrialStatusBar() {
    val activated by LicenseManager.activated.collectAsState()
    val remaining by LicenseManager.trialRemaining.collectAsState()

    if (activated || remaining <= 0L) return

    val progress = (remaining.toFloat() / LicenseManager.TRIAL_MS).coerceIn(0f, 1f)
    val urgent = remaining <= 5 * 60 * 1000L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgSurface)
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = if (urgent) TrialAmber else ShieldGreen,
            trackColor = Color.White.copy(alpha = 0.06f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                if (urgent) "⚠ Tu prueba termina pronto"
                else "Prueba gratis",
                color = if (urgent) TrialAmber else TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal
            )
            Spacer(Modifier.width(8.dp))
            Text(
                LicenseManager.formatRemaining(remaining),
                color = if (urgent) TrialAmber else ShieldGreen,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
