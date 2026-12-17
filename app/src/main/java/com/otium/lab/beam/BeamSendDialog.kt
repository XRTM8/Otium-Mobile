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
    var pinInput by remember { mutableStateOf(prefs.getString("last_pin", "") ?: "") }
    var includeAnnotations by remember { mutableStateOf(true) }

    val allDocs = remember(uri, title, lastPage, extraDocs) {
        if (extraDocs.isNotEmpty()) extraDocs else listOf(Triple(uri, title, lastPage))
    }
    var batchIndex by remember { mutableIntStateOf(0) }
    var batchRunning by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        beamClient.resetTransferState()
        isScanning = true
        discovered = BeamLanDiscovery.discover()
        if (ipInput.isBlank() && discovered.isNotEmpty()) {
            ipInput = discovered.first().ip
            portInput = discovered.first().port.toString()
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
                            ipInput = pc.ip; portInput = pc.port.toString()
                        }
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("${pc.deviceName} (${pc.ip}:${pc.port})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ipInput, onValueChange = { ipInput = it }, label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_ip_label)) }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(value = portInput, onValueChange = { portInput = it }, label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_port_label)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = pinInput, onValueChange = { pinInput = it }, label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_pin_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                    prefs.edit().putString("last_ip", ip).putString("last_port", port.toString()).putString("last_pin", pin).apply()
                    scope.launch {
                        batchRunning = true
                        for ((idx, item) in allDocs.withIndex()) {
                            batchIndex = idx
                            val ok = beamClient.uploadPdf(context, ip, port, pin, item.first, item.second, item.third, includeAnnotations)
                            if (!ok) break
                        }
                        batchRunning = false
                    }
                },
                enabled = !isUploading && ipInput.isNotBlank() && pinInput.isNotBlank()
            ) { Text(androidx.compose.ui.res.stringResource(if (transferState is BeamTransferState.Success) com.otium.lab.R.string.beam_send_again else com.otium.lab.R.string.beam_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !batchRunning && transferState !is BeamTransferState.Uploading) {
                Text(androidx.compose.ui.res.stringResource(if (transferState is BeamTransferState.Success) com.otium.lab.R.string.done else com.otium.lab.R.string.cancel))
            }
        }
    )
}
