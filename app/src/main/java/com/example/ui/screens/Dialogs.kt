package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.PasswordCrypto
import com.example.config.ImportPreview
import com.example.data.local.ServerEntity
import com.example.logging.LogEntry
import com.example.model.InstalledAppInfo
import com.example.model.ProtocolType
import com.example.ui.FormatUtils
import com.example.ui.components.KeyValueRow
import com.example.ui.components.ProtocolBadge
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
fun AddEditServerDialog(
    initial: ServerEntity?,
    onDismiss: () -> Unit,
    onSave: (ServerEntity, rawSecret: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 443).toString()) }
    var protocol by remember {
        mutableStateOf(
            ProtocolType.entries.find { it.name == initial?.protocol } ?: ProtocolType.HTTP_PROXY
        )
    }
    var country by remember { mutableStateOf(initial?.countryCode ?: "UN") }
    var group by remember { mutableStateOf(initial?.groupName ?: "Manual") }
    var sni by remember { mutableStateOf(initial?.sniHost ?: "") }
    var wsPath by remember { mutableStateOf(initial?.wsPath ?: "/") }
    var useTls by remember { mutableStateOf(initial?.useTls ?: true) }
    var username by remember { mutableStateOf(initial?.username ?: "") }
    var secret by remember { mutableStateOf("") }
    var secretTouched by remember { mutableStateOf(false) }

    val canSave = host.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text(if (initial == null) "Add Server" else "Edit Server") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_name_input"),
                )
                Text("Protocol", style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProtocolType.entries) { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = {
                                protocol = p
                                if (initial == null) port = p.defaultPort.toString()
                            },
                            label = { Text(p.shortName) },
                        )
                    }
                }
                protocol.requiresNativeCoreNote?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarn,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("server_host_input"),
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { c -> c.isDigit() } },
                        label = { Text("Port *") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it.take(2).uppercase() },
                        label = { Text("Country") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                    OutlinedTextField(
                        value = group,
                        onValueChange = { group = it },
                        label = { Text("Group") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                }
                OutlinedTextField(
                    value = sni,
                    onValueChange = { sni = it },
                    label = { Text("SNI Hostname (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (protocol == ProtocolType.WEBSOCKET || protocol == ProtocolType.WEBSOCKET_TLS) {
                    OutlinedTextField(
                        value = wsPath,
                        onValueChange = { wsPath = it },
                        label = { Text("WebSocket Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username / Method (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it; secretTouched = true },
                    label = {
                        Text(if (initial != null && initial.encryptedSecret.isNotEmpty()) "Secret (leave blank to keep)" else "Password / UUID / Key")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Use TLS (strict verification)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useTls, onCheckedChange = { useTls = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = (initial ?: ServerEntity(name = "", host = "", port = 443, protocol = protocol.name)).copy(
                        name = name.trim().ifBlank { "${host.trim()}:${port.toInt()}" },
                        host = host.trim(),
                        port = port.toInt(),
                        protocol = protocol.name,
                        countryCode = country.ifBlank { "UN" },
                        groupName = group.trim().ifBlank { "Manual" },
                        sniHost = sni.trim(),
                        wsPath = wsPath.trim().ifBlank { "/" },
                        useTls = useTls,
                        verifyCertificate = true,
                        username = username.trim(),
                    )
                    onSave(entity, if (secretTouched) secret else null)
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                modifier = Modifier.testTag("save_server_confirm_button"),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun QuickServerPickerDialog(
    servers: List<ServerEntity>,
    selectedServerId: Long?,
    onSelect: (Long) -> Unit,
    onAddServer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Quick Server Selection") },
        text = {
            if (servers.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No servers added yet. Add an authorized server to establish a tunnel.")
                    Button(onClick = { onDismiss(); onAddServer() }) { Text("Add Server") }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(servers, key = { it.id }) { srv ->
                        val protocol = ProtocolType.entries.find { it.name == srv.protocol } ?: ProtocolType.HTTP_PROXY
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(srv.id); onDismiss() },
                            shape = RoundedCornerShape(12.dp),
                            color = NavyDeepest,
                            border = BorderStroke(
                                if (srv.id == selectedServerId) 1.5.dp else 1.dp,
                                if (srv.id == selectedServerId) CyanGlow else NavyBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(srv.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ProtocolBadge(protocol)
                                        Spacer(Modifier.width(6.dp))
                                        Text("${srv.host}:${srv.port}", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                                Text(FormatUtils.formatLatency(srv.lastLatencyMs), style = MonoTextStyle, color = CyanGlow)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ImportPasteDialog(
    onPreview: (raw: String, passphrase: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var raw by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Import Config / Share URI") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a .drcfg JSON, WireGuard .conf, vmess://, vless://, trojan://, ss://, or hy2:// link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it },
                    label = { Text("Config Content / URI") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("import_paste_input"),
                    textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase (if encrypted .drcfg)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onPreview(raw, passphrase.ifBlank { null }); onDismiss() },
                enabled = raw.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
            ) { Text("Preview Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ImportPreviewDialog(
    preview: ImportPreview,
    onUnlockEncrypted: (passphrase: String) -> Unit,
    onConfirm: (ImportPreview) -> Unit,
    onDismiss: () -> Unit,
) {
    var unlockKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    val needsUnlock = preview.isEncrypted && !preview.isValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        needsUnlock -> Icons.Rounded.Lock
                        preview.isValid -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.Warning
                    },
                    contentDescription = null,
                    tint = when {
                        needsUnlock -> CyanGlow
                        preview.isValid -> EmeraldActive
                        else -> AmberWarn
                    },
                )
                Spacer(Modifier.width(8.dp))
                Text(if (needsUnlock) "Unlock Encrypted .drcfg" else "Import Preview")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyValueRow("Format", preview.detectedFormat, CyanGlow)
                if (!needsUnlock) {
                    KeyValueRow("Protocol", preview.protocol.shortName)
                    KeyValueRow("Name", preview.name.ifBlank { "—" })
                    KeyValueRow("Endpoint", "${preview.host.ifBlank { "—" }}:${preview.port}")
                    if (preview.sni.isNotBlank()) KeyValueRow("SNI", preview.sni)
                    KeyValueRow("Credentials", if (preview.secretPresent) "Present (will encrypt)" else "None")
                }
                if (needsUnlock) {
                    Text(
                        "Enter the passphrase used when this file was exported. Decryption happens locally in memory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = unlockKey,
                        onValueChange = { unlockKey = it },
                        label = { Text("Decryption Passphrase / Ultra Key") },
                        minLines = 1,
                        maxLines = 4,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKey) "Hide passphrase" else "Show passphrase",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unlock_passphrase_input"),
                    )
                    if (unlockKey.isNotEmpty()) {
                        Text(
                            text = "${unlockKey.length} chars entered",
                            style = MonoTextStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (preview.errors.isNotEmpty()) {
                    preview.errors.forEach { e ->
                        Text("• $e", color = CoralError, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (preview.missingFields.isNotEmpty()) {
                    Text("Missing fields: ${preview.missingFields.joinToString(", ")}", color = CoralError, style = MaterialTheme.typography.bodySmall)
                }
                if (preview.warnings.isNotEmpty()) {
                    preview.warnings.forEach { w ->
                        Text("⚠ $w", color = AmberWarn, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (needsUnlock) {
                Button(
                    onClick = { onUnlockEncrypted(unlockKey) },
                    enabled = unlockKey.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    modifier = Modifier.testTag("unlock_import_button"),
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock")
                }
            } else {
                Button(
                    onClick = { onConfirm(preview) },
                    enabled = preview.isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                ) { Text("Import & Save") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ExportEncryptDialog(
    configName: String,
    onExport: (passphrase: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var encryptEnabled by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var copiedHint by remember { mutableStateOf(false) }

    val mismatch = encryptEnabled && confirmPassphrase.isNotEmpty() && passphrase != confirmPassphrase
    val canConfirm = if (encryptEnabled) {
        passphrase.length >= 6 && passphrase == confirmPassphrase
    } else true

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (encryptEnabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = if (encryptEnabled) EmeraldActive else AmberWarn,
                )
                Spacer(Modifier.width(8.dp))
                Text(if (encryptEnabled) "Encrypted Export" else "Unencrypted Export")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypt with AES-256-GCM", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Protects config & credentials privately",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = encryptEnabled,
                        onCheckedChange = { encryptEnabled = it },
                        modifier = Modifier.testTag("export_encrypt_toggle"),
                    )
                }

                if (encryptEnabled) {
                    val entropy = PasswordCrypto.estimateEntropyBits(passphrase)
                    Text(
                        "Export '$configName' using PBKDF2-HMAC-SHA256 (600,000 rounds, 64B salt) + Dual-Layer AES-256-GCM with header-bound AAD. Droid Tunnel never stores your key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it; copiedHint = false },
                        label = { Text("Ultra Key / Passphrase (min 6 chars)") },
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase",
                                )
                            }
                        },
                        textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                        minLines = 1,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_passphrase_input"),
                    )
                    if (passphrase.isNotEmpty()) {
                        Text(
                            text = "${passphrase.length} chars • ~$entropy bits input entropy • AES-256-GCM",
                            style = MonoTextStyle.copy(fontSize = 10.sp),
                            color = if (entropy >= 128) EmeraldActive else AmberWarn,
                        )
                    }
                    OutlinedTextField(
                        value = confirmPassphrase,
                        onValueChange = { confirmPassphrase = it },
                        label = { Text("Confirm Passphrase") },
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = mismatch,
                        textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_passphrase_confirm_input"),
                    )
                    if (mismatch) {
                        Text("Passphrases do not match.", color = CoralError, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val generated = PasswordCrypto.generateStrongPassphrase(PasswordCrypto.DEFAULT_ULTRA_KEY_LENGTH)
                                passphrase = generated
                                confirmPassphrase = generated
                                showPassphrase = true
                                copiedHint = false
                            },
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("generate_export_key_button"),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generate 2048-Char Key", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                if (passphrase.isNotEmpty()) {
                                    clipboard.setText(AnnotatedString(passphrase))
                                    copiedHint = true
                                }
                            },
                            enabled = passphrase.isNotEmpty(),
                            modifier = Modifier.weight(0.75f),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copiedHint) "Copied" else "Copy")
                        }
                    }
                } else {
                    Text(
                        "Warning: Unencrypted .drcfg files are readable JSON. Passwords and private keys will be automatically stripped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarn,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExport(if (encryptEnabled) passphrase else null)
                    onDismiss()
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_export_button"),
            ) {
                Text(if (encryptEnabled) "Encrypt & Export" else "Export Plaintext")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ExportPreviewDialog(
    fileName: String,
    content: String,
    isEncrypted: Boolean,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Ready: $fileName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isEncrypted) Icons.Rounded.Lock else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (isEncrypted) EmeraldActive else AmberWarn,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isEncrypted) "Dual-Layer AES-256-GCM • 600,000 rounds • AAD protected" else "Unencrypted JSON (credentials stripped)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isEncrypted) EmeraldActive else AmberWarn,
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = NavyDeepest,
                    border = BorderStroke(1.dp, NavyBorder),
                ) {
                    Text(
                        text = content,
                        style = MonoTextStyle.copy(fontSize = 10.sp),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share .drcfg")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun AddSubscriptionDialog(
    onAdd: (name: String, url: String, autoRefresh: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var autoRefresh by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Add Subscription") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("HTTPS Subscription URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-refresh flag", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRefresh, onCheckedChange = { autoRefresh = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, autoRefresh); onDismiss() },
                enabled = url.startsWith("https://", ignoreCase = true),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun SplitTunnelPickerDialog(
    apps: List<InstalledAppInfo>,
    onSave: (List<InstalledAppInfo>) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var localApps by remember(apps) { mutableStateOf(apps) }

    val filtered = remember(localApps, search) {
        if (search.isBlank()) localApps
        else localApps.filter {
            it.appName.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Split Tunnel Apps") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { localApps = localApps.map { it.copy(isSelected = true) } }) { Text("Select All") }
                    TextButton(onClick = { localApps = localApps.map { it.copy(isSelected = false) } }) { Text("Clear All") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    localApps = localApps.map {
                                        if (it.packageName == app.packageName) it.copy(isSelected = !it.isSelected) else it
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = app.isSelected,
                                onCheckedChange = { checked ->
                                    localApps = localApps.map {
                                        if (it.packageName == app.packageName) it.copy(isSelected = checked) else it
                                    }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(localApps); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
            ) { Text("Save Profile") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun LogsViewerDialog(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Engine Logs (${logs.size})")
                OutlinedButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        },
        text = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 380.dp),
                shape = RoundedCornerShape(10.dp),
                color = NavyDeepest,
                border = BorderStroke(1.dp, NavyBorder),
            ) {
                if (logs.isEmpty()) {
                    Text(
                        "No logs captured yet.",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(logs.reversed(), key = { it.id }) { entry ->
                            Text(
                                text = "[${entry.timestamp}] ${entry.level.label}/${entry.tag}: ${entry.message}",
                                style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Normal),
                                color = when (entry.level.label) {
                                    "ERR" -> CoralError
                                    "WRN" -> AmberWarn
                                    "INF" -> EmeraldActive
                                    else -> CyanGlow
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
