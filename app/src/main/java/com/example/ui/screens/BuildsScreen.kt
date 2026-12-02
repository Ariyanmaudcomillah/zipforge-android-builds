package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BuildArtifact
import com.example.data.model.DownloadedApkResult
import com.example.data.model.WorkflowRun
import com.example.ui.ZipForgeUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.ForgeAmberBright
import com.example.ui.theme.ForgeError
import com.example.ui.theme.ForgeSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildsScreen(
    uiState: ZipForgeUiState,
    onRefreshRuns: () -> Unit,
    onLoadArtifacts: (Long) -> Unit,
    onDownloadArtifact: (BuildArtifact) -> Unit,
    onSaveApkAs: () -> Unit,
    onShareApk: (DownloadedApkResult) -> Unit,
    onOpenUrl: (String) -> Unit,
    onGoToForge: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(id = R.string.builds_title),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = uiState.selectedRepo?.fullName
                                ?: stringResource(id = R.string.builds_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.isConnected && uiState.selectedRepo != null) {
                        IconButton(
                            onClick = onRefreshRuns,
                            enabled = !uiState.isLoadingRuns,
                            modifier = Modifier.testTag("refresh_builds_button")
                        ) {
                            if (uiState.isLoadingRuns) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(id = R.string.refresh_builds_cd)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.downloadedApk != null) {
                item {
                    val apk = uiState.downloadedApk
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Latest Extracted APK",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${apk.fileName} • ${formatBytes(apk.sizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = onSaveApkAs) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(id = R.string.save_as_cta))
                                }
                                OutlinedButton(onClick = { onShareApk(apk) }) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(id = R.string.share_apk_cta))
                                }
                            }
                        }
                    }
                }
            }

            if (!uiState.isConnected || uiState.selectedRepo == null || uiState.workflowRuns.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_builds),
                                contentDescription = stringResource(id = R.string.empty_builds_cd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(MaterialTheme.shapes.medium),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = stringResource(id = R.string.empty_builds_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (!uiState.isConnected || uiState.selectedRepo == null) {
                                    stringResource(id = R.string.no_repo_connected_hint)
                                } else {
                                    stringResource(id = R.string.empty_builds_hint)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(onClick = onGoToForge) {
                                Text("Go to Forge")
                            }
                        }
                    }
                }
            } else {
                items(uiState.workflowRuns, key = { it.id }) { run ->
                    WorkflowRunCard(
                        run = run,
                        artifacts = uiState.artifactsByRunId[run.id].orEmpty(),
                        downloadingArtifactId = uiState.downloadingArtifactId,
                        onLoadArtifacts = { onLoadArtifacts(run.id) },
                        onDownloadArtifact = onDownloadArtifact,
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkflowRunCard(
    run: WorkflowRun,
    artifacts: List<BuildArtifact>,
    downloadingArtifactId: Long?,
    onLoadArtifacts: () -> Unit,
    onDownloadArtifact: (BuildArtifact) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val (statusLabel, statusColor) = when {
        run.status != "completed" -> run.status.uppercase() to ForgeAmberBright
        run.conclusion == "success" -> "SUCCESS" to ForgeSuccess
        run.conclusion == "failure" -> "FAILED" to ForgeError
        else -> (run.conclusion ?: "DONE").uppercase() to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = run.displayTitle ?: run.name ?: "Run #${run.runNumber}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "#${run.runNumber} • ${run.headSha.take(7)} • ${run.createdAt.take(10)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = statusLabel,
                    containerColor = statusColor.copy(alpha = 0.16f),
                    contentColor = statusColor
                )
            }

            if (run.status == "completed" && run.conclusion == "success") {
                if (artifacts.isEmpty()) {
                    OutlinedButton(onClick = onLoadArtifacts) {
                        Text("Check APK Artifacts")
                    }
                } else {
                    artifacts.forEach { artifact ->
                        val isDownloading = downloadingArtifactId == artifact.id
                        Button(
                            onClick = { onDownloadArtifact(artifact) },
                            enabled = !isDownloading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Downloading APK…")
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("${stringResource(id = R.string.download_apk_cta)} (${formatBytes(artifact.sizeInBytes)})")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    OutlinedButton(
                        onClick = { onOpenUrl(run.htmlUrl) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(id = R.string.open_github_cta))
                    }
                }
            }
        }
    }
}
