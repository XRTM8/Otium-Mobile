package com.otium.lab.ui.settings.components

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.beam.BeamLanDiscovery
import com.otium.lab.beam.DiscoveredDesktop
import com.otium.lab.core.extensions.appContainer
import kotlinx.coroutines.launch

@Composable
fun BeamSyncCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val beamClient = remember(context) { context.appContainer().beamClient }
    val connected by beamClient.connected.collectAsState()
    val prefs = remember(context) { context.getSharedPreferences("otium_beam_prefs", Context.MODE_PRIVATE) }

    var discovered by remember { mutableStateOf<List<DiscoveredDesktop>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var selectedPc by remember { mutableStateOf<DiscoveredDesktop?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var uriInput by remember { mutableStateOf("") }
    var showManualUri by remember { mutableStateOf(false) }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val scanned = result.contents?.trim().orEmpty()
        if (scanned.startsWith("otium-beams://", ignoreCase = true) ||
            scanned.startsWith("otium-beam://", ignoreCase = true)
        ) {
            uriInput = scanned
            beamClient.connect(scanned)
        }
    }

    fun scanLan() {
        scope.launch {
            isScanning = true
            discovered = BeamLanDiscovery.discover()
            if (selectedPc == null) {
                selectedPc = discovered.firstOrNull()
            }
            isScanning = false
        }
    }

    LaunchedEffect(connected) {
        if (!connected && discovered.isEmpty()) {
            scanLan()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (connected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.beam_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (connected) R.string.beam_connected_desktop
                            else R.string.beam_pair_subtitle
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!connected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val options = ScanOptions().apply {
                                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    setPrompt(context.getString(R.string.beam_pair_subtitle))
                                    setBeepEnabled(false)
                                    setOrientationLocked(true)
                                }
                                qrLauncher.launch(options)
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR", modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = { scanLan() }, enabled = !isScanning, modifier = Modifier.size(40.dp)) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.beam_refresh_lan), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }

            if (!connected) {
                if (discovered.isNotEmpty() && !showManualUri) {
                    discovered.forEach { pc ->
                        val isSelected = selectedPc?.ip == pc.ip && selectedPc?.port == pc.port
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedPc = pc }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${pc.deviceName} (${pc.ip}:${pc.port})",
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

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_pin_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val pc = selectedPc ?: return@Button
                            val scheme = if (pc.tlsEnabled) "otium-beams" else "otium-beam"
                            val params = buildList {
                                add("pin=${pinInput.trim()}")
                                if (pc.certFingerprintSha256.length == 64) add("fp=${pc.certFingerprintSha256}")
                            }.joinToString("&")
                            prefs.edit().putString("last_ip", pc.ip).putString("last_port", pc.port.toString()).apply()
                            beamClient.connect("$scheme://${pc.ip}:${pc.port}?$params")
                        },
                        enabled = selectedPc != null && pinInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.beam_connect))
                    }
                } else {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = uriInput,
                            onValueChange = { uriInput = it },
                            placeholder = { Text("otium-beams://192.168.x.x:8765?pin=...&fp=...", maxLines = 1) },
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = {
                            val clean = uriInput.trim()
                            if (clean.isNotBlank()) beamClient.connect(clean)
                        },
                        enabled = uriInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.beam_connect))
                    }
                }

                if (discovered.isNotEmpty()) {
                    TextButton(
                        onClick = { showManualUri = !showManualUri },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            if (showManualUri) "العودة للاكتشاف التلقائي" else "لصق رابط يدويًا",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { beamClient.disconnect() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.otium.lab.R.string.beam_disconnect))
                }
            }
        }
    }
}
