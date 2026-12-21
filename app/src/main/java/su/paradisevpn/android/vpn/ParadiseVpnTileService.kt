package su.paradisevpn.android.vpn

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import su.paradisevpn.android.R
import su.paradisevpn.android.util.localizedString

/** Quick Settings toggle for the user's last selected Paradise location. */
class ParadiseVpnTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        updateTile(ParadiseVpnRuntime.state.value)
        stateJob?.cancel()
        stateJob = scope.launch {
            ParadiseVpnRuntime.state.collectLatest(::updateTile)
        }
    }

    override fun onStopListening() {
        stateJob?.cancel()
        stateJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        when (ParadiseVpnRuntime.state.value.phase) {
            VpnPhase.CONNECTED, VpnPhase.CONNECTING -> {
                ParadiseVpnService.disconnect(this)
                updateTile(ParadiseVpnRuntime.state.value.copy(phase = VpnPhase.DISCONNECTING))
            }
            VpnPhase.DISCONNECTING -> Unit
            VpnPhase.ERROR, VpnPhase.DISCONNECTED -> connectFromTile()
        }
    }

    private fun connectFromTile() {
        ParadiseVpnRuntime.clearError()
        val permissionIntent = VpnService.prepare(this)
        if (permissionIntent != null) {
            launchPermissionBridge()
            return
        }

        updateTile(ParadiseVpnStatus(phase = VpnPhase.CONNECTING, profileName = "Auto"))
        scope.launch {
            val result = ParadiseVpnQuickConnector.connectLastSelection(this@ParadiseVpnTileService)
            result.exceptionOrNull()?.message?.let { message ->
                ParadiseVpnRuntime.error(message)
                Toast.makeText(this@ParadiseVpnTileService, message, Toast.LENGTH_LONG).show()
            }
            updateTile(ParadiseVpnRuntime.state.value)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchPermissionBridge() {
        val intent = Intent(this, ParadiseVpnTilePermissionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                7120,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTile(status: ParadiseVpnStatus) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_paradise_tile)
        tile.label = str(R.string.app_name)
        tile.state = when (status.phase) {
            VpnPhase.CONNECTED -> Tile.STATE_ACTIVE
            VpnPhase.CONNECTING, VpnPhase.DISCONNECTING -> Tile.STATE_UNAVAILABLE
            VpnPhase.DISCONNECTED, VpnPhase.ERROR -> Tile.STATE_INACTIVE
        }
        val detail = when (status.phase) {
            VpnPhase.CONNECTED -> status.profileName?.let { str(R.string.tile_connected_profile, it) } ?: str(R.string.tile_connected)
            VpnPhase.CONNECTING -> status.detail ?: str(R.string.tile_connecting)
            VpnPhase.DISCONNECTING -> str(R.string.tile_disconnecting)
            VpnPhase.ERROR -> str(R.string.tile_error)
            VpnPhase.DISCONNECTED -> str(R.string.tile_disconnected)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = detail
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = detail
        }
        tile.contentDescription = str(R.string.tile_content_description, detail)
        tile.updateTile()
    }

    private fun str(resId: Int, vararg args: Any): String =
        localizedString(this, resId, *args)

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                TileService.requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, ParadiseVpnTileService::class.java),
                )
            }
        }
    }
}
