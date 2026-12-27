package com.actionpulse.app.ui.screens.runs

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.actionpulse.app.R
import com.actionpulse.app.core.util.TimeFormatter
import com.actionpulse.app.data.model.WorkflowRun
import com.actionpulse.app.ui.MainUiState
import com.actionpulse.app.ui.RunFilter
import com.actionpulse.app.ui.components.EmptyOrErrorCard
import com.actionpulse.app.ui.components.PulsingDot
import com.actionpulse.app.ui.components.StatusPill
import com.actionpulse.app.ui.theme.LocalStatusColors
import kotlinx.coroutines.delay
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunsScreen(
    state: MainUiState,
    autoPollEnabled: Boolean,
    onOpenRepoPicker: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFilter: (RunFilter) -> Unit,
    onOpenRun: (WorkflowRun) -> Unit,
    onOpenDispatch: () -> Unit
) {
    val sc = LocalStatusColors.current
    var now by remember { mutableStateOf(Instant.now()) }

    // Tick every second only when an active run is on screen so durations update live
    LaunchedEffect(state.hasActiveRuns) {
        if (state.hasActiveRuns) {
            while (true) {
                now = Instant.now()
                delay(1000L)
            }
        }
    }

    val activeCount = remember(state.runs) { state.runs.count { it.isActive } }
    val passedCount = remember(state.runs) { state.runs.count { it.isSuccess } }
    val failedCount = remember(state.runs) { state.runs.count { it.isFailure } }
    val avgDurationText = remember(state.runs) {
        val completed = state.runs.mapNotNull { run ->
            if (run.isActive) null
            else TimeFormatter.runDurationSeconds(run.runStartedAt ?: run.createdAt, run.updatedAt, false)
        }
        if (completed.isEmpty()) "—"
        else TimeFormatter.formatDurationSeconds(completed.average().toLong())
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with Repo Selector Pill & Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenRepoPicker() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, sc.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (state.selectedRepo?.isPrivate == true) R.drawable.ic_lock else R.drawable.ic_repo
                            ),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.selectedRepo?.name ?: "Select repository",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.selectedRepo?.ownerLogin ?: "Tap to choose repo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_down),
                            contentDescription = "Switch repository",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onRefresh, enabled = !state.runsLoading) {
                    if (state.runsLoading && state.runs.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = "Refresh runs"
                        )
                    }
                }
            }

            // Live 15s polling status pill + filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = if (state.hasActiveRuns && autoPollEnabled) sc.runningContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (state.hasActiveRuns && autoPollEnabled) sc.running.copy(alpha = 0.45f) else sc.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.hasActiveRuns && autoPollEnabled) {
                            PulsingDot(sc.running)
                            Text(
                                text = if (state.isPollingNow) "Syncing..." else "Live · ${state.pollCountdownSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = sc.running
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_clock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (autoPollEnabled) "15s idle" else "Poll off",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                RunFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        RunFilter.ALL -> state.runs.size
                        RunFilter.ACTIVE -> activeCount
                        RunFilter.FAILED -> failedCount
                        RunFilter.SUCCESS -> passedCount
                    }
                    FilterChip(
                        selected = state.runFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text("${filter.label} ($count)", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = state.runsLoading,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.runs.isNotEmpty()) {
                        item(key = "metrics") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricTile("Active", activeCount.toString(), sc.running, Modifier.weight(1f))
                                MetricTile("Passed", passedCount.toString(), sc.success, Modifier.weight(1f))
                                MetricTile("Failed", failedCount.toString(), sc.failure, Modifier.weight(1f))
                                MetricTile("Avg Time", avgDurationText, MaterialTheme.colorScheme.primary, Modifier.weight(1.2f))
                            }
                        }
                    }

                    if (!state.runsError.isNullOrBlank()) {
                        item(key = "error") {
                            EmptyOrErrorCard(
                                iconRes = R.drawable.ic_warning,
                                title = "Unable to sync workflow runs",
                                subtitle = state.runsError,
                                actionLabel = "Retry",
                                onAction = onRefresh,
                                isError = true
                            )
                        }
                    }

                    if (state.selectedRepo == null && !state.reposLoading) {
                        item(key = "no_repo") {
                            EmptyOrErrorCard(
                                iconRes = R.drawable.ic_repo,
                                title = "No repository selected",
                                subtitle = "Pick a repository from your GitHub account to monitor live workflows.",
                                actionLabel = "Choose Repo",
                                onAction = onOpenRepoPicker
                            )
                        }
                    } else if (state.filteredRuns.isEmpty() && !state.runsLoading && state.runsError == null) {
                        item(key = "empty") {
                            EmptyOrErrorCard(
                                iconRes = R.drawable.ic_runs,
                                title = if (state.runs.isEmpty()) "No workflow runs yet" else "No runs match this filter",
                                subtitle = if (state.runs.isEmpty()) {
                                    "Push a commit or trigger a manual workflow_dispatch run on ${state.selectedRepo?.fullName.orEmpty()}."
                                } else {
                                    "Try switching back to All to view recent runs."
                                },
                                actionLabel = if (state.runs.isEmpty()) "Run Workflow" else "Show All",
                                onAction = {
                                    if (state.runs.isEmpty()) onOpenDispatch()
                                    else onSelectFilter(RunFilter.ALL)
                                }
                            )
                        }
                    }

                    items(state.filteredRuns, key = { it.id }) { run ->
                        WorkflowRunCard(
                            run = run,
                            now = now,
                            onClick = { onOpenRun(run) }
                        )
                    }
                }
            }
        }

        if (state.selectedRepo != null) {
            ExtendedFloatingActionButton(
                onClick = onOpenDispatch,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                text = { Text("Run Workflow") }
            )
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val sc = LocalStatusColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, sc.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WorkflowRunCard(
    run: WorkflowRun,
    now: Instant,
    onClick: () -> Unit
) {
    val sc = LocalStatusColors.current
    val borderColor = when {
        run.isActive -> sc.running.copy(alpha = 0.45f)
        run.isFailure -> sc.failure.copy(alpha = 0.35f)
        else -> sc.cardBorder
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = run.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(status = run.status, conclusion = run.conclusion)
            }

            if (run.commitHeadline.isNotBlank()) {
                Text(
                    text = run.commitHeadline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetaChip(R.drawable.ic_branch, run.headBranch ?: "detached")
                MetaChip(R.drawable.ic_commit, run.shortSha)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "#${run.runNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetaChip(R.drawable.ic_person, run.actor?.login ?: run.event)
                Text(
                    text = TimeFormatter.relativeTime(run.createdAt, now),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    painter = painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = if (run.isActive) sc.running else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = TimeFormatter.formatRunDuration(run.runStartedAt ?: run.createdAt, run.updatedAt, run.isActive, now),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (run.isActive) sc.running else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetaChip(iconRes: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
