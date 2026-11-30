package su.paradisevpn.android.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.regex.Pattern

data class AppUpdateInfo(
    val rawTag: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val releaseUrl: String,
    val isNewer: Boolean,
)

object AppUpdateManager {
    private const val GITHUB_OWNER = "paradise-inc-off"
    private const val GITHUB_REPO = "Paradise-VPN-Android"
    private const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    private const val RELEASES_ATOM_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases.atom"
    const val REPO_RELEASES_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"

    suspend fun checkLatestRelease(currentVersionName: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val fromApi = runCatching { fetchFromApi(currentVersionName) }.getOrNull()
        if (fromApi != null) return@withContext fromApi

        val fromAtom = runCatching { fetchFromAtom(currentVersionName) }.getOrNull()
        fromAtom
    }

    private fun fetchFromApi(currentVersionName: String): AppUpdateInfo? {
        val url = URL(RELEASES_API_URL)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github.v3+json")
            setRequestProperty("User-Agent", "ParadiseVPN-Android")
        }
        try {
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.readBoundedUtf8(2 * 1024 * 1024)
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "")
            val title = json.optString("name", tagName)
            val changelog = json.optString("body", "")
            val releaseUrl = trustedReleaseUrl(json.optString("html_url")) ?: REPO_RELEASES_URL
            val normalizedVersion = extractVersionName(tagName.ifBlank { title })

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = trustedReleaseUrl(asset.optString("browser_download_url"), apk = true)
                        if (apkUrl != null) break
                    }
                }
            }

            val isNewer = isVersionNewer(normalizedVersion, currentVersionName)
            return AppUpdateInfo(
                rawTag = tagName,
                versionName = normalizedVersion,
                title = title,
                changelog = changelog,
                apkDownloadUrl = apkUrl ?: releaseUrl,
                releaseUrl = releaseUrl,
                isNewer = isNewer,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromAtom(currentVersionName: String): AppUpdateInfo? {
        val url = URL(RELEASES_ATOM_URL)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "ParadiseVPN-Android")
        }
        try {
            if (conn.responseCode != 200) return null
            val xml = conn.inputStream.readBoundedUtf8(2 * 1024 * 1024)
            
            // Simple robust regex extraction from Atom feed
            val titleMatcher = Pattern.compile("<title>(.*?)</title>").matcher(xml)
            // Skip the first feed title
            if (!titleMatcher.find()) return null
            if (!titleMatcher.find()) return null
            val releaseTitle = titleMatcher.group(1)?.trim().orEmpty()

            val linkMatcher = Pattern.compile("<link rel=\"alternate\" type=\"text/html\" href=\"(.*?)\"/>").matcher(xml)
            var releaseUrl = REPO_RELEASES_URL
            if (linkMatcher.find() && linkMatcher.find()) {
                releaseUrl = trustedReleaseUrl(linkMatcher.group(1).orEmpty().trim()) ?: REPO_RELEASES_URL
            }

            val contentMatcher = Pattern.compile("<content type=\"html\">(.*?)</content>", Pattern.DOTALL).matcher(xml)
            var changelog = ""
            if (contentMatcher.find()) {
                changelog = unescapeHtml(contentMatcher.group(1)?.trim().orEmpty())
            }

            val normalizedVersion = extractVersionName(releaseTitle)
            val isNewer = isVersionNewer(normalizedVersion, currentVersionName)

            return AppUpdateInfo(
                rawTag = releaseTitle,
                versionName = normalizedVersion,
                title = releaseTitle,
                changelog = changelog,
                apkDownloadUrl = releaseUrl,
                releaseUrl = releaseUrl,
                isNewer = isNewer,
            )
        } finally {
            conn.disconnect()
        }
    }

    fun extractVersionName(raw: String): String {
        val cleaned = raw.replace("ParadiseVPN-", "", ignoreCase = true)
            .replace("v", "", ignoreCase = true)
            .trim()
        val versionPattern = Pattern.compile("(\\d+\\.\\d+(\\.\\d+)?)")
        val matcher = versionPattern.matcher(cleaned)
        return if (matcher.find()) matcher.group(1) ?: cleaned else cleaned
    }

    fun isVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        if (remoteVersion.isBlank() || currentVersion.isBlank()) return false
        val remoteParts = remoteVersion.split(".").mapNotNull { it.toIntOrNull() }
        val currentParts = currentVersion.split(".").mapNotNull { it.toIntOrNull() }

        val length = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until length) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun unescapeHtml(html: String): String {
        return html
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("<br\\s*/?>"), "\n")
            .replace(Regex("</p>"), "\n\n")
            .replace(Regex("</li>"), "\n")
            .replace(Regex("<li[^>]*>"), "• ")
            .replace(Regex("<[^>]+>"), "")
            .trim()
    }

    private fun trustedReleaseUrl(value: String, apk: Boolean = false): String? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host != "github.com" || uri.userInfo != null ||
            uri.port != -1 || uri.rawQuery != null || uri.rawFragment != null ||
            uri.normalize() != uri
        ) return null
        val path = uri.path ?: return null
        val releasePath = "/$GITHUB_OWNER/$GITHUB_REPO/releases"
        val valid = when {
            path.startsWith("$releasePath/download/") -> path.endsWith(".apk", ignoreCase = true)
            apk -> false
            else -> path == releasePath || path.startsWith("$releasePath/tag/")
        }
        if (path.split('/').any { it == "." || it == ".." } || '\\' in path) return null
        return value.takeIf { valid }
    }

    fun openDownloadUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trustedReleaseUrl(url) ?: REPO_RELEASES_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
