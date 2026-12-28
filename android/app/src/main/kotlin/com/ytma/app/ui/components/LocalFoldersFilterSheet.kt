package com.ytma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.FolderFilterMode
import com.ytma.app.domain.model.LocalFolderFilterConfig
import com.ytma.app.domain.model.LocalFolderSummary
import com.ytma.app.domain.model.LocalLibraryFilter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LocalFoldersFilterSheet(
    config: LocalFolderFilterConfig,
    discoveredFolders: List<LocalFolderSummary>,
    accentColor: Color,
    onSelectMode: (FolderFilterMode) -> Unit,
    onToggleFolder: (String) -> Unit,
    onAddCustomRule: (String) -> Unit,
    onToggleHideShortClips: (Boolean) -> Unit,
    onApplyVoiceNotesPreset: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var customPathInput by remember { mutableStateOf("") }
    val activeRules = if (config.mode == FolderFilterMode.WHITELIST) {
        config.whitelistFolders
    } else {
        config.blacklistFolders
    }
    val extraRules = activeRules.filter { rule ->
        discoveredFolders.none { it.folderPath.equals(rule, ignoreCase = true) }
    }.sorted()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Carpetas locales",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = onReset) { Text("Restablecer", color = accentColor) }
            }

            Text(
                text = if (config.mode == FolderFilterMode.WHITELIST) {
                    "Lista blanca: solo se mostrarán las carpetas marcadas."
                } else {
                    "Lista negra: se ocultarán las carpetas marcadas y sus subcarpetas."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FolderFilterMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.mode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.labelEs) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ocultar audios cortos (< ${config.minDurationSeconds} s)",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = config.hideShortClips, onCheckedChange = onToggleHideShortClips)
            }

            OutlinedButton(onClick = onApplyVoiceNotesPreset, modifier = Modifier.fillMaxWidth()) {
                Text("Excluir notas de voz, alarmas y tonos")
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customPathInput,
                    onValueChange = { customPathInput = it },
                    placeholder = { Text("Ej. Music/FLAC") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        onAddCustomRule(customPathInput)
                        customPathInput = ""
                    },
                    enabled = customPathInput.isNotBlank()
                ) {
                    Text("Añadir", color = accentColor)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            if (discoveredFolders.isEmpty() && extraRules.isEmpty()) {
                Text(
                    text = "Escanea la música del teléfono para ver las carpetas detectadas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                discoveredFolders.forEach { folder ->
                    val isChecked = activeRules.any { rule ->
                        LocalLibraryFilter.matchesFolderRule(folder.folderPath, rule)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = isChecked, onCheckedChange = { onToggleFolder(folder.folderPath) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val flacSuffix = if (folder.losslessCount > 0) " · ${folder.losslessCount} FLAC/Lossless" else ""
                            Text(
                                text = "${folder.folderPath} · ${folder.trackCount} pistas$flacSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (extraRules.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Reglas manuales",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    extraRules.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = true, onCheckedChange = { onToggleFolder(rule) })
                            Text(
                                text = rule,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
