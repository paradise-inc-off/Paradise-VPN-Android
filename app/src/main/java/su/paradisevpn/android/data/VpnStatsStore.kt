package su.paradisevpn.android.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent store for VPN usage statistics:
 * - Total time spent connected to VPN
 * - Total number of successful connections
 * - Duration of the last completed session
 * - Cumulative upload/download bytes
 * - Session history (last [MAX_SESSION_HISTORY] entries)
 */
class VpnStatsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var totalConnectedMillis: Long
        get() = prefs.getLong(KEY_TOTAL_CONNECTED_MILLIS, 0L)
        private set(value) = prefs.edit().putLong(KEY_TOTAL_CONNECTED_MILLIS, value).apply()

    var totalSessionsCount: Long
        get() = prefs.getLong(KEY_TOTAL_SESSIONS_COUNT, 0L)
        private set(value) = prefs.edit().putLong(KEY_TOTAL_SESSIONS_COUNT, value).apply()

    var lastSessionDurationMillis: Long
        get() = prefs.getLong(KEY_LAST_SESSION_MILLIS, 0L)
        private set(value) = prefs.edit().putLong(KEY_LAST_SESSION_MILLIS, value).apply()

    var totalUploadBytes: Long
        get() = prefs.getLong(KEY_TOTAL_UPLOAD_BYTES, 0L)
        private set(value) = prefs.edit().putLong(KEY_TOTAL_UPLOAD_BYTES, value).apply()

    var totalDownloadBytes: Long
        get() = prefs.getLong(KEY_TOTAL_DOWNLOAD_BYTES, 0L)
        private set(value) = prefs.edit().putLong(KEY_TOTAL_DOWNLOAD_BYTES, value).apply()

    /**
     * Records a completed VPN session.
     */
    @Synchronized
    fun recordSession(
        durationMillis: Long,
        serverName: String = "",
        uploadBytes: Long = 0L,
        downloadBytes: Long = 0L,
    ) {
        if (durationMillis <= 0L) return
        val currentTotal = totalConnectedMillis
        val currentCount = totalSessionsCount
        val currentUpload = totalUploadBytes
        val currentDownload = totalDownloadBytes

        val record = SessionRecord(
            startMillis = System.currentTimeMillis() - durationMillis,
            durationMillis = durationMillis,
            serverName = serverName,
            uploadBytes = uploadBytes,
            downloadBytes = downloadBytes,
        )

        val existing = loadSessionHistory().toMutableList()
        existing.add(0, record)
        if (existing.size > MAX_SESSION_HISTORY) {
            existing.subList(MAX_SESSION_HISTORY, existing.size).clear()
        }

        prefs.edit()
            .putLong(KEY_TOTAL_CONNECTED_MILLIS, currentTotal + durationMillis)
            .putLong(KEY_TOTAL_SESSIONS_COUNT, currentCount + 1)
            .putLong(KEY_LAST_SESSION_MILLIS, durationMillis)
            .putLong(KEY_TOTAL_UPLOAD_BYTES, currentUpload + uploadBytes)
            .putLong(KEY_TOTAL_DOWNLOAD_BYTES, currentDownload + downloadBytes)
            .putString(KEY_SESSION_HISTORY, encodeHistory(existing))
            .apply()
    }

    /**
     * Returns the stored session history, newest first.
     */
    fun loadSessionHistory(): List<SessionRecord> {
        val json = prefs.getString(KEY_SESSION_HISTORY, null) ?: return emptyList()
        return decodeHistory(json)
    }

    /**
     * Resets all accumulated stats.
     */
    fun resetStats() {
        prefs.edit()
            .remove(KEY_TOTAL_CONNECTED_MILLIS)
            .remove(KEY_TOTAL_SESSIONS_COUNT)
            .remove(KEY_LAST_SESSION_MILLIS)
            .remove(KEY_TOTAL_UPLOAD_BYTES)
            .remove(KEY_TOTAL_DOWNLOAD_BYTES)
            .remove(KEY_SESSION_HISTORY)
            .apply()
    }

    private fun encodeHistory(records: List<SessionRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject()
                    .put("start", r.startMillis)
                    .put("dur", r.durationMillis)
                    .put("srv", r.serverName)
                    .put("up", r.uploadBytes)
                    .put("dn", r.downloadBytes)
            )
        }
        return arr.toString()
    }

    private fun decodeHistory(json: String): List<SessionRecord> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    SessionRecord(
                        startMillis = obj.optLong("start"),
                        durationMillis = obj.optLong("dur"),
                        serverName = obj.optString("srv", ""),
                        uploadBytes = obj.optLong("up"),
                        downloadBytes = obj.optLong("dn"),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val PREFS_NAME = "paradise_vpn_stats"
        private const val KEY_TOTAL_CONNECTED_MILLIS = "total_connected_millis"
        private const val KEY_TOTAL_SESSIONS_COUNT = "total_sessions_count"
        private const val KEY_LAST_SESSION_MILLIS = "last_session_millis"
        private const val KEY_TOTAL_UPLOAD_BYTES = "total_upload_bytes"
        private const val KEY_TOTAL_DOWNLOAD_BYTES = "total_download_bytes"
        private const val KEY_SESSION_HISTORY = "session_history"
        private const val MAX_SESSION_HISTORY = 30

        /**
         * Formats milliseconds into human-readable duration (e.g. "12 ч 40 мин" or "12h 40m").
         */
        fun formatDuration(millis: Long, isRu: Boolean = true): String {
            if (millis <= 0L) return if (isRu) "0 сек" else "0s"
            val totalSeconds = millis / 1000
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60

            return when {
                hours > 0 -> {
                    if (isRu) "${hours} ч ${minutes} мин" else "${hours}h ${minutes}m"
                }
                minutes > 0 -> {
                    if (isRu) "${minutes} мин ${seconds} сек" else "${minutes}m ${seconds}s"
                }
                else -> {
                    if (isRu) "${seconds} сек" else "${seconds}s"
                }
            }
        }

        /**
         * Formats live timer into HH:MM:SS or MM:SS format.
         */
        fun formatLiveTimer(millis: Long): String {
            if (millis <= 0L) return "00:00"
            val totalSeconds = millis / 1000
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60

            return if (hours > 0) {
                String.format("%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
        }
    }
}

/**
 * A single completed VPN session record.
 */
data class SessionRecord(
    val startMillis: Long,
    val durationMillis: Long,
    val serverName: String,
    val uploadBytes: Long,
    val downloadBytes: Long,
)
