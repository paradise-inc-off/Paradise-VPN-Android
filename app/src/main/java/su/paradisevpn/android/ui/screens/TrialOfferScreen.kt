package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.data.ParadiseTrialInfo
import su.paradisevpn.android.ui.i18n.tr

@Composable
fun AccountSyncScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 4.dp)
        Spacer(Modifier.height(22.dp))
        Text(
            tr("Синхронизируем Paradise", "Syncing Paradise"),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            tr(
                "Загружаем подписку, устройства и серверы. Обычно это занимает пару секунд.",
                "Loading your subscription, devices and servers. This usually takes a few seconds.",
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun TrialOfferScreen(
    trial: ParadiseTrialInfo,
    loading: Boolean,
    onActivate: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (loading) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "trialScale",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
                shape = ParadiseShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        AppIcons.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(54.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        tr("Пробный период доступен", "Your trial is available"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (trial.requiresPayment) {
                            tr(
                                "Попробуйте Paradise ${trial.durationDays} дн. за ${formatRubles(trial.priceRubles)} ₽",
                                "Try Paradise for ${trial.durationDays} days for ${formatRubles(trial.priceRubles)} ₽",
                            )
                        } else {
                            tr(
                                "${trial.durationDays} дн. доступа перед покупкой",
                                "${trial.durationDays} days of access before you buy",
                            )
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(22.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TrialMetric(
                            modifier = Modifier.weight(1f),
                            icon = AppIcons.Speed,
                            title = if (trial.trafficLimitGb <= 0.0) tr("Безлимит", "Unlimited") else "${trial.trafficLimitGb.toInt()} GB",
                            subtitle = tr("Трафик", "Traffic"),
                        )
                        TrialMetric(
                            modifier = Modifier.weight(1f),
                            icon = AppIcons.Devices,
                            title = trial.deviceLimit.coerceAtLeast(1).toString(),
                            subtitle = tr("Устройств", "Devices"),
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = onActivate,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                    ) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("  " + tr("Активируем…", "Activating…"))
                        } else {
                            Text(
                                if (trial.requiresPayment) tr("Активировать за ${formatRubles(trial.priceRubles)} ₽", "Activate for ${formatRubles(trial.priceRubles)} ₽")
                                else tr("Активировать бесплатно", "Activate for free"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onLater,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = ParadiseShape,
            ) {
                Text(tr("Не сейчас", "Not now"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TrialMetric(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Card(
        modifier = modifier,
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatRubles(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.2f", value)
