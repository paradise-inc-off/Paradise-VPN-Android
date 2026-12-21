package su.paradisevpn.android.vpn

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Serializes native core ownership across starts, including service recreation. */
internal class TunnelOwnership {
    private val mutex = Mutex()

    suspend fun run(release: suspend () -> Unit, start: suspend () -> Unit) {
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            try {
                start()
            } finally {
                withContext(NonCancellable) { release() }
            }
        }
    }

    suspend fun awaitRelease() {
        mutex.withLock { /* The previous owner's cleanup has finished. */ }
    }
}
