package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.DownloadedApkResult
import com.example.ui.ZipForgeViewModel
import com.example.ui.navigation.BuildsRoute
import com.example.ui.navigation.ForgeRoute
import com.example.ui.navigation.SetupRoute
import com.example.ui.screens.BuildsScreen
import com.example.ui.screens.ForgeScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.ZipForgeTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ZipForgeTheme {
                ZipForgeApp()
            }
        }
    }
}

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun ZipForgeApp(viewModel: ZipForgeViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectSelectedZip(uri)
        }
    }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportApkToCustomUri(uri)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    val openExternalUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    val shareApkFile: (DownloadedApkResult) -> Unit = { apk ->
        runCatching {
            val file = File(apk.cachedPath)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share APK"))
        }
    }

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = ForgeRoute,
                labelRes = R.string.nav_forge,
                selectedIcon = Icons.Filled.Build,
                unselectedIcon = Icons.Outlined.Build
            ),
            TopLevelDestination(
                route = BuildsRoute,
                labelRes = R.string.nav_builds,
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History
            ),
            TopLevelDestination(
                route = SetupRoute,
                labelRes = R.string.nav_setup,
                selectedIcon = Icons.Filled.Key,
                unselectedIcon = Icons.Outlined.Key
            )
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val navigateTo: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = dest.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = dest.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ForgeRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<ForgeRoute> {
                        ForgeScreen(
                            uiState = uiState,
                            onPickZip = { zipPickerLauncher.launch(arrayOf("*/*")) },
                            onSelectRepo = viewModel::selectRepository,
                            onRefreshRepos = { viewModel.refreshRepositories() },
                            onCreateRepo = viewModel::createNewRepository,
                            onClearCreateRepoError = viewModel::clearCreateRepoError,
                            onSelectVariant = viewModel::selectBuildVariant,
                            onStartBuild = viewModel::startCloudBuild,
                            onGoToSetup = { navigateTo(SetupRoute) },
                            onDownloadArtifact = viewModel::downloadArtifactToDownloads,
                            onSaveApkAs = {
                                val name = uiState.downloadedApk?.fileName ?: "app-debug.apk"
                                saveApkLauncher.launch(name)
                            },
                            onShareApk = shareApkFile,
                            onOpenUrl = openExternalUrl
                        )
                    }

                    composable<BuildsRoute> {
                        BuildsScreen(
                            uiState = uiState,
                            onRefreshRuns = viewModel::refreshWorkflowRuns,
                            onLoadArtifacts = viewModel::loadArtifactsForRun,
                            onDownloadArtifact = viewModel::downloadArtifactToDownloads,
                            onSaveApkAs = {
                                val name = uiState.downloadedApk?.fileName ?: "app-debug.apk"
                                saveApkLauncher.launch(name)
                            },
                            onShareApk = shareApkFile,
                            onOpenUrl = openExternalUrl,
                            onGoToForge = { navigateTo(ForgeRoute) }
                        )
                    }

                    composable<SetupRoute> {
                        SetupScreen(
                            uiState = uiState,
                            onTokenChange = viewModel::updateTokenInput,
                            onVerifyAndConnect = viewModel::verifyAndConnect,
                            onDisconnect = viewModel::disconnectGitHub,
                            onOpenUrl = openExternalUrl
                        )
                    }
                }
            }
        }
    }
}
