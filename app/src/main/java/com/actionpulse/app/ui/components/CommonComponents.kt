package com.actionpulse.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.actionpulse.app.R
import com.actionpulse.app.core.util.DispatchInputType
import com.actionpulse.app.data.local.CachedRepoEntity
import com.actionpulse.app.ui.DispatchSheetState
import com.actionpulse.app.ui.DownloadProgressState
import com.actionpulse.app.ui.theme.LocalStatusColors
import java.io.File

data class StatusVisual(
    val label: String,
    val iconRes: Int,
    val color: Color,
    val container: Color,
    val isPulsing: Boolean = false
)

@Composable
fun rememberStatusVisual(status: String?, conclusion: String?): StatusVisual {
    val sc = LocalStatusColors.current
    return when {
        status == "in_progress" -> StatusVisual("Running", R.drawable.ic_runs, sc.running, sc.runningContainer, isPulsing = true)
        status == "queued" || status == "waiting" || status == "pending" || status == "requested" ->
            StatusVisual("Queued", R.drawable.ic_clock, sc.queued, sc.queuedContainer, isPulsing = true)
        conclusion == "success" -> StatusVisual("Passed", R.drawable.ic_check_circle, sc.success, sc.successContainer)
        conclusion == "failure" || conclusion == "startup_failure" -> StatusVisual("Failed", R.drawable.ic_error_circle, sc.failure, sc.failureContainer)
        conclusion == "timed_out" -> StatusVisual("Timed Out", R.drawable.ic_warning, sc.failure, sc.failureContainer)
        conclusion == "cancelled" -> StatusVisual("Cancelled", R.drawable.ic_cancel_circle, sc.neutral, sc.neutralContainer)
        conclusion == "skipped" -> StatusVisual("Skipped", R.drawable.ic_cancel_circle, sc.neutral, sc.neutralContainer)
        else -> StatusVisual(
            (conclusion ?: status ?: "Unknown").replace('_', ' ').replaceFirstChar { it.uppercase() },
            R.drawable.ic_clock,
            sc.neutral,
            sc.neutralContainer
        )
    }
}

@Composable
fun PulsingDot(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun StatusPill(status: String?, conclusion: String?, modifier: Modifier = Modifier) {
    val vis = rememberStatusVisual(status, conclusion)
    Surface(
        modifier = modifier,
        color = vis.container,
        shape = RoundedCornerShape(100.dp),
        border = BorderStroke(1.dp, vis.color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (vis.isPulsing) {
                PulsingDot(vis.color)
            } else {
                Icon(
                    painter = painterResource(vis.iconRes),
                    contentDescription = vis.label,
                    tint = vis.color,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = vis.label,
                style = MaterialTheme.typography.labelMedium,
                color = vis.color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun EmptyOrErrorCard(
    iconRes: Int,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val sc = LocalStatusColors.current
    val tint = if (isError) sc.failure else MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isError) sc.failure.copy(alpha = 0.35f) else sc.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun DownloadBanner(
    state: DownloadProgressState?,
    onInstall: (File) -> Unit,
    onShare: (File, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = state != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val current = state ?: return@AnimatedVisibility
        val sc = LocalStatusColors.current
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.dp,
                when {
                    current.error != null -> sc.failure.copy(alpha = 0.5f)
                    current.isFinished -> sc.success.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(
                            when {
                                current.error != null -> R.drawable.ic_error_circle
                                current.isFinished -> R.drawable.ic_check_circle
                                else -> R.drawable.ic_download
                            }
                        ),
                        contentDescription = null,
                        tint = when {
                            current.error != null -> sc.failure
                            current.isFinished -> sc.success
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = current.error ?: current.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (current.error != null) sc.failure else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (current.isFinished || current.error != null) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (!current.isFinished && current.error == null) {
                    if (current.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { current.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                val file = current.completedFile
                if (current.isFinished && file != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (current.isApk) {
                            Button(
                                onClick = { onInstall(file) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_install),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Install APK")
                            }
                        }
                        OutlinedButton(
                            onClick = { onShare(file, current.isApk) },
                            modifier = if (current.isApk) Modifier else Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoPickerBottomSheet(
    repos: List<CachedRepoEntity>,
    selectedFullName: String?,
    isLoading: Boolean,
    onSelect: (CachedRepoEntity) -> Unit,
    onTogglePin: (CachedRepoEntity) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(repos, query) {
        if (query.isBlank()) repos
        else repos.filter {
            it.fullName.contains(query, ignoreCase = true) ||
                it.description.orEmpty().contains(query, ignoreCase = true)
        }
    }
    val sc = LocalStatusColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Select Repository",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = "Refresh repositories")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search repositories...") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(painter = painterResource(R.drawable.ic_close), contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = if (isLoading) "Loading repositories from GitHub..." else "No matching repositories found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.fullName }) { repo ->
                        val isSelected = repo.fullName == selectedFullName
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelect(repo)
                                    onDismiss()
                                },
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else sc.cardBorder
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(if (repo.isPrivate) R.drawable.ic_lock else R.drawable.ic_repo),
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = repo.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = repo.defaultBranch,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!repo.language.isNullOrBlank()) {
                                            Text(
                                                text = repo.language,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { onTogglePin(repo) }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_pin),
                                        contentDescription = if (repo.isPinned) "Unpin" else "Pin",
                                        tint = if (repo.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(17.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowDispatchBottomSheet(
    state: DispatchSheetState,
    onSelectWorkflow: (com.actionpulse.app.data.model.GitHubWorkflow) -> Unit,
    onSelectBranch: (String) -> Unit,
    onTrigger: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inputValues = remember(state.selectedWorkflow?.id, state.metadata?.inputs) {
        mutableStateMapOf<String, String>().apply {
            state.metadata?.inputs?.forEach { spec ->
                put(spec.name, spec.defaultValue.ifBlank {
                    when (spec.type) {
                        DispatchInputType.BOOLEAN -> "false"
                        DispatchInputType.CHOICE -> spec.options.firstOrNull().orEmpty()
                        else -> ""
                    }
                })
            }
        }
    }
    var wfExpanded by remember { mutableStateOf(false) }
    var brExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Trigger Manual Workflow", style = MaterialTheme.typography.titleLarge)

            if (state.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Loading workflows and branches...")
                }
            } else if (state.workflows.isEmpty()) {
                Text(
                    text = state.error ?: "No active GitHub Actions workflows found in this repository.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                ExposedDropdownMenuBox(
                    expanded = wfExpanded,
                    onExpandedChange = { wfExpanded = !wfExpanded }
                ) {
                    OutlinedTextField(
                        value = state.selectedWorkflow?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Workflow") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = wfExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = wfExpanded, onDismissRequest = { wfExpanded = false }) {
                        state.workflows.forEach { wf ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(wf.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(wf.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = {
                                    wfExpanded = false
                                    onSelectWorkflow(wf)
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = brExpanded,
                    onExpandedChange = { brExpanded = !brExpanded }
                ) {
                    OutlinedTextField(
                        value = state.selectedBranch,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Branch / Ref") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = brExpanded, onDismissRequest = { brExpanded = false }) {
                        state.branches.forEach { branch ->
                            DropdownMenuItem(
                                text = { Text(branch.name) },
                                onClick = {
                                    brExpanded = false
                                    onSelectBranch(branch.name)
                                }
                            )
                        }
                    }
                }

                if (state.isLoadingMetadata) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Checking workflow_dispatch inputs...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                state.metadata?.let { meta ->
                    if (!meta.supportsDispatch) {
                        Surface(
                            color = LocalStatusColors.current.queuedContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_warning),
                                    contentDescription = null,
                                    tint = LocalStatusColors.current.queued,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "This workflow YAML may not declare workflow_dispatch. Dispatching it will fail if GitHub rejects it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalStatusColors.current.queued
                                )
                            }
                        }
                    }

                    meta.inputs.forEach { spec ->
                        val currentVal = inputValues[spec.name] ?: ""
                        when (spec.type) {
                            DispatchInputType.BOOLEAN -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(spec.name, style = MaterialTheme.typography.titleSmall)
                                        if (spec.description.isNotBlank()) {
                                            Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Switch(
                                        checked = currentVal.equals("true", ignoreCase = true),
                                        onCheckedChange = { inputValues[spec.name] = it.toString() }
                                    )
                                }
                            }
                            DispatchInputType.CHOICE -> {
                                var choiceExpanded by remember { mutableStateOf(false) }
                                ExposedDropdownMenuBox(
                                    expanded = choiceExpanded,
                                    onExpandedChange = { choiceExpanded = !choiceExpanded }
                                ) {
                                    OutlinedTextField(
                                        value = currentVal,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(spec.name + if (spec.required) " *" else "") },
                                        supportingText = if (spec.description.isNotBlank()) { { Text(spec.description) } } else null,
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = choiceExpanded) },
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    ExposedDropdownMenu(expanded = choiceExpanded, onDismissRequest = { choiceExpanded = false }) {
                                        spec.options.forEach { opt ->
                                            DropdownMenuItem(
                                                text = { Text(opt) },
                                                onClick = {
                                                    choiceExpanded = false
                                                    inputValues[spec.name] = opt
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            else -> {
                                OutlinedTextField(
                                    value = currentVal,
                                    onValueChange = { inputValues[spec.name] = it },
                                    label = { Text(spec.name + if (spec.required) " *" else "") },
                                    supportingText = if (spec.description.isNotBlank()) { { Text(spec.description) } } else null,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }
                }

                if (state.error != null) {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalStatusColors.current.failure
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val filtered = inputValues.filterValues { it.isNotBlank() }.toMap()
                            onTrigger(filtered)
                        },
                        enabled = !state.isDispatching && state.selectedWorkflow != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isDispatching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(painter = painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dispatch")
                        }
                    }
                }
            }
        }
    }
}
