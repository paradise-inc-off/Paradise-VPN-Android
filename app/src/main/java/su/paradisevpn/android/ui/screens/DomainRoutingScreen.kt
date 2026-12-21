package su.paradisevpn.android.ui.screens
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.data.DomainRoutingPreferences
import su.paradisevpn.android.ui.components.ParadiseSwitch
import su.paradisevpn.android.ui.components.RoutingListSelector
import su.paradisevpn.android.ui.i18n.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DomainRoutingScreen(
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { DomainRoutingPreferences(context) }
    val keyboard = LocalSoftwareKeyboardController.current

    var isEnabled by remember { mutableStateOf(prefs.isEnabled) }
    var isWhitelist by remember { mutableStateOf(prefs.isWhitelist) }
    var domains by remember { mutableStateOf(prefs.selectedDomains.sorted()) }
    var inputText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    fun addDomain() {
        val raw = inputText.trim().lowercase().trimEnd('.')
        if (raw.isBlank()) return
        // Basic validation: must contain a dot (e.g. google.com)
        if (!raw.contains('.')) {
            inputError = tr("Введите домен вида: google.com", "Enter a domain like: google.com")
            return
        }
        val added = prefs.addDomain(raw)
        if (added) {
            domains = prefs.selectedDomains.sorted()
            inputText = ""
            inputError = null
        } else {
            inputError = tr("Такой домен уже добавлен", "This domain is already added")
        }
        keyboard?.hide()
    }

    fun removeDomain(domain: String) {
        prefs.removeDomain(domain)
        domains = prefs.selectedDomains.sorted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Маршрутизация сайтов", "Domain Routing"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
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
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = ParadiseShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    isEnabled = !isEnabled
                                    prefs.isEnabled = isEnabled
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = ParadiseShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Icon(
                                    AppIcons.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(8.dp).size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tr("Маршрутизация сайтов", "Domain Routing"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    if (isEnabled)
                                        tr("Фильтрация по доменам активна", "Domain filtering is active")
                                    else
                                        tr("Все сайты используют общие настройки VPN", "All sites use global VPN settings"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ParadiseSwitch(
                                checked = isEnabled,
                            label = tr("Маршрутизация сайтов", "Domain routing"),
                                onCheckedChange = { v ->
                                    isEnabled = v
                                    prefs.isEnabled = v
                                },
                            )
                        }
                    }
                }

            AnimatedContent(
                targetState = isEnabled,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(180)))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.95f, animationSpec = tween(120)))
                },
                label = "domainRoutingMode",
                modifier = Modifier.fillMaxSize(),
            ) { enabled ->
                if (!enabled) {
                    Box(Modifier.fillMaxSize())
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Spacer(Modifier.height(10.dp))
                                RoutingListSelector(
                                    isWhitelist = isWhitelist,
                                    onWhitelistChange = { selected ->
                                        isWhitelist = selected
                                        prefs.isWhitelist = selected
                                    },
                                )

                                // Mode description card
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    shape = ParadiseShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        text = if (isWhitelist)
                                            tr(
                                                "VPN используется для распознанных доменов из списка и их поддоменов. Если имя скрыто или соединение идёт по IP, трафик может пойти напрямую. После изменений переподключитесь.",
                                                "Recognized domains on the list and their subdomains use the VPN. Hidden names and IP-only connections may go directly. Reconnect to apply changes.",
                                            )
                                        else
                                            tr(
                                                "Распознанные домены из списка и их поддомены обходят VPN. Остальные соединения следуют правилам профиля. После изменений переподключитесь.",
                                                "Recognized domains on the list and their subdomains bypass the VPN. Other connections follow the profile rules. Reconnect to apply changes.",
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    OutlinedTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it; inputError = null },
                                        modifier = Modifier.weight(1f),
                                        label = { Text(tr("Домен", "Domain")) },
                                        placeholder = { Text("google.com") },
                                        singleLine = true,
                                        isError = inputError != null,
                                        shape = ParadiseShape,
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.None,
                                            autoCorrectEnabled = false,
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Done,
                                        ),
                                        keyboardActions = KeyboardActions(onDone = { addDomain() }),
                                    )
                                    Button(
                                        onClick = ::addDomain,
                                        modifier = Modifier.heightIn(min = 56.dp),
                                        shape = ParadiseShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("Добавить", "Add"), fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (inputError != null) {
                                    Text(
                                        text = inputError ?: "",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(start = 12.dp),
                                    )
                                }
                        }
                        if (domains.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    tr("Список пуст. Добавьте домены выше.", "List is empty. Add domains above."),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 24.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item {
                                    Text(
                                        tr("Домены (${domains.size})", "Domains (${domains.size})"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                items(domains, key = { it }) { domain ->
                                    DomainRow(
                                        domain = domain,
                                        onRemove = { removeDomain(domain) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainRow(
    domain: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(),
        label = "domainRowBg",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ParadiseShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ParadiseShape)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = ParadiseShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Icon(
                AppIcons.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(6.dp).size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                domain,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                tr("*.${domain}", "*.${domain}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                AppIcons.Delete,
                contentDescription = tr("Удалить", "Remove"),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
