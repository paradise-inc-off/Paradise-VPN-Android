package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import su.paradisevpn.android.ui.theme.ParadiseMono
import su.paradisevpn.android.ui.theme.LocalParadiseStatus
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import su.paradisevpn.android.data.LocationProbeEndpoint
import su.paradisevpn.android.data.ServerLocations
import su.paradisevpn.android.data.splitServerLabel
import su.paradisevpn.android.ui.components.paradiseBottomClearance
import su.paradisevpn.android.data.ParadiseNode
import su.paradisevpn.android.data.PinnedServersStore
import su.paradisevpn.android.data.VpnAccessState
import su.paradisevpn.android.ui.description
import su.paradisevpn.android.ui.title
import su.paradisevpn.android.ui.i18n.tr
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

// ---------------------------------------------------------------------------
// Ping state — sealed class at the top level (required by Kotlin)
// ---------------------------------------------------------------------------

sealed class PingState {
    object Idle : PingState()
    object Measuring : PingState()
    data class Success(val latencyMs: Long) : PingState()
    object Error : PingState()
}

// ---------------------------------------------------------------------------
// Private helper model
// ---------------------------------------------------------------------------

private data class ServerItem(
    val id: String,
    val flag: String,
    val name: String,
    val subtitle: String,
    val endpoints: List<LocationProbeEndpoint> = emptyList(),
    val auto: Boolean = false,
)

// ---------------------------------------------------------------------------
// Ping logic — pure suspend fun, no Compose, no imports inside body
// ---------------------------------------------------------------------------

private val pingSlots = Semaphore(4)

/** TCP handshake only. DNS is resolved first so it does not inflate the number. */
private suspend fun measureLocationMs(endpoints: List<LocationProbeEndpoint>): Long = coroutineScope {
    val results = endpoints.map { endpoint ->
        async { endpoint.fallback to measurePingMs(endpoint.address, endpoint.port) }
    }.awaitAll().filter { (_, sample) -> sample >= 0L }
    results.filterNot { (fallback, _) -> fallback }.minOfOrNull { (_, sample) -> sample }
        ?: results.minOfOrNull { (_, sample) -> sample }
        ?: -1L
}

private suspend fun measurePingMs(address: String, port: Int): Long = withContext(Dispatchers.IO) {
    pingSlots.withPermit {
        val host = resolvePingHost(address) ?: return@withContext -1L
        val samples = buildList {
            repeat(2) {
                val sample = tcpHandshakeMs(host, port)
                if (sample >= 0L) add(sample)
            }
        }
        samples.minOrNull() ?: -1L
    }
}

private fun resolvePingHost(address: String): InetAddress? {
    val task = FutureTask {
        val resolved = InetAddress.getAllByName(address)
        resolved.firstOrNull { it is Inet4Address } ?: resolved.firstOrNull()
    }
    val thread = Thread(task, "paradise-ping-dns")
    thread.isDaemon = true
    thread.start()
    return try {
        task.get(1_500, TimeUnit.MILLISECONDS)
    } catch (e: Exception) {
        task.cancel(true)
        null
    }
}

private fun tcpHandshakeMs(host: InetAddress, port: Int): Long {
    val socket = Socket()
    return try {
        socket.tcpNoDelay = true
        val start = System.nanoTime()
        socket.connect(InetSocketAddress(host, port), 2_000)
        (System.nanoTime() - start) / 1_000_000L
    } catch (e: Exception) {
        -1L
    } finally {
        runCatching { socket.close() }
    }
}

// ---------------------------------------------------------------------------
// Main screen composable
// ---------------------------------------------------------------------------

@Composable
fun ServersScreen(
    selectedId: String,
    locations: ServerLocations,
    loading: Boolean,
    error: String?,
    access: VpnAccessState,
    onOpenSubscription: () -> Unit,
    onRefresh: () -> Unit,
    onServerSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!access.allowed) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Text(
                tr("Локации", "Locations"),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(18.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ParadiseShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Surface(
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            AppIcons.Lock,
                            contentDescription = null,
                            modifier = Modifier.padding(14.dp).size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(access.title(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(access.description(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(
                        onClick = onOpenSubscription,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                    ) {
                        Text(tr("Открыть подписку", "Open subscription"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val pinnedStore = remember(context) { PinnedServersStore(context) }
    var pinnedIds by remember { mutableStateOf(pinnedStore.pinnedIds()) }
    val nodes = locations.manualNodes
    val items = remember(locations, pinnedIds) {
        buildList {
            val (autoTitle, autoNote) = locations.label("auto")
            add(ServerItem("auto", "", autoTitle, autoNote, auto = true))
            nodes
                .sortedWith(compareByDescending<ParadiseNode> { it.id in pinnedIds }.thenBy { it.displayName })
                .forEach { node ->
                    val (title, note) = splitServerLabel(node.name)
                    val endpoints = node.probeEndpoints.ifEmpty {
                        node.address?.takeIf { it.isNotBlank() }?.let {
                            listOf(LocationProbeEndpoint(it, node.port?.takeIf { port -> port in 1..65535 } ?: 443))
                        }.orEmpty()
                    }
                    add(ServerItem(node.id, countryFlag(node.countryCode), title, note, endpoints))
                }
        }
    }

    // Ping state map — keyed by server id
    val pingStates = remember { mutableStateMapOf<String, PingState>() }
    val scope = rememberCoroutineScope()

    // Helper: launch ping for one server item
    fun pingItem(item: ServerItem) {
        if (item.auto) return
        pingStates[item.id] = PingState.Measuring
        scope.launch {
            val ms = measureLocationMs(item.endpoints)
            pingStates[item.id] = if (ms >= 0) PingState.Success(ms) else PingState.Error
        }
    }

    // Helper: ping all real servers
    fun pingAll() {
        items.filter { !it.auto }.forEach { pingItem(it) }
    }

    // Determine global ping button state
    val anyMeasuring = pingStates.values.any { it is PingState.Measuring }
    var sawRefresh by remember { mutableStateOf(false) }
    var refreshFinished by remember { mutableStateOf(false) }
    LaunchedEffect(loading, error) {
        if (loading) {
            sawRefresh = true
            refreshFinished = false
        } else if (sawRefresh && error == null) {
            refreshFinished = true
            delay(2200)
            refreshFinished = false
            sawRefresh = false
        }
    }
    val bottomClearance = paradiseBottomClearance()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 340.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, top = 18.dp, end = 18.dp, bottom = bottomClearance),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {

        // ── Header ──────────────────────────────────────────────────────────
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Локации", "Locations"),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    AnimatedVisibility(visible = loading || refreshFinished) {
                        Row(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Text(
                                    tr("Обновляем локации…", "Refreshing locations…"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Icon(
                                    AppIcons.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    tr("Локации обновлены", "Locations updated"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // ── Ping All button ─────────────────────────────────────────
                if (nodes.isNotEmpty()) {
                    Surface(
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        IconButton(onClick = { pingAll() }, enabled = !anyMeasuring) {
                            AnimatedContent(
                                targetState = anyMeasuring,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) + scaleIn(initialScale = 0.8f, animationSpec = tween(180)))
                                        .togetherWith(fadeOut(animationSpec = tween(120, easing = FastOutLinearInEasing)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120)))
                                },
                                label = "pingAllIconTransition",
                            ) { measuring ->
                                if (measuring) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        AppIcons.NetworkCheck,
                                        contentDescription = tr("Проверить пинг всех серверов", "Ping all servers"),
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Refresh button ──────────────────────────────────────────
                Surface(
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    IconButton(onClick = onRefresh, enabled = !loading) {
                        AnimatedContent(
                            targetState = loading,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) + scaleIn(initialScale = 0.8f, animationSpec = tween(180)))
                                    .togetherWith(fadeOut(animationSpec = tween(120, easing = FastOutLinearInEasing)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120)))
                            },
                            label = "refreshIconTransition",
                        ) { isLoading ->
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(AppIcons.Refresh, contentDescription = tr("Обновить локации", "Refresh locations"))
                            }
                        }
                    }
                }
            }
        }

        // ── Error banner ─────────────────────────────────────────────────────
        item(span = { GridItemSpan(maxLineSpan) }) {
            AnimatedVisibility(
                visible = error != null,
                enter = fadeIn(animationSpec = tween(250, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { -it / 3 },
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                        ),
                exit = fadeOut(animationSpec = tween(150, easing = FastOutLinearInEasing)),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(AppIcons.CloudOff, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text(tr("Не удалось обновить серверы", "Could not refresh servers"), fontWeight = FontWeight.Bold)
                                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        FilledTonalButton(
                            onClick = onRefresh,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = ParadiseShape,
                        ) {
                            Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  " + tr("Попробовать ещё раз", "Try again"))
                        }
                    }
                }
            }
        }

        // ── Server cards ──────────────────────────────────────────────────────
        items(
            items = items,
            key = { server -> server.id },
        ) { server ->
            val selected = selectedId == server.id
            val pingState = pingStates[server.id] ?: PingState.Idle

            ServerCard(
                server = server,
                selected = selected,
                pingState = pingState,
                modifier = Modifier.animateItem(),
                onClick = { onServerSelected(server.id) },
                pinned = server.id in pinnedIds,
                onTogglePinned = if (server.auto) null else {
                    {
                        if (pinnedStore.isPinned(server.id)) pinnedStore.unpin(server.id) else pinnedStore.pin(server.id)
                        pinnedIds = pinnedStore.pinnedIds()
                    }
                },
            )
        }

        // ── Empty state ───────────────────────────────────────────────────────
        if (nodes.isEmpty() && !loading && error == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ParadiseShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        tr(
                            "Пока в подписке не найдено ручных серверов. Auto всё ещё доступен.",
                            "No manual servers were found in the subscription yet. Auto is still available.",
                        ),
                        modifier = Modifier.padding(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ── Skeleton loading ──────────────────────────────────────────────────
        if (nodes.isEmpty() && loading && error == null) {
            items(4) {
                Card(
                    modifier = Modifier.fillMaxWidth().height(86.dp),
                    shape = ParadiseShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Box(Modifier.fillMaxSize().shimmerEffect())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Server card — private top-level composable
// ---------------------------------------------------------------------------

@Composable
private fun ServerCard(
    server: ServerItem,
    selected: Boolean,
    pingState: PingState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    onTogglePinned: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── Flag / icon chip ────────────────────────────────────────────
            val chipColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "chipColor",
            )
            val chipContentColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "chipContent",
            )
            Surface(
                shape = ParadiseShape,
                color = chipColor,
                contentColor = chipContentColor,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                if (server.auto) {
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            AppIcons.Stars,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        Text(server.flag, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            // ── Text column ─────────────────────────────────────────────────
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    server.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (server.subtitle.isNotBlank()) {
                    Text(
                        server.subtitle,
                        modifier = Modifier.padding(top = 1.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = if (server.auto) 12.sp else 11.sp,
                        lineHeight = if (server.auto) 15.sp else 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Ping result badge — only for real servers
                if (!server.auto) {
                    PingBadge(pingState = pingState, modifier = Modifier.padding(top = 3.dp))
                }
            }

            if (onTogglePinned != null) {
                IconButton(onClick = onTogglePinned) {
                    Icon(AppIcons.PushPin, contentDescription = if (pinned) tr("Открепить", "Unpin") else tr("Закрепить", "Pin"), tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ── Selection indicator ─────────────────────────────────────────
            val indicatorColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "indicatorColor",
            )
            Surface(
                shape = ParadiseShape,
                color = indicatorColor,
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    AnimatedContent(
                        targetState = selected,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) + scaleIn(initialScale = 0.75f, animationSpec = tween(180)))
                                .togetherWith(fadeOut(animationSpec = tween(120, easing = FastOutLinearInEasing)) + scaleOut(targetScale = 0.75f, animationSpec = tween(120)))
                        },
                        label = "indicatorIconTransition",
                    ) { isSel ->
                        if (isSel) {
                            Icon(
                                AppIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                if (server.auto) AppIcons.Stars else AppIcons.Public,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Ping badge — inline composable
// ---------------------------------------------------------------------------

@Composable
private fun PingBadge(pingState: PingState, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = pingState,
        transitionSpec = {
            (fadeIn(animationSpec = tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)))
                .togetherWith(fadeOut(animationSpec = tween(120)) + scaleOut(targetScale = 0.9f, animationSpec = tween(120)))
        },
        label = "pingBadgeTransition",
    ) { state ->
        when (state) {
            is PingState.Idle -> {
                // Nothing shown — ping not yet measured
            }
            is PingState.Measuring -> {
                CircularProgressIndicator(
                    modifier = modifier.size(12.dp),
                    strokeWidth = 1.5.dp,
                )
            }
            is PingState.Success -> {
                val ms = state.latencyMs
                // Keep successful measurements readable in both themes.
                val normal = ms <= NORMAL_PING_MS
                Text(
                    text = "${ms}ms",
                    modifier = modifier,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = ParadiseMono,
                    color = if (normal) LocalParadiseStatus.current.success else LocalParadiseStatus.current.warning,
                    fontSize = 12.sp,
                )
            }
            is PingState.Error -> {
                Icon(
                    AppIcons.CloudOff,
                    contentDescription = tr("Пинг не удался", "Ping failed"),
                    modifier = modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shimmer modifier
// ---------------------------------------------------------------------------

private const val NORMAL_PING_MS = 800L

fun Modifier.shimmerEffect(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -1000f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
        ),
        label = "shimmerTranslate",
    )
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
    val brush = Brush.linearGradient(
        colors = listOf(Color.Transparent, color, Color.Transparent),
        start = Offset(translateAnim - 200f, translateAnim - 200f),
        end = Offset(translateAnim + 200f, translateAnim + 200f),
    )
    this.then(Modifier.background(brush))
}
