package com.actionpulse.app.ui.screens.rundetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.actionpulse.app.AppContainer
import com.actionpulse.app.core.network.ApiResult
import com.actionpulse.app.data.model.WorkflowArtifact
import com.actionpulse.app.data.model.WorkflowJob
import com.actionpulse.app.data.model.WorkflowRun
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RunDetailUiState(
    val run: WorkflowRun? = null,
    val jobs: List<WorkflowJob> = emptyList(),
    val artifacts: List<WorkflowArtifact> = emptyList(),
    val isLoading: Boolean = true,
    val actionInProgress: String? = null,
    val error: String? = null,
    val message: String? = null,
    val expandedJobIds: Set<Long> = emptySet(),
    val pollCountdown: Int = 15
)

class RunDetailViewModel(
    private val container: AppContainer,
    private val repoFullName: String,
    private val runId: Long
) : ViewModel() {
    private val repo = container.repository

    private val _uiState = MutableStateFlow(RunDetailUiState())
    val uiState: StateFlow<RunDetailUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    init {
        refresh(initial = true)
        startPollingIfActive()
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            if (initial) _uiState.update { it.copy(isLoading = true, error = null) }

            val runRes = repo.fetchWorkflowRun(repoFullName, runId)
            val jobsRes = repo.fetchRunJobs(repoFullName, runId)
            val artRes = repo.fetchRunArtifacts(repoFullName, runId)

            val run = (runRes as? ApiResult.Success)?.data ?: _uiState.value.run
            val jobs = (jobsRes as? ApiResult.Success)?.data ?: _uiState.value.jobs
            val artifacts = (artRes as? ApiResult.Success)?.data ?: _uiState.value.artifacts
            val err = when {
                runRes is ApiResult.Error -> runRes.message
                jobsRes is ApiResult.Error -> jobsRes.message
                else -> null
            }

            _uiState.update { state ->
                val defaultExpanded = if (state.expandedJobIds.isEmpty() && jobs.isNotEmpty()) {
                    jobs.filter { it.conclusion == "failure" || it.isActive }
                        .map { it.id }
                        .ifEmpty { listOf(jobs.first().id) }
                        .toSet()
                } else state.expandedJobIds

                state.copy(
                    run = run,
                    jobs = jobs,
                    artifacts = artifacts,
                    isLoading = false,
                    error = err,
                    expandedJobIds = defaultExpanded,
                    pollCountdown = 15
                )
            }
        }
    }

    private fun startPollingIfActive() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val s = _uiState.value
                val isActive = s.run?.isActive == true || s.jobs.any { it.isActive }
                if (!isActive) {
                    if (s.pollCountdown != 15) _uiState.update { it.copy(pollCountdown = 15) }
                    continue
                }
                val next = s.pollCountdown - 1
                if (next <= 0) {
                    refresh(initial = false)
                } else {
                    _uiState.update { it.copy(pollCountdown = next) }
                }
            }
        }
    }

    fun toggleJobExpanded(jobId: Long) {
        _uiState.update { state ->
            val updated = state.expandedJobIds.toMutableSet()
            if (!updated.add(jobId)) updated.remove(jobId)
            state.copy(expandedJobIds = updated)
        }
    }

    fun rerunFailedJobs() {
        performAction("Re-running failed jobs...") {
            repo.rerunFailedJobs(repoFullName, runId)
        }
    }

    fun rerunAll() {
        performAction("Re-running workflow...") {
            repo.rerunWorkflow(repoFullName, runId)
        }
    }

    fun cancelRun() {
        performAction("Cancelling run...") {
            repo.cancelWorkflowRun(repoFullName, runId)
        }
    }

    private fun performAction(label: String, action: suspend () -> ApiResult<Unit>) {
        viewModelScope.launch {
            _uiState.update { it.copy(actionInProgress = label, error = null) }
            when (val res = action()) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(actionInProgress = null, message = "Command accepted by GitHub.") }
                    delay(1200L)
                    refresh(initial = false)
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(actionInProgress = null, error = res.message) }
                }
            }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    class Factory(
        private val container: AppContainer,
        private val repoFullName: String,
        private val runId: Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RunDetailViewModel(container, repoFullName, runId) as T
        }
    }
}
