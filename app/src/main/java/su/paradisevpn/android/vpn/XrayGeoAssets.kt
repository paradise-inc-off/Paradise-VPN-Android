package su.paradisevpn.android.vpn

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * AndroidLibXrayLite points Xray's asset path at a normal filesystem directory.
 * AndroidLibXrayLite packages Loyalsoldier geodata at the assets root. This helper copies it once
 * to files/xray-assets/ before the core parses geoip:/geosite: rules.
 */
object XrayGeoAssets {
    private const val INSTALL_DIR = "xray-assets"
    private const val MIN_FILE_SIZE = 64 * 1024L
    private val requiredFiles = listOf("geoip.dat", "geosite.dat")

    suspend fun ensureInstalled(context: Context): File = withContext(Dispatchers.IO) {
        val targetDir = File(context.filesDir, INSTALL_DIR).apply { mkdirs() }
        requiredFiles.forEach { name ->
            val target = File(targetDir, name)
            if (target.isFile && target.length() > MIN_FILE_SIZE) return@forEach

            val temp = File(targetDir, "$name.tmp")
            temp.delete()
            context.assets.open(name).use { input ->
                temp.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            check(temp.length() > MIN_FILE_SIZE) { "$name is missing or invalid" }
            if (target.exists()) target.delete()
            check(temp.renameTo(target)) { "Could not install $name" }
        }
        targetDir
    }
}
