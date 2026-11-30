package su.paradisevpn.android

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import su.paradisevpn.android.data.ParadiseSessionController
import su.paradisevpn.android.data.SubscriptionRefreshScheduler
import su.paradisevpn.android.data.SubscriptionRefreshSettings
import su.paradisevpn.android.data.ThemePreferences
import su.paradisevpn.android.ui.ParadiseVpnApp
import su.paradisevpn.android.ui.theme.ParadiseVpnTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val refreshSettings = SubscriptionRefreshSettings(applicationContext)
        SubscriptionRefreshScheduler.applySettings(applicationContext, refreshSettings.intervalHours)
        su.paradisevpn.android.util.ParadiseNotificationHelper.createChannels(applicationContext)

        setContent {
            val themePreferences = remember { ThemePreferences(applicationContext) }
            var useAndroidAccent by rememberSaveable { mutableStateOf(themePreferences.useAndroidAccent) }
            val session = remember { ParadiseSessionController(applicationContext) }

            LaunchedEffect(session) {
                session.restoreSession()
            }

            ParadiseVpnTheme(useAndroidAccent = useAndroidAccent) {
                val lightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }
                ParadiseVpnApp(
                    session = session,
                    useAndroidAccent = useAndroidAccent,
                    onAndroidAccentChange = {
                        useAndroidAccent = it
                        themePreferences.useAndroidAccent = it
                    },
                )
            }
        }
    }
}
