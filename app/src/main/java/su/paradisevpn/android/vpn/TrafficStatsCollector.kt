package su.paradisevpn.android.vpn

import android.net.TrafficStats
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SpeedPoint(val rxBps: Long, val txBps: Long)

data class TrafficSnapshot(
    /** Total bytes received since session start. */
    val rxSessionBytes: Long = 0L,
    /** Total bytes sent since session start. */
    val txSessionBytes: Long = 0L,
    /** Current download speed in bytes/sec. */
    val rxSpeedBps: Long = 0L,
    /** Current upload speed in bytes/sec. */
    val txSpeedBps: Long = 0L,
    /** History of speed samples for the chart (newest last, up to MAX_HISTORY entries). */
    val speedHistory: List<SpeedPoint> = emptyList(),
) {
    val isActive: Boolean get() = rxSessionBytes > 0L || txSessionBytes > 0L
}

/**
 * Polls [TrafficStats] once per second while a VPN session is active and publishes
 * incremental upload/download speed and cumulative session totals.
 *
 * Lifecycle:
 *   - Call [start] when the VPN connects (inside [ParadiseVpnService]).
 *   - Call [stop] (and read [sessionRxBytes]/[sessionTxBytes]) when the session ends.
 *   - [traffic] is reset to a blank [TrafficSnapshot] on each [start].
 */
object TrafficStatsCollector {
    private const val POLL_INTERVAL_MS = 1_000L
    private const val MAX_HISTORY = 60

    private val _traffic = MutableStateFlow(TrafficSnapshot())
    val traffic: StateFlow<TrafficSnapshot> = _traffic.asStateFlow()

    private var scope: CoroutineScope? = null
    private var pollJob: Job? = null

    /** Total bytes received during the last completed session (set by [stop]). */
    var sessionRxBytes: Long = 0L
        private set

    /** Total bytes sent during the last completed session (set by [stop]). */
    var sessionTxBytes: Long = 0L
        private set

    /** Starts polling. Resets all counters. */
    fun start() {
        stop()
        _traffic.value = TrafficSnapshot()

        val uid = Process.myUid()
        val baseRx = TrafficStats.getUidRxBytes(uid).takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L
        val baseTx = TrafficStats.getUidTxBytes(uid).takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L

        var prevRx = baseRx
        var prevTx = baseTx
        var sessionRx = 0L
        var sessionTx = 0L
        val history = ArrayDeque<SpeedPoint>(MAX_HISTORY + 1)

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        pollJob = newScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                val curRx = TrafficStats.getUidRxBytes(uid).takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: prevRx
                val curTx = TrafficStats.getUidTxBytes(uid).takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: prevTx

                val deltaRx = (curRx - prevRx).coerceAtLeast(0L)
                val deltaTx = (curTx - prevTx).coerceAtLeast(0L)
                sessionRx += deltaRx
                sessionTx += deltaTx
                prevRx = curRx
                prevTx = curTx

                val point = SpeedPoint(rxBps = deltaRx, txBps = deltaTx)
                if (history.size >= MAX_HISTORY) history.removeFirst()
                history.addLast(point)

                _traffic.value = TrafficSnapshot(
                    rxSessionBytes = sessionRx,
                    txSessionBytes = sessionTx,
                    rxSpeedBps = deltaRx,
                    txSpeedBps = deltaTx,
                    speedHistory = history.toList(),
                )
            }
        }
    }

    /** Stops polling and captures session totals for external use. */
    fun stop() {
        pollJob?.cancel()
        pollJob = null
        scope?.cancel()
        scope = null

        val snapshot = _traffic.value
        sessionRxBytes = snapshot.rxSessionBytes
        sessionTxBytes = snapshot.txSessionBytes
        _traffic.value = TrafficSnapshot()
    }

    /** Formats byte count as human-readable speed (e.g. "1.2 MB/s"). */
    fun formatSpeed(bps: Long): String = when {
        bps >= 1_000_000L -> String.format("%.1f MB/s", bps / 1_000_000.0)
        bps >= 1_000L -> String.format("%.0f KB/s", bps / 1_000.0)
        else -> "$bps B/s"
    }

    /** Formats byte total as human-readable size (e.g. "45.2 MB"). */
    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format("%.0f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }
}
