package com.otium.desktop.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import java.io.File

@Composable
fun DesktopUpdateBanner(
    state: DesktopUpdateState,
    strings: DesktopStrings,
    onDownload: (DesktopUpdateInfo) -> Unit,
    onInstallAndRestart: (File) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        is DesktopUpdateState.Available,
        is DesktopUpdateState.Downloading,
        is DesktopUpdateState.ReadyToInstall -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdateAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        when (state) {
                            is DesktopUpdateState.Available -> {
                                Text(
                                    text = "${strings.updateAvailable}: v${state.update.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            is DesktopUpdateState.Downloading -> {
                                Text(
                                    text = "${strings.downloadingUpdate} (${state.downloadedMb} / ${state.totalMb} ${strings.mbUnit})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                                )
                            }
                            is DesktopUpdateState.ReadyToInstall -> {
                                Text(
                                    text = strings.updateReady,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            else -> {}
                        }
                    }

                    when (state) {
                        is DesktopUpdateState.Available -> {
                            Button(onClick = { onDownload(state.update) }) {
                                Text(strings.downloadNow)
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.dismissLabel)
                            }
                        }
                        is DesktopUpdateState.Downloading -> {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                            }
                        }
                        is DesktopUpdateState.ReadyToInstall -> {
                            Button(onClick = { onInstallAndRestart(state.installerFile) }) {
                                Text(strings.installAndRestart)
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.dismissLabel)
                            }
                        }
                        else -> {}
                    }
                }
            }
        }
        else -> {}
    }
}
