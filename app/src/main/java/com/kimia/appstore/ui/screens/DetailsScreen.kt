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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimia.appstore.R
import com.kimia.appstore.catalog.VersionComparator
import com.kimia.appstore.data.DownloadStatus
import com.kimia.appstore.data.InstallationMethod
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.AppIcon
import com.kimia.appstore.ui.components.EmptyState
import com.kimia.appstore.ui.components.SectionTitle
import com.kimia.appstore.util.Formats

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(appId: String, viewModel: StoreViewModel, onBack: () -> Unit) {
    val entries by viewModel.entries.collectAsState()
    val installed by viewModel.installed.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val entry = entries.firstOrNull { it.app.id == appId }
    var confirmRoot by remember { mutableStateOf(false) }
    if (entry == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.applications)) }, navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
            EmptyState(stringResource(R.string.loading))
        }
        return
    }
    val installedApp = installed.firstOrNull { it.packageName == entry.app.packageName }
    val release = entry.release
    val asset = entry.selectedAsset
    val versionDownloads = downloads.filter { it.appId == entry.app.id && it.version == release?.tag }
    val activeDownload = versionDownloads.firstOrNull { it.isActive }
    val recoverableDownload = versionDownloads.firstOrNull {
        it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
    }
    val downloaded = versionDownloads.firstOrNull { it.status == DownloadStatus.SUCCESSFUL }
    val isUpdate = installedApp != null && release != null && VersionComparator.isNewer(entry.app.versionName ?: release.tag, installedApp.versionName)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(entry.app.name) },
            navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
            actions = {
                TextButton(onClick = { viewModel.loadCatalog(force = true) }) { Text(stringResource(R.string.refresh)) }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(entry, 88.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.app.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(entry.app.category, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when {
                                installedApp != null -> stringResource(R.string.installed_version) + " ${installedApp.versionName}"
                                else -> stringResource(R.string.not_installed)
                            },
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (entry.error != null) {
                item { Text(entry.error ?: "", color = MaterialTheme.colorScheme.error) }
            }
            item {
                SectionTitle(stringResource(R.string.category))
                Text(entry.app.description.ifBlank { entry.app.name })
            }
            if (entry.app.features.isNotEmpty()) {
                item {
                    SectionTitle(stringResource(R.string.features))
                    entry.app.features.forEach { feature -> Text("• $feature", modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            if (entry.app.screenshotUrls.isNotEmpty()) {
                item {
                    SectionTitle(stringResource(R.string.screenshots))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(entry.app.screenshotUrls) { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = entry.app.name,
                                modifier = Modifier.width(220.dp).height(140.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
            item {
                SectionTitle(stringResource(R.string.release_notes))
                InfoRow(stringResource(R.string.version), entry.app.versionName ?: release?.tag ?: stringResource(R.string.unknown))
                InfoRow(stringResource(R.string.release_date), Formats.date(release?.publishedAt))
                InfoRow(stringResource(R.string.file_size), asset?.let { Formats.bytes(it.size) } ?: stringResource(R.string.unknown))
                InfoRow(stringResource(R.string.supported_android), androidVersion(entry.app.minSdk))
                InfoRow(stringResource(R.string.supported_abis), entry.app.supportedAbis.joinToString().ifBlank { "all / universal" })
                InfoRow(stringResource(R.string.release_channel), if (entry.app.channel.name == "BETA") stringResource(R.string.channel_beta) else stringResource(R.string.channel_stable))
                Spacer(Modifier.height(8.dp))
                Text(release?.body?.ifBlank { stringResource(R.string.no_release_description) } ?: stringResource(R.string.release_unavailable))
            }
            item {
                SectionTitle(stringResource(R.string.release_history))
                if (entry.history.isEmpty()) {
                    TextButton(onClick = { viewModel.loadHistory(entry.app.id) }) { Text(stringResource(R.string.release_history)) }
                } else {
                    entry.history.take(10).forEach { item ->
                        Text("${item.tag} · ${Formats.date(item.publishedAt)}${if (item.prerelease) " · Beta" else ""}", modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                if (release == null || asset == null) {
                    Button(enabled = false, onClick = {}) { Text(stringResource(R.string.no_release)) }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.loadCatalog(force = true) }) { Text(stringResource(R.string.retry)) }
                } else if (activeDownload != null) {
                    Text("${activeDownload.appName}: ${(activeDownload.progress * 100).toInt()}%")
                    LinearProgressIndicator(progress = { activeDownload.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.pauseDownload(activeDownload.id) }) { Text(stringResource(R.string.pause)) }
                        Button(onClick = { viewModel.cancelDownload(activeDownload.id) }) { Text(stringResource(R.string.cancel)) }
                    }
                } else if (recoverableDownload != null) {
                    Button(onClick = { viewModel.resumeDownload(recoverableDownload.id) }) {
                        Text(if (recoverableDownload.status == DownloadStatus.FAILED) stringResource(R.string.retry_download) else stringResource(R.string.resume))
                    }
                } else if (downloaded != null) {
                    Button(onClick = {
                        if (settings.installationMethod == InstallationMethod.ROOT) confirmRoot = true else viewModel.installDownload(downloaded)
                    }) {
                        Text(if (isUpdate) stringResource(R.string.update) else stringResource(R.string.install))
                    }
                } else {
                    Button(onClick = { viewModel.download(entry.app, release, asset) }) {
                        Text(if (isUpdate) stringResource(R.string.update) else stringResource(R.string.download))
                    }
                }
            }
        }
    }
    if (confirmRoot) {
        AlertDialog(
            onDismissRequest = { confirmRoot = false },
            title = { Text(stringResource(R.string.root_install)) },
            text = { Text(stringResource(R.string.root_install_confirm)) },
            confirmButton = { Button(onClick = { confirmRoot = false; downloaded?.let(viewModel::installDownload) }) { Text(stringResource(R.string.root_install)) } },
            dismissButton = { TextButton(onClick = { confirmRoot = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
    }
}

private fun androidVersion(api: Int): String = when (api) {
    29 -> "Android 10+"
    30 -> "Android 11+"
    31, 32 -> "Android 12+"
    33 -> "Android 13+"
    34 -> "Android 14+"
    35 -> "Android 15+"
    else -> "API $api+"
}
