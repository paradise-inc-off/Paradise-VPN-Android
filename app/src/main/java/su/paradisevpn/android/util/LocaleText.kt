package su.paradisevpn.android.util

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

fun appLocale(context: Context): Locale {
    val requested = AppCompatDelegate.getApplicationLocales().get(0)
    return requested ?: context.resources.configuration.locales[0] ?: Locale("ru")
}

fun localized(context: Context, ru: String, en: String): String =
    if (appLocale(context).language.equals("ru", ignoreCase = true)) ru else en

/**
 * Reads a values/values-en resource using Paradise's selected app language even from
 * Service/TileService contexts on Android 12 and below.
 */
fun localizedString(context: Context, @StringRes resId: Int, vararg args: Any): String {
    val locale = appLocale(context)
    val config = Configuration(context.resources.configuration).apply {
        setLocales(LocaleList(locale))
    }
    val resources = context.createConfigurationContext(config).resources
    return if (args.isEmpty()) resources.getString(resId) else resources.getString(resId, *args)
}
