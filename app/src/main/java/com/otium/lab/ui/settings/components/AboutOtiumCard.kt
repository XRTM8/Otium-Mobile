package com.otium.lab.ui.settings.components

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.BuildConfig
import com.otium.lab.R
import com.otium.lab.update.UpdateState

@Composable
fun AboutOtiumCard(
    updateState: UpdateState,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showTechDetails by remember { mutableStateOf(false) }
    var triggeredManualCheck by remember { mutableStateOf(false) }
    val isChecking = updateState is UpdateState.Checking

    LaunchedEffect(updateState) {
        if (!triggeredManualCheck) return@LaunchedEffect
        when (updateState) {
            is UpdateState.UpToDate -> {
                triggeredManualCheck = false
                Toast.makeText(context, context.getString(R.string.update_up_to_date, updateState.currentVersion), Toast.LENGTH_SHORT).show()
            }
            is UpdateState.Available -> {
                triggeredManualCheck = false
                Toast.makeText(context, context.getString(R.string.update_available_toast, updateState.update.version), Toast.LENGTH_LONG).show()
            }
            is UpdateState.Error -> {
                triggeredManualCheck = false
                Toast.makeText(context, updateState.message, Toast.LENGTH_SHORT).show()
            }
            else -> Unit
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.about_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = stringResource(R.string.about_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp).clickable(enabled = !isChecking) {
                            triggeredManualCheck = true
                            onCheckUpdates()
                        }
                    ) {
                        Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                            if (isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.check_updates), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.clickable { showTechDetails = true }
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                    Text(text = stringResource(R.string.privacy_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(text = stringResource(R.string.privacy_value), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF10B981))
            }
        }
    }

    if (showTechDetails) {
        AlertDialog(
            onDismissRequest = { showTechDetails = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.tech_specs_title), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TechSpecRow(stringResource(R.string.spec_version), "v${BuildConfig.VERSION_NAME}")
                    TechSpecRow(stringResource(R.string.spec_ui), "Kotlin + Jetpack Compose")
                    TechSpecRow(stringResource(R.string.spec_search), "Rust Native Bridge")
                    TechSpecRow(stringResource(R.string.spec_arch), Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a")
                }
            },
            confirmButton = { TextButton(onClick = { showTechDetails = false }) { Text(stringResource(R.string.close)) } }
        )
    }
}

@Composable
private fun TechSpecRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
