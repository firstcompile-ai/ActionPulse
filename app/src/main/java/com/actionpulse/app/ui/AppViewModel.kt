package com.actionpulse.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.actionpulse.app.AppContainer
import com.actionpulse.app.core.network.ApiResult
import com.actionpulse.app.core.network.RateLimitInfo
import com.actionpulse.app.core.storage.AppPreferences
import com.actionpulse.app.core.storage.ThemeMode
import com.actionpulse.app.core.util.DownloadResult
import com.actionpulse.app.data.local.CachedRepoEntity
import com.actionpulse.app.data.model.DeviceCodeResponse
import com.actionpulse.app.data.model.GitHubBranch
import com.actionpulse.app.data.model.GitHubRelease
import com.actionpulse.app.data.model.GitHubWorkflow
import com.actionpulse.app.data.model.ReleaseAsset
import com.actionpulse.app.data.model.WorkflowArtifact
import com.actionpulse.app.data.model.WorkflowRun
import com.actionpulse.app.data.repository.WorkflowDispatchMetadata
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class RunFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    FAILED("Failed"),
    SUCCESS("Passed")
}

data class DownloadProgressState(
    val itemKey: String,
    val title: String,
    val progress: Float,
    val statusText: String,
    val isFinished: Boolean = false,
    val completedFile: File? = null,
    val isApk: Boolean = false,
    val error: String? = null
)

data class OAuthFlowUiState(
    val isRequestingCode: Boolean = false,
    val deviceCode: DeviceCodeResponse? = null,
    val isPolling: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null,
    val secondsRemaining: Int = 0
)

data class DispatchSheetState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val workflows: List<GitHubWorkflow> = emptyList(),
    val branches: List<GitHubBranch> = emptyList(),
    val selectedWorkflow: GitHubWorkflow? = null,
    val selectedBranch: String = "",
    val metadata: WorkflowDispatchMetadata? = null,
    val isLoadingMetadata: Boolean = false,
    val isDispatching: Boolean = false,
    val error: String? = null
)

data class MainUiState(
    val isAuthenticated: Boolean = false,
    val authLoading: Boolean = false,
    val authError: String? = null,
    val authMethod: String = "PAT",
    val tokenScopes: String = "",
    val repos: List<CachedRepoEntity> = emptyList(),
    val reposLoading: Boolean = false,
    val selectedRepo: CachedRepoEntity? = null,
    val runs: List<WorkflowRun> = emptyList(),
    val runsLoading: Boolean = false,
    val runsError: String? = null,
    val runFilter: RunFilter = RunFilter.ALL,
    val lastRunsSyncMillis: Long = 0L,
    val pollCountdownSeconds: Int = POLL_INTERVAL_SECONDS,
    val isPollingNow: Boolean = false,
    val artifacts: List<WorkflowArtifact> = emptyList(),
    val releases: List<GitHubRelease> = emptyList(),
    val buildsLoading: Boolean = false,
    val buildsError: String? = null,
    val snackbarMessage: String? = null,
    val downloadState: DownloadProgressState? = null,
    val oauthState: OAuthFlowUiState = OAuthFlowUiState(),
    val dispatchState: DispatchSheetState = DispatchSheetState()
) {
    val hasActiveRuns: Boolean
        get() = runs.any { it.isActive }

    val filteredRuns: List<WorkflowRun>
        get() = when (runFilter) {
            RunFilter.ALL -> runs
            RunFilter.ACTIVE -> runs.filter { it.isActive }
            RunFilter.FAILED -> runs.filter { it.isFailure }
            RunFilter.SUCCESS -> runs.filter { it.isSuccess }
        }

    companion object {
        const val POLL_INTERVAL_SECONDS = 15
    }
}

class AppViewModel(
    private val container: AppContainer
) : ViewModel() {
    private val repo = container.repository
    private val tokenStore = container.tokenStore
    private val prefsStore = container.preferencesStore
    private val downloader = container.apkDownloader

    val preferences: StateFlow<AppPreferences> = prefsStore.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val rateLimit: StateFlow<RateLimitInfo?> = container.networkModule.rateLimitTracker.state

    val cachedRepoCount: StateFlow<Int> = repo.observeCachedRepoCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _uiState = MutableStateFlow(
        MainUiState(
            isAuthenticated = tokenStore.hasToken(),
            authMethod = tokenStore.getAuthMethod(),
            tokenScopes = tokenStore.getScopes()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var runsObserveJob: Job? = null
    private var pollingJob: Job? = null
    private var oauthPollJob: Job? = null

    init {
        viewModelScope.launch {
            repo.observeCachedRepos().collect { cached ->
                _uiState.update { state ->
                    val target = state.selectedRepo?.fullName
                        ?: preferences.value.selectedRepoFullName
                    val selected = cached.find { it.fullName == target } ?: cached.firstOrNull()
                    state.copy(repos = cached, selectedRepo = selected)
                }
                val activeRepoName = _uiState.value.selectedRepo?.fullName
                if (activeRepoName != null && runsObserveJob == null) {
                    observeRunsFor(activeRepoName)
                }
            }
        }

        if (_uiState.value.isAuthenticated) {
            bootstrapAuthenticatedSession()
        }
    }

    private fun bootstrapAuthenticatedSession() {
        viewModelScope.launch {
            when (val userRes = repo.refreshAuthenticatedUser()) {
                is ApiResult.Success -> {
                    val (user, scopes) = userRes.data
                    prefsStore.saveUserProfile(user.login, user.name ?: user.login, user.avatarUrl)
                    _uiState.update {
                        it.copy(
                            tokenScopes = scopes.ifBlank { tokenStore.getScopes() },
                            authMethod = tokenStore.getAuthMethod()
                        )
                    }
                }
                is ApiResult.Error -> {
                    if (userRes.code == 401) {
                        signOut()
                        _uiState.update { it.copy(authError = userRes.message) }
                        return@launch
                    }
                }
            }
            refreshRepos(initialLoad = true)
        }
        startAutoPollLoop()
    }

    fun connectWithPat(token: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, authError = null) }
            when (val result = repo.validateAndSavePat(token)) {
                is ApiResult.Success -> {
                    val (user, scopes) = result.data
                    prefsStore.saveUserProfile(user.login, user.name ?: user.login, user.avatarUrl)
                    _uiState.update {
                        it.copy(
                            isAuthenticated = true,
                            authLoading = false,
                            authError = null,
                            authMethod = "PAT",
                            tokenScopes = scopes
                        )
                    }
                    refreshRepos(initialLoad = true)
                    startAutoPollLoop()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(authLoading = false, authError = result.message) }
                }
            }
        }
    }

    fun startOAuthDeviceFlow(clientId: String) {
        val cleaned = clientId.trim()
        if (cleaned.isBlank()) {
            _uiState.update {
                it.copy(oauthState = it.oauthState.copy(error = "Enter your GitHub OAuth App Client ID."))
            }
            return
        }
        oauthPollJob?.cancel()
        viewModelScope.launch {
            prefsStore.setOAuthClientId(cleaned)
            _uiState.update {
                it.copy(oauthState = OAuthFlowUiState(isRequestingCode = true))
            }
            when (val res = repo.requestDeviceCode(cleaned)) {
                is ApiResult.Success -> {
                    val code = res.data
                    _uiState.update {
                        it.copy(
                            oauthState = OAuthFlowUiState(
                                deviceCode = code,
                                isPolling = true,
                                secondsRemaining = code.expiresIn,
                                statusMessage = "Waiting for authorization on GitHub..."
                            )
                        )
                    }
                    pollOAuthToken(cleaned, code)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(oauthState = OAuthFlowUiState(error = res.message))
                    }
                }
            }
        }
    }

    private fun pollOAuthToken(clientId: String, code: DeviceCodeResponse) {
        oauthPollJob = viewModelScope.launch {
            var intervalSec = code.interval.coerceAtLeast(5)
            var remaining = code.expiresIn

            while (remaining > 0) {
                var waited = 0
                while (waited < intervalSec && remaining > 0) {
                    delay(1000L)
                    waited++
                    remaining--
                    _uiState.update {
                        it.copy(oauthState = it.oauthState.copy(secondsRemaining = remaining))
                    }
                }
                if (remaining <= 0) break

                when (val pollRes = repo.pollDeviceToken(clientId, code.deviceCode)) {
                    is ApiResult.Success -> {
                        val body = pollRes.data
                        val accessToken = body.accessToken
                        if (!accessToken.isNullOrBlank()) {
                            _uiState.update {
                                it.copy(
                                    oauthState = it.oauthState.copy(
                                        isPolling = false,
                                        statusMessage = "Authorized! Loading account..."
                                    )
                                )
                            }
                            when (val userRes = repo.saveOAuthTokenAndLoadUser(accessToken, body.scope.orEmpty())) {
                                is ApiResult.Success -> {
                                    val (user, scopes) = userRes.data
                                    prefsStore.saveUserProfile(user.login, user.name ?: user.login, user.avatarUrl)
                                    _uiState.update {
                                        it.copy(
                                            isAuthenticated = true,
                                            authMethod = "OAuth Device",
                                            tokenScopes = scopes,
                                            oauthState = OAuthFlowUiState()
                                        )
                                    }
                                    refreshRepos(initialLoad = true)
                                    startAutoPollLoop()
                                }
                                is ApiResult.Error -> {
                                    _uiState.update {
                                        it.copy(oauthState = OAuthFlowUiState(error = userRes.message))
                                    }
                                }
                            }
                            return@launch
                        }

                        when (body.error) {
                            "authorization_pending" -> {
                                _uiState.update {
                                    it.copy(oauthState = it.oauthState.copy(statusMessage = "Waiting for approval on GitHub..."))
                                }
                            }
                            "slow_down" -> {
                                intervalSec = (body.interval ?: (intervalSec + 5)).coerceAtLeast(intervalSec + 5)
                            }
                            "expired_token" -> {
                                _uiState.update {
                                    it.copy(oauthState = OAuthFlowUiState(error = "Device code expired. Please request a new code."))
                                }
                                return@launch
                            }
                            "access_denied" -> {
                                _uiState.update {
                                    it.copy(oauthState = OAuthFlowUiState(error = "Authorization was cancelled on GitHub."))
                                }
                                return@launch
                            }
                            else -> {
                                _uiState.update {
                                    it.copy(oauthState = OAuthFlowUiState(error = body.errorDescription ?: body.error ?: "OAuth failed."))
                                }
                                return@launch
                            }
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(oauthState = it.oauthState.copy(statusMessage = "Retrying: ${pollRes.message}"))
                        }
                    }
                }
            }
            _uiState.update {
                it.copy(oauthState = OAuthFlowUiState(error = "Device code expired. Start a new flow."))
            }
        }
    }

    fun cancelOAuthFlow() {
        oauthPollJob?.cancel()
        _uiState.update { it.copy(oauthState = OAuthFlowUiState()) }
    }

    fun refreshRepos(initialLoad: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(reposLoading = true) }
            when (val res = repo.syncRepos()) {
                is ApiResult.Success -> {
                    val list = res.data
                    val savedName = preferences.value.selectedRepoFullName
                    val chosen = list.find { it.fullName == _uiState.value.selectedRepo?.fullName }
                        ?: list.find { it.fullName == savedName }
                        ?: list.firstOrNull()
                    _uiState.update { it.copy(reposLoading = false, repos = list, selectedRepo = chosen) }
                    if (chosen != null) {
                        prefsStore.setSelectedRepo(chosen.fullName)
                        observeRunsFor(chosen.fullName)
                        refreshRuns(silent = false)
                        if (initialLoad) refreshBuilds()
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(reposLoading = false, runsError = res.message)
                    }
                }
            }
        }
    }

    fun selectRepo(repoEntity: CachedRepoEntity) {
        if (_uiState.value.selectedRepo?.fullName == repoEntity.fullName) return
        viewModelScope.launch {
            prefsStore.setSelectedRepo(repoEntity.fullName)
        }
        _uiState.update {
            it.copy(
                selectedRepo = repoEntity,
                runs = emptyList(),
                runsError = null,
                artifacts = emptyList(),
                releases = emptyList(),
                buildsError = null,
                pollCountdownSeconds = MainUiState.POLL_INTERVAL_SECONDS
            )
        }
        observeRunsFor(repoEntity.fullName)
        refreshRuns(silent = false)
        refreshBuilds()
    }

    fun toggleRepoPin(repoEntity: CachedRepoEntity) {
        viewModelScope.launch {
            repo.toggleRepoPin(repoEntity.fullName, repoEntity.isPinned)
        }
    }

    private fun observeRunsFor(repoFullName: String) {
        runsObserveJob?.cancel()
        runsObserveJob = viewModelScope.launch {
            repo.observeCachedRuns(repoFullName).collect { cachedRuns ->
                _uiState.update { state ->
                    if (state.selectedRepo?.fullName == repoFullName) {
                        state.copy(runs = cachedRuns)
                    } else state
                }
            }
        }
    }

    fun setRunFilter(filter: RunFilter) {
        _uiState.update { it.copy(runFilter = filter) }
    }

    fun refreshRuns(silent: Boolean = false) {
        val repoName = _uiState.value.selectedRepo?.fullName ?: return
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(runsLoading = true, runsError = null) }
            else _uiState.update { it.copy(isPollingNow = true) }

            when (val res = repo.syncWorkflowRuns(repoName)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            runs = res.data,
                            runsLoading = false,
                            isPollingNow = false,
                            runsError = null,
                            lastRunsSyncMillis = System.currentTimeMillis(),
                            pollCountdownSeconds = MainUiState.POLL_INTERVAL_SECONDS
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            runsLoading = false,
                            isPollingNow = false,
                            runsError = res.message,
                            pollCountdownSeconds = MainUiState.POLL_INTERVAL_SECONDS
                        )
                    }
                }
            }
        }
    }

    fun refreshBuilds() {
        val repoName = _uiState.value.selectedRepo?.fullName ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(buildsLoading = true, buildsError = null) }
            val artRes = repo.fetchRepoArtifacts(repoName)
            val relRes = repo.fetchReleases(repoName)

            val artifacts = (artRes as? ApiResult.Success)?.data ?: _uiState.value.artifacts
            val releases = (relRes as? ApiResult.Success)?.data ?: _uiState.value.releases
            val error = when {
                artRes is ApiResult.Error && relRes is ApiResult.Error -> artRes.message
                artRes is ApiResult.Error -> artRes.message
                relRes is ApiResult.Error -> relRes.message
                else -> null
            }

            _uiState.update {
                it.copy(
                    artifacts = artifacts,
                    releases = releases,
                    buildsLoading = false,
                    buildsError = error
                )
            }
        }
    }

    private fun startAutoPollLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _uiState.value
                val autoPoll = preferences.value.autoPollEnabled
                if (!state.isAuthenticated || !autoPoll || state.selectedRepo == null || !state.hasActiveRuns) {
                    if (state.pollCountdownSeconds != MainUiState.POLL_INTERVAL_SECONDS) {
                        _uiState.update { it.copy(pollCountdownSeconds = MainUiState.POLL_INTERVAL_SECONDS) }
                    }
                    continue
                }
                if (state.isPollingNow || state.runsLoading) continue

                val next = state.pollCountdownSeconds - 1
                if (next <= 0) {
                    refreshRuns(silent = true)
                } else {
                    _uiState.update { it.copy(pollCountdownSeconds = next) }
                }
            }
        }
    }

    fun openDispatchSheet() {
        val selected = _uiState.value.selectedRepo ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    dispatchState = DispatchSheetState(
                        isOpen = true,
                        isLoading = true,
                        selectedBranch = selected.defaultBranch
                    )
                )
            }
            val wfRes = repo.fetchWorkflows(selected.fullName)
            val brRes = repo.fetchBranches(selected.fullName)
            if (wfRes is ApiResult.Error) {
                _uiState.update {
                    it.copy(dispatchState = it.dispatchState.copy(isLoading = false, error = wfRes.message))
                }
                return@launch
            }
            val workflows = (wfRes as ApiResult.Success).data
            val branches = (brRes as? ApiResult.Success)?.data.orEmpty()
            val defaultBranch = branches.find { it.name == selected.defaultBranch }?.name
                ?: branches.firstOrNull()?.name
                ?: selected.defaultBranch
            val firstWf = workflows.firstOrNull()

            _uiState.update {
                it.copy(
                    dispatchState = DispatchSheetState(
                        isOpen = true,
                        isLoading = false,
                        workflows = workflows,
                        branches = branches,
                        selectedWorkflow = firstWf,
                        selectedBranch = defaultBranch
                    )
                )
            }
            if (firstWf != null) {
                loadWorkflowInputs(firstWf, defaultBranch)
            }
        }
    }

    fun selectDispatchWorkflow(workflow: GitHubWorkflow) {
        val branch = _uiState.value.dispatchState.selectedBranch
        _uiState.update {
            it.copy(dispatchState = it.dispatchState.copy(selectedWorkflow = workflow, error = null))
        }
        loadWorkflowInputs(workflow, branch)
    }

    fun selectDispatchBranch(branch: String) {
        val wf = _uiState.value.dispatchState.selectedWorkflow
        _uiState.update {
            it.copy(dispatchState = it.dispatchState.copy(selectedBranch = branch, error = null))
        }
        if (wf != null) {
            loadWorkflowInputs(wf, branch)
        }
    }

    private fun loadWorkflowInputs(workflow: GitHubWorkflow, ref: String) {
        val repoName = _uiState.value.selectedRepo?.fullName ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(dispatchState = it.dispatchState.copy(isLoadingMetadata = true, metadata = null))
            }
            when (val res = repo.fetchWorkflowDispatchMetadata(repoName, workflow, ref)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(dispatchState = it.dispatchState.copy(isLoadingMetadata = false, metadata = res.data))
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(dispatchState = it.dispatchState.copy(isLoadingMetadata = false, metadata = null))
                    }
                }
            }
        }
    }

    fun triggerDispatch(inputs: Map<String, String>) {
        val repoName = _uiState.value.selectedRepo?.fullName ?: return
        val ds = _uiState.value.dispatchState
        val wf = ds.selectedWorkflow ?: return
        if (ds.selectedBranch.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(dispatchState = it.dispatchState.copy(isDispatching = true, error = null)) }
            when (val res = repo.dispatchWorkflow(repoName, wf.id, ds.selectedBranch, inputs)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            dispatchState = DispatchSheetState(),
                            snackbarMessage = "Dispatched '${wf.name}' on ${ds.selectedBranch}"
                        )
                    }
                    delay(1800L)
                    refreshRuns(silent = false)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(dispatchState = it.dispatchState.copy(isDispatching = false, error = res.message))
                    }
                }
            }
        }
    }

    fun closeDispatchSheet() {
        _uiState.update { it.copy(dispatchState = DispatchSheetState()) }
    }

    fun downloadArtifact(artifact: WorkflowArtifact) {
        viewModelScope.launch {
            val key = "artifact_${artifact.id}"
            _uiState.update {
                it.copy(downloadState = DownloadProgressState(key, artifact.name, 0f, "Starting..."))
            }
            val result = downloader.downloadArtifact(
                archiveUrl = artifact.archiveDownloadUrl,
                artifactName = artifact.name
            ) { progress, status ->
                _uiState.update {
                    it.copy(downloadState = DownloadProgressState(key, artifact.name, progress, status))
                }
            }
            handleDownloadResult(key, artifact.name, result)
        }
    }

    fun downloadReleaseAsset(asset: ReleaseAsset) {
        val isPrivate = _uiState.value.selectedRepo?.isPrivate ?: false
        viewModelScope.launch {
            val key = "release_${asset.id}"
            _uiState.update {
                it.copy(downloadState = DownloadProgressState(key, asset.name, 0f, "Starting..."))
            }
            val result = downloader.downloadReleaseAsset(
                assetApiUrl = asset.url,
                browserDownloadUrl = asset.browserDownloadUrl,
                assetName = asset.name,
                isPrivateRepo = isPrivate
            ) { progress, status ->
                _uiState.update {
                    it.copy(downloadState = DownloadProgressState(key, asset.name, progress, status))
                }
            }
            handleDownloadResult(key, asset.name, result)
        }
    }

    private fun handleDownloadResult(key: String, title: String, result: DownloadResult) {
        when (result) {
            is DownloadResult.Success -> {
                _uiState.update {
                    it.copy(
                        downloadState = DownloadProgressState(
                            itemKey = key,
                            title = result.file.name,
                            progress = 1f,
                            statusText = if (result.extractedFromZip) "APK extracted & saved" else "Saved to Downloads",
                            isFinished = true,
                            completedFile = result.file,
                            isApk = result.isApk
                        ),
                        snackbarMessage = if (result.isApk) "APK ready: ${result.file.name}" else "Saved: ${result.file.name}"
                    )
                }
            }
            is DownloadResult.Failure -> {
                _uiState.update {
                    it.copy(
                        downloadState = DownloadProgressState(
                            itemKey = key,
                            title = title,
                            progress = 0f,
                            statusText = "Failed",
                            error = result.message
                        ),
                        snackbarMessage = result.message
                    )
                }
            }
        }
    }

    fun installDownloadedFile(file: File) {
        downloader.installApk(file).onFailure { e ->
            _uiState.update { it.copy(snackbarMessage = e.message ?: "Unable to launch installer.") }
        }
    }

    fun shareDownloadedFile(file: File, isApk: Boolean) {
        val mime = if (isApk) "application/vnd.android.package-archive" else "application/zip"
        runCatching { downloader.shareFile(file, mime) }.onFailure { e ->
            _uiState.update { it.copy(snackbarMessage = e.message ?: "Unable to share file.") }
        }
    }

    fun dismissDownloadBanner() {
        _uiState.update { it.copy(downloadState = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setAutoPollEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoPollEnabled(enabled) }
    }

    fun updateOAuthClientId(clientId: String) {
        viewModelScope.launch {
            prefsStore.setOAuthClientId(clientId)
            _uiState.update { it.copy(snackbarMessage = "OAuth Client ID saved") }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repo.clearAllCaches()
            _uiState.update { it.copy(snackbarMessage = "Local cache cleared") }
            if (_uiState.value.isAuthenticated) {
                refreshRepos(initialLoad = true)
            }
        }
    }

    fun signOut() {
        pollingJob?.cancel()
        runsObserveJob?.cancel()
        runsObserveJob = null
        oauthPollJob?.cancel()
        tokenStore.clear()
        container.networkModule.rateLimitTracker.clear()
        viewModelScope.launch {
            repo.clearAllCaches()
            prefsStore.clearSessionData()
        }
        _uiState.value = MainUiState(isAuthenticated = false)
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppViewModel(container) as T
        }
    }
}
