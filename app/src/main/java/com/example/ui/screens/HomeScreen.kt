package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ConfigEntity
import com.example.data.local.ServerEntity
import com.example.logging.LogEntry
import com.example.model.ConnectionState
import com.example.model.NetworkSnapshot
import com.example.model.ProtocolType
import com.example.model.TunnelStats
import com.example.ui.FormatUtils
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricTile
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyDeepest

@Composable
fun HomeScreen(
    connectionState: ConnectionState,
    statusDetail: String,
    lastError: String?,
    stats: TunnelStats,
    network: NetworkSnapshot,
    selectedServer: ServerEntity?,
    activeConfig: ConfigEntity?,
    logs: List<LogEntry>,
    onToggleConnect: () -> Unit,
    onOpenQuickServerPicker: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenPayload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeProtocol = selectedServer?.let { srv ->
        ProtocolType.entries.find { it.name == srv.protocol }
    }

    val ringColor by animateColorAsState(
        targetValue = when (connectionState) {
            ConnectionState.CONNECTED -> EmeraldActive
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING, ConnectionState.DISCONNECTING -> AmberWarn
            ConnectionState.ERROR -> CoralError
            ConnectionState.DISCONNECTED -> CyanGlow
        },
        animationSpec = tween(400),
        label = "ringColor",
    )

    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_droid_tunnel_fg),
                        contentDescription = stringResource(R.string.cd_app_logo),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "DROID TUNNEL",
                            style = MaterialTheme.typography.titleLarge.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${network.networkType}${if (network.hasActiveVpn) " • VPN Active" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(state = connectionState)
                    IconButton(
                        onClick = onRefreshNetwork,
                        modifier = Modifier.testTag("refresh_network_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh network status",
                            tint = CyanGlow,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Hero Connect Console with generated network backdrop
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = NavyCard,
                border = BorderStroke(1.dp, ringColor.copy(alpha = 0.38f)),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_tunnel_hero_bg),
                        contentDescription = stringResource(R.string.cd_hero_background),
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(24.dp)),
                        contentScale = ContentScale.Crop,
                        alpha = 0.42f,
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        NavyDeepest.copy(alpha = 0.45f),
                                        NavyDeepest.copy(alpha = 0.85f),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Interactive Glowing Connect Ring
                        Box(
                            modifier = Modifier
                                .size(164.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleConnect)
                                .testTag("connect_toggle_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val baseRadius = size.minDimension / 2f
                                val outerAlpha = if (connectionState == ConnectionState.CONNECTED || connectionState == ConnectionState.CONNECTING) 0.30f else 0.14f
                                val activeRadius = if (connectionState == ConnectionState.CONNECTING || connectionState == ConnectionState.CONNECTED) {
                                    (baseRadius * 0.86f * pulseScale).coerceAtMost(baseRadius)
                                } else {
                                    baseRadius * 0.90f
                                }
                                drawCircle(
                                    color = ringColor.copy(alpha = outerAlpha),
                                    radius = activeRadius,
                                    style = Stroke(width = 3.dp.toPx()),
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(ringColor.copy(alpha = 0.24f), Color.Transparent)
                                    ),
                                    radius = baseRadius * 0.92f,
                                )
                            }
                            Surface(
                                modifier = Modifier.size(116.dp),
                                shape = CircleShape,
                                color = NavyDeepest.copy(alpha = 0.92f),
                                border = BorderStroke(2.5.dp, ringColor),
                                shadowElevation = 10.dp,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PowerSettingsNew,
                                        contentDescription = stringResource(R.string.cd_connect_button),
                                        tint = ringColor,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = when (connectionState) {
                                            ConnectionState.CONNECTED -> "STOP"
                                            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> "CANCEL"
                                            else -> "CONNECT"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp,
                                        ),
                                        color = ringColor,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = FormatUtils.formatDuration(stats.durationSeconds),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = MonoTextStyle.fontFamily,
                                letterSpacing = 1.5.sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(12.dp))
                        // Public IP Pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(NavyDeepest.copy(alpha = 0.72f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Public IP",
                                tint = CyanGlow,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "IP: ${network.publicIp}",
                                style = MonoTextStyle,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = network.publicIpVersion,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanGlow,
                            )
                        }
                    }
                }
            }
        }

        // Error Banner (only when error occurs)
        if (!lastError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CoralContainer,
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Error",
                            tint = CoralError,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFD0D0),
                        )
                    }
                }
            }
        }

        // Quick Server Selector Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenQuickServerPicker)
                    .testTag("quick_server_selector"),
                shape = RoundedCornerShape(18.dp),
                color = NavyCard.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, NavyBorder),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricBlue.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Selected server",
                            tint = CyanGlow,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedServer?.name ?: "No server selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (activeProtocol != null) {
                                ProtocolBadge(protocol = activeProtocol)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = selectedServer?.let { "${it.host}:${it.port}" } ?: "Tap to add or choose a server",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Select server",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Native core notice if selected protocol needs an external Go/Rust core
        val nativeNote = activeProtocol?.requiresNativeCoreNote
        if (!nativeNote.isNullOrBlank()) {
            item {
                GlassCard(borderColor = AmberWarn.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Protocol engine notice",
                            tint = AmberWarn,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${activeProtocol.displayName}: $nativeNote Handshake & endpoint diagnostics remain active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Live Speed & Telemetry Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = "Upload",
                    value = FormatUtils.formatSpeed(stats.uploadSpeedBps),
                    icon = Icons.Rounded.ArrowUpward,
                    accent = CyanGlow,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Download",
                    value = FormatUtils.formatSpeed(stats.downloadSpeedBps),
                    icon = Icons.Rounded.ArrowDownward,
                    accent = EmeraldActive,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = "Total Up",
                    value = FormatUtils.formatBytes(stats.totalUploadedBytes),
                    icon = Icons.Rounded.Speed,
                    accent = ElectricBlue,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Total Down",
                    value = FormatUtils.formatBytes(stats.totalDownloadedBytes),
                    icon = Icons.Rounded.Speed,
                    accent = EmeraldActive,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = "Latency",
                    value = FormatUtils.formatLatency(stats.latencyMs),
                    icon = Icons.Rounded.NetworkCheck,
                    accent = if (stats.latencyMs in 0..120) EmeraldActive else AmberWarn,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Session",
                    value = FormatUtils.formatDuration(stats.durationSeconds),
                    icon = Icons.Rounded.Timer,
                    accent = CyanGlow,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Active Profile Summary Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lan,
                            contentDescription = "Session info",
                            tint = ElectricBlue,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Network & Active Profile", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = onOpenPayload) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Payload")
                    }
                }
                Spacer(Modifier.height(6.dp))
                KeyValueRow("Config", activeConfig?.name ?: "Default")
                KeyValueRow("Protocol", activeProtocol?.shortName ?: "None")
                KeyValueRow("Local IPv4", network.localIpv4)
                KeyValueRow("Local IPv6", network.localIpv6)
                KeyValueRow("VPN Status", if (network.hasActiveVpn || connectionState == ConnectionState.CONNECTED) "Active" else "Inactive")
                KeyValueRow("Metered", if (network.isMetered) "Yes" else "No")
            }
        }

        // Mini Live Log Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "Tunnel logs",
                            tint = CyanGlow,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Recent Engine Logs", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = onOpenLogs, modifier = Modifier.testTag("open_logs_button")) {
                        Text("View All")
                    }
                }
                val recent = logs.takeLast(4)
                if (recent.isEmpty()) {
                    Text(
                        text = "No events logged yet. Connect or run a diagnostic tool to inspect live protocol output.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        recent.forEach { entry ->
                            Text(
                                text = "[${entry.timestamp}] ${entry.level.label}/${entry.tag}: ${entry.message}",
                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                color = when (entry.level.label) {
                                    "ERR" -> CoralError
                                    "WRN" -> AmberWarn
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
