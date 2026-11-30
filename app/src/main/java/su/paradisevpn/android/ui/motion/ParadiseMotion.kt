package su.paradisevpn.android.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

/**
 * Shared motion tokens. Content arrives slower than it leaves, and color/state
 * changes use a separate spring at the call site so every transition is not
 * the same duration.
 */
object ParadiseMotion {
    const val EnterMs = 240
    const val ExitMs = 160

    fun <T> enterSpec(): FiniteAnimationSpec<T> = tween(EnterMs, easing = FastOutSlowInEasing)
    fun <T> exitSpec(): FiniteAnimationSpec<T> = tween(ExitMs, easing = FastOutLinearInEasing)

    fun enterOffset(): FiniteAnimationSpec<IntOffset> = tween(EnterMs, easing = FastOutSlowInEasing)
    fun exitOffset(): FiniteAnimationSpec<IntOffset> = tween(ExitMs, easing = FastOutLinearInEasing)
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
