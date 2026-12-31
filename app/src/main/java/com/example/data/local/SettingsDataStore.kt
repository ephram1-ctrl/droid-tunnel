package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.logging.LogLevel
import com.example.model.AppSettings
import com.example.model.DnsPreset
import com.example.model.DnsTransportMode
import com.example.model.SplitTunnelMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "droid_tunnel_prefs")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val MTU = intPreferencesKey("mtu")
        val CONNECT_TIMEOUT = intPreferencesKey("connect_timeout_sec")
        val KEEPALIVE = intPreferencesKey("keepalive_sec")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val UDP_ENABLED = booleanPreferencesKey("udp_enabled")
        val IPV6_ENABLED = booleanPreferencesKey("ipv6_enabled")
        val COMPRESSION = booleanPreferencesKey("compression_enabled")
        val SWITCH_NETWORK = booleanPreferencesKey("switch_on_network_change")
        val SHOW_NOTIFICATIONS = booleanPreferencesKey("show_notifications")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect_on_launch")
        val DNS_PRESET = stringPreferencesKey("dns_preset")
        val DNS_TRANSPORT = stringPreferencesKey("dns_transport")
        val CUSTOM_DNS_1 = stringPreferencesKey("custom_dns_1")
        val CUSTOM_DNS_2 = stringPreferencesKey("custom_dns_2")
        val CUSTOM_DOH = stringPreferencesKey("custom_doh_url")
        val CUSTOM_DOT = stringPreferencesKey("custom_dot_host")
        val SPLIT_MODE = stringPreferencesKey("split_tunnel_mode")
        val LOG_LEVEL = stringPreferencesKey("log_level")
        val PROXY_CHAIN_ENABLED = booleanPreferencesKey("proxy_chain_enabled")
        val PROXY_CHAIN_HOST = stringPreferencesKey("proxy_chain_host")
        val PROXY_CHAIN_PORT = intPreferencesKey("proxy_chain_port")
        val SELECTED_SERVER_ID = longPreferencesKey("selected_server_id")
        val ACTIVE_CONFIG_ID = longPreferencesKey("active_config_id")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            mtu = (prefs[Keys.MTU] ?: 1400).coerceIn(1280, 1500),
            connectTimeoutSec = (prefs[Keys.CONNECT_TIMEOUT] ?: 15).coerceIn(5, 120),
            keepaliveSec = (prefs[Keys.KEEPALIVE] ?: 30).coerceIn(5, 300),
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            udpEnabled = prefs[Keys.UDP_ENABLED] ?: true,
            ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: true,
            compressionEnabled = prefs[Keys.COMPRESSION] ?: false,
            switchOnNetworkChange = prefs[Keys.SWITCH_NETWORK] ?: true,
            showNotifications = prefs[Keys.SHOW_NOTIFICATIONS] ?: true,
            autoConnectOnLaunch = prefs[Keys.AUTO_CONNECT] ?: false,
            dnsPreset = prefs[Keys.DNS_PRESET]?.let { name -> DnsPreset.entries.find { it.name == name } }
                ?: DnsPreset.CLOUDFLARE,
            dnsTransport = prefs[Keys.DNS_TRANSPORT]?.let { name -> DnsTransportMode.entries.find { it.name == name } }
                ?: DnsTransportMode.DOH,
            customDnsPrimary = prefs[Keys.CUSTOM_DNS_1] ?: "1.1.1.1",
            customDnsSecondary = prefs[Keys.CUSTOM_DNS_2] ?: "1.0.0.1",
            customDohUrl = prefs[Keys.CUSTOM_DOH] ?: "https://cloudflare-dns.com/dns-query",
            customDotHost = prefs[Keys.CUSTOM_DOT] ?: "1dot1dot1dot1.cloudflare-dns.com",
            splitTunnelMode = prefs[Keys.SPLIT_MODE]?.let { name -> SplitTunnelMode.entries.find { it.name == name } }
                ?: SplitTunnelMode.OFF,
            logLevel = prefs[Keys.LOG_LEVEL]?.let { name -> LogLevel.entries.find { it.name == name } }
                ?: LogLevel.INFO,
            proxyChainEnabled = prefs[Keys.PROXY_CHAIN_ENABLED] ?: false,
            proxyChainHost = prefs[Keys.PROXY_CHAIN_HOST] ?: "",
            proxyChainPort = prefs[Keys.PROXY_CHAIN_PORT] ?: 8080,
        )
    }

    val selectedServerIdFlow: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[Keys.SELECTED_SERVER_ID]?.takeIf { it > 0L }
    }

    val activeConfigIdFlow: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_CONFIG_ID]?.takeIf { it > 0L }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                mtu = prefs[Keys.MTU] ?: 1400,
                connectTimeoutSec = prefs[Keys.CONNECT_TIMEOUT] ?: 15,
                keepaliveSec = prefs[Keys.KEEPALIVE] ?: 30,
                autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
                udpEnabled = prefs[Keys.UDP_ENABLED] ?: true,
                ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: true,
                compressionEnabled = prefs[Keys.COMPRESSION] ?: false,
                switchOnNetworkChange = prefs[Keys.SWITCH_NETWORK] ?: true,
                showNotifications = prefs[Keys.SHOW_NOTIFICATIONS] ?: true,
                autoConnectOnLaunch = prefs[Keys.AUTO_CONNECT] ?: false,
                dnsPreset = prefs[Keys.DNS_PRESET]?.let { n -> DnsPreset.entries.find { it.name == n } }
                    ?: DnsPreset.CLOUDFLARE,
                dnsTransport = prefs[Keys.DNS_TRANSPORT]?.let { n -> DnsTransportMode.entries.find { it.name == n } }
                    ?: DnsTransportMode.DOH,
                customDnsPrimary = prefs[Keys.CUSTOM_DNS_1] ?: "1.1.1.1",
                customDnsSecondary = prefs[Keys.CUSTOM_DNS_2] ?: "1.0.0.1",
                customDohUrl = prefs[Keys.CUSTOM_DOH] ?: "https://cloudflare-dns.com/dns-query",
                customDotHost = prefs[Keys.CUSTOM_DOT] ?: "1dot1dot1dot1.cloudflare-dns.com",
                splitTunnelMode = prefs[Keys.SPLIT_MODE]?.let { n -> SplitTunnelMode.entries.find { it.name == n } }
                    ?: SplitTunnelMode.OFF,
                logLevel = prefs[Keys.LOG_LEVEL]?.let { n -> LogLevel.entries.find { it.name == n } }
                    ?: LogLevel.INFO,
                proxyChainEnabled = prefs[Keys.PROXY_CHAIN_ENABLED] ?: false,
                proxyChainHost = prefs[Keys.PROXY_CHAIN_HOST] ?: "",
                proxyChainPort = prefs[Keys.PROXY_CHAIN_PORT] ?: 8080,
            )
            val updated = transform(current)
            prefs[Keys.MTU] = updated.mtu.coerceIn(1280, 1500)
            prefs[Keys.CONNECT_TIMEOUT] = updated.connectTimeoutSec.coerceIn(5, 120)
            prefs[Keys.KEEPALIVE] = updated.keepaliveSec.coerceIn(5, 300)
            prefs[Keys.AUTO_RECONNECT] = updated.autoReconnect
            prefs[Keys.UDP_ENABLED] = updated.udpEnabled
            prefs[Keys.IPV6_ENABLED] = updated.ipv6Enabled
            prefs[Keys.COMPRESSION] = updated.compressionEnabled
            prefs[Keys.SWITCH_NETWORK] = updated.switchOnNetworkChange
            prefs[Keys.SHOW_NOTIFICATIONS] = updated.showNotifications
            prefs[Keys.AUTO_CONNECT] = updated.autoConnectOnLaunch
            prefs[Keys.DNS_PRESET] = updated.dnsPreset.name
            prefs[Keys.DNS_TRANSPORT] = updated.dnsTransport.name
            prefs[Keys.CUSTOM_DNS_1] = updated.customDnsPrimary
            prefs[Keys.CUSTOM_DNS_2] = updated.customDnsSecondary
            prefs[Keys.CUSTOM_DOH] = updated.customDohUrl
            prefs[Keys.CUSTOM_DOT] = updated.customDotHost
            prefs[Keys.SPLIT_MODE] = updated.splitTunnelMode.name
            prefs[Keys.LOG_LEVEL] = updated.logLevel.name
            prefs[Keys.PROXY_CHAIN_ENABLED] = updated.proxyChainEnabled
            prefs[Keys.PROXY_CHAIN_HOST] = updated.proxyChainHost
            prefs[Keys.PROXY_CHAIN_PORT] = updated.proxyChainPort.coerceIn(1, 65535)
        }
    }

    suspend fun setSelectedServerId(id: Long?) {
        context.dataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.SELECTED_SERVER_ID) else prefs[Keys.SELECTED_SERVER_ID] = id
        }
    }

    suspend fun setActiveConfigId(id: Long?) {
        context.dataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.ACTIVE_CONFIG_ID) else prefs[Keys.ACTIVE_CONFIG_ID] = id
        }
    }
}
