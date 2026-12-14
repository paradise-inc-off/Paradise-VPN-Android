package su.paradisevpn.android.data

import android.content.Context

class FragmentationPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("paradise_transport", Context.MODE_PRIVATE)

    var options: FragmentationOptions
        get() = FragmentationOptions.restore(prefs.getString("fragmentation", "").orEmpty())
        set(value) { prefs.edit().putString("fragmentation", value.store()).apply() }
}

data class FragmentationOptions(
    val enabled: Boolean = false,
    val packets: String = "tlshello",
    val length: String = "100-200",
    val interval: String = "10-20",
) {
    val isValid: Boolean
        get() = (packets == "tlshello" || packets == "1-3") &&
            isRange(length, 1, 1500) && isRange(interval, 0, 1000)

    fun store(): String = "${if (enabled) 1 else 0};$packets;${length.trim()};${interval.trim()}"

    companion object {
        private val range = Regex("([0-9]{1,4})(?:-([0-9]{1,4}))?")

        fun restore(value: String): FragmentationOptions {
            val fields = value.split(';')
            if (fields.size != 4 || fields[0] !in listOf("0", "1")) return FragmentationOptions()
            return FragmentationOptions(fields[0] == "1", fields[1], fields[2], fields[3])
                .takeIf { it.isValid } ?: FragmentationOptions()
        }

        private fun isRange(value: String, min: Int, max: Int): Boolean {
            val match = range.matchEntire(value.trim()) ?: return false
            val first = match.groupValues[1].toInt()
            val last = match.groupValues[2].toIntOrNull() ?: first
            return first >= min && first <= last && last <= max
        }
    }
}
