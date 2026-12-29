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
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.EmptyState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun InstalledScreen(viewModel: StoreViewModel, onOpenApp: (String) -> Unit) {
    val installed by viewModel.installed.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val updates by viewModel.updates.collectAsState()
    var uninstallPackage by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.installed)) },
            actions = {
                IconButton(onClick = { viewModel.refreshInstalled() }) { Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.refresh)) }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (installed.isEmpty()) item { EmptyState(stringResource(R.string.not_installed), stringResource(R.string.applications)) }
            items(installed, key = { it.packageName }) { app ->
                val entry = entries.firstOrNull { it.app.packageName == app.packageName }
                val update = updates.firstOrNull { it.app.packageName == app.packageName }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(app.name, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("${stringResource(R.string.version)} ${app.versionName} (${app.versionCode})")
                        if (app.storageBytes != null) Text("${stringResource(R.string.storage)}: ${com.kimia.appstore.util.Formats.bytes(app.storageBytes)}")
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { viewModel.launchApp(app.packageName) }) { Text(stringResource(R.string.launch)) }
                            Button(onClick = { viewModel.openAppSettings(app.packageName) }) { Text(stringResource(R.string.app_settings)) }
                            TextButton(onClick = { uninstallPackage = app.packageName }) { Text(stringResource(R.string.uninstall)) }
                        }
                        if (entry != null) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = { onOpenApp(entry.app.id) }) { Text(stringResource(R.string.release_notes)) }
                        }
                        if (update != null) {
                            Button(onClick = { viewModel.download(update.app, update.release, update.asset) }) { Text(stringResource(R.string.update)) }
                        }
                    }
                }
            }
        }
    }
    uninstallPackage?.let { packageName ->
        AlertDialog(
            onDismissRequest = { uninstallPackage = null },
            title = { Text(stringResource(R.string.uninstall)) },
            text = { Text(stringResource(R.string.uninstall_confirm)) },
            confirmButton = {
                Button(onClick = { uninstallPackage = null; viewModel.uninstall(packageName) }) { Text(stringResource(R.string.uninstall)) }
            },
            dismissButton = { TextButton(onClick = { uninstallPackage = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
