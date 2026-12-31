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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ConfigEntity
import com.example.data.local.SubscriptionEntity
import com.example.model.ProtocolType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConfigsScreen(
    configs: List<ConfigEntity>,
    activeConfigId: Long?,
    subscriptions: List<SubscriptionEntity>,
    syncingSubIds: Set<Long>,
    onSelectConfig: (Long) -> Unit,
    onCreateConfigFromEditor: () -> Unit,
    onOpenImportPaste: () -> Unit,
    onOpenImportFile: () -> Unit,
    onDuplicateConfig: (ConfigEntity) -> Unit,
    onDeleteConfig: (ConfigEntity) -> Unit,
    onExportStandard: (ConfigEntity) -> Unit,
    onExportEncrypted: (ConfigEntity) -> Unit,
    onAddSubscription: () -> Unit,
    onSyncSubscription: (SubscriptionEntity) -> Unit,
    onDeleteSubscription: (SubscriptionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    val df = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SectionHeader(
                title = "Configs & .drcfg",
                subtitle = "AES-256-GCM encrypted export by default for privacy",
            )
            Spacer(Modifier.height(8.dp))
            PrimaryTabRow(
                selectedTabIndex = tabIndex,
                containerColor = Color.Transparent,
                contentColor = CyanGlow,
            ) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Profiles (${configs.size})") },
                    modifier = Modifier.testTag("configs_tab_profiles"),
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Subscriptions (${subscriptions.size})") },
                    modifier = Modifier.testTag("configs_tab_subscriptions"),
                )
            }
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onOpenImportFile,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_file_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import File")
                        }
                        OutlinedButton(
                            onClick = onOpenImportPaste,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_paste_button"),
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste URI")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onCreateConfigFromEditor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_editor_to_config_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create .drcfg From Current Payload Studio")
                    }
                }

                if (configs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Description,
                            title = "No Saved Configurations",
                            description = "Import a .drcfg file, WireGuard .conf, Shadowsocks ss://, Xray vmess:// / vless:// / trojan://, or create one from Payload Studio.",
                            actionLabel = "Paste / Import Config",
                            onAction = onOpenImportPaste,
                        )
                    }
                } else {
                    items(configs, key = { it.id }) { cfg ->
                        val protocol = ProtocolType.entries.find { it.name == cfg.protocol } ?: ProtocolType.HTTP_PROXY
                        val isActive = cfg.id == activeConfigId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectConfig(cfg.id) }
                                .testTag("config_card_${cfg.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = NavyCard.copy(alpha = 0.9f),
                            border = BorderStroke(
                                if (isActive) 1.5.dp else 1.dp,
                                if (isActive) CyanGlow else NavyBorder,
                            ),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        ProtocolBadge(protocol = protocol)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = cfg.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (cfg.isEncryptedExport) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Encrypted",
                                            tint = EmeraldActive,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${cfg.serverHost.ifBlank { "No host" }}:${cfg.serverPort} • Updated ${df.format(Date(cfg.updatedAt))}",
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (cfg.validationNotes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = cfg.validationNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberWarn,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    IconButton(
                                        onClick = { onExportEncrypted(cfg) },
                                        modifier = Modifier.testTag("export_encrypted_${cfg.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Export encrypted .drcfg",
                                            tint = EmeraldActive,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onExportEncrypted(cfg) },
                                        modifier = Modifier.testTag("share_config_${cfg.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = "Share encrypted .drcfg",
                                            tint = CyanGlow,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDuplicateConfig(cfg) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate config", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onDeleteConfig(cfg) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete config", tint = CoralError.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Button(
                        onClick = onAddSubscription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_subscription_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add HTTPS Subscription URL")
                    }
                }
                if (subscriptions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.RssFeed,
                            title = "No Subscriptions Added",
                            description = "Add an authorized HTTPS subscription URL to sync your own server nodes. URLs are encrypted at rest with Android Keystore.",
                            actionLabel = "Add Subscription",
                            onAction = onAddSubscription,
                        )
                    }
                } else {
                    items(subscriptions, key = { it.id }) { sub ->
                        val isSyncing = syncingSubIds.contains(sub.id)
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sub.displayHost, style = MonoTextStyle.copy(fontSize = 11.sp), color = CyanGlow)
                                    Text(
                                        text = "${sub.lastStatus}${if (sub.lastUpdatedAt > 0) " • ${df.format(Date(sub.lastUpdatedAt))}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onSyncSubscription(sub) }) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CyanGlow)
                                        } else {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh subscription", tint = CyanGlow)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteSubscription(sub) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete subscription", tint = CoralError.copy(alpha = 0.85f))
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
