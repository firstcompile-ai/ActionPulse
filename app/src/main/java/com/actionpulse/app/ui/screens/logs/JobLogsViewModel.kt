package com.actionpulse.app.ui.screens.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.actionpulse.app.AppContainer
import com.actionpulse.app.core.network.ApiResult
import com.actionpulse.app.core.util.AnsiLogParser
import com.actionpulse.app.core.util.LogLineKind
import com.actionpulse.app.core.util.ParsedLogLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class JobLogsUiState(
    val isLoading: Boolean = true,
    val rawLog: String = "",
    val allLines: List<ParsedLogLine> = emptyList(),
    val visibleLines: List<ParsedLogLine> = emptyList(),
    val collapsedGroups: Set<Int> = emptySet(),
    val showTimestamps: Boolean = false,
    val searchQuery: String = "",
    val matchIndices: List<Int> = emptyList(),
    val errorIndices: List<Int> = emptyList(),
    val activeMatchPos: Int = 0,
    val error: String? = null
)

class JobLogsViewModel(
    private val container: AppContainer,
    private val repoFullName: String,
    private val jobId: Long,
    private val jobName: String
) : ViewModel() {
    private val _uiState = MutableStateFlow(JobLogsUiState())
    val uiState: StateFlow<JobLogsUiState> = _uiState.asStateFlow()

    init {
        loadLogs()
    }

    fun loadLogs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = container.repository.fetchJobLogs(repoFullName, jobId)) {
                is ApiResult.Success -> {
                    val parsed = withContext(Dispatchers.Default) {
                        AnsiLogParser.parse(res.data)
                    }
                    _uiState.update { state ->
                        val next = state.copy(
                            isLoading = false,
                            rawLog = res.data,
                            allLines = parsed,
                            collapsedGroups = emptySet(),
                            error = null
                        )
                        recompute(next)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = res.message) }
                }
            }
        }
    }

    fun updateSearch(query: String) {
        _uiState.update { recompute(it.copy(searchQuery = query, activeMatchPos = 0)) }
    }

    fun toggleTimestamps() {
        _uiState.update { it.copy(showTimestamps = !it.showTimestamps) }
    }

    fun toggleGroup(groupId: Int) {
        _uiState.update { state ->
            val updated = state.collapsedGroups.toMutableSet()
            if (!updated.add(groupId)) updated.remove(groupId)
            recompute(state.copy(collapsedGroups = updated))
        }
    }

    fun expandAllGroups() {
        _uiState.update { recompute(it.copy(collapsedGroups = emptySet())) }
    }

    fun collapseAllGroups() {
        val allGroupIds = _uiState.value.allLines
            .filter { it.kind == LogLineKind.GROUP_START && it.groupId != null }
            .mapNotNull { it.groupId }
            .toSet()
        _uiState.update { recompute(it.copy(collapsedGroups = allGroupIds)) }
    }

    fun nextSearchMatch(): Int? {
        val matches = _uiState.value.matchIndices
        if (matches.isEmpty()) return null
        val nextPos = (_uiState.value.activeMatchPos + 1) % matches.size
        _uiState.update { it.copy(activeMatchPos = nextPos) }
        return matches[nextPos]
    }

    fun nextErrorLineIndex(currentErrorCursor: Int): Pair<Int, Int>? {
        val errors = _uiState.value.errorIndices
        if (errors.isEmpty()) return null
        val nextCursor = currentErrorCursor % errors.size
        return errors[nextCursor] to (nextCursor + 1)
    }

    fun shareLog() {
        val text = _uiState.value.rawLog.ifBlank { return }
        val fileName = "${jobName.take(40)}_${jobId}.txt"
        container.apkDownloader.shareLogText(fileName, text)
    }

    private fun recompute(state: JobLogsUiState): JobLogsUiState {
        val collapsed = state.collapsedGroups
        val query = state.searchQuery.trim()
        val hasQuery = query.isNotEmpty()

        val visible = ArrayList<ParsedLogLine>(state.allLines.size)
        for (line in state.allLines) {
            if (line.kind == LogLineKind.GROUP_END) continue
            if (line.kind == LogLineKind.GROUP_START) {
                visible.add(line)
                continue
            }
            val insideCollapsed = line.groupId != null && line.groupId in collapsed
            if (insideCollapsed && !hasQuery) continue
            visible.add(line)
        }

        val matches = if (hasQuery) {
            visible.mapIndexedNotNull { idx, line ->
                if (line.text.contains(query, ignoreCase = true)) idx else null
            }
        } else emptyList()

        val errors = visible.mapIndexedNotNull { idx, line ->
            if (line.kind == LogLineKind.ERROR) idx else null
        }

        return state.copy(
            visibleLines = visible,
            matchIndices = matches,
            errorIndices = errors,
            activeMatchPos = state.activeMatchPos.coerceIn(0, (matches.size - 1).coerceAtLeast(0))
        )
    }

    class Factory(
        private val container: AppContainer,
        private val repoFullName: String,
        private val jobId: Long,
        private val jobName: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return JobLogsViewModel(container, repoFullName, jobId, jobName) as T
        }
    }
}
