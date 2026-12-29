package com.otium.lab.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.beam.DiscoveredDesktop

@Composable
internal fun BeamPairingForm(
    discovered: List<DiscoveredDesktop>,
    selectedPc: DiscoveredDesktop?,
    pinInput: String,
    uriInput: String,
    showManualUri: Boolean,
    onSelectPc: (DiscoveredDesktop) -> Unit,
    onPinChange: (String) -> Unit,
    onUriChange: (String) -> Unit,
    onToggleManualUri: () -> Unit,
    onConnectSelected: () -> Unit,
    onConnectUri: () -> Unit
) {
    val mutedButtonColors = ButtonDefaults.buttonColors(
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    )

    if (discovered.isNotEmpty() && !showManualUri) {
        discovered.forEach { pc ->
            val isSelected = selectedPc?.ip == pc.ip && selectedPc?.port == pc.port
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPc(pc) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(text = "${pc.deviceName} (${pc.ip}:${pc.port})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (pc.tlsEnabled) {
                        Icon(Icons.Rounded.Lock, contentDescription = "TLS", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
        OutlinedTextField(
            value = pinInput,
            onValueChange = { onPinChange(it.filter { ch -> ch.isDigit() }.take(8)) },
            label = { Text(stringResource(R.string.beam_pin_label)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = onConnectSelected,
            enabled = selectedPc != null && pinInput.isNotBlank(),
            colors = mutedButtonColors,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.beam_connect))
        }
    } else {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = uriInput,
                onValueChange = onUriChange,
                placeholder = { Text("otium-beams://192.168.x.x:8765?pin=...&fp=...", maxLines = 1) },
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(
            onClick = onConnectUri,
            enabled = uriInput.isNotBlank(),
            colors = mutedButtonColors,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.beam_connect))
        }
    }
    if (discovered.isNotEmpty()) {
        TextButton(onClick = onToggleManualUri, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
            Text(if (showManualUri) "العودة للاكتشاف التلقائي" else "لصق رابط يدويًا", style = MaterialTheme.typography.labelSmall)
        }
    }
}
