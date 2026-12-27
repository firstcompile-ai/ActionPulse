package com.actionpulse.app.ui.screens.rundetail

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.actionpulse.app.R
import com.actionpulse.app.core.util.TimeFormatter
import com.actionpulse.app.data.model.WorkflowArtifact
import com.actionpulse.app.data.model.WorkflowJob
import com.actionpulse.app.ui.DownloadProgressState
import com.actionpulse.app.ui.components.DownloadBanner
import com.actionpulse.app.ui.components.EmptyOrErrorCard
import com.actionpulse.app.ui.components.PulsingDot
import com.actionpulse.app.ui.components.StatusPill
import com.actionpulse.app.ui.components.rememberStatusVisual
import com.actionpulse.app.ui.theme.LocalStatusColors
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunDetailScreen(
    repoFullName: String,
    viewModel: RunDetailViewModel,
    downloadState: DownloadProgressState?,
    onBack: () -> Unit,
    onOpenLogs: (jobId: Long, jobName: String) -> Unit,
    onDownloadArtifact: (WorkflowArtifact) -> Unit,
    onInstallFile: (File) -> Unit,
    onShareFile: (File, Boolean) -> Unit,
    onDismissDownload: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val sc = LocalStatusColors.current

    var confirmAction by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }

    val isActive = state.run?.isActive == true || state.jobs.any { it.isActive }
    LaunchedEffect(isActive) {
        if (isActive) {
            while (true) {
                now = Instant.now()
                delay(1000L)
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            onShowMessage(it)
            viewModel.consumeMessage()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.run?.let { "${it.title} #${it.runNumber}" } ?: "Workflow Run",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isActive) "$repoFullName · Live ${state.pollCountdown}s" else repoFullName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) sc.running else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            state.run?.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                IconButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) {
                    Icon(painter = painterResource(R.drawable.ic_open_external), contentDescription = "Open in GitHub")
                }
            }
            IconButton(onClick = { viewModel.refresh(initial = false) }) {
                Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = "Refresh")
            }
        }

        if (state.actionInProgress != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        DownloadBanner(
            state = downloadState,
            onInstall = onInstallFile,
            onShare = onShareFile,
            onDismiss = onDismissDownload
        )

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = { viewModel.refresh(initial = false) },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.run?.let { run ->
                    item(key = "header") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, sc.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(run.status, run.conclusion)
                                    Text(
                                        text = TimeFormatter.formatRunDuration(
                                            run.runStartedAt ?: run.createdAt,
                                            run.updatedAt,
                                            run.isActive,
                                            now
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "Attempt ${run.runAttempt}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (run.commitHeadline.isNotBlank()) {
                                    Text(run.commitHeadline, style = MaterialTheme.typography.bodyMedium)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Branch: ${run.headBranch ?: "—"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("SHA: ${run.shortSha}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Event: ${run.event}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                // Real Action Controls
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (run.isActive) {
                                        Button(
                                            onClick = { confirmAction = "cancel" },
                                            enabled = state.actionInProgress == null,
                                            colors = ButtonDefaults.buttonColors(containerColor = sc.failure),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(painter = painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Cancel Run")
                                        }
                                    } else {
                                        if (run.isFailure) {
                                            Button(
                                                onClick = { confirmAction = "rerun_failed" },
                                                enabled = state.actionInProgress == null,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Re-run Failed")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { confirmAction = "rerun_all" },
                                            enabled = state.actionInProgress == null,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Re-run All")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!state.error.isNullOrBlank()) {
                    item(key = "err") {
                        EmptyOrErrorCard(
                            iconRes = R.drawable.ic_warning,
                            title = "Action or sync failed",
                            subtitle = state.error.orEmpty(),
                            actionLabel = "Retry",
                            onAction = { viewModel.refresh(initial = false) },
                            isError = true
                        )
                    }
                }

                if (state.artifacts.isNotEmpty()) {
                    item(key = "artifacts_header") {
                        Text("Run Artifacts (${state.artifacts.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.artifacts, key = { "art_${it.id}" }) { artifact ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, sc.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_package),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artifact.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = TimeFormatter.formatBytes(artifact.sizeInBytes) + if (artifact.expired) " · Expired" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (artifact.expired) sc.failure else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onDownloadArtifact(artifact) },
                                    enabled = !artifact.expired && downloadState?.let { !it.isFinished && it.error == null } != true,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(painter = painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (artifact.looksLikeApk) "APK" else "Get")
                                }
                            }
                        }
                    }
                }

                item(key = "jobs_header") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Jobs & Steps (${state.jobs.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (state.isLoading && state.jobs.isEmpty()) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }
                }

                if (state.jobs.isEmpty() && !state.isLoading) {
                    item(key = "no_jobs") {
                        EmptyOrErrorCard(
                            iconRes = R.drawable.ic_terminal,
                            title = "No jobs reported yet",
                            subtitle = "GitHub Actions may still be initializing the runner."
                        )
                    }
                }

                items(state.jobs, key = { it.id }) { job ->
                    JobCard(
                        job = job,
                        expanded = job.id in state.expandedJobIds,
                        now = now,
                        onToggle = { viewModel.toggleJobExpanded(job.id) },
                        onViewLogs = { onOpenLogs(job.id, job.name) }
                    )
                }
            }
        }
    }

    confirmAction?.let { action ->
        val (title, text, label, call) = when (action) {
            "cancel" -> Quad("Cancel Active Run?", "This will ask GitHub Actions to stop all in-progress jobs for this run.", "Cancel Run") { viewModel.cancelRun() }
            "rerun_failed" -> Quad("Re-run Failed Jobs?", "Only failed jobs in this workflow run will be executed again.", "Re-run Failed") { viewModel.rerunFailedJobs() }
            else -> Quad("Re-run Entire Workflow?", "All jobs in this workflow run will start again.", "Re-run All") { viewModel.rerunAll() }
        }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                Button(onClick = {
                    confirmAction = null
                    call()
                }) { Text(label) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("Dismiss") }
            }
        )
    }
}

private data class Quad(val title: String, val text: String, val button: String, val action: () -> Unit)

@Composable
private fun JobCard(
    job: WorkflowJob,
    expanded: Boolean,
    now: Instant,
    onToggle: () -> Unit,
    onViewLogs: () -> Unit
) {
    val sc = LocalStatusColors.current
    val vis = rememberStatusVisual(job.status, job.conclusion)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (job.conclusion == "failure") sc.failure.copy(alpha = 0.4f) else sc.cardBorder)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (vis.isPulsing) {
                    PulsingDot(vis.color)
                } else {
                    Icon(
                        painter = painterResource(vis.iconRes),
                        contentDescription = vis.label,
                        tint = vis.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(job.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = TimeFormatter.formatRunDuration(job.startedAt, job.completedAt, job.isActive, now),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!job.runnerName.isNullOrBlank()) {
                            Text(
                                text = job.runnerName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    painter = painterResource(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down),
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    HorizontalDivider(color = sc.cardBorder)
                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onViewLogs,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_terminal), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Full Job Logs")
                    }

                    if (job.steps.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            job.steps.forEach { step ->
                                val sVis = rememberStatusVisual(step.status, step.conclusion)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .padding(vertical = 3.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (sVis.isPulsing) {
                                        PulsingDot(sVis.color)
                                    } else {
                                        Icon(
                                            painter = painterResource(sVis.iconRes),
                                            contentDescription = sVis.label,
                                            tint = sVis.color,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "${step.number}. ${step.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = TimeFormatter.formatRunDuration(
                                            step.startedAt,
                                            step.completedAt,
                                            step.status == "in_progress",
                                            now
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
