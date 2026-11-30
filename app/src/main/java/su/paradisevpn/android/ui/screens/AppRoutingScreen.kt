package su.paradisevpn.android.ui.screens
import su.paradisevpn.android.ui.icons.AppIcons

import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.ImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import su.paradisevpn.android.data.AppRoutingPreferences
import su.paradisevpn.android.ui.components.ParadiseSwitch
import su.paradisevpn.android.ui.components.RoutingListSelector
import su.paradisevpn.android.ui.i18n.tr
import java.util.Locale

data class AppInfo(
    val packageName: String,
    val name: String,
    val icon: Drawable
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoutingScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { AppRoutingPreferences(context) }
    
    var isWhitelist by remember { mutableStateOf(prefs.isWhitelist) }
    var selectedApps by remember { mutableStateOf(prefs.selectedApps) }
    var isEnabled by remember { mutableStateOf(prefs.isEnabled) }
    
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installedPackages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
            val appList = mutableListOf<AppInfo>()
            
            for (pkg in installedPackages) {
                // Exclude our own package
                if (pkg.packageName == context.packageName) continue
                
                val appInfo = pkg.applicationInfo
                if (appInfo != null) {
                    val name = pm.getApplicationLabel(appInfo).toString()
                    val icon = pm.getApplicationIcon(appInfo)
                    appList.add(AppInfo(pkg.packageName, name, icon))
                }
            }
            appList.sortBy { it.name.lowercase(Locale.getDefault()) }
            apps = appList
            isLoading = false
        }
    }

    LaunchedEffect(isWhitelist, selectedApps, isEnabled) {
        prefs.isWhitelist = isWhitelist
        prefs.selectedApps = selectedApps
        prefs.isEnabled = isEnabled
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Приложения через VPN", "Apps using VPN"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = tr("Назад", "Back"))
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp)) {
                Card(
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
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
                                AppIcons.Devices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp).size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tr("Приложения через VPN", "Apps using VPN"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                tr(
                                    if (!isEnabled) "Все приложения используют VPN"
                                    else if (isWhitelist) "Только выбранные приложения идут через VPN"
                                    else "Выбранные приложения обходят VPN",
                                    if (!isEnabled) "Every app uses the VPN"
                                    else if (isWhitelist) "Only selected apps go through the VPN"
                                    else "Selected apps bypass the VPN",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ParadiseSwitch(
                            checked = isEnabled,
                            label = tr("Приложения через VPN", "Apps using VPN"),
                            onCheckedChange = { enabled ->
                                isEnabled = enabled
                                prefs.isEnabled = enabled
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
                label = "appRoutingMode",
                modifier = Modifier.fillMaxSize(),
            ) { enabled ->
                if (!enabled) {
                    Box(Modifier.fillMaxSize())
                } else {
                Column {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Spacer(Modifier.height(10.dp))
                        RoutingListSelector(
                            isWhitelist = isWhitelist,
                            onWhitelistChange = { isWhitelist = it },
                        )
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            shape = ParadiseShape,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = if (isWhitelist) {
                                    tr(
                                        "Через VPN идут только отмеченные приложения. Остальной трафик телефона идёт напрямую.",
                                        "Only checked apps go through the VPN. Everything else on the phone connects directly.",
                                    )
                                } else {
                                    tr(
                                        "Отмеченные приложения обходят VPN. Весь остальной трафик идёт через VPN.",
                                        "Checked apps bypass the VPN. All other traffic goes through the VPN.",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Поиск приложений", "Search apps")) },
                            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(AppIcons.Clear, contentDescription = tr("Очистить", "Clear"))
                                    }
                                }
                            },
                            shape = ParadiseShape,
                            singleLine = true
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val filteredApps = remember(apps, searchQuery, selectedApps) {
                            val filtered = apps.filter { 
                                it.name.contains(searchQuery, ignoreCase = true) || 
                                it.packageName.contains(searchQuery, ignoreCase = true) 
                            }
                            filtered.sortedWith(
                                compareByDescending<AppInfo> { selectedApps.contains(it.packageName) }
                                    .thenBy { it.name.lowercase(Locale.getDefault()) }
                            )
                        }
                        
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val isChecked = selectedApps.contains(app.packageName)
                                AppItemRow(
                                    modifier = Modifier.animateItem(),
                                    app = app,
                                    isChecked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedApps = if (checked) {
                                            selectedApps + app.packageName
                                        } else {
                                            selectedApps - app.packageName
                                        }
                                    }
                                )
                            }
                            item {
                                Spacer(Modifier.height(110.dp))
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
private fun AppItemRow(
    app: AppInfo,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!isChecked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = isChecked,
            onCheckedChange = null,
            modifier = Modifier.padding(end = 16.dp)
        )
        
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    setImageDrawable(app.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
            },
            modifier = Modifier
                .size(44.dp)
                .clip(ParadiseShape)
        )
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
