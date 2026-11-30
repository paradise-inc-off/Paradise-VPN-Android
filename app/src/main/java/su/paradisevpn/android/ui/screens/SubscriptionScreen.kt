@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.background

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import su.paradisevpn.android.data.DevicesResponse
import su.paradisevpn.android.data.ParadiseBalance
import su.paradisevpn.android.data.ParadiseDevice
import su.paradisevpn.android.data.ParadiseDevicePrice
import su.paradisevpn.android.data.ParadiseDeviceReductionInfo
import su.paradisevpn.android.data.ParadiseRenewalOption
import su.paradisevpn.android.data.ParadisePurchaseOptions
import su.paradisevpn.android.data.RenewalPriceSplit
import su.paradisevpn.android.data.renewalBillingMonths
import su.paradisevpn.android.data.splitRenewalPrice
import su.paradisevpn.android.data.ParadiseSubscription
import su.paradisevpn.android.ui.components.ParadiseBottomSpacer
import su.paradisevpn.android.ui.components.ParadiseDecisionDialog
import su.paradisevpn.android.ui.components.paradiseAction
import su.paradisevpn.android.ui.components.paradiseToggle
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.components.IconTile
import su.paradisevpn.android.ui.components.ParadiseSwitch

@Composable
fun SubscriptionScreen(
    subscription: ParadiseSubscription?,
    devices: DevicesResponse?,
    deviceReductionInfo: ParadiseDeviceReductionInfo?,
    balance: ParadiseBalance?,
    purchaseOptions: ParadisePurchaseOptions?,
    subscriptionPurchaseLoading: Boolean,
    renewalOptions: List<ParadiseRenewalOption>,
    renewalLoading: Boolean,
    devicePurchaseLoading: Boolean = false,
    revokeLoading: Boolean = false,
    locationCount: Int,
    onRefreshRenewalOptions: () -> Unit,
    onRenewSubscription: (Int) -> Unit,
    onOpenBalance: () -> Unit,
    onPurchaseTariff: (Long, Int) -> Unit,
    onAutopayChange: (Boolean) -> Unit,
    onRenameDevice: (ParadiseDevice, String) -> Unit,
    onDeleteDevice: (ParadiseDevice) -> Unit,
    onGetDevicePrice: suspend (Int) -> ParadiseDevicePrice? = { null },
    onPurchaseDevices: (Int) -> Unit = {},
    onReduceDevices: (Int) -> Unit = {},
    onRevokeSubscription: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var renameTarget by remember { mutableStateOf<ParadiseDevice?>(null) }
    var deleteTarget by remember { mutableStateOf<ParadiseDevice?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var renewalSheetOpen by remember { mutableStateOf(false) }
    var purchaseSheetOpen by remember { mutableStateOf(false) }
    var selectedTariffId by remember { mutableStateOf<Long?>(null) }
    var selectedPurchaseDays by remember { mutableStateOf<Int?>(null) }
    var buyDevicesSheetOpen by remember { mutableStateOf(false) }
    var reduceDevicesDialogOpen by remember { mutableStateOf(false) }
    var targetDeviceLimit by remember { mutableStateOf(1) }
    var revokeConfirmDialogOpen by remember { mutableStateOf(false) }
    var selectedRenewalDays by remember { mutableStateOf<Int?>(null) }
    var expandedDevices by remember { mutableStateOf(false) }

    LaunchedEffect(renewalOptions) {
        if (selectedRenewalDays == null || renewalOptions.none { it.periodDays == selectedRenewalDays }) {
            selectedRenewalDays = renewalOptions.firstOrNull()?.periodDays
        }
    }
    LaunchedEffect(purchaseOptions) {
        val tariff = purchaseOptions?.tariffs?.firstOrNull { it.id == selectedTariffId }
            ?: purchaseOptions?.tariffs?.firstOrNull { it.isHighlighted }
            ?: purchaseOptions?.tariffs?.firstOrNull()
        selectedTariffId = tariff?.id
        if (tariff?.periods?.none { it.days == selectedPurchaseDays } != false) {
            selectedPurchaseDays = tariff?.periods?.firstOrNull()?.days
        }
    }
    val copyableSubscriptionUrl = subscription
        ?.takeIf { !it.hideSubscriptionLink }
        ?.subscriptionUrl
        ?.takeIf { it.isNotBlank() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
    ) {
        Text(tr("Подписка", "Subscription"), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

        Spacer(Modifier.height(18.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessLow)),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(
                containerColor = if (subscription?.isActive == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (subscription?.isActive == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
        ) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.WorkspacePremium)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(
                            subscription?.tariffName?.takeIf { it.isNotBlank() } ?: "Paradise",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            if (subscription == null) tr("Нет активного тарифа", "No active plan") else tr("Текущий тариф", "Current plan"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    AnimatedVisibility(
                        visible = subscription?.isActive == true,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Surface(shape = ParadiseShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Text(
                                tr("Активна", "Active"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                if (subscription != null) {
                    Text(tr("Осталось", "Remaining"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        remainingText(subscription.timeLeftDisplay, subscription.daysLeft),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        trafficText(subscription),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f),
                    )
                } else {
                    Text(
                        tr("Выберите тариф и оплатите подписку.", "Choose a plan and purchase a subscription."),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }

                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        if (subscription != null) {
                            renewalSheetOpen = true
                            if (renewalOptions.isEmpty()) onRefreshRenewalOptions()
                        } else {
                            purchaseSheetOpen = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = ParadiseShape,
                ) {
                    Text(if (subscription == null) tr("Выбрать тариф", "Choose a plan") else tr("Продлить подписку", "Renew subscription"), fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        ExpressiveAction(
            icon = AppIcons.Devices,
            title = tr("Мои устройства", "My devices"),
            subtitle = if (subscription == null) tr("Нет данных", "No data") else tr("${devices?.total ?: 0} из ${devices?.deviceLimit ?: subscription.deviceLimit} подключено", "${devices?.total ?: 0} of ${devices?.deviceLimit ?: subscription.deviceLimit} connected"),
            actionIcon = if (subscription != null) AppIcons.Add else null,
            onClick = if (subscription != null) { { buyDevicesSheetOpen = true } } else null,
        )
        val currentLimit = devices?.deviceLimit ?: subscription?.deviceLimit ?: 0
        val minimumLimit = maxOf(
            devices?.total ?: 0,
            deviceReductionInfo?.minimumLimit ?: (currentLimit - 1),
            1,
        )
        if (subscription != null && currentLimit > minimumLimit && deviceReductionInfo?.canReduce != false) {
            ExpressiveAction(
                icon = AppIcons.Remove,
                title = tr("Уменьшить лимит", "Reduce device limit"),
                subtitle = tr("Сейчас $currentLimit устройств", "$currentLimit devices now"),
                actionIcon = AppIcons.KeyboardArrowRight,
                onClick = {
                    targetDeviceLimit = (currentLimit - 1).coerceAtLeast(minimumLimit)
                    reduceDevicesDialogOpen = true
                },
            )
        }
        ExpressiveAction(
            icon = AppIcons.Link,
            title = tr("Ссылка подписки", "Subscription link"),
            subtitle = when {
                subscription == null -> tr("Нет активной подписки", "No active subscription")
                subscription.hideSubscriptionLink -> tr("Скрыта настройками сервера", "Hidden by server settings")
                subscription.subscriptionUrl.isNullOrBlank() -> tr("Пока недоступна", "Not available yet")
                else -> tr("Нажмите, чтобы скопировать", "Tap to copy")
            },
            actionIcon = if (copyableSubscriptionUrl != null) AppIcons.ContentCopy else null,
            onClick = copyableSubscriptionUrl?.let { link ->
                { clipboard.setText(AnnotatedString(link)) }
            },
        )
        ExpressiveAction(
            icon = AppIcons.Speed,
            title = tr("Локации", "Locations"),
            subtitle = when {
                subscription == null -> tr("Нет данных", "No data")
                locationCount > 0 -> tr("$locationCount доступно", "$locationCount available")
                else -> tr("Загружаем из подписки", "Loading from subscription")
            },
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessLow)),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .paradiseToggle(
                        label = tr("Автопродление", "Auto-renewal"),
                        checked = subscription?.autopayEnabled == true,
                        enabled = subscription != null,
                        semanticRole = Role.Switch,
                        onCheckedChange = { onAutopayChange(it) },
                    )
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(AppIcons.Autorenew)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                ) {
                    Text(tr("Автопродление", "Auto-renewal"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (subscription == null) tr("Нужна активная подписка", "An active subscription is required")
                        else tr("За ${subscription.autopayDaysBefore.coerceAtLeast(1)} дн. до окончания", "${subscription.autopayDaysBefore.coerceAtLeast(1)} days before expiration"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ParadiseSwitch(
                    checked = subscription?.autopayEnabled == true,
                    onCheckedChange = null,
                    modifier = Modifier.clearAndSetSemantics { },
                    enabled = subscription != null,
                )
            }
        }

        AnimatedVisibility(
            visible = !devices?.devices.isNullOrEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                ExpandableDevicesAction(
                    title = tr("Подключённые устройства", "Connected devices"),
                    subtitle = tr("Можно переименовать или отключить устройство прямо здесь", "You can rename or disconnect a device here"),
                    expanded = expandedDevices,
                    onClick = { expandedDevices = !expandedDevices }
                ) {
                    devices?.devices.orEmpty().forEachIndexed { index, device ->
                        DeviceCard(
                            device = device,
                            index = index,
                            onRename = {
                                renameTarget = device
                                renameValue = device.localName ?: device.deviceModel
                            },
                            onDelete = { deleteTarget = device }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        if (subscription != null) {
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ParadiseShape)
                    .clickable { revokeConfirmDialogOpen = true },
                shape = ParadiseShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = tr("Перевыпустить подписку", "Reissue subscription"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("Новая ссылка, сброс устройств", "New link, reset connected devices"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconTile(AppIcons.Refresh)
                }
            }
        }

        ParadiseBottomSpacer()
    }

    if (revokeConfirmDialogOpen) {
        ParadiseDecisionDialog(
            onDismissRequest = { if (!revokeLoading) revokeConfirmDialogOpen = false },
            title = tr("Перевыпустить подписку?", "Reissue subscription?"),
            confirmLabel = tr("Перевыпустить", "Reissue"),
            confirmEnabled = !revokeLoading,
            destructive = true,
            icon = AppIcons.Refresh,
            onConfirm = {
                onRevokeSubscription()
                revokeConfirmDialogOpen = false
            },
        ) {
            Text(
                tr(
                    "Будет сгенерирована новая ссылка на подписку, а все текущие подключённые устройства будут отключены. Вам потребуется заново подключить ваши устройства.",
                    "A new subscription link will be generated, and all currently connected devices will be disconnected. You will need to reconnect your devices.",
                )
            )
        }
    }

    if (reduceDevicesDialogOpen) {
        val currentLimit = devices?.deviceLimit ?: subscription?.deviceLimit ?: 1
        val minimumLimit = maxOf(
            devices?.total ?: 0,
            deviceReductionInfo?.minimumLimit ?: (currentLimit - 1),
            1,
        )
        ParadiseDecisionDialog(
            onDismissRequest = { if (!devicePurchaseLoading) reduceDevicesDialogOpen = false },
            title = tr("Уменьшить лимит", "Reduce device limit"),
            confirmLabel = tr("Сохранить", "Save"),
            confirmEnabled = targetDeviceLimit in minimumLimit until currentLimit && !devicePurchaseLoading,
            icon = AppIcons.Devices,
            onConfirm = {
                onReduceDevices(targetDeviceLimit)
                reduceDevicesDialogOpen = false
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Лимит нельзя сделать меньше числа подключённых устройств.", "The limit cannot be lower than the number of connected devices."))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { targetDeviceLimit-- },
                        enabled = targetDeviceLimit > minimumLimit && !devicePurchaseLoading,
                    ) { Icon(AppIcons.Remove, tr("Уменьшить", "Decrease")) }
                    Text("$targetDeviceLimit", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    IconButton(
                        onClick = { targetDeviceLimit++ },
                        enabled = targetDeviceLimit < currentLimit - 1 && !devicePurchaseLoading,
                    ) { Icon(AppIcons.Add, tr("Увеличить", "Increase")) }
                }
            }
        }
    }

    if (renewalSheetOpen) {
        val renewalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!renewalLoading) renewalSheetOpen = false },
            sheetState = renewalSheetState,
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            val selectedOption = renewalOptions.firstOrNull { it.periodDays == selectedRenewalDays }
            val hasEnoughBalance = selectedOption?.let { option -> (balance?.balanceKopeks ?: 0L) >= option.priceKopeks } ?: false

            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.WorkspacePremium)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(tr("Продлить подписку", "Renew subscription"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            tr("Оплата списывается с баланса Paradise", "Payment is deducted from your Paradise balance"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.WorkspacePremium, contentDescription = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(tr("Ваш баланс", "Your balance"), style = MaterialTheme.typography.labelLarge)
                            Text(
                                formatMoney(balance?.balanceKopeks ?: 0L),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                if (renewalLoading && renewalOptions.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text("  " + tr("Загружаем варианты…", "Loading options…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (renewalOptions.isEmpty()) {
                    Text(
                        tr("Варианты продления пока не получены. Попробуйте обновить ещё раз.", "Renewal options are not available yet. Try refreshing again."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = onRefreshRenewalOptions, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Обновить варианты", "Refresh options"))
                    }
                } else {
                    renewalOptions.forEach { option ->
                        RenewalOptionCard(
                            option = option,
                            selected = option.periodDays == selectedRenewalDays,
                            onClick = { if (!renewalLoading) selectedRenewalDays = option.periodDays },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

                selectedOption?.let { option ->
                    val currentDeviceLimit = devices?.deviceLimit?.takeIf { it > 0 }
                        ?: subscription?.deviceLimit?.takeIf { it > 0 }
                        ?: 0
                    val includedDeviceLimit = deviceReductionInfo?.minimumLimit ?: currentDeviceLimit
                    val priceSplit = splitRenewalPrice(
                        periodDays = option.periodDays,
                        totalKopeks = option.priceKopeks,
                        currentDeviceLimit = currentDeviceLimit,
                        includedDeviceLimit = includedDeviceLimit,
                    )
                    if (priceSplit.extraDevices > 0) {
                        Spacer(Modifier.height(8.dp))
                        RenewalPriceBreakdown(
                            periodTitle = periodLabel(option.periodDays),
                            split = priceSplit,
                            totalKopeks = option.priceKopeks,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onRenewSubscription(option.periodDays)
                            renewalSheetOpen = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .height(52.dp),
                        enabled = hasEnoughBalance && !renewalLoading,
                        shape = ParadiseShape,
                    ) {
                        if (renewalLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.4.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Text("  " + tr("Продлеваем…", "Renewing…"), fontWeight = FontWeight.Bold)
                        } else {
                            Text(tr("Продлить за ${formatMoney(option.priceKopeks)}", "Renew for ${formatMoney(option.priceKopeks)}"), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!hasEnoughBalance) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                renewalSheetOpen = false
                                onOpenBalance()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .height(52.dp),
                            shape = ParadiseShape,
                        ) {
                            Text(tr("Пополнить баланс", "Add funds"))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (purchaseSheetOpen) {
        val tariffs = purchaseOptions?.tariffs.orEmpty()
        val selectedTariff = tariffs.firstOrNull { it.id == selectedTariffId }
        val selectedPeriod = selectedTariff?.periods?.firstOrNull { it.days == selectedPurchaseDays }
        val currentBalance = balance?.balanceKopeks ?: purchaseOptions?.balanceKopeks ?: 0L
        val enoughBalance = selectedPeriod != null && currentBalance >= selectedPeriod.priceKopeks

        val purchaseSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!subscriptionPurchaseLoading) purchaseSheetOpen = false },
            sheetState = purchaseSheetState,
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.WorkspacePremium)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(tr("Выберите тариф", "Choose a plan"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(tr("Оплата с баланса Paradise", "Paid from your Paradise balance"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (tariffs.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text("  " + tr("Загружаем тарифы…", "Loading plans…"))
                    }
                } else {
                    tariffs.forEach { tariff ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .paradiseAction(
                                    label = tr("Выбрать тариф ${tariff.name}", "Select ${tariff.name} plan"),
                                    action = {
                                        selectedTariffId = tariff.id
                                        selectedPurchaseDays = tariff.periods.firstOrNull()?.days
                                    },
                                    isSelected = tariff.id == selectedTariffId,
                                    semanticRole = Role.RadioButton,
                                ),
                            shape = ParadiseShape,
                            colors = CardDefaults.cardColors(
                                containerColor = if (tariff.id == selectedTariffId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(tariff.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    listOfNotNull(
                                        tariff.trafficLabel.takeIf { it.isNotBlank() },
                                        tr("${tariff.deviceLimit} устройств", "${tariff.deviceLimit} devices"),
                                        tr("${tariff.serversCount} сервер", "${tariff.serversCount} server"),
                                    ).joinToString(" • "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    selectedTariff?.periods?.forEach { period ->
                        Box(Modifier.padding(bottom = 8.dp)) {
                            RenewalOptionCard(
                                option = ParadiseRenewalOption(
                                    periodDays = period.days,
                                    priceKopeks = period.priceKopeks,
                                    priceRubles = period.priceKopeks / 100.0,
                                    discountPercent = 0.0,
                                    originalPriceKopeks = null,
                                ),
                                selected = period.days == selectedPurchaseDays,
                                onClick = { if (!subscriptionPurchaseLoading) selectedPurchaseDays = period.days },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val tariffId = selectedTariff?.id ?: return@Button
                            val days = selectedPeriod?.days ?: return@Button
                            onPurchaseTariff(tariffId, days)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                        enabled = enoughBalance && !subscriptionPurchaseLoading,
                    ) {
                        if (subscriptionPurchaseLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                selectedPeriod?.let { tr("Купить за ${formatMoney(it.priceKopeks)}", "Buy for ${formatMoney(it.priceKopeks)}") }
                                    ?: tr("Выберите период", "Choose a period"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (!enoughBalance && selectedPeriod != null) {
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = onOpenBalance,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = ParadiseShape,
                        ) { Text(tr("Пополнить баланс", "Top up balance"), fontWeight = FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (buyDevicesSheetOpen) {
        val devicesSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!devicePurchaseLoading) buyDevicesSheetOpen = false },
            sheetState = devicesSheetState,
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            var selectedDevicesCount by remember { mutableStateOf(1) }
            var priceInfo by remember { mutableStateOf<ParadiseDevicePrice?>(null) }
            var priceLoading by remember { mutableStateOf(false) }

            LaunchedEffect(selectedDevicesCount) {
                priceLoading = true
                priceInfo = onGetDevicePrice(selectedDevicesCount)
                priceLoading = false
            }

            val currentBalanceKopeks = balance?.balanceKopeks ?: 0L
            val calculatedPriceKopeks = priceInfo?.priceKopeks?.takeIf { it > 0L }
                ?: priceInfo?.pricePerDeviceKopeks?.takeIf { it > 0L }?.let { it * selectedDevicesCount }
                ?: (priceInfo?.priceRubles?.takeIf { it > 0.0 }?.let { (it * 100).toLong() })
                ?: (priceInfo?.pricePerDeviceRubles?.takeIf { it > 0.0 }?.let { (it * 100 * selectedDevicesCount).toLong() })
                ?: (10000L * selectedDevicesCount)

            val hasEnoughBalance = currentBalanceKopeks >= calculatedPriceKopeks

            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.Devices)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(tr("Докупить устройства", "Add device slots"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            tr("Увеличьте количество доступных устройств в подписке", "Increase the number of device slots in your subscription"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.WorkspacePremium, contentDescription = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(tr("Ваш баланс", "Your balance"), style = MaterialTheme.typography.labelLarge)
                            Text(
                                formatMoney(currentBalanceKopeks),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(tr("Количество слотов", "Number of slots"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                // Stepper Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { if (selectedDevicesCount > 1) selectedDevicesCount-- },
                        enabled = selectedDevicesCount > 1 && !devicePurchaseLoading,
                    ) {
                        Icon(AppIcons.Remove, contentDescription = tr("Уменьшить", "Decrease"))
                    }

                    Text(
                        text = tr("$selectedDevicesCount ${if (selectedDevicesCount == 1) "устройство" else if (selectedDevicesCount in 2..4) "устройства" else "устройств"}", "$selectedDevicesCount ${if (selectedDevicesCount == 1) "device" else "devices"}"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )

                    IconButton(
                        onClick = { if (selectedDevicesCount < 20) selectedDevicesCount++ },
                        enabled = selectedDevicesCount < 20 && !devicePurchaseLoading,
                    ) {
                        Icon(AppIcons.Add, contentDescription = tr("Увеличить", "Increase"))
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quick selector chips (+1, +2, +3, +5)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(1, 2, 3, 5).forEach { count ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(ParadiseShape)
                                .clickable { selectedDevicesCount = count },
                            color = if (selectedDevicesCount == count) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (selectedDevicesCount == count) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+$count", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("Стоимость", "Cost"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (priceLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    formatMoney(calculatedPriceKopeks),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        val perDeviceKopeks = priceInfo?.pricePerDeviceKopeks?.takeIf { it > 0L }
                            ?: (calculatedPriceKopeks / selectedDevicesCount)
                        val days = priceInfo?.daysRemaining ?: subscription?.daysLeft
                        if (days != null && days > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                tr("${formatMoney(perDeviceKopeks)}/устройство ($days дней)", "${formatMoney(perDeviceKopeks)}/device ($days days)"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

            }

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = {
                        onPurchaseDevices(selectedDevicesCount)
                        buyDevicesSheetOpen = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(52.dp),
                    enabled = hasEnoughBalance && !devicePurchaseLoading && !priceLoading,
                    shape = ParadiseShape,
                ) {
                    if (devicePurchaseLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text("  " + tr("Добавляем слоты…", "Adding slots…"), fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            tr("Купить за ${formatMoney(calculatedPriceKopeks)}", "Buy for ${formatMoney(calculatedPriceKopeks)}"),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (!hasEnoughBalance) {
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            buyDevicesSheetOpen = false
                            onOpenBalance()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .height(52.dp),
                        shape = ParadiseShape,
                    ) {
                        Text(tr("Пополнить баланс", "Add funds"))
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    renameTarget?.let { device ->
        ParadiseDecisionDialog(
            onDismissRequest = { renameTarget = null },
            title = tr("Имя устройства", "Device name"),
            confirmLabel = tr("Сохранить", "Save"),
            icon = AppIcons.Devices,
            onConfirm = {
                onRenameDevice(device, renameValue)
                renameTarget = null
            },
        ) {
            OutlinedTextField(
                value = renameValue,
                onValueChange = { renameValue = it.take(48) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(tr("Название", "Name")) },
                shape = ParadiseShape,
            )
        }
    }

    deleteTarget?.let { device ->
        ParadiseDecisionDialog(
            onDismissRequest = { deleteTarget = null },
            title = tr("Отключить устройство?", "Disconnect device?"),
            confirmLabel = tr("Отключить", "Disconnect"),
            destructive = true,
            icon = AppIcons.Devices,
            onConfirm = {
                onDeleteDevice(device)
                deleteTarget = null
            },
        ) {
            Text(
                tr(
                    "${device.localName ?: device.deviceModel.ifBlank { tr("Это устройство", "This device") }} будет удалено из списка подключённых устройств.",
                    "${device.localName ?: device.deviceModel.ifBlank { tr("Это устройство", "This device") }} will be removed from connected devices.",
                ),
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: ParadiseDevice,
    index: Int,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = ParadiseShape

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessLow)),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = ParadiseShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Icon(
                    AppIcons.Devices,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    device.localName ?: device.deviceModel.ifBlank { tr("Устройство", "Device") },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    buildString {
                        append(device.platform.ifBlank { "Android" })
                        if (device.hwid.isNotBlank()) append("  •  ").append(device.hwid.take(8))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onRename) {
                    Icon(AppIcons.Edit, contentDescription = tr("Переименовать", "Rename"))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        AppIcons.DeleteOutline,
                        contentDescription = tr("Отключить", "Disconnect"),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun RenewalOptionCard(
    option: ParadiseRenewalOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isFeatured = option.periodDays in 180..183
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .paradiseAction(
                label = tr("Выбрать период: ${periodLabel(option.periodDays)}", "Select period: ${periodLabel(option.periodDays)}"),
                action = onClick,
                isSelected = selected,
                statusDescription = if (selected) tr("Выбрано", "Selected") else tr("Не выбрано", "Not selected"),
            ),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else if (isFeatured) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (isFeatured) {
                Surface(
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Text(
                        text = tr("ОПТИМАЛЬНЫЙ ВЫБОР", "BEST VALUE"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(periodLabel(option.periodDays), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (option.discountPercent > 0.0) {
                        Text(
                            tr("Скидка ${option.discountPercent.toInt()}%", "${option.discountPercent.toInt()}% off"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatMoney(option.priceKopeks), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    val perMonth = if (renewalBillingMonths(option.periodDays) > 1) {
                        option.priceKopeks / renewalBillingMonths(option.periodDays)
                    } else {
                        null
                    }
                    perMonth?.let { monthPrice ->
                        Text(
                            tr("${formatMoney(monthPrice)}/мес", "${formatMoney(monthPrice)}/mo"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    option.originalPriceKopeks?.takeIf { it > option.priceKopeks }?.let { original ->
                        Text(
                            formatMoney(original),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.LineThrough,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenewalPriceBreakdown(
    periodTitle: String,
    split: RenewalPriceSplit,
    totalKopeks: Long,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RenewalPriceLine(
                label = tr("Тариф: $periodTitle", "Plan: $periodTitle"),
                value = formatMoney(split.tariffKopeks),
            )
            RenewalPriceLine(
                label = tr("Доп. устройства (${split.extraDevices})", "Extra devices (${split.extraDevices})"),
                value = "+${formatMoney(split.deviceKopeks)}",
            )
            RenewalPriceLine(
                label = tr("К оплате", "To pay"),
                value = formatMoney(totalKopeks),
                emphasize = true,
            )
        }
    }
}

@Composable
private fun RenewalPriceLine(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = if (emphasize) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal,
        )
        Text(
            value,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            style = if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun periodLabel(days: Int): String = when (days) {
    7 -> tr("1 неделя", "1 week")
    14 -> tr("2 недели", "2 weeks")
    30, 31 -> tr("1 месяц", "1 month")
    60, 61, 62 -> tr("2 месяца", "2 months")
    90, 91, 92 -> tr("3 месяца", "3 months")
    180, 181, 182, 183 -> tr("6 месяцев", "6 months")
    365, 366 -> tr("12 месяцев", "12 months")
    else -> tr("$days дн.", "$days days")
}

private fun formatMoney(kopeks: Long): String {
    val rubles = kopeks / 100.0
    return if (kopeks % 100L == 0L) "${kopeks / 100} ₽" else String.format(java.util.Locale("ru", "RU"), "%.2f ₽", rubles)
}

@Composable
private fun trafficText(subscription: ParadiseSubscription): String = when {
    subscription.trafficLimitGb <= 0.0 -> tr("Безлимитный трафик", "Unlimited traffic")
    else -> tr("${formatGb(subscription.trafficUsedGb)} из ${formatGb(subscription.trafficLimitGb)} ГБ использовано", "${formatGb(subscription.trafficUsedGb)} of ${formatGb(subscription.trafficLimitGb)} GB used")
}

private fun formatGb(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

@Composable
private fun ExpressiveAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.paradiseAction(label = title, action = onClick) else Modifier),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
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
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                actionIcon != null -> Icon(actionIcon, contentDescription = null)
                onClick != null -> Icon(AppIcons.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ExpandableDevicesAction(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val arrowRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessLow),
        label = "devicesArrow",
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
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(AppIcons.Devices)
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
            androidx.compose.animation.AnimatedVisibility(
                visible = expanded,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(),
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
}
