package su.paradisevpn.android.vpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import su.paradisevpn.android.R
import su.paradisevpn.android.util.localizedString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Minimal activity used only when Android still needs the system VPN consent dialog. */
class ParadiseVpnTilePermissionActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permissionIntent = VpnService.prepare(this)
        if (permissionIntent == null) {
            connectAndFinish()
        } else {
            @Suppress("DEPRECATION")
            startActivityForResult(permissionIntent, REQUEST_VPN_PERMISSION)
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VPN_PERMISSION) return
        if (resultCode == RESULT_OK) {
            connectAndFinish()
        } else {
            ParadiseVpnRuntime.permissionDenied(localizedString(this, R.string.vpn_permission_denied))
            Toast.makeText(this, localizedString(this, R.string.vpn_permission_denied_toast), Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun connectAndFinish() {
        scope.launch {
            val result = ParadiseVpnQuickConnector.connectLastSelection(this@ParadiseVpnTilePermissionActivity)
            result.exceptionOrNull()?.message?.let {
                Toast.makeText(this@ParadiseVpnTilePermissionActivity, it, Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_VPN_PERMISSION = 7110
    }
}
