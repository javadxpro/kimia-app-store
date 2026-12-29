package com.kimia.appstore.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kimia.appstore.R
import com.kimia.appstore.ui.screens.ApplicationsScreen
import com.kimia.appstore.ui.screens.DetailsScreen
import com.kimia.appstore.ui.screens.DownloadsScreen
import com.kimia.appstore.ui.screens.HomeScreen
import com.kimia.appstore.ui.screens.InstalledScreen
import com.kimia.appstore.ui.screens.SettingsScreen
import com.kimia.appstore.ui.screens.UpdatesScreen

private data class Destination(
    val route: String,
    val label: Int,
    val icon: @Composable () -> Unit,
)

private val destinations = listOf(
    Destination("home", R.string.home, { Icon(Icons.Filled.Home, contentDescription = null) }),
    Destination("applications", R.string.applications, { Icon(painterResource(R.drawable.ic_apps), contentDescription = null) }),
    Destination("updates", R.string.updates, { Icon(painterResource(R.drawable.ic_refresh), contentDescription = null) }),
    Destination("downloads", R.string.downloads, { Icon(painterResource(R.drawable.ic_download), contentDescription = null) }),
    Destination("installed", R.string.installed, { Icon(Icons.Filled.List, contentDescription = null) }),
    Destination("settings", R.string.settings, { Icon(Icons.Filled.Settings, contentDescription = null) }),
)

@Composable
fun StoreApp(viewModel: StoreViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is StoreEvent.Message -> event.text
                is StoreEvent.Error -> event.text
            }
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.installResults.collect { result ->
            val message = when (result.status) {
                com.kimia.appstore.data.InstallStatus.PERMISSION_REQUIRED -> context.getString(R.string.install_permission_message)
                com.kimia.appstore.data.InstallStatus.PENDING -> context.getString(R.string.installation_pending)
                com.kimia.appstore.data.InstallStatus.SUCCESS -> context.getString(R.string.installation_success)
                com.kimia.appstore.data.InstallStatus.FAILED -> context.getString(R.string.installation_failed)
                com.kimia.appstore.data.InstallStatus.UNKNOWN -> context.getString(R.string.installation_unknown)
                com.kimia.appstore.data.InstallStatus.ROOT_DENIED -> context.getString(R.string.root_denied_fallback)
                com.kimia.appstore.data.InstallStatus.VERIFICATION_FAILED -> context.getString(R.string.verification_failed) + ": " + (result.message.orEmpty())
            }
            snackbarHostState.showSnackbar(message)
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Row(modifier = Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail {
                    destinations.forEach { destination ->
                        NavigationRailItem(
                            selected = navController.currentBackStackEntryAsState().value?.destination?.hierarchy?.any { it.route == destination.route } == true,
                            onClick = { navController.navigateTop(destination.route) },
                            icon = destination.icon,
                            label = { Text(stringResource(destination.label)) },
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f).widthIn(max = 1100.dp),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!wide) {
                        NavigationBar {
                            destinations.forEach { destination ->
                                NavigationBarItem(
                                    selected = navController.currentBackStackEntryAsState().value?.destination?.hierarchy?.any { it.route == destination.route } == true,
                                    onClick = { navController.navigateTop(destination.route) },
                                    icon = destination.icon,
                                    label = { Text(stringResource(destination.label), maxLines = 1) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    modifier = Modifier.padding(padding),
                ) {
                    composable("home") {
                        HomeScreen(viewModel, onOpenApp = { id -> navController.navigate("app/$id") }, onNavigate = { navController.navigateTop(it) })
                    }
                    composable("applications") { ApplicationsScreen(viewModel, onOpenApp = { id -> navController.navigate("app/$id") }) }
                    composable("updates") { UpdatesScreen(viewModel, onOpenApp = { id -> navController.navigate("app/$id") }) }
                    composable("downloads") { DownloadsScreen(viewModel) }
                    composable("installed") { InstalledScreen(viewModel, onOpenApp = { id -> navController.navigate("app/$id") }) }
                    composable("settings") { SettingsScreen(viewModel) }
                    composable("app/{appId}") { backStack ->
                        DetailsScreen(backStack.arguments?.getString("appId").orEmpty(), viewModel, onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}

private fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
