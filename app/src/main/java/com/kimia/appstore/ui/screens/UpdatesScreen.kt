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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimia.appstore.R
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.EmptyState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(viewModel: StoreViewModel, onOpenApp: (String) -> Unit) {
    val updates by viewModel.updates.collectAsState()
    val checking by viewModel.checking.collectAsState()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.updates)) },
            actions = {
                IconButton(onClick = { viewModel.checkUpdates() }, enabled = !checking) {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.check_updates))
                }
            },
        )
        if (checking) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.checking_updates), modifier = Modifier.padding(16.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Button(onClick = { viewModel.checkUpdates() }, enabled = !checking) { Text(stringResource(R.string.check_updates)) }
                Spacer(Modifier.height(8.dp))
            }
            if (updates.isEmpty() && !checking) {
                item { EmptyState(stringResource(R.string.no_updates), stringResource(R.string.up_to_date)) }
            }
            items(updates, key = { it.app.id }) { update ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(update.app.name, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("${update.previousVersion} → ${update.latestVersion}", color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        Text(update.app.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.download(update.app, update.release, update.asset) }) { Text(stringResource(R.string.update)) }
                            Button(onClick = { onOpenApp(update.app.id) }) { Text(stringResource(R.string.release_notes)) }
                        }
                    }
                }
            }
        }
    }
}
