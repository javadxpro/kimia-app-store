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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimia.appstore.R
import com.kimia.appstore.catalog.VersionComparator
import com.kimia.appstore.ui.StoreViewModel
import com.kimia.appstore.ui.components.AppCard
import com.kimia.appstore.ui.components.EmptyState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ApplicationsScreen(viewModel: StoreViewModel, onOpenApp: (String) -> Unit) {
    val entries by viewModel.entries.collectAsState()
    val installed by viewModel.installed.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val error by viewModel.error.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("recent") }
    var sortMenu by remember { mutableStateOf(false) }
    val installedByPackage = installed.associateBy { it.packageName }
    val categories = entries.map { it.app.category }.distinct().sorted()
    val filtered = remember(entries, query, category, sort) {
        entries.filter { entry ->
            (query.isBlank() || entry.app.name.contains(query, true) || entry.app.description.contains(query, true) || entry.app.category.contains(query, true)) &&
                (category.isBlank() || entry.app.category == category)
        }.sortedWith { left, right ->
            when (sort) {
                "name" -> left.app.name.compareTo(right.app.name, true)
                "version" -> VersionComparator.compare(left.release?.tag.orEmpty(), right.release?.tag.orEmpty())
                else -> (right.release?.publishedAt?.toEpochMilli() ?: 0L).compareTo(left.release?.publishedAt?.toEpochMilli() ?: 0L)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.applications)) },
            actions = {
                IconButton(onClick = { viewModel.loadCatalog(force = true) }) {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.refresh))
                }
            },
        )
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear)) }
                },
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = category.isEmpty(), onClick = { category = "" }, label = { Text(stringResource(R.string.all_categories)) }) }
                items(categories) { item -> FilterChip(selected = category == item, onClick = { category = if (category == item) "" else item }, label = { Text(item) }) }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (error != null) stringResource(R.string.cached_data) else "${filtered.size}", color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Button(onClick = { sortMenu = true }) {
                    Text(when (sort) { "name" -> stringResource(R.string.sort_name); "version" -> stringResource(R.string.sort_version); else -> stringResource(R.string.sort_recent) })
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.sort_recent)) }, onClick = { sort = "recent"; sortMenu = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.sort_name)) }, onClick = { sort = "name"; sortMenu = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.sort_version)) }, onClick = { sort = "version"; sortMenu = false })
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filtered.isEmpty() && !loading) {
                item { EmptyState(stringResource(R.string.no_apps), stringResource(R.string.no_apps_description)) }
            }
            items(filtered, key = { it.app.id }) { entry ->
                AppCard(entry, installedByPackage[entry.app.packageName], onClick = { onOpenApp(entry.app.id) })
            }
        }
    }
}
