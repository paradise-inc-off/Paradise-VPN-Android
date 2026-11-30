@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package su.paradisevpn.android.ui.components
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import su.paradisevpn.android.ui.components.ParadiseOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.util.AppUpdateInfo
import su.paradisevpn.android.util.AppUpdateManager

@Composable
fun AppUpdateBottomSheet(
    updateInfo: AppUpdateInfo,
    onDismiss: () -> Unit,
    onIgnoreVersion: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = ParadiseShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(AppIcons.SystemUpdate)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(
                        text = tr("Доступно обновление ${updateInfo.versionName}", "Update ${updateInfo.versionName} available"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Новая версия в репозитории GitHub", "New version available on GitHub"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            if (updateInfo.changelog.isNotBlank()) {
                Text(
                    text = tr("Что нового:", "What's new:"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        Text(
                            text = updateInfo.changelog,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            Button(
                onClick = {
                    AppUpdateManager.openDownloadUrl(context, updateInfo.apkDownloadUrl ?: updateInfo.releaseUrl)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = ParadiseShape,
            ) {
                Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tr("Скачать обновление", "Download update"),
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        AppUpdateManager.openDownloadUrl(context, updateInfo.releaseUrl)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = ParadiseShape,
                ) {
                    Icon(AppIcons.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("На GitHub", "On GitHub"), maxLines = 1)
                }

                if (onIgnoreVersion != null) {
                    OutlinedButton(
                        onClick = {
                            onIgnoreVersion(updateInfo.versionName)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = ParadiseShape,
                    ) {
                        Text(tr("Пропустить", "Skip"), maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
