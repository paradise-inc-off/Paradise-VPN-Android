package su.paradisevpn.android.vpn

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TunnelHealthTest {
    @Test fun failedDestinationsNeverYieldConnectedLatency() = runBlocking {
        val targets = mutableSetOf<String>()
        assertNull(probeRoute { targets.add(it); -1L })
        assertEquals(2, targets.size)
    }

    @Test fun blockedFirstTargetDoesNotTriggerRestart() = runBlocking {
        var calls = 0
        assertEquals(42L, probeRoute { if (++calls == 1) -1L else 42L })
        assertEquals(2, calls)
    }

    @Test fun reachableFirstTargetDoesNotContactFallback() = runBlocking {
        var calls = 0
        assertEquals(0L, probeRoute { calls++; 0L })
        assertEquals(1, calls)
    }
}
