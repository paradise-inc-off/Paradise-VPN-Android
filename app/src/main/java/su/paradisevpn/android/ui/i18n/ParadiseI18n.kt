package su.paradisevpn.android.ui.i18n

import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

/**
 * Lightweight Paradise language selector that is safe to call from Compose,
 * coroutines, callbacks, services and other non-@Composable code.
 *
 * setApplicationLocales() recreates the Activity when the user changes language,
 * so Compose is rebuilt with the new locale without making this helper composable.
 */
fun tr(ru: String, en: String): String {
    val requested = AppCompatDelegate.getApplicationLocales().get(0)?.language
    val language = requested ?: Locale.getDefault().language
    return if (language.equals("ru", ignoreCase = true)) ru else en
}

fun isRussian(locale: Locale = Locale.getDefault()): Boolean =
    locale.language.equals("ru", ignoreCase = true)
