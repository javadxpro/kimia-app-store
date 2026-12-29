package com.kimia.appstore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimia.appstore.BuildConfig
import com.kimia.appstore.R
import com.kimia.appstore.data.AccentColor
import com.kimia.appstore.data.DownloadLocation
import com.kimia.appstore.data.InstallationMethod
import com.kimia.appstore.data.ThemeMode
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.SectionTitle
import com.kimia.appstore.util.Formats

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: StoreViewModel) {
    val settings by viewModel.settings.collectAsState()
    val rootStatus by viewModel.rootStatus.collectAsState()
    var registryUrl by rememberSaveable(settings.registryUrl) { mutableStateOf(settings.registryUrl) }
    val storage = viewModel.storageInfo()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium) }
        item {
            SettingsCard {
                SettingsDropdown(
                    title = stringResource(R.string.settings_language),
                    selected = settings.language,
                    options = listOf("en" to stringResource(R.string.english), "fa" to stringResource(R.string.persian)),
                    onSelect = { language -> viewModel.updateSettings { current -> current.copy(language = language) } },
                )
                HorizontalDivider()
                SettingsDropdown(
                    title = stringResource(R.string.theme),
                    selected = settings.theme,
                    options = listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                    ),
                    onSelect = { viewModel.updateSettings { current -> current.copy(theme = it) } },
                )
                HorizontalDivider()
                SettingsDropdown(
                    title = stringResource(R.string.accent_color),
                    selected = settings.accent,
                    options = listOf(
                        AccentColor.PURPLE to "Purple", AccentColor.BLUE to "Blue", AccentColor.TEAL to "Teal",
                        AccentColor.ORANGE to "Orange", AccentColor.PINK to "Pink",
                    ),
                    onSelect = { viewModel.updateSettings { current -> current.copy(accent = it) } },
                )
            }
        }
        item {
            SettingsCard {
                SettingsDropdown(
                    title = stringResource(R.string.installation_method),
                    selected = settings.installationMethod,
                    options = listOf(
                        InstallationMethod.AUTOMATIC to stringResource(R.string.method_automatic),
                        InstallationMethod.STANDARD to stringResource(R.string.method_standard),
                        InstallationMethod.ROOT to stringResource(R.string.method_root),
                    ),
                    onSelect = { viewModel.updateSettings { current -> current.copy(installationMethod = it) } },
                )
                HorizontalDivider()
                Text(stringResource(R.string.automatic_install_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                SettingsDropdown(
                    title = stringResource(R.string.download_location),
                    selected = settings.downloadLocation,
                    options = listOf(
                        DownloadLocation.APP_PRIVATE to stringResource(R.string.location_app),
                        DownloadLocation.PUBLIC to stringResource(R.string.location_public),
                    ),
                    onSelect = { viewModel.updateSettings { current -> current.copy(downloadLocation = it) } },
                )
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.automatic_updates), modifier = Modifier.weight(1f))
                    Switch(checked = settings.automaticUpdates, onCheckedChange = { viewModel.updateSettings { current -> current.copy(automaticUpdates = it) } })
                }
                HorizontalDivider()
                Text(
                    when {
                        rootStatus.granted -> stringResource(R.string.root_granted)
                        rootStatus.available -> stringResource(R.string.root_available) + " · " + stringResource(R.string.root_not_granted)
                        else -> stringResource(R.string.root_unavailable)
                    },
                    color = if (rootStatus.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { viewModel.refreshRootStatus() }) { Text(stringResource(R.string.refresh)) }
            }
        }
        item {
            SettingsCard {
                SectionTitle(stringResource(R.string.registry_url))
                OutlinedTextField(
                    value = registryUrl,
                    onValueChange = { registryUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.registry_url_hint)) },
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { viewModel.saveRegistry(registryUrl) }) { Text(stringResource(R.string.save)) }
            }
        }
        item {
            SettingsCard {
                SectionTitle(stringResource(R.string.cache))
                Text(stringResource(R.string.clear_cache))
                Spacer(Modifier.height(8.dp))
                Button(onClick = { viewModel.clearCache(); viewModel.loadCatalog(force = true) }) { Text(stringResource(R.string.clear_cache)) }
                HorizontalDivider()
                SectionTitle(stringResource(R.string.storage))
                Text(stringResource(R.string.total_storage) + ": " + (storage?.let { Formats.bytes(it.totalBytes) } ?: stringResource(R.string.storage_unavailable)))
                Text(stringResource(R.string.available_storage) + ": " + (storage?.let { Formats.bytes(it.availableBytes) } ?: stringResource(R.string.storage_unavailable)))
                storage?.appBytes?.let { Text(stringResource(R.string.installed) + ": " + Formats.bytes(it)) }
            }
        }
        item {
            SettingsCard {
                SectionTitle(stringResource(R.string.update_history))
                val history = viewModel.updateHistory().takeLast(5).reversed()
                if (history.isEmpty()) Text(stringResource(R.string.no_updates))
                history.forEach { record -> Text("${record.packageName}: ${record.fromVersion} → ${record.toVersion}") }
            }
        }
        item {
            SettingsCard {
                SectionTitle(stringResource(R.string.about))
                Text(stringResource(R.string.about_text))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.version_info) + ": ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun <T> SettingsDropdown(
    title: String,
    selected: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { expanded = true }) {
            Text(stringResource(R.string.select))
            androidx.compose.material3.Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option.second) }, onClick = { expanded = false; onSelect(option.first) })
            }
        }
    }
}
