package su.paradisevpn.android.util

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

internal fun InputStream.readBoundedUtf8(maxBytes: Int): String = use { stream ->
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = stream.read(buffer)
        if (count == -1) break
        if (count > maxBytes - result.size()) throw IOException("HTTP response exceeds size limit")
        result.write(buffer, 0, count)
    }
    String(result.toByteArray(), Charsets.UTF_8)
}
