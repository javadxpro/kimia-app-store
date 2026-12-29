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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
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
import com.kimia.appstore.ui.components.AppCard
import com.kimia.appstore.ui.components.EmptyState
import com.kimia.appstore.ui.components.SectionTitle

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: StoreViewModel,
    onOpenApp: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val entries by viewModel.entries.collectAsState()
    val installed by viewModel.installed.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val error by viewModel.error.collectAsState()
    val installedByPackage = installed.associateBy { it.packageName }
    val featured = entries.filter { it.app.featured && it.release != null }
    // Keep registry entries visible even when their release request is offline or rate-limited.
    val recent = entries.sortedByDescending { it.release?.publishedAt?.toEpochMilli() ?: 0L }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.app_name)) },
            actions = {
                IconButton(onClick = { viewModel.loadCatalog(force = true) }) {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.refresh))
                }
            },
        )
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error != null) {
                item {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(error ?: "", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { viewModel.loadCatalog(force = true) }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            item {
                Text(stringResource(R.string.featured), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                if (featured.isEmpty()) {
                    Text(stringResource(R.string.no_release), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(featured, key = { it.app.id }) { entry ->
                            AppCard(entry, installedByPackage[entry.app.packageName], onClick = { onOpenApp(entry.app.id) }, modifier = Modifier.width(300.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onNavigate("applications") }) { Text(stringResource(R.string.applications)) }
            }
            item { SectionTitle(stringResource(R.string.recently_updated)) }
            if (!loading && entries.isEmpty()) {
                item { EmptyState(stringResource(R.string.no_apps), stringResource(R.string.error_load)) }
            }
            items(recent, key = { it.app.id }) { entry ->
                AppCard(entry, installedByPackage[entry.app.packageName], onClick = { onOpenApp(entry.app.id) })
            }
        }
    }
}
