package com.comssincy.app.core

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.comssincy.app.MainActivity
import com.comssincy.app.data.SettingsStore
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.TunnelStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DualHopTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        collectScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        collectScope = scope
        scope.launch {
            ConnectionController.state.collect { state -> renderTile(state) }
        }
    }

    override fun onStopListening() {
        collectScope?.cancel()
        collectScope = null
        super.onStopListening()
    }

    override fun onDestroy() {
        collectScope?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val current = ConnectionController.state.value
        val app = applicationContext
        if (current.activeMode != null || current.status == TunnelStatus.CONNECTING) {
            serviceScope.launch { ConnectionController.disconnect(app) }
            return
        }

        serviceScope.launch {
            val (settings, activeProfile, bridgeProfile) = withContext(Dispatchers.IO) {
                val store = SettingsStore(app)
                val loadedSettings = store.loadSettings()
                val profiles = store.loadProfiles().profiles
                Triple(
                    loadedSettings,
                    profiles.firstOrNull { it.id == loadedSettings.selectedProfileId },
                    profiles.firstOrNull { it.id == loadedSettings.aiProxyProfileId }
                )
            }
            if (activeProfile == null) {
                openApp(requestConnect = false)
                return@launch
            }
            ConnectionController.connect(
                context = app,
                settings = settings,
                profile = activeProfile,
                aiProxyProfile = bridgeProfile,
                onNeedVpnPermission = { openApp(requestConnect = true) }
            )
        }
    }

    private suspend fun renderTile(state: ConnectionState) {
        val tile = qsTile ?: return
        tile.label = "DualHop"
        tile.state = when (state.status) {
            TunnelStatus.CONNECTED, TunnelStatus.CONNECTING -> Tile.STATE_ACTIVE
            TunnelStatus.DISCONNECTED, TunnelStatus.ERROR -> Tile.STATE_INACTIVE
        }
        tile.subtitle = when (state.status) {
            TunnelStatus.CONNECTED -> withContext(Dispatchers.IO) {
                val store = SettingsStore(applicationContext)
                val settings = store.loadSettings()
                val profiles = store.loadProfiles().profiles
                val hop1 = profiles.firstOrNull { it.id == settings.selectedProfileId }?.name?.trim()
                val hop2 = profiles.firstOrNull { it.id == settings.aiProxyProfileId }?.name?.trim()
                when {
                    !hop1.isNullOrEmpty() && !hop2.isNullOrEmpty() -> "$hop1 → $hop2"
                    !hop1.isNullOrEmpty() -> hop1
                    else -> "Подключено"
                }
            }
            TunnelStatus.CONNECTING -> "Подключение…"
            TunnelStatus.ERROR -> "Ошибка"
            TunnelStatus.DISCONNECTED -> "Отключено"
        }
        tile.updateTile()
    }

    private fun openApp(requestConnect: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (requestConnect) putExtra(MainActivity.EXTRA_REQUEST_CONNECT, true)
        }
        val wrapper = PendingIntentActivityWrapper(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false
        )
        TileServiceCompat.startActivityAndCollapse(this, wrapper)
    }

    companion object {
        fun requestUpdate(context: Context?) {
            runCatching {
                context?.let {
                    requestListeningState(it, ComponentName(it, DualHopTileService::class.java))
                }
            }
        }
    }
}
