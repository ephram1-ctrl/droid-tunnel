package com.example

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ConfigEntity
import com.example.data.local.ServerEntity
import com.example.model.ConnectionState
import com.example.ui.AppDestination
import com.example.ui.DroidTunnelViewModel
import com.example.ui.screens.AddEditServerDialog
import com.example.ui.screens.AddSubscriptionDialog
import com.example.ui.screens.ConfigsScreen
import com.example.ui.screens.ExportEncryptDialog
import com.example.ui.screens.ExportPreviewDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportPasteDialog
import com.example.ui.screens.ImportPreviewDialog
import com.example.ui.screens.LogsViewerDialog
import com.example.ui.screens.PayloadScreen
import com.example.ui.screens.QuickServerPickerDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplitTunnelPickerDialog
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DroidTunnelTheme
import com.example.ui.theme.NavyDeepest
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    private val viewModel: DroidTunnelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DroidTunnelTheme(darkTheme = true) {
                DroidTunnelAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun DroidTunnelAppRoot(viewModel: DroidTunnelViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val configs by viewModel.configs.collectAsStateWithLifecycle()
    val templates by viewModel.payloadTemplates.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val requestHistory by viewModel.requestHistory.collectAsStateWithLifecycle()
    val splitApps by viewModel.splitTunnelApps.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val selectedServerId by viewModel.selectedServerId.collectAsStateWithLifecycle()
    val activeConfig by viewModel.activeConfig.collectAsStateWithLifecycle()
    val activeConfigId by viewModel.activeConfigId.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val stats by viewModel.tunnelStats.collectAsStateWithLifecycle()
    val statusDetail by viewModel.statusDetail.collectAsStateWithLifecycle()
    val lastVpnError by viewModel.lastVpnError.collectAsStateWithLifecycle()
    val networkSnapshot by viewModel.networkSnapshot.collectAsStateWithLifecycle()
    val payloadEditor by viewModel.payloadEditor.collectAsStateWithLifecycle()
    val toolsState by viewModel.toolsState.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val testingServerIds by viewModel.testingServerIds.collectAsStateWithLifecycle()
    val syncingSubIds by viewModel.syncingSubIds.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    val exportedPreview by viewModel.exportedPreview.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(AppDestination.HOME) }
    var showAddEditServer by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<ServerEntity?>(null) }
    var showQuickPicker by remember { mutableStateOf(false) }
    var showImportPaste by remember { mutableStateOf(false) }
    var encryptExportTarget by remember { mutableStateOf<ConfigEntity?>(null) }
    var showAddSub by remember { mutableStateOf(false) }
    var showSplitPicker by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }

    // Return to Home on system back from any secondary tab
    BackHandler(enabled = currentDest != AppDestination.HOME) {
        currentDest = AppDestination.HOME
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    // Android VpnService permission launcher
    var pendingConnectServer by remember { mutableStateOf<ServerEntity?>(null) }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingConnectServer?.let { srv ->
                viewModel.startVpnConnection(context, srv)
            }
        } else {
            viewModel.postToast(context.getString(R.string.error_vpn_permission_denied))
        }
        pendingConnectServer = null
    }

    // Android 13+ notification permission launcher (requested softly before connecting)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingConnectServer?.let { srv ->
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.startVpnConnection(context, srv)
                pendingConnectServer = null
            }
        }
    }

    // Storage Access Framework zero-permission file picker for .drcfg / .conf / .json import
    val openConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                viewModel.previewImport(raw)
            } ?: viewModel.postToast("Unable to read selected file")
        }
    }

    fun handleConnectToggle() {
        if (connectionState == ConnectionState.CONNECTED ||
            connectionState == ConnectionState.CONNECTING ||
            connectionState == ConnectionState.RECONNECTING
        ) {
            viewModel.stopVpnConnection(context)
            return
        }
        val srv = selectedServer
        if (srv == null) {
            viewModel.postToast(context.getString(R.string.error_no_server))
            showQuickPicker = true
            return
        }
        pendingConnectServer = srv
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.startVpnConnection(context, srv)
                pendingConnectServer = null
            }
        }
    }

    val navItems = remember {
        listOf(
            Triple(AppDestination.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
            Triple(AppDestination.CONFIGS, Icons.Rounded.Description, Icons.Outlined.Description),
            Triple(AppDestination.SERVERS, Icons.Rounded.Dns, Icons.Outlined.Dns),
            Triple(AppDestination.PAYLOAD, Icons.Rounded.Tune, Icons.Outlined.Tune),
            Triple(AppDestination.TOOLS, Icons.Rounded.NetworkCheck, Icons.Outlined.NetworkCheck),
            Triple(AppDestination.SETTINGS, Icons.Rounded.Settings, Icons.Outlined.Settings),
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(NavyDeepest, Color(0xFF081020), NavyDeepest)
                )
            ),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = NavySurface.copy(alpha = 0.96f),
                        contentColor = CyanGlow,
                    ) {
                        navItems.forEach { (dest, activeIcon, inactiveIcon) ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) activeIcon else inactiveIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanGlow,
                                    selectedTextColor = CyanGlow,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = NavySurface.copy(alpha = 0.95f),
                        contentColor = CyanGlow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        navItems.forEach { (dest, activeIcon, inactiveIcon) ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) activeIcon else inactiveIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanGlow,
                                    selectedTextColor = CyanGlow,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDest) {
                        AppDestination.HOME -> HomeScreen(
                            connectionState = connectionState,
                            statusDetail = statusDetail,
                            lastError = lastVpnError,
                            stats = stats,
                            network = networkSnapshot,
                            selectedServer = selectedServer,
                            activeConfig = activeConfig,
                            logs = logs,
                            onToggleConnect = ::handleConnectToggle,
                            onOpenQuickServerPicker = { showQuickPicker = true },
                            onRefreshNetwork = { viewModel.refreshNetworkSnapshot(fetchPublic = true) },
                            onOpenLogs = { showLogs = true },
                            onOpenPayload = { currentDest = AppDestination.PAYLOAD },
                        )

                        AppDestination.CONFIGS -> ConfigsScreen(
                            configs = configs,
                            activeConfigId = activeConfigId,
                            subscriptions = subscriptions,
                            syncingSubIds = syncingSubIds,
                            onSelectConfig = { viewModel.selectConfig(it) },
                            onCreateConfigFromEditor = { viewModel.createQuickConfigFromEditor() },
                            onOpenImportPaste = { showImportPaste = true },
                            onOpenImportFile = { openConfigLauncher.launch(arrayOf("*/*")) },
                            onDuplicateConfig = { viewModel.duplicateConfig(it) },
                            onDeleteConfig = { viewModel.deleteConfig(it) },
                            onExportStandard = { viewModel.exportConfigToFile(it, null) },
                            onExportEncrypted = { encryptExportTarget = it },
                            onAddSubscription = { showAddSub = true },
                            onSyncSubscription = { viewModel.syncSubscription(it) },
                            onDeleteSubscription = { viewModel.deleteSubscription(it) },
                        )

                        AppDestination.SERVERS -> ServersScreen(
                            servers = servers,
                            selectedServerId = selectedServerId,
                            testingServerIds = testingServerIds,
                            onSelectServer = { viewModel.selectServer(it) },
                            onAddServer = { editingServer = null; showAddEditServer = true },
                            onEditServer = { editingServer = it; showAddEditServer = true },
                            onDeleteServer = { viewModel.deleteServer(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onTestServer = { viewModel.testServer(it) },
                            onTestAll = { viewModel.testAllServers() },
                            onAutoSelectBest = { viewModel.autoSelectBestServer() },
                        )

                        AppDestination.PAYLOAD -> PayloadScreen(
                            state = payloadEditor,
                            templates = templates,
                            selectedServerName = selectedServer?.name,
                            onUpdate = { viewModel.updatePayloadEditor(it) },
                            onLoadTemplate = { viewModel.applyPayloadTemplate(it) },
                            onSaveTemplate = { viewModel.saveCurrentPayloadTemplate() },
                            onDeleteTemplate = { viewModel.deletePayloadTemplate(it) },
                            onApplyToServer = { viewModel.applyPayloadToSelectedServer() },
                        )

                        AppDestination.TOOLS -> ToolsScreen(
                            state = toolsState,
                            history = requestHistory,
                            onRunHttp = { m, u, h, b -> viewModel.runHttpRequest(m, u, h, b) },
                            onRunHostCheck = { viewModel.runHostCheck(it) },
                            onRunTls = { h, p, s -> viewModel.runTlsInspection(h, p, s) },
                            onRunDns = { d, t -> viewModel.runDnsLookup(d, t) },
                            onRunTcpPing = { h, p -> viewModel.runTcpPing(h, p) },
                            onRunWebSocket = { u, m -> viewModel.runWebSocketTest(u, m) },
                            onClearHistory = { viewModel.clearHttpHistory() },
                            onOpenLogs = { showLogs = true },
                        )

                        AppDestination.SETTINGS -> SettingsScreen(
                            settings = settings,
                            splitTunnelCount = splitApps.size,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onOpenSplitTunnelPicker = {
                                viewModel.loadInstalledAppsForSplitTunnel()
                                showSplitPicker = true
                            },
                            onOpenLogs = { showLogs = true },
                        )
                    }
                }
            }
        }
    }

    // Modal Dialogs & Sheets
    if (showAddEditServer) {
        AddEditServerDialog(
            initial = editingServer,
            onDismiss = { showAddEditServer = false },
            onSave = { entity, rawSecret ->
                viewModel.saveServer(entity, rawSecret)
                showAddEditServer = false
            },
        )
    }
    if (showQuickPicker) {
        QuickServerPickerDialog(
            servers = servers,
            selectedServerId = selectedServerId,
            onSelect = { viewModel.selectServer(it) },
            onAddServer = { editingServer = null; showAddEditServer = true },
            onDismiss = { showQuickPicker = false },
        )
    }
    if (showImportPaste) {
        ImportPasteDialog(
            onPreview = { raw, pw -> viewModel.previewImport(raw, pw) },
            onDismiss = { showImportPaste = false },
        )
    }
    importPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onUnlockEncrypted = { pw -> viewModel.unlockEncryptedImport(pw) },
            onConfirm = { viewModel.confirmImport(it) },
            onDismiss = { viewModel.dismissImportPreview() },
        )
    }
    encryptExportTarget?.let { target ->
        ExportEncryptDialog(
            configName = target.name,
            onExport = { pw -> viewModel.exportConfigToFile(target, pw) },
            onDismiss = { encryptExportTarget = null },
        )
    }
    exportedPreview?.let { (fileName, content) ->
        ExportPreviewDialog(
            fileName = fileName,
            content = content,
            isEncrypted = com.example.security.PasswordCrypto.isEncryptedEnvelope(content),
            onShare = { viewModel.shareExportedFile(context, fileName, content) },
            onDismiss = { viewModel.dismissExportPreview() },
        )
    }
    if (showAddSub) {
        AddSubscriptionDialog(
            onAdd = { n, u, a -> viewModel.addSubscription(n, u, a) },
            onDismiss = { showAddSub = false },
        )
    }
    if (showSplitPicker) {
        SplitTunnelPickerDialog(
            apps = installedApps,
            onSave = { viewModel.saveSplitTunnelApps(it) },
            onDismiss = { showSplitPicker = false },
        )
    }
    if (showLogs) {
        LogsViewerDialog(
            logs = logs,
            onClear = { viewModel.clearLogs() },
            onDismiss = { showLogs = false },
        )
    }
}
