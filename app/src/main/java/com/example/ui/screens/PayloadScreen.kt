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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PayloadTemplateEntity
import com.example.model.HttpHeaderEntry
import com.example.payload.PayloadEngine
import com.example.ui.PayloadEditorState
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeepest

@Composable
fun PayloadScreen(
    state: PayloadEditorState,
    templates: List<PayloadTemplateEntity>,
    selectedServerName: String?,
    onUpdate: ((PayloadEditorState) -> PayloadEditorState) -> Unit,
    onLoadTemplate: (PayloadTemplateEntity) -> Unit,
    onSaveTemplate: () -> Unit,
    onDeleteTemplate: (PayloadTemplateEntity) -> Unit,
    onApplyToServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var newHeaderName by remember { mutableStateOf("") }
    var newHeaderValue by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "Payload Studio",
                subtitle = "Legitimate HTTP CONNECT, proxy headers & WebSocket templates",
            )
        }

        // Easy / Advanced Mode Switcher
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = state.easyMode,
                    onClick = { onUpdate { it.copy(easyMode = true) } },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("payload_mode_easy"),
                ) { Text("Easy Builder") }
                SegmentedButton(
                    selected = !state.easyMode,
                    onClick = { onUpdate { it.copy(easyMode = false) } },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("payload_mode_advanced"),
                ) { Text("Raw Editor") }
            }
        }

        // Name & Actions
        item {
            GlassCard {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = { v -> onUpdate { it.copy(name = v) } },
                    label = { Text("Template Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSaveTemplate,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_payload_template_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = onApplyToServer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("apply_payload_server_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(selectedServerName?.let { "Apply" } ?: "No Server")
                    }
                }
            }
        }

        if (state.easyMode) {
            item {
                GlassCard {
                    Text("Request Line", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("CONNECT", "GET", "POST", "HEAD", "OPTIONS")) { m ->
                            FilterChip(
                                selected = state.method == m,
                                onClick = { onUpdate { it.copy(method = m) } },
                                label = { Text(m) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.target,
                            onValueChange = { v -> onUpdate { it.copy(target = v) } },
                            label = { Text("Request Target") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = state.httpVersion,
                            onValueChange = { v -> onUpdate { it.copy(httpVersion = v) } },
                            label = { Text("Version") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f),
                        )
                    }
                }
            }

            item {
                GlassCard {
                    Text("Headers & Ordering", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    state.headers.forEachIndexed { idx, header ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = header.enabled,
                                onCheckedChange = { checked ->
                                    onUpdate { st ->
                                        val list = st.headers.toMutableList()
                                        list[idx] = header.copy(enabled = checked)
                                        st.copy(headers = list)
                                    }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(header.name, style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                                Text(header.value, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = {
                                    if (idx > 0) onUpdate { st ->
                                        val list = st.headers.toMutableList()
                                        val tmp = list[idx - 1]; list[idx - 1] = list[idx]; list[idx] = tmp
                                        st.copy(headers = list)
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move header up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx < state.headers.lastIndex) onUpdate { st ->
                                        val list = st.headers.toMutableList()
                                        val tmp = list[idx + 1]; list[idx + 1] = list[idx]; list[idx] = tmp
                                        st.copy(headers = list)
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move header down", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    onUpdate { st ->
                                        val list = st.headers.toMutableList().apply { removeAt(idx) }
                                        st.copy(headers = list)
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove header", tint = CoralError.copy(0.85f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newHeaderName,
                            onValueChange = { newHeaderName = it },
                            label = { Text("Header") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = newHeaderValue,
                            onValueChange = { newHeaderValue = it },
                            label = { Text("Value") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f),
                        )
                        IconButton(
                            onClick = {
                                if (newHeaderName.isNotBlank()) {
                                    onUpdate { st ->
                                        st.copy(headers = st.headers + HttpHeaderEntry(newHeaderName.trim(), newHeaderValue.trim(), true))
                                    }
                                    newHeaderName = ""
                                    newHeaderValue = ""
                                }
                            },
                            modifier = Modifier.testTag("add_header_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add header", tint = CyanGlow)
                        }
                    }
                }
            }
        } else {
            item {
                GlassCard {
                    Text("Raw Payload Template", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PayloadEngine.supportedVariables) { (token, _) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = NavyDeepest,
                                border = BorderStroke(1.dp, NavyBorder),
                                modifier = Modifier.clickable {
                                    onUpdate { it.copy(rawPayload = it.rawPayload + token) }
                                },
                            ) {
                                Text(
                                    text = token,
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = CyanGlow,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.rawPayload,
                        onValueChange = { v -> onUpdate { it.copy(rawPayload = v) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .testTag("raw_payload_editor"),
                        textStyle = MonoTextStyle,
                        placeholder = { Text("CONNECT [host_port] [protocol][crlf]Host: [host][crlf][crlf]") },
                    )
                }
            }
        }

        // Validation & Live Preview
        item {
            GlassCard(
                borderColor = if (state.validation.isValid) EmeraldActive.copy(alpha = 0.45f) else CoralError.copy(alpha = 0.55f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (state.validation.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = "Validation status",
                        tint = if (state.validation.isValid) EmeraldActive else CoralError,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.validation.isValid) "Payload Valid" else "Validation Issues",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                state.validation.errors.forEach { err ->
                    Spacer(Modifier.height(4.dp))
                    Text("• $err", style = MaterialTheme.typography.bodySmall, color = CoralError)
                }
                state.validation.warnings.forEach { warn ->
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(warn, style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.previewHost,
                        onValueChange = { v -> onUpdate { it.copy(previewHost = v) } },
                        label = { Text("Preview Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = state.previewPort,
                        onValueChange = { v -> onUpdate { it.copy(previewPort = v.filter { c -> c.isDigit() }) } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = NavyDeepest,
                    border = BorderStroke(1.dp, NavyBorder),
                ) {
                    Text(
                        text = state.validation.renderedPreview.ifBlank { "(empty)" },
                        style = MonoTextStyle.copy(fontSize = 11.sp),
                        color = CyanGlow,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        // Saved Templates & Presets Library
        item {
            SectionHeader(title = "Payload Library", subtitle = "${templates.size} template(s)")
        }
        items(templates, key = { it.id }) { tpl ->
            GlassCard(
                modifier = Modifier.clickable { onLoadTemplate(tpl) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tpl.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${tpl.category}${if (tpl.isPreset) " • Preset" else " • Saved"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = CyanGlow,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tpl.rawPayload,
                            style = MonoTextStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                    if (!tpl.isPreset) {
                        IconButton(onClick = { onDeleteTemplate(tpl) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete template", tint = CoralError.copy(0.85f))
                        }
                    }
                }
            }
        }
    }
}
