package su.paradisevpn.android.data

import android.content.Context

enum class DnsProfile {
    STANDARD,      // Автоматически
    CLOUDFLARE,    // Cloudflare
    GOOGLE,        // Google
    ADGUARD,       // AdGuard
    XBOX,          // Xbox DNS
    QUAD9,         // Quad9
}

class DnsPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var profile: DnsProfile
        get() = try {
            val saved = prefs.getString(KEY_DNS_PROFILE, DnsProfile.STANDARD.name) ?: DnsProfile.STANDARD.name
            if (saved == "CLOUDFLARE_FAMILY") DnsProfile.CLOUDFLARE
            else DnsProfile.valueOf(saved)
        } catch (e: Exception) {
            DnsProfile.STANDARD
        }
        set(value) {
            prefs.edit().putString(KEY_DNS_PROFILE, value.name).apply()
        }

    companion object {
        private const val PREFS = "paradise_dns"
        private const val KEY_DNS_PROFILE = "dns_profile"
    }
}
