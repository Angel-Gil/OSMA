package com.osma.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.AppUpdateInfo
import com.osma.app.domain.model.UpdateDownloadState

@Composable
fun UpdateAvailableDialog(
    updateInfo: AppUpdateInfo,
    downloadState: UpdateDownloadState,
    onDownloadClick: () -> Unit,
    onInstallClick: () -> Unit,
    onOpenBrowserClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_dialog_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(
                        R.string.update_dialog_versions,
                        updateInfo.currentVersion,
                        updateInfo.latestTag
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (updateInfo.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = updateInfo.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                when (downloadState) {
                    is UpdateDownloadState.Idle -> Unit
                    is UpdateDownloadState.Downloading -> {
                        Text(
                            text = stringResource(R.string.update_downloading, downloadState.progressPercent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { downloadState.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is UpdateDownloadState.Verifying -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.update_verifying),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    is UpdateDownloadState.WaitingInstallPermission -> {
                        Text(
                            text = "Activa «Permitir desde esta fuente» para OSMA y al volver se instalará automáticamente.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is UpdateDownloadState.Installing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Preparando instalación…",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        val messageRes = if (downloadState.verifiedSha256) {
                            R.string.update_ready_verified
                        } else {
                            R.string.update_ready_unverified
                        }
                        Text(
                            text = stringResource(messageRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloading,
                is UpdateDownloadState.Verifying,
                is UpdateDownloadState.Installing -> Unit
                is UpdateDownloadState.WaitingInstallPermission -> {
                    TextButton(onClick = onInstallClick) {
                        Text("Dar permiso")
                    }
                }
                is UpdateDownloadState.ReadyToInstall -> {
                    TextButton(onClick = onInstallClick) {
                        Text(stringResource(R.string.update_install_action))
                    }
                }
                is UpdateDownloadState.Error -> {
                    TextButton(onClick = onOpenBrowserClick) {
                        Text(stringResource(R.string.update_open_browser))
                    }
                }
                is UpdateDownloadState.Idle -> {
                    TextButton(onClick = onDownloadClick) {
                        Text(stringResource(R.string.update_download_action))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.update_later))
            }
        }
    )
}
