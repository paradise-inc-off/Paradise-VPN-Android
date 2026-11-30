package su.paradisevpn.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.ui.i18n.tr

val ParadiseShape = RoundedCornerShape(2.dp)
val ParadisePageInset = 20.dp
val ParadiseSectionGap = 12.dp
internal val ParadiseAccent = Color(0xFFC2491C)

private val Dark = darkColorScheme()
private val Light = lightColorScheme()

private fun editorialColors(dark: Boolean): ColorScheme {
    val background = if (dark) Color(0xFF050505) else Color(0xFFF4EEE5)
    val card = if (dark) Color(0xFF100F0E) else Color(0xFFECE6DC)
    val ink = if (dark) Color(0xFFD5CCC1) else Color(0xFF27211D)
    val muted = if (dark) Color(0xFFACA59C) else Color(0xFF5D554D)
    val line = if (dark) Color(0xFF49433D) else Color(0xFFA79C8D)
    val soft = if (dark) Color(0xFF211F1D) else Color(0xFFE3DBCE)
    val popover = if (dark) Color(0xFF151311) else Color(0xFFFAF5ED)
    val accentInk = if (dark) Color(0xFFDE805D) else Color(0xFFA03916)
    val accentSurface = if (dark) Color(0xFF261D18) else Color(0xFFE9DCD0)
    val status = if (dark) DarkStatus else LightStatus
    return (if (dark) Dark else Light).copy(
        primary = accentInk,
        onPrimary = background,
        primaryContainer = accentSurface,
        onPrimaryContainer = accentInk,
        inversePrimary = ParadiseAccent,
        secondary = muted,
        onSecondary = background,
        secondaryContainer = soft,
        onSecondaryContainer = ink,
        tertiary = status.success,
        onTertiary = background,
        tertiaryContainer = if (dark) Color(0xFF18211A) else Color(0xFFDFE7DB),
        onTertiaryContainer = status.success,
        error = status.error,
        onError = background,
        errorContainer = if (dark) Color(0xFF301D1D) else Color(0xFFF2D9D6),
        onErrorContainer = status.error,
        background = background,
        onBackground = ink,
        surface = background,
        onSurface = ink,
        surfaceVariant = soft,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        inverseSurface = ink,
        inverseOnSurface = background,
        surfaceDim = background,
        surfaceBright = popover,
        surfaceContainerLowest = background,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = popover,
        surfaceContainerHighest = soft,
        outline = line,
        outlineVariant = line,
    )
}

internal data class ParadiseStatusColors(val success: Color, val warning: Color, val error: Color)

// Lighter and darker ink variants of #63866A, #B38242 and #BF6262.
private val DarkStatus = ParadiseStatusColors(Color(0xFF8EAF93), Color(0xFFD5AA70), Color(0xFFDB8C8C))
private val LightStatus = ParadiseStatusColors(Color(0xFF40604A), Color(0xFF77501B), Color(0xFF943E3E))
internal val LocalParadiseStatus = staticCompositionLocalOf { LightStatus }

private val DarkColors = editorialColors(true)
private val LightColors = editorialColors(false)
private val ParadiseShapes = Shapes(
    extraSmall = ParadiseShape,
    small = ParadiseShape,
    medium = ParadiseShape,
    large = ParadiseShape,
    extraLarge = ParadiseShape,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ParadiseVpnTheme(useAndroidAccent: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val editorial = if (dark) DarkColors else LightColors
    val colors = if (useAndroidAccent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        val system = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        editorial.copy(
            primary = system.primary,
            onPrimary = system.onPrimary,
            primaryContainer = system.primaryContainer,
            onPrimaryContainer = system.onPrimaryContainer,
            inversePrimary = system.primary,
        )
    } else {
        editorial
    }
    CompositionLocalProvider(LocalParadiseStatus provides if (dark) DarkStatus else LightStatus) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            shapes = ParadiseShapes,
            typography = if (tr("ru", "en") == "ru") CyrillicTypography else LatinTypography,
            motionScheme = MotionScheme.standard(),
            content = content,
        )
    }
}
