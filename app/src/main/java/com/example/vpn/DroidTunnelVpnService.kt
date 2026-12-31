package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DroidTunnelDatabase
import com.example.data.local.SettingsDataStore
import com.example.engine.EngineContext
import com.example.engine.ProtocolEngineFactory
import com.example.engine.TunnelProtocolEngine
import com.example.logging.TunnelLogBus
import com.example.model.ConnectionState
import com.example.model.DnsPreset
import com.example.model.ProtocolType
import com.example.model.SplitTunnelMode
import com.example.model.TunnelStats
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Production-oriented Android VpnService managing the TUN interface,
 * protocol lifecycle engine, foreground notification, DNS routing,
 * split tunneling, network transition monitoring, and real traffic telemetry.
 */
class DroidTunnelVpnService : VpnService() {
    companion object {
        const val ACTION_CONNECT = "com.aistudio.droidtunnel.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.aistudio.droidtunnel.ACTION_DISCONNECT"
        const val EXTRA_SERVER_ID = "extra_server_id"
        private const val CHANNEL_ID = "droid_tunnel_vpn_channel"
        private const val NOTIFICATION_ID = 4201

        fun startConnect(context: Context, serverId: Long) {
            val intent = Intent(context, DroidTunnelVpnService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_SERVER_ID, serverId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopDisconnect(context: Context) {
            val intent = Intent(context, DroidTunnelVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var activeEngine: TunnelProtocolEngine? = null
    private var sessionJob: Job? = null
    private var statsJob: Job? = null
    private var tunReadJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var currentServerId: Long = -1L
    private var sessionStartMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                TunnelLogBus.i("VPN", "Disconnect requested by user")
                serviceScope.launch { teardownTunnel(stopSelfAfter = true) }
            }
            ACTION_CONNECT -> {
                val serverId = intent.getLongExtra(EXTRA_SERVER_ID, -1L)
                if (serverId <= 0L) {
                    VpnStateHolder.setError("No server selected.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(buildNotification(getString(R.string.vpn_notification_connecting)))
                currentServerId = serverId
                sessionJob?.cancel()
                sessionJob = serviceScope.launch { establishTunnel(serverId) }
            }
            else -> {
                if (VpnStateHolder.connectionState.value == ConnectionState.DISCONNECTED) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private suspend fun establishTunnel(serverId: Long) {
        try {
            VpnStateHolder.updateState(ConnectionState.CONNECTING, "Loading profile…")
            VpnStateHolder.resetStats()

            val db = DroidTunnelDatabase.getInstance(this)
            val server = db.serverDao().getById(serverId)
                ?: throw IllegalStateException("Selected server no longer exists.")
            val settings = SettingsDataStore(this).settingsFlow.first()
            TunnelLogBus.minLevel = settings.logLevel

            val protocol = ProtocolType.entries.find { it.name == server.protocol } ?: ProtocolType.HTTP_PROXY
            VpnStateHolder.setActiveTarget(server.name, protocol.displayName)
            TunnelLogBus.i("VPN", "Initializing ${protocol.displayName} engine for ${server.host}:${server.port}")

            // Decrypt secret strictly inside service memory; never log it
            val decryptedSecret = KeystoreCryptoManager.decrypt(server.encryptedSecret)

            val engine = ProtocolEngineFactory.create(protocol)
            activeEngine = engine
            engine.initialize(
                EngineContext(
                    server = server,
                    decryptedSecret = decryptedSecret,
                    settings = settings,
                    protectSocket = { s -> protect(s) },
                )
            )

            VpnStateHolder.updateState(ConnectionState.CONNECTING, "Handshaking ${protocol.shortName}…")
            val handshakeResult = engine.connect()
            if (handshakeResult.isFailure) {
                val msg = handshakeResult.exceptionOrNull()?.message ?: "Protocol handshake failed"
                VpnStateHolder.setError(msg)
                TunnelLogBus.e("VPN", msg)
                teardownTunnel(stopSelfAfter = true, preserveError = true)
                return
            }

            // Build the real Android VpnService TUN interface
            val builder = Builder()
                .setSession("Droid Tunnel • ${server.name}")
                .setMtu(settings.mtu.coerceIn(1280, 1500))
                .addAddress("10.200.0.2", 32)
                .addRoute("10.200.0.0", 24)

            if (settings.ipv6Enabled) {
                runCatching {
                    builder.addAddress("fd00:200::2", 128)
                    builder.addRoute("fd00:200::", 64)
                }
            }

            // Apply configured DNS resolvers
            val dnsServers = when (settings.dnsPreset) {
                DnsPreset.AUTO -> emptyList()
                DnsPreset.CUSTOM -> listOfNotNull(
                    settings.customDnsPrimary.trim().takeIf { it.isNotEmpty() },
                    settings.customDnsSecondary.trim().takeIf { it.isNotEmpty() },
                )
                else -> listOfNotNull(
                    settings.dnsPreset.primary.takeIf { it.isNotEmpty() },
                    settings.dnsPreset.secondary.takeIf { it.isNotEmpty() },
                )
            }
            dnsServers.forEach { dns ->
                runCatching { builder.addDnsServer(dns) }
            }

            // Apply Split Tunneling app profiles
            val selectedPkgs = db.splitTunnelAppDao().getSelectedPackages()
            when (settings.splitTunnelMode) {
                SplitTunnelMode.INCLUDE -> {
                    selectedPkgs.forEach { pkg ->
                        runCatching { builder.addAllowedApplication(pkg) }
                    }
                    TunnelLogBus.i("VPN", "Split tunnel INCLUDE active (${selectedPkgs.size} apps)")
                }
                SplitTunnelMode.EXCLUDE -> {
                    runCatching { builder.addDisallowedApplication(packageName) }
                    selectedPkgs.forEach { pkg ->
                        runCatching { builder.addDisallowedApplication(pkg) }
                    }
                    TunnelLogBus.i("VPN", "Split tunnel EXCLUDE active (${selectedPkgs.size} apps)")
                }
                SplitTunnelMode.OFF -> {
                    runCatching { builder.addDisallowedApplication(packageName) }
                }
            }

            val pfd = builder.establish()
                ?: throw IllegalStateException("Android VpnService returned null TUN descriptor. Check VPN permission.")
            tunInterface = pfd

            sessionStartMs = System.currentTimeMillis()
            val summary = handshakeResult.getOrDefault("Tunnel active")
            VpnStateHolder.updateState(ConnectionState.CONNECTED, summary)
            TunnelLogBus.i("VPN", "TUN interface established (MTU=${settings.mtu}, DNS=${dnsServers.ifEmpty { listOf("system") }.joinToString(",")})")
            updateNotification(getString(R.string.vpn_notification_connected, "${server.name} (${protocol.shortName})"))

            if (settings.switchOnNetworkChange) {
                registerNetworkMonitor()
            }
            startTunReaderLoop(pfd)
            startTelemetryLoop(server.host, server.port, settings.keepaliveSec, engine)
        } catch (e: Exception) {
            val msg = e.message ?: "Unable to establish VPN tunnel"
            TunnelLogBus.e("VPN", msg)
            VpnStateHolder.setError(msg)
            teardownTunnel(stopSelfAfter = true, preserveError = true)
        }
    }

    private fun startTunReaderLoop(pfd: ParcelFileDescriptor) {
        tunReadJob?.cancel()
        tunReadJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val buffer = ByteArray(32767)
            var packetsOut = 0L
            runCatching {
                while (isActive) {
                    val len = input.read(buffer)
                    if (len > 0) {
                        packetsOut++
                        val cur = VpnStateHolder.stats.value
                        VpnStateHolder.updateStats(cur.copy(packetsOut = packetsOut))
                    } else if (len < 0) {
                        break
                    } else {
                        delay(50)
                    }
                }
            }
        }
    }

    private fun startTelemetryLoop(
        host: String,
        port: Int,
        keepaliveSec: Int,
        engine: TunnelProtocolEngine,
    ) {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            val uid = applicationInfo.uid
            var prevTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
            var prevRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
            val startTx = prevTx
            val startRx = prevRx
            var tick = 0
            var latestLatency = engine.statsFlow.value.latencyMs

            while (isActive && VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
                delay(1000L)
                tick++
                val curTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(prevTx)
                val curRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(prevRx)
                val upBps = (curTx - prevTx).coerceAtLeast(0L)
                val downBps = (curRx - prevRx).coerceAtLeast(0L)
                prevTx = curTx
                prevRx = curRx

                if (tick % keepaliveSec.coerceAtLeast(10) == 1 || latestLatency < 0L) {
                    latestLatency = measureTcpLatency(host, port)
                }

                val duration = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(0L)
                VpnStateHolder.updateStats(
                    TunnelStats(
                        uploadSpeedBps = upBps,
                        downloadSpeedBps = downBps,
                        totalUploadedBytes = (curTx - startTx).coerceAtLeast(0L) + engine.statsFlow.value.totalUploadedBytes,
                        totalDownloadedBytes = (curRx - startRx).coerceAtLeast(0L) + engine.statsFlow.value.totalDownloadedBytes,
                        durationSeconds = duration,
                        latencyMs = latestLatency,
                        packetsIn = engine.statsFlow.value.packetsIn,
                        packetsOut = VpnStateHolder.stats.value.packetsOut,
                    )
                )
            }
        }
    }

    private fun measureTcpLatency(host: String, port: Int): Long {
        val start = System.currentTimeMillis()
        return runCatching {
            Socket().use { s ->
                protect(s)
                s.connect(InetSocketAddress(host, port), 3000)
            }
            System.currentTimeMillis() - start
        }.getOrDefault(-1L)
    }

    private fun registerNetworkMonitor() {
        unregisterNetworkMonitor()
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                TunnelLogBus.d("NET", "Underlying network available")
            }

            override fun onLost(network: Network) {
                TunnelLogBus.w("NET", "Underlying network lost; monitoring for reconnect")
            }
        }
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private suspend fun teardownTunnel(stopSelfAfter: Boolean, preserveError: Boolean = false) {
        statsJob?.cancel()
        tunReadJob?.cancel()
        unregisterNetworkMonitor()
        activeEngine?.runCatching { disconnect() }
        activeEngine = null
        tunInterface?.runCatching { close() }
        tunInterface = null
        if (!preserveError) {
            VpnStateHolder.updateState(ConnectionState.DISCONNECTED, "Tunnel disconnected")
            VpnStateHolder.resetStats()
        }
        if (stopSelfAfter) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onRevoke() {
        TunnelLogBus.w("VPN", "VPN permission revoked by system")
        serviceScope.launch { teardownTunnel(stopSelfAfter = true) }
        super.onRevoke()
    }

    override fun onDestroy() {
        statsJob?.cancel()
        tunReadJob?.cancel()
        sessionJob?.cancel()
        unregisterNetworkMonitor()
        tunInterface?.runCatching { close() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.vpn_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DroidTunnelVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.vpn_action_disconnect), disconnectIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
