package com.otium.lab.beam

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.otium.lab.core.extensions.appContainer
import kotlinx.coroutines.launch

@Composable
fun BeamSendDialog(
    uri: Uri,
    title: String,
    lastPage: Int = 1,
    extraDocs: List<Triple<Uri, String, Int>> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val beamClient = remember(context) { context.appContainer().beamClient }
    val transferState by beamClient.transferState.collectAsState()
    val prefs = remember(context) { context.getSharedPreferences("otium_beam_prefs", Context.MODE_PRIVATE) }

    var discovered by remember { mutableStateOf<List<DiscoveredDesktop>>(emptyList()) }
    var isScanning by remember { mutableStateOf(true) }
    var ipInput by remember { mutableStateOf(prefs.getString("last_ip", "") ?: "") }
    var portInput by remember { mutableStateOf(prefs.getString("last_port", "8765") ?: "8765") }
    var selectedFingerprint by remember { mutableStateOf("") }
    var showManualFields by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var includeAnnotations by remember { mutableStateOf(true) }
    val deviceId = remember(prefs) {
        prefs.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }
    var savedToken by remember { mutableStateOf(prefs.getString("trusted_token", "") ?: "") }
    val hasTrustedToken = savedToken.isNotBlank() && ipInput.isNotBlank()

    val allDocs = remember(uri, title, lastPage, extraDocs) {
        if (extraDocs.isNotEmpty()) extraDocs else listOf(Triple(uri, title, lastPage))
    }
    var batchIndex by remember { mutableIntStateOf(0) }
    var batchRunning by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        beamClient.resetTransferState()
        isScanning = true
        discovered = BeamLanDiscovery.discover()
        val matched = discovered.firstOrNull { it.ip == ipInput && it.port.toString() == portInput }
            ?: discovered.firstOrNull()
        if (matched != null) {
            ipInput = matched.ip
            portInput = matched.port.toString()
            selectedFingerprint = matched.certFingerprintSha256
        } else {
            showManualFields = true
        }
        isScanning = false
    }

    AlertDialog(
        onDismissRequest = { if (transferState !is BeamTransferState.Uploading) onDismiss() },
        icon = { Icon(Icons.Rounded.Cast, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_send_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = if (allDocs.size > 1) "${allDocs.size} PDF (${batchIndex + 1}/${allDocs.size})" else title
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (isScanning) androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_scanning_lan)
                        else androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_nearby_pcs, discovered.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { scope.launch { isScanning = true; discovered = BeamLanDiscovery.discover(); isScanning = false } }, enabled = !isScanning, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_refresh_lan), modifier = Modifier.size(18.dp))
                    }
                }
                discovered.forEach { pc ->
                    val selected = ipInput == pc.ip && portInput == pc.port.toString()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            ipInput = pc.ip
                            portInput = pc.port.toString()
                            selectedFingerprint = pc.certFingerprintSha256
                        }
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                "${pc.deviceName} (${pc.ip}:${pc.port})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (pc.tlsEnabled) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "TLS",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
                if (discovered.isNotEmpty()) {
                    TextButton(
                        onClick = { showManualFields = !showManualFields },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            if (showManualFields) "إخفاء الإعدادات اليدوية" else "إدخال IP يدويًا",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (showManualFields || discovered.isEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ipInput,
                            onValueChange = {
                                ipInput = it
                                selectedFingerprint = discovered.firstOrNull { pc -> pc.ip == it.trim() }?.certFingerprintSha256.orEmpty()
                            },
                            label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_ip_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it },
                            label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_port_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    label = {
                        Text(
                            if (hasTrustedToken) "PIN (اختياري - الجهاز موثوق)"
                            else androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_pin_label)
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_include_annotations), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = includeAnnotations, onCheckedChange = { includeAnnotations = it })
                }
                when (val st = transferState) {
                    is BeamTransferState.Uploading -> {
                        LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${(st.progress * 100).toInt()}% • ${st.bytesSent / 1024} / ${st.totalBytes / 1024} KB", style = MaterialTheme.typography.labelSmall)
                    }
                    is BeamTransferState.Success -> Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_sent_file, st.fileName), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    is BeamTransferState.Error -> Text(st.message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    BeamTransferState.Idle -> {}
                }
            }
        },
        confirmButton = {
            val isUploading = batchRunning || transferState is BeamTransferState.Uploading
            Button(
                onClick = {
                    val ip = ipInput.trim()
                    val port = portInput.trim().toIntOrNull() ?: 8765
                    val pin = pinInput.trim()
                    prefs.edit().putString("last_ip", ip).putString("last_port", port.toString()).remove("last_pin").apply()
                    val fpToUse = selectedFingerprint.ifEmpty {
                        discovered.firstOrNull { it.ip == ip && it.port == port }?.certFingerprintSha256.orEmpty()
                    }
                    scope.launch {
                        batchRunning = true
                        for ((idx, item) in allDocs.withIndex()) {
                            batchIndex = idx
                            val ok = beamClient.uploadPdf(
                                context = context,
                                ip = ip,
                                port = port,
                                pin = pin,
                                uri = item.first,
                                title = item.second,
                                lastPage = item.third,
                                includeAnnotations = includeAnnotations,
                                certFingerprintSha256 = fpToUse,
                                deviceId = deviceId,
                                deviceToken = savedToken,
                                deviceName = android.os.Build.MODEL ?: "Otium Android",
                                onTokenIssued = { newToken ->
                                    savedToken = newToken
                                    prefs.edit().putString("trusted_token", newToken).apply()
                                }
                            )
                            if (!ok) {
                                if (beamClient.transferState.value is BeamTransferState.Error &&
                                    (beamClient.transferState.value as BeamTransferState.Error).message.contains("401")
                                ) {
                                    savedToken = ""
                                    prefs.edit().remove("trusted_token").apply()
                                }
                                break
                            }
                        }
                        batchRunning = false
                    }
                },
                enabled = !isUploading && ipInput.isNotBlank() && (pinInput.isNotBlank() || hasTrustedToken)
            ) { Text(androidx.compose.ui.res.stringResource(if (transferState is BeamTransferState.Success) com.otium.lab.R.string.beam_send_again else com.otium.lab.R.string.beam_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !batchRunning && transferState !is BeamTransferState.Uploading) {
                Text(androidx.compose.ui.res.stringResource(if (transferState is BeamTransferState.Success) com.otium.lab.R.string.done else com.otium.lab.R.string.cancel))
            }
        }
    )
}
