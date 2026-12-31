package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logging.LogLevel
import com.example.model.AppSettings
import com.example.model.DnsPreset
import com.example.model.DnsTransportMode
import com.example.model.SplitTunnelMode
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MonoTextStyle

@Composable
fun SettingsScreen(
    settings: AppSettings,
    splitTunnelCount: Int,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenSplitTunnelPicker: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "Settings",
                subtitle = "DNS, split tunneling, engine tuning & security controls",
            )
        }

        // DNS Changer
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DNS Changer", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DnsPreset.entries) { preset ->
                        FilterChip(
                            selected = settings.dnsPreset == preset,
                            onClick = { onUpdateSettings { it.copy(dnsPreset = preset) } },
                            label = { Text(preset.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DnsTransportMode.entries) { mode ->
                        FilterChip(
                            selected = settings.dnsTransport == mode,
                            onClick = { onUpdateSettings { it.copy(dnsTransport = mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
                if (settings.dnsPreset == DnsPreset.CUSTOM) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = settings.customDnsPrimary,
                            onValueChange = { v -> onUpdateSettings { it.copy(customDnsPrimary = v) } },
                            label = { Text("Primary DNS") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = settings.customDnsSecondary,
                            onValueChange = { v -> onUpdateSettings { it.copy(customDnsSecondary = v) } },
                            label = { Text("Secondary DNS") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.customDohUrl,
                        onValueChange = { v -> onUpdateSettings { it.copy(customDohUrl = v) } },
                        label = { Text("Custom DoH Endpoint URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (settings.dnsPreset.primary.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${settings.dnsPreset.primary} / ${settings.dnsPreset.secondary} • ${settings.dnsPreset.dohUrl}",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Split Tunneling
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Split Tunneling", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SplitTunnelMode.entries) { mode ->
                        FilterChip(
                            selected = settings.splitTunnelMode == mode,
                            onClick = { onUpdateSettings { it.copy(splitTunnelMode = mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenSplitTunnelPicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_split_tunnel_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                ) {
                    Text("Select Apps ($splitTunnelCount selected)")
                }
            }
        }

        // Advanced Tunneling Parameters
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Advanced Tunnel Engine", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text("MTU Size: ${settings.mtu} bytes", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.mtu.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(mtu = v.toInt()) } },
                    valueRange = 1280f..1500f,
                )
                Text("Connect Timeout: ${settings.connectTimeoutSec}s", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.connectTimeoutSec.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(connectTimeoutSec = v.toInt()) } },
                    valueRange = 5f..60f,
                )
                Text("Keepalive Interval: ${settings.keepaliveSec}s", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.keepaliveSec.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(keepaliveSec = v.toInt()) } },
                    valueRange = 10f..120f,
                )
                SettingToggle("Auto-Reconnect", "Reconnect automatically if the tunnel drops", settings.autoReconnect) { v ->
                    onUpdateSettings { it.copy(autoReconnect = v) }
                }
                SettingToggle("IPv6 Routing", "Configure dual-stack fd00:200::2 TUN interface", settings.ipv6Enabled) { v ->
                    onUpdateSettings { it.copy(ipv6Enabled = v) }
                }
                SettingToggle("UDP Forwarding", "Enable UDP metadata for compatible native cores", settings.udpEnabled) { v ->
                    onUpdateSettings { it.copy(udpEnabled = v) }
                }
                SettingToggle("Network Switch Monitoring", "Monitor Wi-Fi / Cellular transitions", settings.switchOnNetworkChange) { v ->
                    onUpdateSettings { it.copy(switchOnNetworkChange = v) }
                }
                SettingToggle("Compression", "Request transport compression where supported", settings.compressionEnabled) { v ->
                    onUpdateSettings { it.copy(compressionEnabled = v) }
                }
                SettingToggle("Connection Notifications", "Keep status notification active", settings.showNotifications) { v ->
                    onUpdateSettings { it.copy(showNotifications = v) }
                }
            }
        }

        // Proxy Chaining & Logging
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Logging Level", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(onClick = onOpenLogs) { Text("View Logs") }
                }
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LogLevel.entries) { lvl ->
                        FilterChip(
                            selected = settings.logLevel == lvl,
                            onClick = { onUpdateSettings { it.copy(logLevel = lvl) } },
                            label = { Text(lvl.label) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                SettingToggle("Upstream Proxy Chain", "Chain outgoing connections through an authorized proxy", settings.proxyChainEnabled) { v ->
                    onUpdateSettings { it.copy(proxyChainEnabled = v) }
                }
                if (settings.proxyChainEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = settings.proxyChainHost,
                            onValueChange = { v -> onUpdateSettings { it.copy(proxyChainHost = v) } },
                            label = { Text("Proxy Host") },
                            singleLine = true,
                            modifier = Modifier.weight(1.5f),
                        )
                        OutlinedTextField(
                            value = settings.proxyChainPort.toString(),
                            onValueChange = { v -> onUpdateSettings { it.copy(proxyChainPort = v.filter { c -> c.isDigit() }.toIntOrNull() ?: 8080) } },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f),
                        )
                    }
                }
            }
        }

        // Tethering / HotShare Compatibility & Battery Optimization
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Router, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tethering & HotShare Compatibility", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Android does not route Wi-Fi hotspot client traffic through a non-root VpnService interface by default. Many OEMs restrict VPN tethering at the kernel policy layer. Droid Tunnel does not bypass carrier authorization or hotspot restrictions. Use standard device hotspot settings or an authorized LAN proxy on rooted/enterprise-managed devices only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("System VPN") }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Battery")
                    }
                }
            }
        }

        // Security & Privacy Disclosure
        item {
            GlassCard(borderColor = EmeraldActive.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = EmeraldActive, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Security & Privacy", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.privacy_notice_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Policy, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Keystore AES-256-GCM • Strict TLS • Redacted Logs",
                        style = MonoTextStyle,
                        color = CyanGlow,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
