package su.paradisevpn.android.ui.screens
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.data.ParadiseBalance
import su.paradisevpn.android.data.ParadisePaymentMethod
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.components.IconTile
import su.paradisevpn.android.ui.components.ParadiseBottomSpacer
import su.paradisevpn.android.ui.components.paradiseAction
import java.text.NumberFormat
import java.util.Locale

@Composable
fun BalanceScreen(
    balance: ParadiseBalance?,
    paymentMethods: List<ParadisePaymentMethod>,
    topUpLoading: Boolean,
    onActivatePromo: (String) -> Unit,
    onTopUp: (Long, String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var promo by remember { mutableStateOf("") }
    var amountRubles by remember { mutableStateOf("") }
    var selectedMethodId by remember { mutableStateOf<String?>(null) }
    var selectedOptionId by remember { mutableStateOf<String?>(null) }

    val sortedMethods = remember(paymentMethods) {
        paymentMethods.sortedByDescending { it.id.contains("yoo", ignoreCase = true) || it.name.contains("yoo", ignoreCase = true) }
    }

    LaunchedEffect(sortedMethods) {
        if (selectedMethodId == null || sortedMethods.none { it.id == selectedMethodId }) {
            selectedMethodId = sortedMethods.firstOrNull()?.id
            selectedOptionId = sortedMethods.firstOrNull()?.options?.firstOrNull()?.id
        }
    }

    val selectedMethod = sortedMethods.firstOrNull { it.id == selectedMethodId }
    val amountKopeks = amountRubles.replace(',', '.').toDoubleOrNull()?.times(100)?.toLong()
    val amountValid = amountKopeks != null && selectedMethod != null &&
        amountKopeks >= selectedMethod.minAmountKopeks &&
        (selectedMethod.maxAmountKopeks <= 0 || amountKopeks <= selectedMethod.maxAmountKopeks)

    val language = LocalConfiguration.current.locales[0]?.language ?: "ru"
    val numberLocale = if (language.equals("ru", ignoreCase = true)) Locale("ru", "RU") else Locale.US
    val formattedBalance = remember(balance?.balanceRubles, numberLocale) {
        NumberFormat.getNumberInstance(numberLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(balance?.balanceRubles ?: 0.0) + " ₽"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
    ) {
        Text(tr("Баланс", "Balance"), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

        Spacer(Modifier.height(18.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        ) {
            Column(Modifier.padding(20.dp)) {
                IconTile(AppIcons.AccountBalanceWallet)
                Spacer(Modifier.height(16.dp))
                Text(tr("Текущий баланс", "Current balance"), style = MaterialTheme.typography.titleMedium)
                AnimatedContent(formattedBalance, label = "balance") { value ->
                    Text(value, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    tr("Синхронизирован с вашим кабинетом", "Synced with your cabinet"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.ConfirmationNumber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("  " + tr("Промокод", "Promo code"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = promo,
                    onValueChange = { promo = it.trim().uppercase() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Промокод", "Promo code")) },
                    singleLine = true,
                    shape = ParadiseShape,
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onActivatePromo(promo)
                        promo = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = ParadiseShape,
                    enabled = promo.isNotBlank(),
                ) {
                    Text(tr("Активировать", "Activate"), fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(tr("Пополнить баланс", "Add funds"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            if (sortedMethods.isEmpty()) tr("Способы оплаты сейчас недоступны", "Payment methods are currently unavailable") else tr("Доступные способы оплаты", "Available payment methods"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))

        sortedMethods.forEach { method ->
            val selected = method.id == selectedMethodId
            PaymentCard(
                method = method,
                selected = selected,
                onClick = {
                    selectedMethodId = method.id
                    selectedOptionId = method.options.firstOrNull()?.id
                    if (amountRubles.isBlank() && method.quickAmountsKopeks.isNotEmpty()) {
                        amountRubles = (method.quickAmountsKopeks.first() / 100.0).toMoneyInput()
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
        }

        AnimatedVisibility(
            visible = selectedMethod != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            selectedMethod?.let { method ->
                Column {
                    if (method.paidThroughBot()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ParadiseShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(Modifier.padding(18.dp)) {
                                Text(
                                    tr("Оплата через бота", "Payment through the bot"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    tr(
                                        "Telegram Stars оплачиваются в @paradise_vpn_bot. Откройте бота и пополните баланс там.",
                                        "Telegram Stars are paid in @paradise_vpn_bot. Open the bot and top up there.",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { onTopUp(0L, "stars", null) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = ParadiseShape,
                                ) {
                                    Text(tr("Открыть бота", "Open the bot"), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        return@Column
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ParadiseShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(
                                tr("Сумма пополнения", "Top-up amount"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = amountRubles,
                                onValueChange = { raw ->
                                    amountRubles = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(9)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                suffix = { Text("₽") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = ParadiseShape,
                                supportingText = {
                                    val min = method.minAmountKopeks / 100.0
                                    val max = method.maxAmountKopeks / 100.0
                                    Text(
                                        if (method.maxAmountKopeks > 0) {
                                            tr("От ${min.toCleanRubles()} до ${max.toCleanRubles()} ₽", "From ${min.toCleanRubles()} to ${max.toCleanRubles()} ₽")
                                        } else {
                                            tr("От ${min.toCleanRubles()} ₽", "From ${min.toCleanRubles()} ₽")
                                        },
                                    )
                                },
                            )

                            if (method.quickAmountsKopeks.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    method.quickAmountsKopeks.forEach { quick ->
                                        FilterChip(
                                            selected = amountKopeks == quick,
                                            onClick = { amountRubles = (quick / 100.0).toMoneyInput() },
                                            label = { Text("${(quick / 100.0).toCleanRubles()} ₽") },
                                        )
                                    }
                                }
                            }

                            if (method.options.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(tr("Вариант оплаты", "Payment option"), style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    method.options.forEach { option ->
                                        FilterChip(
                                            selected = selectedOptionId == option.id,
                                            onClick = { selectedOptionId = option.id },
                                            leadingIcon = {
                                                Icon(
                                                    paymentOptionIcon(option.id, option.name),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            },
                                            label = { Text(paymentOptionLabel(option.name)) },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { onTopUp(amountKopeks ?: 0, method.id, selectedOptionId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = ParadiseShape,
                                enabled = amountValid && !topUpLoading,
                            ) {
                                AnimatedContent(
                                    targetState = topUpLoading,
                                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.92f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.92f)) },
                                    label = "topUpProgress",
                                ) { loading ->
                                    if (loading) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.4.dp,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                            Text(tr("Создаём платёж…", "Creating payment…"), fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Text(tr("Перейти к оплате", "Continue to payment"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = topUpLoading,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                Text(
                                    tr("Связываемся с YooKassa. Обычно это занимает пару секунд.", "Contacting YooKassa. This usually takes a few seconds."),
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        ParadiseBottomSpacer()
    }
}

@Composable
private fun PaymentCard(
    method: ParadisePaymentMethod,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "paymentContainer",
    )
    val elevation by animateDpAsState(
        targetValue = if (selected) 7.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "paymentElevation",
    )
    val icon: ImageVector = when {
        method.id.contains("star", ignoreCase = true) -> AppIcons.Stars
        method.id.contains("yoo", ignoreCase = true) || method.id.contains("card", ignoreCase = true) -> AppIcons.CreditCard
        else -> AppIcons.Payments
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .paradiseAction(
                label = tr("Выбрать способ оплаты: ${method.name}", "Select payment method: ${method.name}"),
                action = onClick,
                isSelected = selected,
                statusDescription = if (selected) tr("Выбрано", "Selected") else tr("Не выбрано", "Not selected"),
            ),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = container),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
                Text(method.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (method.paidThroughBot()) {
                        tr("Оплата через бота", "Payment through the bot")
                    } else {
                        method.description?.takeIf { it.isNotBlank() }
                            ?: tr("Оплата через кабинет", "Payment through cabinet")
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(AppIcons.KeyboardArrowRight, contentDescription = null)
        }
    }
}

private fun ParadisePaymentMethod.paidThroughBot(): Boolean =
    id.contains("star", ignoreCase = true) || name.contains("star", ignoreCase = true)

private fun paymentOptionLabel(name: String): String {
    val cleaned = name.replace(Regex("""^[\p{So}\p{Sk}\p{Cn}\uFE0F\u200D]+\s*"""), "").trim()
    return cleaned.ifBlank { name }
}

private fun paymentOptionIcon(id: String, name: String): ImageVector {
    val key = "$id $name".lowercase()
    return when {
        key.contains("sbp") || key.contains("сбп") || key.contains("банк") -> AppIcons.Bank
        key.contains("card") || key.contains("карт") || key.contains("yoo") -> AppIcons.CreditCard
        else -> AppIcons.Payments
    }
}

private fun Double.toMoneyInput(): String = if (this % 1.0 == 0.0) toLong().toString() else String.format(Locale.US, "%.2f", this)
private fun Double.toCleanRubles(): String = if (this % 1.0 == 0.0) toLong().toString() else String.format(Locale("ru", "RU"), "%.2f", this)
