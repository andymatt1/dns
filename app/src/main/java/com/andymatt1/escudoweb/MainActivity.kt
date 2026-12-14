package com.andymatt1.escudoweb

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.andymatt1.escudoweb.ui.analysis.AnalysisScreen
import com.andymatt1.escudoweb.ui.common.ForceUpdateDialog
import com.andymatt1.escudoweb.ui.common.TrialStatusBar
import com.andymatt1.escudoweb.ui.home.HomeScreen
import com.andymatt1.escudoweb.ui.settings.SettingsScreen
import com.andymatt1.escudoweb.ui.theme.BgDeep
import com.andymatt1.escudoweb.ui.theme.EscudoWebTheme
import com.andymatt1.escudoweb.updater.UpdateManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Re-valida la licencia contra el servidor en cada arranque:
        // si el código fue revocado, el premium se quita aquí mismo.
        lifecycleScope.launch {
            runCatching {
                com.andymatt1.escudoweb.license.LicenseManager.revalidate(applicationContext)
            }
        }

        setContent {
            EscudoWebTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Flujo del permiso de VPN: Android muestra su diálogo nativo una sola vez.
    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            com.andymatt1.escudoweb.vpn.DnsVpnService.start(context)
        }
    }

    val toggleProtection: () -> Unit = {
        if (viewModel.vpnRunning.value) {
            viewModel.toggleProtection()
        } else {
            val prepare = VpnService.prepare(context)
            if (prepare != null) vpnLauncher.launch(prepare)
            else viewModel.toggleProtection()
        }
    }

    val background = Brush.verticalGradient(
        colors = listOf(BgDeep, androidx.compose.ui.graphics.Color(0xFF08142E), BgDeep)
    )

    // Al abrir la app: consulta version.json una vez (dispara forceUpdate)
    // y programa el informe semanal de protección.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        UpdateManager.checkOnStart(context)
        runCatching {
            com.andymatt1.escudoweb.report.WeeklyReport.schedule(context)
        }
    }

    Scaffold(
        containerColor = BgDeep,
        bottomBar = {
            NavigationBar(containerColor = androidx.compose.ui.graphics.Color(0xFF0A1128)) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = {
                        Icon(
                            if (tab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Escudo"
                        )
                    },
                    label = { Text("Escudo") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        Icon(
                            if (tab == 1) Icons.Filled.Analytics else Icons.Outlined.Analytics,
                            contentDescription = "Analizar"
                        )
                    },
                    label = { Text("Analizar") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = {
                        Icon(
                            if (tab == 2) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = "Ajustes"
                        )
                    },
                    label = { Text("Ajustes") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                .padding(padding)
        ) {
            // Cuenta regresiva visible en las tres pestañas.
            TrialStatusBar()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (tab) {
                    0 -> HomeScreen(viewModel = viewModel, onToggle = toggleProtection)
                    1 -> AnalysisScreen()
                    else -> SettingsScreen(viewModel = viewModel)
                }
            }
        }
    }

    // Actualización obligatoria: bloquea la app hasta instalar la nueva.
    ForceUpdateDialog()
}
