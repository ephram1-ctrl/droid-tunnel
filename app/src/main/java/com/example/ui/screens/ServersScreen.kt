package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ServerEntity
import com.example.model.ProtocolType
import com.example.ui.FormatUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyDeepest

@Composable
fun ServersScreen(
    servers: List<ServerEntity>,
    selectedServerId: Long?,
    testingServerIds: Set<Long>,
    onSelectServer: (Long) -> Unit,
    onAddServer: () -> Unit,
    onEditServer: (ServerEntity) -> Unit,
    onDeleteServer: (ServerEntity) -> Unit,
    onToggleFavorite: (ServerEntity) -> Unit,
    onTestServer: (ServerEntity) -> Unit,
    onTestAll: () -> Unit,
    onAutoSelectBest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val groups = remember(servers) {
        listOf("All", "Favorites") + servers.map { it.groupName }.distinct().sorted()
    }

    val filtered = remember(servers, query, selectedFilter) {
        servers.filter { s ->
            val matchesGroup = when (selectedFilter) {
                "All" -> true
                "Favorites" -> s.isFavorite
                else -> s.groupName == selectedFilter
            }
            val matchesQuery = query.isBlank() ||
                s.name.contains(query, ignoreCase = true) ||
                s.host.contains(query, ignoreCase = true) ||
                s.protocol.contains(query, ignoreCase = true) ||
                s.countryCode.contains(query, ignoreCase = true)
            matchesGroup && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddServer,
                containerColor = ElectricBlue,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_server_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add server")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionHeader(
                    title = "Servers",
                    subtitle = "${servers.size} authorized endpoint(s) saved",
                    trailing = {
                        Row {
                            TextButton(
                                onClick = onAutoSelectBest,
                                modifier = Modifier.testTag("auto_select_best_button"),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Best")
                            }
                            TextButton(
                                onClick = onTestAll,
                                modifier = Modifier.testTag("test_all_servers_button"),
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ping All")
                            }
                        }
                    },
                )
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_search_input"),
                    placeholder = { Text("Search name, host, country, protocol…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            }

            if (groups.size > 2) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(groups) { group ->
                            FilterChip(
                                selected = selectedFilter == group,
                                onClick = { selectedFilter = group },
                                label = { Text(group) },
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Dns,
                        title = if (servers.isEmpty()) "No Servers Configured" else "No Matching Servers",
                        description = if (servers.isEmpty()) {
                            "Add your own authorized HTTP/HTTPS proxy, SOCKS4/5, WebSocket, SSH, WireGuard, Xray, or Shadowsocks server to start."
                        } else {
                            "Try clearing your search query or switching group filters."
                        },
                        actionLabel = if (servers.isEmpty()) "Add Server" else null,
                        onAction = if (servers.isEmpty()) onAddServer else null,
                    )
                }
            } else {
                items(filtered, key = { it.id }) { server ->
                    val protocol = ProtocolType.entries.find { it.name == server.protocol } ?: ProtocolType.HTTP_PROXY
                    val isSelected = server.id == selectedServerId
                    val isTesting = testingServerIds.contains(server.id)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectServer(server.id) }
                            .testTag("server_card_${server.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) NavyCard.copy(alpha = 0.98f) else NavyCard.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) CyanGlow else NavyBorder,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = NavyDeepest,
                                    border = BorderStroke(1.dp, NavyBorder),
                                ) {
                                    Text(
                                        text = server.countryCode.uppercase().take(2),
                                        style = MonoTextStyle.copy(fontWeight = FontWeight.Bold),
                                        color = CyanGlow,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = server.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isSelected) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = EmeraldActive,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${server.host}:${server.port}",
                                        style = MonoTextStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onToggleFavorite(server) }) {
                                    Icon(
                                        imageVector = if (server.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = "Toggle favorite",
                                        tint = if (server.isFavorite) AmberWarn else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ProtocolBadge(protocol = protocol)
                                    Text(
                                        text = server.groupName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = FormatUtils.formatLatency(server.lastLatencyMs),
                                        style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = when {
                                            server.lastLatencyMs < 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                            server.lastLatencyMs < 150 -> EmeraldActive
                                            server.lastLatencyMs < 350 -> AmberWarn
                                            else -> CoralError
                                        },
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onTestServer(server) }) {
                                        if (isTesting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = CyanGlow,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Speed,
                                                contentDescription = "Test server latency",
                                                tint = CyanGlow,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onEditServer(server) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit server",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDeleteServer(server) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete server",
                                            tint = CoralError.copy(alpha = 0.85f),
                                            modifier = Modifier.size(20.dp),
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
}
