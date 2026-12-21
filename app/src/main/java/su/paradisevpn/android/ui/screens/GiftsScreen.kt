@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import su.paradisevpn.android.ui.components.ParadiseOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import su.paradisevpn.android.data.ParadiseGiftConfig
import su.paradisevpn.android.data.ParadiseGiftItem
import su.paradisevpn.android.data.ParadiseGiftPeriodOption
import su.paradisevpn.android.data.ParadiseGiftPurchaseResult
import su.paradisevpn.android.ui.components.IconTile
import su.paradisevpn.android.ui.components.ParadiseBottomSpacer
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.motion.ParadiseMotion
import su.paradisevpn.android.ui.motion.rememberReducedMotion

@Composable
fun GiftsScreen(
    giftConfig: ParadiseGiftConfig?,
    sentGifts: List<ParadiseGiftItem>,
    receivedGifts: List<ParadiseGiftItem>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onPurchaseGift: suspend (tariffId: Long, periodDays: Int, paymentMethod: String, paymentOption: String?) -> ParadiseGiftPurchaseResult?,
    onActivateGift: suspend (code: String) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var activationCode by remember { mutableStateOf("") }
    var activating by remember { mutableStateOf(false) }

    var selectedTariffId by remember(giftConfig) {
        mutableStateOf(giftConfig?.tariffs?.firstOrNull()?.id ?: 1L)
    }
    val currentTariff = giftConfig?.tariffs?.firstOrNull { it.id == selectedTariffId }
        ?: giftConfig?.tariffs?.firstOrNull()

    var selectedPeriodDays by remember(currentTariff) {
        mutableStateOf(currentTariff?.periods?.firstOrNull()?.days ?: 30)
    }
    val selectedPeriod = currentTariff?.periods?.firstOrNull { it.days == selectedPeriodDays }
        ?: currentTariff?.periods?.firstOrNull()

    LaunchedEffect(giftConfig) {
        val firstTariff = giftConfig?.tariffs?.firstOrNull()
        if (firstTariff != null && (selectedTariffId == 0L || giftConfig.tariffs.none { it.id == selectedTariffId })) {
            selectedTariffId = firstTariff.id
            selectedPeriodDays = firstTariff.periods.firstOrNull()?.days ?: 30
        }
    }

    val reducedMotion = rememberReducedMotion()

    var purchaseResultSheet by remember { mutableStateOf<ParadiseGiftPurchaseResult?>(null) }
    var purchasing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    GiftsLayout(modifier, onBack) {
        // 3 Tabs
        val tabs = listOf(
            tr("Купить", "Buy"),
            tr("Активировать", "Activate"),
            tr("Мои подарки", "My gifts")
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEachIndexed { index, label ->
                    val isSelected = selectedTab == index
                    val tabColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                        label = "giftTabColor",
                    )
                    val tabContent by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                        label = "giftTabContent",
                    )
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(ParadiseShape)
                            .clickable { selectedTab = index },
                        shape = ParadiseShape,
                        color = tabColor,
                        contentColor = tabContent,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(ParadiseMotion.exitSpec()) togetherWith fadeOut(ParadiseMotion.exitSpec())
                } else {
                    val forward = targetState > initialState
                    (fadeIn(ParadiseMotion.enterSpec()) +
                        slideInHorizontally(ParadiseMotion.enterOffset()) { full -> if (forward) full / 5 else -full / 5 })
                        .togetherWith(
                            fadeOut(ParadiseMotion.exitSpec()) +
                                slideOutHorizontally(ParadiseMotion.exitOffset()) { full -> if (forward) -full / 6 else full / 6 },
                        )
                }.using(null)
            },
            contentAlignment = Alignment.TopCenter,
            label = "giftTab",
        ) { tab ->
        Column(Modifier.fillMaxWidth()) {
        when (tab) {
            0 -> {
                // Tab 1: Buy Gift
                if (giftConfig?.tariffs.isNullOrEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ParadiseShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(AppIcons.CardGiftcard, contentDescription = null, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(
                                tr("Загрузка доступных подарков…", "Loading available gifts…"),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    // Tariff selector if multiple
                    if ((giftConfig?.tariffs?.size ?: 0) > 1) {
                        Text(tr("Тарифный план", "Tariff plan"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            giftConfig?.tariffs?.forEach { tariff ->
                                val isSelected = tariff.id == selectedTariffId
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(ParadiseShape)
                                        .clickable {
                                            selectedTariffId = tariff.id
                                            selectedPeriodDays = tariff.periods.firstOrNull()?.days ?: 30
                                        },
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    shape = ParadiseShape,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = tariff.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    // Promo Group Badge
                    if (!giftConfig?.promoGroupName.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ParadiseShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AppIcons.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        tr("Ваша группа: ${giftConfig?.promoGroupName}", "Your group: ${giftConfig?.promoGroupName}"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        tr("Персональные скидки применены к ценам", "Personal discounts applied to prices"),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }

                    // Period options
                    Text(
                        tr("Период подписки", "Subscription period"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))

                    val periods = currentTariff?.periods ?: fallbackPeriods()
                    periods.forEach { period ->
                        val isSelected = selectedPeriodDays == period.days
                        val periodColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                            label = "periodColor",
                        )
                        val periodContent by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                            label = "periodContent",
                        )
                        val periodBorder by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                            label = "periodBorder",
                        )
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(ParadiseShape)
                                .clickable { selectedPeriodDays = period.days },
                            shape = ParadiseShape,
                            color = periodColor,
                            contentColor = periodContent,
                            border = BorderStroke(1.dp, periodBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = formatDaysLabel(period.days),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (period.discountPercent != null && period.discountPercent > 0) {
                                        Text(
                                            text = "-${period.discountPercent.toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (period.originalPriceKopeks != null && period.originalPriceKopeks > period.priceKopeks) {
                                        Text(
                                            text = "${period.originalPriceKopeks / 100} ₽",
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = TextDecoration.LineThrough,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = period.priceLabel.ifBlank { "${period.priceKopeks / 100} ₽" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    val balanceKopeks = giftConfig?.balanceKopeks ?: 0L
                    val requiredKopeks = selectedPeriod?.priceKopeks ?: 9900L
                    val hasEnoughBalance = balanceKopeks >= requiredKopeks

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Text(
                                tr("Оплата с баланса", "Pay from balance"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tr("Доступно ${balanceKopeks / 100} ₽", "Available ${balanceKopeks / 100} ₽"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    Button(
                        onClick = {
                            val tariffId = currentTariff?.id ?: 1L
                            val period = selectedPeriodDays
                            purchasing = true
                            scope.launch {
                                val res = onPurchaseGift(tariffId, period, "balance", null)
                                purchasing = false
                                if (res != null && res.purchaseToken.isNotBlank()) {
                                    purchaseResultSheet = res
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        enabled = hasEnoughBalance && !purchasing,
                        shape = ParadiseShape,
                    ) {
                        if (purchasing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.4.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Создаём подарок…", "Creating gift…"), fontWeight = FontWeight.Bold)
                        } else {
                            val priceStr = selectedPeriod?.priceLabel ?: "${requiredKopeks / 100} ₽"
                            Text(
                                tr("Купить подарок за $priceStr", "Buy gift for $priceStr"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (!hasEnoughBalance) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tr("Недостаточно средств. Пополните баланс, чтобы подарить подписку.", "Not enough balance. Top it up to send a gift."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            1 -> {
                // Tab 2: Activate Gift
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(AppIcons.Redeem)
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(tr("Активация подарка", "Activate gift"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    tr("Введите полученный подарочный код", "Enter your received gift code"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(Modifier.height(20.dp))

                        OutlinedTextField(
                            value = activationCode,
                            onValueChange = { activationCode = it.trim().uppercase() },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Подарочный код", "Gift code")) },
                            placeholder = { Text("PARADISE-GIFT-XXXXX") },
                            shape = ParadiseShape,
                            singleLine = true,
                        )

                        Spacer(Modifier.height(18.dp))

                        Button(
                            onClick = {
                                if (activationCode.isNotBlank()) {
                                    activating = true
                                    scope.launch {
                                        val success = onActivateGift(activationCode)
                                        activating = false
                                        if (success) {
                                             activationCode = ""
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            enabled = activationCode.isNotBlank() && !activating,
                            shape = ParadiseShape,
                        ) {
                            if (activating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.4.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Активируем…", "Activating…"), fontWeight = FontWeight.Bold)
                            } else {
                                Text(tr("Активировать", "Activate"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            2 -> {
                // Tab 3: My Gifts
                Column {
                    Text(
                        tr("Отправленные подарки", "Sent gifts"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))

                    if (sentGifts.isEmpty()) {
                        Text(
                            tr("Вы ещё не дарили подписок", "You haven't sent any gifts yet"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        sentGifts.forEach { gift ->
                            GiftItemCard(
                                gift = gift,
                                onCopy = { clipboard.setText(AnnotatedString(gift.token)) },
                                onShare = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Вам подарок в Paradise VPN! Код активации: ${gift.token}\nhttps://t.me/paradise_vpn_bot")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Поделиться подарком"))
                                },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    if (receivedGifts.isNotEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        Text(
                            tr("Полученные подарки", "Received gifts"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(10.dp))
                        receivedGifts.forEach { gift ->
                            GiftItemCard(gift = gift, onCopy = null, onShare = null)
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
        }
        }

        ParadiseBottomSpacer()
    }

    // Success Gift Purchase Sheet
    purchaseResultSheet?.let { result ->
        ModalBottomSheet(
            onDismissRequest = { purchaseResultSheet = null },
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconTile(AppIcons.CardGiftcard)
                Spacer(Modifier.height(14.dp))
                Text(
                    tr("Подарок успешно создан!", "Gift created successfully!"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    tr("Отправьте этот код получателю для активации", "Send this code to the recipient to activate"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(18.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = result.purchaseToken,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        IconButton(onClick = { clipboard.setText(AnnotatedString(result.purchaseToken)) }) {
                            Icon(AppIcons.ContentCopy, contentDescription = tr("Скопировать", "Copy"))
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Вам подарок в Paradise VPN! Код активации: ${result.purchaseToken}\nhttps://t.me/paradise_vpn_bot")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Поделиться подарком"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = ParadiseShape,
                ) {
                    Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Поделиться подарком", "Share gift"), fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { purchaseResultSheet = null },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = ParadiseShape,
                ) {
                    Text(tr("Готово", "Done"))
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun GiftsLayout(
    modifier: Modifier,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(tr("Подарки", "Gifts"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = tr("Назад", "Back"))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            content = content,
        )
    }
}

@Composable
private fun GiftItemCard(
    gift: ParadiseGiftItem,
    onCopy: (() -> Unit)?,
    onShare: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Подарочная подписка", "Gift subscription"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = ParadiseShape,
                    color = if (gift.status == "activated") MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = if (gift.status == "activated") tr("Активирован", "Activated") else tr("Ожидает", "Pending"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (gift.status == "activated") MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "${formatDaysLabel(gift.periodDays)} • Код: ${gift.token}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!gift.activatedByUsername.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tr("Активировал: @${gift.activatedByUsername}", "Activated by: @${gift.activatedByUsername}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (onCopy != null || onShare != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onCopy != null) {
                        FilledTonalButton(
                            onClick = onCopy,
                            shape = ParadiseShape,
                            modifier = Modifier.height(36.dp),
                        ) {
                            Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Копировать код", "Copy code"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (onShare != null) {
                        FilledTonalButton(
                            onClick = onShare,
                            shape = ParadiseShape,
                            modifier = Modifier.height(36.dp),
                        ) {
                            Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Поделиться", "Share"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun formatDaysLabel(days: Int): String = when (days) {
    14 -> "2 недели"
    30 -> "1 месяц"
    60 -> "2 месяца"
    90 -> "3 месяца"
    180 -> "6 месяцев"
    365 -> "12 месяцев"
    else -> "$days дн."
}

private fun fallbackPeriods(): List<ParadiseGiftPeriodOption> = listOf(
    ParadiseGiftPeriodOption(14, 9900, "99 ₽"),
    ParadiseGiftPeriodOption(30, 14900, "149 ₽"),
    ParadiseGiftPeriodOption(60, 25900, "259 ₽"),
    ParadiseGiftPeriodOption(90, 39900, "399 ₽"),
    ParadiseGiftPeriodOption(180, 74900, "749 ₽"),
    ParadiseGiftPeriodOption(365, 139900, "1399 ₽"),
)
