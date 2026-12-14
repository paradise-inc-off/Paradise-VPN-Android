package su.paradisevpn.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.data.FragmentationOptions
import su.paradisevpn.android.data.FragmentationPreferences
import su.paradisevpn.android.ui.components.ParadiseSwitch
import su.paradisevpn.android.ui.components.SettingsRow
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.icons.AppIcons

@Composable
internal fun FragmentationSettings() {
    val context = LocalContext.current
    val preferences = remember(context) { FragmentationPreferences(context) }
    var options by remember(preferences) { mutableStateOf(preferences.options) }
    var draft by remember { mutableStateOf<FragmentationOptions?>(null) }
    val title = tr("Фрагментирование", "Fragmentation")

    SettingsRow(
        icon = AppIcons.Speed,
        title = title,
        subtitle = tr("Для TLS и REALITY через TCP. После переподключения.", "For TLS and REALITY over TCP. Reconnect to apply."),
        onClick = { draft = options },
        trailingContent = {
            ParadiseSwitch(
                checked = options.enabled,
                label = title,
                onCheckedChange = { enabled ->
                    options = options.copy(enabled = enabled)
                    preferences.options = options
                },
            )
        },
    )

    draft?.let { value ->
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Пакеты", "Packets"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = value.packets == "tlshello",
                            onClick = { draft = value.copy(packets = "tlshello") },
                            label = { Text("TLS ClientHello") },
                        )
                        FilterChip(
                            selected = value.packets == "1-3",
                            onClick = { draft = value.copy(packets = "1-3") },
                            label = { Text(tr("Первые три", "First three")) },
                        )
                    }
                    OutlinedTextField(
                        value = value.length,
                        onValueChange = { draft = value.copy(length = it) },
                        label = { Text(tr("Длина, байты", "Length, bytes")) },
                        supportingText = { Text(tr("Число или диапазон от 1 до 1500", "Number or range from 1 to 1500")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = value.interval,
                        onValueChange = { draft = value.copy(interval = it) },
                        label = { Text(tr("Интервал, мс", "Interval, ms")) },
                        supportingText = { Text(tr("Число или диапазон от 0 до 1000", "Number or range from 0 to 1000")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = value.isValid,
                    onClick = {
                        options = value.copy(length = value.length.trim(), interval = value.interval.trim())
                        preferences.options = options
                        draft = null
                    },
                ) { Text(tr("Сохранить", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { draft = null }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }
}
