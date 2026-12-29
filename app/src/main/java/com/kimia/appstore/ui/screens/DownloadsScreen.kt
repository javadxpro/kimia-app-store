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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimia.appstore.R
import com.kimia.appstore.data.DownloadItem
import com.kimia.appstore.data.DownloadStatus
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.EmptyState
import com.kimia.appstore.util.Formats

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(viewModel: StoreViewModel) {
    val downloads by viewModel.downloads.collectAsState()
    var cancelId by remember { mutableStateOf<Long?>(null) }
    var deleteId by remember { mutableStateOf<Long?>(null) }
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.downloads)) },
            actions = {
                IconButton(onClick = { viewModel.refreshInstalled() }) { Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.refresh)) }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (downloads.isEmpty()) item { EmptyState(stringResource(R.string.downloads), stringResource(R.string.no_downloaded_apk)) }
            items(downloads, key = { it.id }) { item ->
                DownloadCard(
                    item = item,
                    onPause = { viewModel.pauseDownload(item.id) },
                    onResume = { viewModel.resumeDownload(item.id) },
                    onCancel = { cancelId = item.id },
                    onRetry = { viewModel.retryDownload(item.id) },
                    onInstall = { viewModel.installDownload(item) },
                    onDelete = { deleteId = item.id },
                )
            }
        }
    }
    cancelId?.let { id ->
        AlertDialog(
            onDismissRequest = { cancelId = null },
            title = { Text(stringResource(R.string.cancel)) },
            text = { Text(stringResource(R.string.cancel_download_confirm)) },
            confirmButton = { Button(onClick = { cancelId = null; viewModel.cancelDownload(id) }) { Text(stringResource(R.string.cancel)) } },
            dismissButton = { TextButton(onClick = { cancelId = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(stringResource(R.string.delete_downloaded_file)) },
            text = { Text(stringResource(R.string.download_delete_confirm)) },
            confirmButton = { Button(onClick = { deleteId = null; viewModel.deleteDownload(id) }) { Text(stringResource(R.string.delete_downloaded_file)) } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(item.appName, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("${item.version} · ${statusLabel(item.status)}")
            if (item.totalBytes > 0 || item.isActive) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text("${Formats.bytes(item.bytesSoFar)} ${stringResource(R.string.of)} ${Formats.bytes(item.totalBytes)} · ${Formats.speed(item.speedBytesPerSecond)}")
            }
            item.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (item.status) {
                    DownloadStatus.PENDING, DownloadStatus.RUNNING -> {
                        Button(onClick = onPause) { Text(stringResource(R.string.pause)) }
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                    }
                    DownloadStatus.PAUSED -> {
                        Button(onClick = onResume) { Text(stringResource(R.string.resume)) }
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        Button(onClick = onRetry) { Text(stringResource(R.string.retry_download)) }
                        TextButton(onClick = onDelete) { Text(stringResource(R.string.delete_downloaded_file)) }
                    }
                    DownloadStatus.SUCCESSFUL -> {
                        Button(onClick = onInstall) { Text(stringResource(R.string.open_installer)) }
                        TextButton(onClick = onDelete) { Text(stringResource(R.string.delete_downloaded_file)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.PENDING, DownloadStatus.RUNNING -> stringResource(R.string.download)
    DownloadStatus.PAUSED -> stringResource(R.string.download_paused)
    DownloadStatus.SUCCESSFUL -> stringResource(R.string.download_completed)
    DownloadStatus.FAILED -> stringResource(R.string.download_failed)
    DownloadStatus.CANCELLED -> stringResource(R.string.download_cancelled)
}
