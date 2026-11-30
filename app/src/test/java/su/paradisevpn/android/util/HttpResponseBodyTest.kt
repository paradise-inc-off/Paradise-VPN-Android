package su.paradisevpn.android.util

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HttpResponseBodyTest {
    @Test
    fun enforcesByteLimitOnUtf8Response() {
        val payload = "аб".toByteArray(Charsets.UTF_8)
        assertEquals("аб", payload.inputStream().readBoundedUtf8(payload.size))
        assertThrows(IOException::class.java) {
            payload.inputStream().readBoundedUtf8(payload.size - 1)
        }
    }
}
