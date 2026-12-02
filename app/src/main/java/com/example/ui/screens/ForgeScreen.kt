package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BuildArtifact
import com.example.data.model.BuildVariant
import com.example.data.model.DownloadedApkResult
import com.example.data.model.GitHubRepo
import com.example.ui.ZipForgeUiState
import com.example.ui.components.CreateRepoDialog
import com.example.ui.components.HeroForgeBanner
import com.example.ui.components.PipelineProgressCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.ForgeSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeScreen(
    uiState: ZipForgeUiState,
    onPickZip: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onRefreshRepos: () -> Unit,
    onCreateRepo: (name: String, isPrivate: Boolean, onDone: () -> Unit) -> Unit,
    onClearCreateRepoError: () -> Unit,
    onSelectVariant: (BuildVariant) -> Unit,
    onStartBuild: () -> Unit,
    onGoToSetup: () -> Unit,
    onDownloadArtifact: (BuildArtifact) -> Unit,
    onSaveApkAs: () -> Unit,
    onShareApk: (DownloadedApkResult) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    var repoDropdownExpanded by remember { mutableStateOf(false) }

    if (showCreateRepoDialog) {
        CreateRepoDialog(
            isCreating = uiState.isCreatingRepo,
            error = uiState.createRepoError,
            onDismiss = {
                onClearCreateRepoError()
                showCreateRepoDialog = false
            },
            onCreate = { name, isPrivate ->
                onCreateRepo(name, isPrivate) {
                    showCreateRepoDialog = false
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroForgeBanner(
                    isConnected = uiState.isConnected,
                    username = uiState.connectedUser?.login
                )
            }

            // Step 1: Select & Inspect Project ZIP
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(id = R.string.step_select_zip),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (uiState.zipInspection != null) {
                                StatusPill(
                                    label = "READY",
                                    containerColor = ForgeSuccess.copy(alpha = 0.16f),
                                    contentColor = ForgeSuccess
                                )
                            }
                        }

                        if (uiState.isInspectingZip) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = "Inspecting Android Gradle files inside ZIP…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else if (uiState.zipInspection == null) {
                            Text(
                                text = "Choose the exported Android project .zip file from your device Downloads or Drive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = onPickZip,
                                enabled = !uiState.isBuilding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_zip_button")
                            ) {
                                Icon(Icons.Default.FolderZip, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(id = R.string.pick_zip_cta))
                            }
                        } else {
                            val info = uiState.zipInspection
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = info.appName ?: info.archiveName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = info.applicationId ?: info.archiveName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StatusPill(
                                            label = "${info.fileCount} files",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        StatusPill(
                                            label = formatBytes(info.totalSizeBytes),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        if (info.gradleVersion != null) {
                                            StatusPill(
                                                label = "Gradle ${info.gradleVersion}",
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (info.usesCompose) {
                                            StatusPill(
                                                label = "Compose",
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        StatusPill(
                                            label = if (info.hasGradleWrapper) "Wrapper OK" else "Auto-Gradle CI",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (info.strippedRootFolder != null) {
                                        Text(
                                            text = "Normalized nested root: ${info.strippedRootFolder}/",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onPickZip,
                                enabled = !uiState.isBuilding,
                                modifier = Modifier.testTag("change_zip_button")
                            ) {
                                Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(id = R.string.change_zip_cta))
                            }
                        }

                        if (uiState.zipError != null) {
                            Text(
                                text = uiState.zipError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Step 2: Target GitHub Repository
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(id = R.string.step_select_repo),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (uiState.isConnected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = onRefreshRepos,
                                        enabled = !uiState.isLoadingRepos && !uiState.isBuilding
                                    ) {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = stringResource(id = R.string.refresh_repos_cd)
                                        )
                                    }
                                    TextButton(
                                        onClick = { showCreateRepoDialog = true },
                                        enabled = !uiState.isBuilding,
                                        modifier = Modifier.testTag("new_repo_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(id = R.string.create_repo_cta))
                                    }
                                }
                            }
                        }

                        if (!uiState.isConnected) {
                            Text(
                                text = "Link your GitHub account once so ZipForge can push the project and trigger GitHub Actions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = onGoToSetup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("connect_github_shortcut_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(id = R.string.connect_github_cta))
                            }
                        } else if (uiState.isLoadingRepos && uiState.repos.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Loading your GitHub repositories…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (uiState.repos.isEmpty()) {
                            Text(
                                text = "No repositories found yet. Create a dedicated build repository in one tap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { showCreateRepoDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Create Build Repository")
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !uiState.isBuilding) {
                                            repoDropdownExpanded = true
                                        }
                                        .testTag("repo_selector_card"),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.selectedRepo?.private == true) {
                                                    Icons.Default.Lock
                                                } else {
                                                    Icons.Default.Public
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column {
                                                Text(
                                                    text = uiState.selectedRepo?.fullName ?: "Select repository",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Branch: ${uiState.selectedBranch}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Change",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = repoDropdownExpanded,
                                    onDismissRequest = { repoDropdownExpanded = false }
                                ) {
                                    uiState.repos.forEach { repo ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(repo.fullName, style = MaterialTheme.typography.bodyMedium)
                                                    Text(
                                                        text = if (repo.private) "Private • ${repo.defaultBranch}" else "Public • ${repo.defaultBranch}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (repo.private) Icons.Default.Lock else Icons.Default.Public,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                repoDropdownExpanded = false
                                                onSelectRepo(repo)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Step 3: Build Variant + Primary CTA
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.step_build_options),
                            style = MaterialTheme.typography.titleMedium
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BuildVariant.entries.forEach { variant ->
                                FilterChip(
                                    selected = uiState.selectedVariant == variant,
                                    onClick = { onSelectVariant(variant) },
                                    enabled = !uiState.isBuilding,
                                    label = { Text(variant.label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (variant == BuildVariant.DEBUG) {
                                                Icons.Default.Android
                                            } else {
                                                Icons.Default.Build
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }

                        Text(
                            text = if (uiState.selectedVariant == BuildVariant.DEBUG) {
                                "Debug APK is auto-signed with a debug key so you can install it directly on your phone."
                            } else {
                                "Release APK runs assembleRelease. Unsigned unless your project configures release signing."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(2.dp))

                        val canBuild = uiState.isConnected &&
                            uiState.selectedRepo != null &&
                            uiState.zipInspection != null &&
                            !uiState.isBuilding

                        Button(
                            onClick = {
                                if (!uiState.isConnected) onGoToSetup() else onStartBuild()
                            },
                            enabled = if (!uiState.isConnected) true else canBuild,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("build_apk_button")
                        ) {
                            if (uiState.isBuilding) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(id = R.string.building_cta),
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Icon(
                                    imageVector = if (uiState.isConnected) Icons.Default.RocketLaunch else Icons.Default.Code,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (uiState.isConnected) {
                                        stringResource(id = R.string.build_apk_cta)
                                    } else {
                                        stringResource(id = R.string.connect_github_cta)
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Live Pipeline Status
            item {
                PipelineProgressCard(
                    stage = uiState.buildStage,
                    downloadingArtifactId = uiState.downloadingArtifactId,
                    downloadedApk = uiState.downloadedApk,
                    onDownloadArtifact = onDownloadArtifact,
                    onSaveApkAs = onSaveApkAs,
                    onShareApk = onShareApk,
                    onOpenUrl = onOpenUrl
                )
            }
        }
    }
}
