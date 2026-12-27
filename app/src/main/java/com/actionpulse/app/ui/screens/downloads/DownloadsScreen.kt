package com.actionpulse.app.ui.screens.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.actionpulse.app.R
import com.actionpulse.app.core.util.TimeFormatter
import com.actionpulse.app.data.model.GitHubRelease
import com.actionpulse.app.data.model.ReleaseAsset
import com.actionpulse.app.data.model.WorkflowArtifact
import com.actionpulse.app.ui.MainUiState
import com.actionpulse.app.ui.components.EmptyOrErrorCard
import com.actionpulse.app.ui.theme.LocalStatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onDownloadArtifact: (WorkflowArtifact) -> Unit,
    onDownloadReleaseAsset: (ReleaseAsset) -> Unit
) {
    val sc = LocalStatusColors.current
    var tabIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.selectedRepo?.fullName) {
        if (state.selectedRepo != null && state.artifacts.isEmpty() && state.releases.isEmpty() && !state.buildsLoading) {
            onRefresh()
        }
    }

    val isDownloading = state.downloadState != null && !state.downloadState.isFinished && state.downloadState.error == null

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("APK Builds & Releases", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = state.selectedRepo?.fullName ?: "Select a repository in Runs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRefresh, enabled = !state.buildsLoading) {
                Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = "Refresh builds")
            }
        }

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            val labels = listOf("Artifacts (${state.artifacts.size})", "Releases (${state.releases.size})")
            labels.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = labels.size),
                    icon = {}
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.buildsLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!state.buildsError.isNullOrBlank()) {
                    item(key = "err") {
                        EmptyOrErrorCard(
                            iconRes = R.drawable.ic_warning,
                            title = "Could not load builds",
                            subtitle = state.buildsError,
                            actionLabel = "Retry",
                            onAction = onRefresh,
                            isError = true
                        )
                    }
                }

                if (tabIndex == 0) {
                    if (state.artifacts.isEmpty() && !state.buildsLoading) {
                        item(key = "empty_art") {
                            EmptyOrErrorCard(
                                iconRes = R.drawable.ic_package,
                                title = "No Actions artifacts",
                                subtitle = "Upload an APK artifact via actions/upload-artifact in your workflow to download and install it in 1 tap."
                            )
                        }
                    } else {
                        items(state.artifacts, key = { it.id }) { artifact ->
                            ArtifactCard(
                                artifact = artifact,
                                enabled = !artifact.expired && !isDownloading,
                                onDownload = { onDownloadArtifact(artifact) }
                            )
                        }
                    }
                } else {
                    if (state.releases.isEmpty() && !state.buildsLoading) {
                        item(key = "empty_rel") {
                            EmptyOrErrorCard(
                                iconRes = R.drawable.ic_tag,
                                title = "No GitHub releases",
                                subtitle = "Publish a release with an .apk asset to download directly here."
                            )
                        }
                    } else {
                        items(state.releases, key = { it.id }) { release ->
                            ReleaseCard(
                                release = release,
                                downloadEnabled = !isDownloading,
                                onDownloadAsset = onDownloadReleaseAsset
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtifactCard(
    artifact: WorkflowArtifact,
    enabled: Boolean,
    onDownload: () -> Unit
) {
    val sc = LocalStatusColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (artifact.looksLikeApk && !artifact.expired) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else sc.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (artifact.expired) sc.neutralContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    painter = painterResource(if (artifact.looksLikeApk) R.drawable.ic_install else R.drawable.ic_package),
                    contentDescription = null,
                    tint = if (artifact.expired) sc.neutral else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = artifact.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(TimeFormatter.formatBytes(artifact.sizeInBytes))
                        artifact.workflowRun?.headBranch?.let { append(" · $it") }
                        append(" · ${TimeFormatter.relativeTime(artifact.createdAt)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artifact.expired) {
                    Text("Expired on GitHub", style = MaterialTheme.typography.labelSmall, color = sc.failure)
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onDownload,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(painter = painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (artifact.looksLikeApk) "APK" else "ZIP")
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: GitHubRelease,
    downloadEnabled: Boolean,
    onDownloadAsset: (ReleaseAsset) -> Unit
) {
    val sc = LocalStatusColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, sc.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tag),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = release.name?.takeIf { it.isNotBlank() } ?: release.tagName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (release.prerelease) {
                    Surface(color = sc.queuedContainer, shape = RoundedCornerShape(100.dp)) {
                        Text(
                            "Pre-release",
                            style = MaterialTheme.typography.labelMedium,
                            color = sc.queued,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = "${release.tagName} · ${TimeFormatter.relativeTime(release.publishedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            release.body?.trim()?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(
                    text = notes.replace(Regex("[#*`]+"), "").take(220),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (release.assets.isEmpty()) {
                Text("No downloadable assets attached.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                release.assets.forEach { asset ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (asset.isApk) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else sc.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(if (asset.isApk) R.drawable.ic_install else R.drawable.ic_package),
                                contentDescription = null,
                                tint = if (asset.isApk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(asset.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${TimeFormatter.formatBytes(asset.size)} · ${asset.downloadCount} downloads",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onDownloadAsset(asset) },
                                enabled = downloadEnabled,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(if (asset.isApk) "Install" else "Get")
                            }
                        }
                    }
                }
            }
        }
    }
}
