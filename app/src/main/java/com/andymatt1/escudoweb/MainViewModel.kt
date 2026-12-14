package com.andymatt1.escudoweb

import android.app.Application
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andymatt1.escudoweb.data.BlocklistManager
import com.andymatt1.escudoweb.data.StatsStore
import com.andymatt1.escudoweb.license.LicenseManager
import com.andymatt1.escudoweb.updater.UpdateManager
import com.andymatt1.escudoweb.vpn.DnsVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val vpnRunning = DnsVpnService.isRunning
    val licensed = LicenseManager.activated
    val blockedTotal = StatsStore.blockedTotal
    val recentBlocked = StatsStore.recent
    val whitelist = StatsStore.whitelist
    val blocklistState = BlocklistManager.state
    val updateState = UpdateManager.state
    val autoUpdateLists = StatsStore.autoUpdate

    /**
     * Si el usuario tiene "DNS privado" con hostname propio (AdGuard DNS, etc.),
     * esas consultas no pasan por nuestra VPN y el bloqueo no aplica ahí.
     */
    private val _privateDnsActive = MutableStateFlow(false)
    val privateDnsActive: StateFlow<Boolean> = _privateDnsActive.asStateFlow()

    init {
        LicenseManager.init(app)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                StatsStore.init(app)
                BlocklistManager.ensureLoaded(app)
                val mode = Settings.Global.getString(
                    app.contentResolver, "private_dns_mode"
                )
                _privateDnsActive.value =
                    mode != null && mode != "off" && mode != "opportunistic"
            }
        }
    }

    fun toggleProtection() {
        // Premium o prueba gratis vigente.
        if (!LicenseManager.hasAccess()) return
        val context = getApplication<Application>()
        if (vpnRunning.value) {
            StatsStore.flushRecent()
            DnsVpnService.stop(context)
        } else {
            DnsVpnService.start(context)
        }
    }

    fun updateLists() {
        viewModelScope.launch {
            BlocklistManager.updateNow(getApplication())
        }
    }

    fun setAutoUpdateLists(enabled: Boolean) = StatsStore.setAutoUpdateLists(enabled)

    fun checkForUpdates() = UpdateManager.checkForUpdates(getApplication())

    fun downloadUpdate() = UpdateManager.downloadAndInstall(getApplication())

    fun addWhitelistedDomain(domain: String) = StatsStore.addWhitelist(domain)

    fun removeWhitelistedDomain(domain: String) = StatsStore.removeWhitelist(domain)

    fun resetCounter() = StatsStore.resetCounter()

    override fun onCleared() {
        StatsStore.flushRecent()
        super.onCleared()
    }
}
