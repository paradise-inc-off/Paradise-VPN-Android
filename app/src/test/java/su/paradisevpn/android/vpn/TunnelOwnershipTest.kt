package su.paradisevpn.android.vpn

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class TunnelOwnershipTest {
    @Test fun replacementWaitsForCancelledOwnerEvenIfAnIntermediateRequestWasCancelled() = runBlocking {
        withTimeout(5_000) {
            val owner = TunnelOwnership()
            val events = mutableListOf<String>()
            val allowRelease = CompletableDeferred<Unit>()
            val a = launch(start = CoroutineStart.UNDISPATCHED) {
                owner.run(release = {
                    allowRelease.await()
                    events += "release A"
                }) {
                    events += "start A"
                    awaitCancellation()
                }
            }
            a.cancel()
            val b = launch(start = CoroutineStart.UNDISPATCHED) {
                owner.run({ events += "release B" }) { events += "start B" }
            }
            b.cancel()
            val c = launch(start = CoroutineStart.UNDISPATCHED) {
                owner.run({ events += "release C" }) { events += "start C" }
            }
            assertEquals(listOf("start A"), events)
            allowRelease.complete(Unit)
            c.join()
            owner.awaitRelease()
            assertEquals(listOf("start A", "release A", "start C", "release C"), events)
        }
    }

    @Test fun failedStartupReleasesOwnershipExactlyOnce() = runBlocking {
        val owner = TunnelOwnership()
        var releases = 0
        val error = runCatching { owner.run({ releases++ }) { error("native startup failed") } }
        assertEquals("native startup failed", error.exceptionOrNull()?.message)
        owner.run({ releases++ }) { assertEquals(1, releases) }
        assertEquals(2, releases)
    }
}
