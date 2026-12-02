package su.paradisevpn.android.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores user-configured domain routing rules.
 *
 * Each entry in [selectedDomains] is a bare domain like "google.com".
 * Matching is suffix-based: a rule for "google.com" covers
 * "google.com", "www.google.com", "mail.google.com", etc.
 *
 * [isWhitelist] = true  → only listed domains go through VPN
 * [isWhitelist] = false → listed domains are EXCLUDED from VPN (split-tunnel)
 */
class DomainRoutingPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_IS_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_IS_ENABLED, value).apply() }

    var isWhitelist: Boolean
        get() = prefs.getBoolean(KEY_IS_WHITELIST, false)
        set(value) { prefs.edit().putBoolean(KEY_IS_WHITELIST, value).apply() }

    var blockAdsAndTrackers: Boolean
        get() = prefs.getBoolean("block_ads_and_trackers", false)
        set(value) { prefs.edit().putBoolean("block_ads_and_trackers", value).apply() }

    /** Raw set of apex/subdomain patterns, e.g. {"google.com", "reddit.com"} */
    var selectedDomains: Set<String>
        get() = prefs.getStringSet(KEY_SELECTED_DOMAINS, emptySet()) ?: emptySet()
        set(value) { prefs.edit().putStringSet(KEY_SELECTED_DOMAINS, value).apply() }

    /**
     * Returns true if [host] should be routed through VPN according to the
     * current whitelist/blacklist rules.
     *
     * Call this from the VPN service DNS / TCP intercept layer.
     * When routing is disabled the method always returns true (full VPN).
     */
    fun shouldRouteVpn(host: String): Boolean {
        if (!isEnabled) return true
        val normalized = host.trimEnd('.').lowercase()
        val matched = selectedDomains.any { pattern ->
            val p = pattern.trimEnd('.').lowercase()
            normalized == p || normalized.endsWith(".$p")
        }
        return if (isWhitelist) matched else !matched
    }

    /** Adds a domain, trimming whitespace and lowercasing. Returns true if it was new. */
    fun addDomain(domain: String): Boolean {
        val cleaned = domain.trim().lowercase().trimEnd('.')
        if (cleaned.isBlank()) return false
        val current = selectedDomains.toMutableSet()
        return if (current.add(cleaned)) { selectedDomains = current; true } else false
    }

    /** Removes a domain. Returns true if it existed. */
    fun removeDomain(domain: String): Boolean {
        val cleaned = domain.trim().lowercase().trimEnd('.')
        val current = selectedDomains.toMutableSet()
        return if (current.remove(cleaned)) { selectedDomains = current; true } else false
    }

    companion object {
        private const val PREFS            = "paradise_domain_routing"
        private const val KEY_IS_ENABLED   = "is_enabled"
        private const val KEY_IS_WHITELIST = "is_whitelist"
        private const val KEY_SELECTED_DOMAINS = "selected_domains"
    }
}
