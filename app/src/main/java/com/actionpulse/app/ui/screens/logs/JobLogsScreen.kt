package com.actionpulse.app.ui.screens.logs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.actionpulse.app.R
import com.actionpulse.app.core.util.LogLineKind
import com.actionpulse.app.ui.components.EmptyOrErrorCard
import com.actionpulse.app.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch

@Composable
fun JobLogsScreen(
    jobName: String,
    viewModel: JobLogsViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val sc = LocalStatusColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val horizontalScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var errorCursor by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sc.logBackground)
    ) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = jobName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.isLoading) "Downloading job logs..." else "${state.allLines.size} lines · ${state.errorIndices.size} errors",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.errorIndices.isNotEmpty()) sc.failure else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (state.rawLog.isNotBlank()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(jobName, state.rawLog.take(250_000)))
                                onShowMessage("Logs copied to clipboard")
                            }
                        },
                        enabled = state.rawLog.isNotBlank()
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_copy), contentDescription = "Copy logs", modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = { viewModel.shareLog() },
                        enabled = state.rawLog.isNotBlank()
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_share), contentDescription = "Share log file", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { viewModel.loadLogs() }) {
                        Icon(painter = painterResource(R.drawable.ic_refresh), contentDescription = "Reload", modifier = Modifier.size(19.dp))
                    }
                }

                // Search & utility controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearch,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Search logs...") },
                        leadingIcon = {
                            Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (state.matchIndices.isNotEmpty()) {
                                        Text(
                                            text = "${state.activeMatchPos + 1}/${state.matchIndices.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        IconButton(onClick = {
                                            viewModel.nextSearchMatch()?.let { idx ->
                                                scope.launch { listState.animateScrollToItem(idx) }
                                            }
                                        }, modifier = Modifier.size(28.dp)) {
                                            Icon(painter = painterResource(R.drawable.ic_chevron_down), contentDescription = "Next match", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(onClick = { viewModel.updateSearch("") }, modifier = Modifier.size(28.dp)) {
                                        Icon(painter = painterResource(R.drawable.ic_close), contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.showTimestamps,
                        onClick = viewModel::toggleTimestamps,
                        label = { Text("Timestamps") }
                    )
                    if (state.errorIndices.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.nextErrorLineIndex(errorCursor)?.let { (lineIdx, nextCursor) ->
                                    errorCursor = nextCursor
                                    scope.launch { listState.animateScrollToItem(lineIdx) }
                                }
                            },
                            label = { Text("Next Error (${state.errorIndices.size})") }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = viewModel::expandAllGroups,
                        label = { Text("Expand All") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = viewModel::collapseAllGroups,
                        label = { Text("Collapse Groups") }
                    )
                }
            }
        }

        // Body
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Fetching full job log stream...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            !state.error.isNullOrBlank() -> {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyOrErrorCard(
                        iconRes = R.drawable.ic_warning,
                        title = "Could not load job logs",
                        subtitle = state.error.orEmpty(),
                        actionLabel = "Retry",
                        onAction = { viewModel.loadLogs() },
                        isError = true
                    )
                }
            }

            state.visibleLines.isEmpty() -> {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyOrErrorCard(
                        iconRes = R.drawable.ic_terminal,
                        title = "Log output is empty",
                        subtitle = "GitHub returned no log lines for this job yet."
                    )
                }
            }

            else -> {
                val activeMatchIdx = state.matchIndices.getOrNull(state.activeMatchPos)
                val query = state.searchQuery.trim()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    itemsIndexed(state.visibleLines, key = { _, line -> line.lineNumber }) { idx, line ->
                        val isMatch = query.isNotEmpty() && line.text.contains(query, ignoreCase = true)
                        val isActiveMatch = idx == activeMatchIdx

                        if (line.kind == LogLineKind.GROUP_START && line.groupId != null) {
                            val collapsed = line.groupId in state.collapsedGroups
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(sc.logGutter)
                                    .clickable { viewModel.toggleGroup(line.groupId) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(if (collapsed) R.drawable.ic_chevron_right else R.drawable.ic_chevron_down),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = line.text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            val bgColor = when {
                                isActiveMatch -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                isMatch -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                line.kind == LogLineKind.ERROR -> sc.failure.copy(alpha = 0.15f)
                                line.kind == LogLineKind.WARNING -> sc.queued.copy(alpha = 0.10f)
                                else -> Color.Transparent
                            }
                            val textColor = when (line.kind) {
                                LogLineKind.ERROR -> sc.failure
                                LogLineKind.WARNING -> sc.queued
                                LogLineKind.COMMAND -> MaterialTheme.colorScheme.secondary
                                LogLineKind.SUCCESS -> sc.success
                                else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bgColor)
                                    .horizontalScroll(horizontalScroll)
                                    .padding(horizontal = 10.dp, vertical = 1.5.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = line.lineNumber.toString().padStart(4, ' '),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                )
                                Spacer(Modifier.width(10.dp))
                                if (state.showTimestamps && line.timestamp != null) {
                                    Text(
                                        text = line.timestamp,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = line.text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = textColor,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
