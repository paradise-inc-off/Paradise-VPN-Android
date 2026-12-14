@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package su.paradisevpn.android.ui.screens
import su.paradisevpn.android.ui.icons.AppIcons

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.widget.Toast
import su.paradisevpn.android.BuildConfig
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import su.paradisevpn.android.ui.components.ParadiseOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.R
import su.paradisevpn.android.data.ParadiseTicketMessage
import su.paradisevpn.android.data.SessionRecord
import su.paradisevpn.android.data.ParadiseUiState
import su.paradisevpn.android.ui.components.SettingsGroup
import su.paradisevpn.android.ui.components.SettingsRow
import su.paradisevpn.android.ui.components.ExpandableSettingsRow
import su.paradisevpn.android.ui.components.ParadiseSwitch
import su.paradisevpn.android.ui.components.IconTile
import su.paradisevpn.android.ui.components.ParadiseBottomSpacer
import su.paradisevpn.android.ui.components.ParadiseBrand
import su.paradisevpn.android.ui.components.ParadiseDecisionDialog
import su.paradisevpn.android.ui.components.paradiseAction
import su.paradisevpn.android.ui.components.paradiseToggle
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.util.localized
import su.paradisevpn.android.vpn.ParadiseVpnTileService
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

private enum class MoreSection { Trial, Referral, Gift, Support, Info, Language, Config, Tile, Stats }

@Composable
fun MoreScreen(
    state: ParadiseUiState,
    useAndroidAccent: Boolean,
    onAndroidAccentChange: (Boolean) -> Unit,
    onActivateGift: (String) -> Unit,
    onCreateTicket: (String, String) -> Unit,
    onOpenTicket: (Long) -> Unit,
    onCloseTicket: () -> Unit,
    onReplyTicket: (Long, String) -> Unit,
    onShowSnackbar: (String) -> Unit = {},
    onRequestPasswordReset: (String) -> Unit = {},
    onClearPasswordReset: () -> Unit = {},
    onRefreshOnLaunchChange: (Boolean) -> Unit,
    onRefreshIntervalChange: (Long) -> Unit,
    onRefreshNow: () -> Unit,
    onActivateTrial: () -> Unit,
    onLogout: () -> Unit,
    onOpenAppRouting: () -> Unit,
    onOpenDomainRouting: () -> Unit,
    onOpenGifts: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf<MoreSection?>(null) }
    var giftCode by remember { mutableStateOf("") }
    var ticketTitle by remember { mutableStateOf("") }
    var ticketMessage by remember { mutableStateOf("") }
        var showChangePassword by rememberSaveable { mutableStateOf(false) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var openedTicketId by rememberSaveable { mutableStateOf<Long?>(null) }
    var replyText by rememberSaveable(openedTicketId) { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val routingPrefs = remember(context) { su.paradisevpn.android.data.AppRoutingPreferences(context) }
    var showKillSwitchHelp by rememberSaveable { mutableStateOf(false) }

    if (showKillSwitchHelp) {
        AlertDialog(
            onDismissRequest = { showKillSwitchHelp = false },
            title = { Text(tr("Блокировка без VPN", "Block without VPN")) },
            text = { Text(tr(
                "В настройках Android выберите Paradise VPN. Включите «Постоянная VPN» и «Блокировать соединения без VPN». Приложения, исключённые из VPN, тоже потеряют доступ к интернету.",
                "In Android settings, select Paradise VPN. Enable Always-on VPN and Block connections without VPN. Apps excluded from the VPN will also lose internet access.",
            )) },
            confirmButton = {
                TextButton(onClick = {
                    showKillSwitchHelp = false
                    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_VPN_SETTINGS)) }
                        .onFailure { onShowSnackbar(localized(context, "Не удалось открыть настройки VPN", "Could not open VPN settings")) }
                }) { Text(tr("Открыть настройки", "Open settings")) }
            },
            dismissButton = { TextButton(onClick = { showKillSwitchHelp = false }) { Text(tr("Закрыть", "Close")) } },
        )
    }
    
    val user = state.user
    val referral = state.referralInfo
    val gifts = state.giftConfig
    val tickets = state.tickets
    // Resolved once per recomposition; pure helper formatRubles receives this.
    val numberLocaleTag = LocalConfiguration.current.locales[0]?.language ?: "ru"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
    ) {
        ParadiseBrand(markSize = 26.dp)
        Spacer(Modifier.height(22.dp))
        Text(tr("Ещё", "More"), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(tr("Настройки и возможности", "Settings and features"), color = MaterialTheme.colorScheme.onSurfaceVariant)

        state.error?.takeIf { it.isNotBlank() }?.let { error ->
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = ParadiseShape,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.ErrorOutline, contentDescription = null)
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(AppIcons.Person)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                ) {
                    Text(
                        user?.displayName ?: "Paradise",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        user?.email ?: user?.username?.let { "@$it" } ?: tr("Аккаунт подключён", "Account connected"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (user != null) {
                        Text(
                            tr("Вход: ${user.authType}", "Sign-in: ${user.authType}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsGroup(tr("Профиль и Бонусы", "Profile & Bonuses")) {
        SettingsRow(
            icon = AppIcons.Lock,
            title = tr("Сменить пароль", "Change password"),
            subtitle = tr("Сбросить пароль через письмо", "Reset password via email"),
            onClick = { showChangePassword = true },
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )

        if (state.subscription == null && state.trialInfo?.isAvailable == true) {
            val trial = state.trialInfo
            ExpandableSettingsRow(
                icon = AppIcons.RocketLaunch,
                title = tr("Пробный период", "Trial"),
                subtitle = if (trial.requiresPayment) {
                    tr("${trial.durationDays} дн. • ${formatRubles(trial.priceRubles, numberLocaleTag)} ₽", "${trial.durationDays} days • ${formatRubles(trial.priceRubles, numberLocaleTag)} ₽")
                } else {
                    tr("${trial.durationDays} дн. бесплатно • доступен сейчас", "${trial.durationDays} days free • available now")
                },
                expanded = expanded == MoreSection.Trial,
                onClick = { expanded = MoreSection.Trial.takeUnless { expanded == it } },
            ) {
                MutedText(
                    tr(
                        "Пробный период ещё не использован. Активируйте его прямо здесь — подписка и серверы появятся автоматически.",
                        "Your trial has not been used yet. Activate it here and your subscription and servers will appear automatically.",
                    ),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onActivateTrial,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.trialLoading,
                ) {
                    if (state.trialLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("  " + tr("Активируем…", "Activating…"))
                    } else {
                        Text(if (trial.requiresPayment) tr("Активировать триал", "Activate trial") else tr("Попробовать бесплатно", "Try for free"))
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }

        ExpandableSettingsRow(
            icon = AppIcons.SupervisorAccount,
            title = tr("Реферальная программа", "Referral program"),
            subtitle = referral?.let { tr("${formatPercent(it.commissionPercent)} комиссии • ${it.totalReferrals} рефералов", "${formatPercent(it.commissionPercent)} commission • ${it.totalReferrals} referrals") }
                ?: tr("Данные загружаются с сервера", "Loading data from Cabinet"),
            expanded = expanded == MoreSection.Referral,
            onClick = { expanded = MoreSection.Referral.takeUnless { expanded == it } },
        ) {
            if (referral == null) {
                MutedText(tr("Реферальная программа недоступна или отключена на сервере.", "The referral program is unavailable or disabled in Cabinet."))
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniMetric(tr("Всего", "Total"), referral.totalReferrals.toString(), Modifier.weight(1f))
                    MiniMetric(tr("Активных", "Active"), referral.activeReferrals.toString(), Modifier.weight(1f))
                    MiniMetric(tr("Комиссия", "Commission"), formatPercent(referral.commissionPercent), Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                MiniMetric(tr("Заработано", "Earned"), formatRubles(referral.totalEarningsRubles, numberLocaleTag), Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { clipboard.setText(AnnotatedString(referral.referralLink)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(AppIcons.ContentCopy, contentDescription = null)
                    Text("  " + tr("Копировать реферальную ссылку", "Copy referral link"))
                }
            }
        }

        SettingsRow(
            icon = AppIcons.CardGiftcard,
            title = tr("Подарки", "Gifts"),
            subtitle = when {
                gifts == null -> tr("Подарить подписку или активировать код", "Send a gift subscription or activate code")
                gifts.activeDiscountPercent != null -> tr("Скидка ${formatPercent(gifts.activeDiscountPercent)} • Подарить подписку", "${formatPercent(gifts.activeDiscountPercent)} discount • Send a gift")
                else -> tr("Подарить подписку или активировать код", "Send a gift subscription or activate code")
            },
            onClick = onOpenGifts,
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )

        }

        SettingsGroup(tr("Соединение и Сеть", "Connection & Network")) {

        Spacer(Modifier.height(2.dp))
        SettingsRow(
            icon = AppIcons.Shield,
            title = tr("Kill Switch", "Kill Switch"),
            subtitle = tr("Настроить блокировку в Android", "Configure blocking in Android"),
            onClick = { showKillSwitchHelp = true },
            trailingContent = {
                Icon(AppIcons.KeyboardArrowRight, contentDescription = null)
            },
        )
        Spacer(Modifier.height(10.dp))
        SettingsRow(
            icon = AppIcons.Devices,
            title = tr("Приложения через VPN", "Apps using VPN"),
            subtitle = if (!routingPrefs.isEnabled) {
                tr("Все приложения", "All apps")
            } else {
                tr(if (routingPrefs.isWhitelist) "Только ${routingPrefs.selectedApps.size} приложения через VPN" else "${routingPrefs.selectedApps.size} исключено из VPN", if (routingPrefs.isWhitelist) "${routingPrefs.selectedApps.size} apps through VPN" else "${routingPrefs.selectedApps.size} apps excluded")
            },
            onClick = onOpenAppRouting,
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )
        Spacer(Modifier.height(10.dp))
        val domainRoutingPrefs = remember(context) { su.paradisevpn.android.data.DomainRoutingPreferences(context) }
        SettingsRow(
            icon = AppIcons.Public,
            title = tr("Сайты через VPN", "Websites via VPN"),
            subtitle = if (!domainRoutingPrefs.isEnabled) {
                tr("Все сайты", "All websites")
            } else {
                val cnt = domainRoutingPrefs.selectedDomains.size
                tr(
                    if (domainRoutingPrefs.isWhitelist) "Только $cnt доменов через VPN" else "$cnt доменов исключено из VPN",
                    if (domainRoutingPrefs.isWhitelist) "$cnt domains through VPN" else "$cnt domains excluded",
                )
            },
            onClick = onOpenDomainRouting,
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )
        Spacer(Modifier.height(10.dp))
        var blockAdsAndTrackers by remember { mutableStateOf(domainRoutingPrefs.blockAdsAndTrackers) }
        SettingsRow(
            icon = AppIcons.VisibilityOff,
            title = tr("Блокировать рекламу и трекеры", "Block ads and trackers"),
            subtitle = tr("Применится при следующем подключении", "Applies on the next connection"),
            checked = blockAdsAndTrackers,
            onClick = {
                val next = !blockAdsAndTrackers
                blockAdsAndTrackers = next
                domainRoutingPrefs.blockAdsAndTrackers = next
            },
            trailingContent = {
                ParadiseSwitch(checked = blockAdsAndTrackers, onCheckedChange = null)
            },
        )
        Spacer(Modifier.height(10.dp))
        FragmentationSettings()
        Spacer(Modifier.height(10.dp))
        }

        val statsStore = remember(context) { su.paradisevpn.android.data.VpnStatsStore(context) }
        val isRuLocale = su.paradisevpn.android.ui.i18n.isRussian()

        SettingsGroup(tr("Статистика", "Statistics")) {
            ExpandableSettingsRow(
                icon = AppIcons.Speed,
                title = tr("Статистика VPN", "VPN Statistics"),
                subtitle = tr(
                    "Всего в сети: ${su.paradisevpn.android.data.VpnStatsStore.formatDuration(statsStore.totalConnectedMillis, isRuLocale)}",
                    "Total protected: ${su.paradisevpn.android.data.VpnStatsStore.formatDuration(statsStore.totalConnectedMillis, isRuLocale)}"
                ),
                expanded = expanded == MoreSection.Stats,
                onClick = { expanded = MoreSection.Stats.takeUnless { expanded == it } },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniMetric(
                        tr("Всего в сети", "Total Time"),
                        su.paradisevpn.android.data.VpnStatsStore.formatDuration(statsStore.totalConnectedMillis, isRuLocale),
                        Modifier.weight(1f)
                    )
                    MiniMetric(
                        tr("Подключений", "Sessions"),
                        statsStore.totalSessionsCount.toString(),
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                MiniMetric(
                    tr("Передано", "Uploaded"),
                    su.paradisevpn.android.vpn.TrafficStatsCollector.formatBytes(statsStore.totalUploadBytes),
                    Modifier.weight(1f),
                )
                MiniMetric(
                    tr("Получено", "Downloaded"),
                    su.paradisevpn.android.vpn.TrafficStatsCollector.formatBytes(statsStore.totalDownloadBytes),
                    Modifier.weight(1f),
                )
                Spacer(Modifier.height(8.dp))
                MiniMetric(
                    tr("Последняя сессия", "Last Session"),
                    if (statsStore.lastSessionDurationMillis > 0L) {
                        su.paradisevpn.android.data.VpnStatsStore.formatDuration(statsStore.lastSessionDurationMillis, isRuLocale)
                    } else tr("Нет завершённых сессий", "No completed sessions"),
                    Modifier.fillMaxWidth()
                )

                // п.4: История сессий
                val sessionHistory = remember(statsStore) { statsStore.loadSessionHistory() }
                if (sessionHistory.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = tr("История сессий", "Session History"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sessionHistory.take(15).forEach { record ->
                            SessionHistoryItem(record = record, isRu = isRuLocale)
                        }
                    }
                }
            }
        }

        SettingsGroup(tr("Приложение", "App")) {
        ExpandableSettingsRow(
            icon = AppIcons.Bolt,
            title = tr("VPN в быстрых настройках", "VPN in Quick Settings"),
            subtitle = tr("Подключайте последнюю выбранную локацию прямо из шторки", "Connect to the last selected location directly from Quick Settings"),
            expanded = expanded == MoreSection.Tile,
            onClick = { expanded = MoreSection.Tile.takeUnless { expanded == it } },
        ) {
            Text(
                tr("Добавьте плитку Paradise VPN в быстрые настройки, чтобы подключаться одним нажатием.", "Add the Paradise VPN tile to Quick Settings for one-tap connections."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { requestParadiseTile(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  " + tr("Добавить переключатель", "Add toggle"))
            }
        }

        Spacer(Modifier.height(10.dp))
        ExpandableSettingsRow(
            icon = AppIcons.Language,
            title = tr("Язык", "Language"),
            subtitle = tr("Язык интерфейса и уведомлений", "Interface and notification language"),
            expanded = expanded == MoreSection.Language,
            onClick = { expanded = MoreSection.Language.takeUnless { expanded == it } },
        ) {
            val currentConfiguration = LocalConfiguration.current
            val currentLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.language
                ?: currentConfiguration.locales[0]?.language
                ?: "ru"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentLanguage == "ru") {
                    Button(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ru")) }, modifier = Modifier.weight(1f).semantics { selected = true }) { Text("Русский") }
                    OutlinedButton(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en")) }, modifier = Modifier.weight(1f).semantics { selected = false }) { Text("English") }
                } else {
                    OutlinedButton(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ru")) }, modifier = Modifier.weight(1f).semantics { selected = false }) { Text("Русский") }
                    Button(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en")) }, modifier = Modifier.weight(1f).semantics { selected = true }) { Text("English") }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        ExpandableSettingsRow(
            icon = AppIcons.Sync,
            title = tr("Конфигурация подписки", "Subscription configuration"),
            subtitle = tr("Обновляет список локаций", "Updates your location list"),
            expanded = expanded == MoreSection.Config,
            onClick = { expanded = MoreSection.Config.takeUnless { expanded == it } },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .paradiseToggle(
                        label = tr("Обновлять при запуске", "Refresh on app launch"),
                        checked = state.refreshOnLaunch,
                        onCheckedChange = onRefreshOnLaunchChange,
                        semanticRole = Role.Switch,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Обновлять при запуске", "Refresh on app launch"), fontWeight = FontWeight.SemiBold)
                    Text(tr("Проверять новые локации при открытии приложения", "Check for new locations when the app opens"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ParadiseSwitch(
                    checked = state.refreshOnLaunch,
                    onCheckedChange = null,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("Фоновое обновление", "Background refresh"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf(0L, 6L, 12L, 24L).forEach { hours ->
                    val label = when (hours) {
                        0L -> tr("Выкл", "Off")
                        else -> tr("${hours} ч", "${hours}h")
                    }
                    val buttonModifier = Modifier
                        .width(72.dp)
                        .semantics { selected = state.refreshIntervalHours == hours }
                    if (state.refreshIntervalHours == hours) {
                        FilledTonalButton(
                            onClick = { onRefreshIntervalChange(hours) },
                            modifier = buttonModifier,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(label, maxLines = 1, softWrap = false)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onRefreshIntervalChange(hours) },
                            modifier = buttonModifier,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(label, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val lastRefreshText = if (state.lastSubscriptionRefreshMillis > 0L) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(state.lastSubscriptionRefreshMillis))
            } else tr("ещё не обновлялась", "not refreshed yet")
            Text(tr("Последнее обновление: $lastRefreshText", "Last refresh: $lastRefreshText"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onRefreshNow, modifier = Modifier.fillMaxWidth(), enabled = !state.nodesLoading) {
                if (state.nodesLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("  " + tr("Обновляем…", "Refreshing…"))
                } else {
                    Icon(AppIcons.Sync, contentDescription = null)
                    Text("  " + tr("Обновить сейчас", "Refresh now"))
                }
            }
            state.nodesError?.takeIf { it.isNotBlank() }?.let { error ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(AppIcons.ErrorOutline, contentDescription = null)
                        Text(error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(Modifier.height(10.dp))
            SettingsRow(
                icon = AppIcons.ColorLens,
                title = tr("Акцент Android", "Android accent color"),
                subtitle = tr("Использовать системный акцентный цвет", "Use the system accent color"),
                checked = useAndroidAccent,
                onClick = { onAndroidAccentChange(!useAndroidAccent) },
                trailingContent = {
                    ParadiseSwitch(checked = useAndroidAccent, onCheckedChange = null)
                },
            )
        }

        val updatePrefs = remember(context) { su.paradisevpn.android.data.AppUpdatePreferences(context) }
        var autoCheckUpdates by remember { mutableStateOf(updatePrefs.autoCheckUpdates) }

        Spacer(Modifier.height(10.dp))
        SettingsRow(
            icon = AppIcons.SystemUpdate,
            title = tr("Проверка обновлений", "Check for updates"),
            subtitle = if (autoCheckUpdates) tr("Автоматически при запуске", "Automatically on launch") else tr("Отключено", "Disabled"),
            checked = autoCheckUpdates,
            onClick = {
                val next = !autoCheckUpdates
                autoCheckUpdates = next
                updatePrefs.autoCheckUpdates = next
            },
            trailingContent = {
                ParadiseSwitch(
                    checked = autoCheckUpdates,
                    onCheckedChange = null,
                )
            }
        )

        
        }

        SettingsGroup(tr("Помощь и Инфо", "Help & Info")) {
ExpandableSettingsRow(
            icon = AppIcons.SupportAgent,
            title = tr("Поддержка", "Support"),
            subtitle = tickets?.let { tr("${it.total} обращений", "${it.total} tickets") } ?: tr("Тикеты и помощь Paradise", "Paradise tickets and help"),
            expanded = expanded == MoreSection.Support,
            onClick = { expanded = MoreSection.Support.takeUnless { expanded == it } },
        ) {
            tickets?.items?.take(5)?.forEach { ticket ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(ParadiseShape)
                        .paradiseAction(
                            label = tr("Открыть обращение: ${ticket.title}", "Open ticket: ${ticket.title}"),
                            action = {
                                openedTicketId = ticket.id
                                onOpenTicket(ticket.id)
                            },
                        ),
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(ticket.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                tr("${ticketStatusLabel(ticket.status)} • ${ticket.messagesCount} сообщ.", "${ticketStatusLabel(ticket.status)} • ${ticket.messagesCount} messages"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(AppIcons.KeyboardArrowRight, contentDescription = tr("Открыть тикет", "Open ticket"))
                    }
                }
            }
            OutlinedTextField(
                value = ticketTitle,
                onValueChange = { ticketTitle = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Тема", "Subject")) },
                singleLine = true,
                shape = ParadiseShape,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = ticketMessage,
                onValueChange = { ticketMessage = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Сообщение", "Message")) },
                minLines = 3,
                shape = ParadiseShape,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    onCreateTicket(ticketTitle, ticketMessage)
                    ticketTitle = ""
                    ticketMessage = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = ParadiseShape,
                enabled = ticketTitle.isNotBlank() && ticketMessage.isNotBlank(),
            ) {
                Icon(AppIcons.Send, contentDescription = null)
                Text("  " + tr("Создать тикет", "Create ticket"))
            }
        }

        ExpandableSettingsRow(
            icon = AppIcons.Info,
            title = tr("Информация", "Information"),
            subtitle = "Paradise VPN",
            expanded = expanded == MoreSection.Info,
            onClick = { expanded = MoreSection.Info.takeUnless { expanded == it } },
        ) {
                    SettingsRow(
            icon = AppIcons.Security,
            title = tr("Политика конфиденциальности", "Privacy Policy"),
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://paradisevpn.su/privacy"))) },
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )
        SettingsRow(
            icon = AppIcons.Description,
            title = tr("Условия использования", "Terms of Use"),
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://paradisevpn.su/terms"))) },
            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        )
            Spacer(Modifier.height(12.dp))
            MutedText(tr("Нативный клиент Paradise VPN. Аккаунт, подписка, баланс и сервисные разделы синхронизируются с Paradise API.", "Native Paradise VPN client. Account, subscription, balance and service sections sync with the Paradise API."))
            Spacer(Modifier.height(12.dp))
            TelegramInfoCard(
                icon = AppIcons.Info,
                title = tr("Новости и розыгрыши", "News and giveaways"),
                subtitle = tr("@para_dise_vpn • обновления Paradise и розыгрыши", "@para_dise_vpn • Paradise updates and giveaways"),
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/para_dise_vpn"))) },
            )
            Spacer(Modifier.height(8.dp))
            TelegramInfoCard(
                icon = AppIcons.Send,
                title = "Paradise VPN Bot",
                subtitle = tr("@paradise_vpn_bot • подписка, оплата и помощь", "@paradise_vpn_bot • subscription, payments and help"),
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/paradise_vpn_bot"))) },
            )
            Spacer(Modifier.height(10.dp))
            MutedText(tr("Версия приложения: ${BuildConfig.VERSION_NAME}", "App version: ${BuildConfig.VERSION_NAME}"))
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onCheckUpdates,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.SystemUpdate, contentDescription = null)
                Text("  " + tr("Проверить обновления", "Check for updates"))
            }
        }

        
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { confirmLogout = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = ParadiseShape,
        ) {
            Icon(AppIcons.Logout, contentDescription = null)
            Text("  " + tr("Выйти из аккаунта", "Sign out"), fontWeight = FontWeight.SemiBold)
        }
        ParadiseBottomSpacer()
    }

    if (confirmLogout) {
        ParadiseDecisionDialog(
            onDismissRequest = { confirmLogout = false },
            title = tr("Выйти из аккаунта?", "Sign out?"),
            confirmLabel = tr("Выйти", "Sign out"),
            destructive = true,
            icon = AppIcons.Logout,
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
        ) {
            Text(tr(
                "Сессия на этом устройстве будет завершена.",
                "This device will be signed out.",
            ))
        }
    }

    if (showChangePassword) {
        ModalBottomSheet(
            onDismissRequest = {
                showChangePassword = false
                onClearPasswordReset()
            },
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                if (state.forgotPasswordSent) {
                    Surface(
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            AppIcons.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.padding(20.dp).size(48.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        tr("Письмо отправлено", "Email sent"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr(
                            "Откройте письмо и перейдите по ссылке для смены пароля.",
                            "Open the email and follow the link to change your password.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        tr(
                            "После смены пароля нужно будет войти заново.",
                            "You will need to sign in again after changing your password.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            showChangePassword = false
                            onClearPasswordReset()
                            onLogout()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                    ) {
                        Text(tr("Выйти и войти заново", "Sign out and sign in again"), fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        tr("Сменить пароль", "Change password"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr(
                            "Мы отправим письмо на ${state.user?.email ?: "ваш email"} со ссылкой для смены пароля.",
                            "We will send an email to ${state.user?.email ?: "your email"} with a link to change your password.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val userEmail = state.user?.email
                            if (userEmail.isNullOrBlank()) {
                                onShowSnackbar(tr("У аккаунта нет email для сброса пароля", "This account has no email for password reset"))
                            } else {
                                onRequestPasswordReset(userEmail)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                        enabled = !state.forgotPasswordLoading,
                    ) {
                        if (state.forgotPasswordLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                tr("Отправить ссылку", "Send reset link"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (openedTicketId != null) {
        ModalBottomSheet(
            onDismissRequest = {
                openedTicketId = null
                onCloseTicket()
            },
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            val detail = state.ticketDetail
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            AppIcons.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(detail?.title ?: tr("Обращение", "Ticket"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            detail?.let { ticketStatusLabel(it.status) } ?: tr("Загружаем переписку…", "Loading conversation…"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (state.ticketLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (detail == null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            tr("Не удалось открыть переписку. Закройте окно и попробуйте снова.", "Could not open the conversation. Close the sheet and try again."),
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (detail.messages.isEmpty()) {
                            MutedText(tr("В этом обращении пока нет сообщений.", "There are no messages in this ticket yet."))
                        } else {
                            detail.messages.forEach { TicketMessageBubble(it) }
                        }
                    }

                    val canReply = !detail.isReplyBlocked && detail.status.lowercase(Locale.ROOT) !in setOf("closed", "resolved")
                    Spacer(Modifier.height(14.dp))
                    if (canReply) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Ответить", "Reply")) },
                            minLines = 2,
                            maxLines = 5,
                            shape = ParadiseShape,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                onReplyTicket(detail.id, replyText)
                                replyText = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = ParadiseShape,
                            enabled = replyText.isNotBlank(),
                        ) {
                            Icon(AppIcons.Send, contentDescription = null)
                            Text("  " + tr("Отправить", "Send"))
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ParadiseShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                tr("Тикет закрыт. История переписки доступна для просмотра.", "This ticket is closed. The conversation history is still available."),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TicketMessageBubble(message: ParadiseTicketMessage) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (message.isFromAdmin) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.84f),
            shape = if (message.isFromAdmin) {
                ParadiseShape
            } else {
                ParadiseShape
            },
            color = if (message.isFromAdmin) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                Text(
                    if (message.isFromAdmin) tr("Поддержка Paradise", "Paradise Support") else tr("Вы", "You"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(3.dp))
                Text(message.messageText.ifBlank { tr("Сообщение", "Message") })
            }
        }
    }
}

@Composable
private fun TelegramInfoCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ParadiseShape)
            .paradiseAction(
                label = tr("Открыть $title", "Open $title"),
                action = onClick,
            ),
        shape = ParadiseShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(AppIcons.KeyboardArrowRight, contentDescription = null)
        }
    }
}

private fun requestParadiseTile(context: android.content.Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(
            context,
            localized(context, "Откройте шторку → Изменить и перетащите плитку Paradise VPN", "Open Quick Settings → Edit and drag the Paradise VPN tile"),
            Toast.LENGTH_LONG,
        ).show()
        return
    }
    val manager = context.getSystemService(StatusBarManager::class.java)
    if (manager == null) {
        Toast.makeText(context, localized(context, "Системная панель быстрых настроек недоступна", "Quick Settings panel is unavailable"), Toast.LENGTH_SHORT).show()
        return
    }
    val component = ComponentName(context, ParadiseVpnTileService::class.java)
    manager.requestAddTileService(
        component,
        "Paradise VPN",
        AndroidIcon.createWithResource(context, R.drawable.ic_paradise_tile),
        context.mainExecutor,
    ) { result ->
        val text = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> localized(context, "Paradise VPN добавлен в быстрые настройки", "Paradise VPN was added to Quick Settings")
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> localized(context, "Плитка Paradise VPN уже добавлена", "Paradise VPN tile is already added")
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> localized(context, "Плитка не добавлена", "Tile was not added")
            else -> localized(context, "Не удалось добавить плитку автоматически", "Could not add the tile automatically")
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ExpandableSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "moreArrow",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ParadiseShape)
            .paradiseAction(
                label = title,
                action = onClick,
                statusDescription = if (expanded) tr("Развернуто", "Expanded") else tr("Свернуто", "Collapsed"),
            ),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(icon)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    AppIcons.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                ) {
                    content()
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = ParadiseShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MutedText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ticketStatusLabel(status: String): String = when (status.lowercase(Locale.ROOT)) {
    "open" -> tr("Открыт", "Open")
    "pending" -> tr("Ожидает ответа", "Pending")
    "answered" -> tr("Есть ответ", "Answered")
    "resolved" -> tr("Решён", "Resolved")
    "closed" -> tr("Закрыт", "Closed")
    else -> status.ifBlank { tr("Обращение", "Ticket") }
}

private fun formatPercent(value: Double): String = if (value % 1.0 == 0.0) "${value.toInt()}%" else "${String.format(Locale.US, "%.1f", value)}%"

// Not @Composable: pure formatting that takes a pre-resolved locale tag.
// Avoids reading LocalConfiguration on every recomposition of caller.
private fun formatRubles(value: Double, localeTag: String = "ru"): String {
    val locale = if (localeTag.equals("ru", ignoreCase = true)) Locale("ru", "RU") else Locale.US
    return NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(value) + " ₽"
}

@Composable
private fun SessionHistoryItem(record: SessionRecord, isRu: Boolean) {
    val dateStr = remember(record.startMillis) {
        val fmt = java.text.SimpleDateFormat(
            if (isRu) "d MMM, HH:mm" else "MMM d, HH:mm",
            if (isRu) java.util.Locale.forLanguageTag("ru-RU") else java.util.Locale.ENGLISH
        )
        fmt.format(java.util.Date(record.startMillis))
    }
    Surface(
        shape = ParadiseShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.serverName.ifBlank { tr("Автоматически", "Auto") },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = su.paradisevpn.android.data.VpnStatsStore.formatDuration(record.durationMillis, isRu),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (record.uploadBytes > 0L || record.downloadBytes > 0L) {
                    Text(
                        text = "↑${su.paradisevpn.android.vpn.TrafficStatsCollector.formatBytes(record.uploadBytes)} ↓${su.paradisevpn.android.vpn.TrafficStatsCollector.formatBytes(record.downloadBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
