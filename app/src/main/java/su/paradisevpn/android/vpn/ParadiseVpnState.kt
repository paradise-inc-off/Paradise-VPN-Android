package su.paradisevpn.android.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VpnPhase {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR,
}

data class ParadiseVpnStatus(
    val phase: VpnPhase = VpnPhase.DISCONNECTED,
    val profileName: String? = null,
    val error: String? = null,
    val connectedAtMillis: Long? = null,
    val latencyMs: Long? = null,
    val reconnecting: Boolean = false,
) {
    val connected: Boolean get() = phase == VpnPhase.CONNECTED
    val busy: Boolean get() = phase == VpnPhase.CONNECTING || phase == VpnPhase.DISCONNECTING
}

/**
 * Process-wide connection state exposed to Compose.
 * ParadiseVpnService is the only writer while the app UI observes the StateFlow.
 */
object ParadiseVpnRuntime {
    private val _state = MutableStateFlow(ParadiseVpnStatus())
    val state: StateFlow<ParadiseVpnStatus> = _state.asStateFlow()

    internal fun connecting(profileName: String, reconnecting: Boolean = false) {
        _state.value = ParadiseVpnStatus(
            phase = VpnPhase.CONNECTING,
            profileName = profileName,
            reconnecting = reconnecting,
        )
    }

    internal fun connected(profileName: String, latencyMs: Long? = null) {
        _state.value = ParadiseVpnStatus(
            phase = VpnPhase.CONNECTED,
            profileName = profileName,
            connectedAtMillis = System.currentTimeMillis(),
            latencyMs = latencyMs,
        )
    }

    internal fun disconnecting() {
        _state.value = _state.value.copy(
            phase = VpnPhase.DISCONNECTING,
            error = null,
        )
    }

    internal fun disconnected() {
        _state.value = ParadiseVpnStatus()
    }

    internal fun error(message: String, profileName: String? = _state.value.profileName) {
        _state.value = ParadiseVpnStatus(
            phase = VpnPhase.ERROR,
            profileName = profileName,
            error = message,
        )
    }

    fun permissionDenied(message: String) {
        error(message)
    }

    fun clearError() {
        if (_state.value.phase == VpnPhase.ERROR) disconnected()
    }
}
