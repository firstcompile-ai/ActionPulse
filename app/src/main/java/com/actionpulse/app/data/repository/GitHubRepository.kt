package com.actionpulse.app.data.repository

import android.util.Base64
import com.actionpulse.app.core.network.ApiResult
import com.actionpulse.app.core.network.GitHubErrorMapper
import com.actionpulse.app.core.network.NetworkModule
import com.actionpulse.app.core.security.EncryptedTokenStore
import com.actionpulse.app.core.util.DispatchInputSpec
import com.actionpulse.app.core.util.WorkflowYamlParser
import com.actionpulse.app.data.local.ActionPulseDao
import com.actionpulse.app.data.local.CachedRepoEntity
import com.actionpulse.app.data.local.toEntity
import com.actionpulse.app.data.local.toModel
import com.actionpulse.app.data.model.DeviceCodeResponse
import com.actionpulse.app.data.model.DeviceTokenResponse
import com.actionpulse.app.data.model.GitHubBranch
import com.actionpulse.app.data.model.GitHubRelease
import com.actionpulse.app.data.model.GitHubUser
import com.actionpulse.app.data.model.GitHubWorkflow
import com.actionpulse.app.data.model.WorkflowArtifact
import com.actionpulse.app.data.model.WorkflowDispatchRequest
import com.actionpulse.app.data.model.WorkflowJob
import com.actionpulse.app.data.model.WorkflowRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody
import retrofit2.Response

data class WorkflowDispatchMetadata(
    val workflow: GitHubWorkflow,
    val supportsDispatch: Boolean,
    val inputs: List<DispatchInputSpec>
)

class GitHubRepository(
    private val networkModule: NetworkModule,
    private val tokenStore: EncryptedTokenStore,
    private val dao: ActionPulseDao
) {
    private val api get() = networkModule.apiService
    private val oauth get() = networkModule.oauthService

    fun observeCachedRepos(): Flow<List<CachedRepoEntity>> = dao.observeRepos()

    fun observeCachedRepoCount(): Flow<Int> = dao.observeRepoCount()

    fun observeCachedRuns(repoFullName: String): Flow<List<WorkflowRun>> =
        dao.observeRuns(repoFullName).map { list -> list.map { it.toModel() } }

    suspend fun toggleRepoPin(fullName: String, currentlyPinned: Boolean) {
        dao.setRepoPinned(fullName, !currentlyPinned)
    }

    suspend fun clearAllCaches() {
        dao.clearAllRuns()
        dao.clearRepos()
    }

    suspend fun validateAndSavePat(token: String): ApiResult<Pair<GitHubUser, String>> =
        withContext(Dispatchers.IO) {
            val trimmed = token.trim()
            if (trimmed.isBlank()) {
                return@withContext ApiResult.Error("Please paste a valid GitHub Personal Access Token.")
            }
            val previousToken = tokenStore.getToken()
            val previousMethod = tokenStore.getAuthMethod()
            val previousScopes = tokenStore.getScopes()
            try {
                tokenStore.saveToken(trimmed, "PAT", "")
                val response = api.getAuthenticatedUser()
                if (response.isSuccessful && response.body() != null) {
                    val user = response.body()!!
                    val scopes = response.headers()["X-OAuth-Scopes"].orEmpty()
                    tokenStore.updateScopes(scopes)
                    ApiResult.Success(user to scopes)
                } else {
                    restoreOrClear(previousToken, previousMethod, previousScopes)
                    ApiResult.Error(extractError(response), response.code())
                }
            } catch (e: Exception) {
                restoreOrClear(previousToken, previousMethod, previousScopes)
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    suspend fun saveOAuthTokenAndLoadUser(token: String, scope: String): ApiResult<Pair<GitHubUser, String>> =
        withContext(Dispatchers.IO) {
            val previousToken = tokenStore.getToken()
            val previousMethod = tokenStore.getAuthMethod()
            val previousScopes = tokenStore.getScopes()
            try {
                tokenStore.saveToken(token.trim(), "OAuth Device", scope)
                val response = api.getAuthenticatedUser()
                if (response.isSuccessful && response.body() != null) {
                    val user = response.body()!!
                    val headerScopes = response.headers()["X-OAuth-Scopes"].orEmpty().ifBlank { scope }
                    tokenStore.updateScopes(headerScopes)
                    ApiResult.Success(user to headerScopes)
                } else {
                    restoreOrClear(previousToken, previousMethod, previousScopes)
                    ApiResult.Error(extractError(response), response.code())
                }
            } catch (e: Exception) {
                restoreOrClear(previousToken, previousMethod, previousScopes)
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    private fun restoreOrClear(prev: String?, method: String, scopes: String) {
        if (!prev.isNullOrBlank()) {
            tokenStore.saveToken(prev, method, scopes)
        } else {
            tokenStore.clear()
        }
    }

    suspend fun requestDeviceCode(clientId: String): ApiResult<DeviceCodeResponse> =
        safeCall { oauth.requestDeviceCode(clientId.trim()) }.let { result ->
            when (result) {
                is ApiResult.Success -> {
                    if (result.data.error != null) {
                        ApiResult.Error(result.data.errorDescription ?: result.data.error)
                    } else if (result.data.deviceCode.isBlank()) {
                        ApiResult.Error("GitHub did not return a device code. Verify your OAuth App Client ID and Device Flow setting.")
                    } else {
                        result
                    }
                }
                is ApiResult.Error -> result
            }
        }

    suspend fun pollDeviceToken(clientId: String, deviceCode: String): ApiResult<DeviceTokenResponse> =
        safeCall { oauth.pollDeviceToken(clientId.trim(), deviceCode) }

    suspend fun refreshAuthenticatedUser(): ApiResult<Pair<GitHubUser, String>> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.getAuthenticatedUser()
                if (response.isSuccessful && response.body() != null) {
                    val scopes = response.headers()["X-OAuth-Scopes"].orEmpty()
                    if (scopes.isNotBlank()) tokenStore.updateScopes(scopes)
                    ApiResult.Success(response.body()!! to scopes)
                } else {
                    ApiResult.Error(extractError(response), response.code())
                }
            } catch (e: Exception) {
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    suspend fun syncRepos(): ApiResult<List<CachedRepoEntity>> = withContext(Dispatchers.IO) {
        when (val result = safeCall { api.getUserRepos() }) {
            is ApiResult.Success -> {
                val pinned = dao.getPinnedRepoNames().toSet()
                val now = System.currentTimeMillis()
                val entities = result.data.map { repo ->
                    repo.toEntity(isPinned = repo.fullName in pinned, syncedAt = now)
                }
                dao.clearRepos()
                dao.upsertRepos(entities)
                ApiResult.Success(entities.sortedWith(compareByDescending<CachedRepoEntity> { it.isPinned }.thenByDescending { it.pushedAt ?: it.updatedAt ?: "" }))
            }
            is ApiResult.Error -> result
        }
    }

    suspend fun syncWorkflowRuns(repoFullName: String): ApiResult<List<WorkflowRun>> =
        withContext(Dispatchers.IO) {
            val (owner, repo) = splitRepo(repoFullName)
                ?: return@withContext ApiResult.Error("Invalid repository name.")
            when (val result = safeCall { api.getWorkflowRuns(owner, repo) }) {
                is ApiResult.Success -> {
                    val now = System.currentTimeMillis()
                    val runs = result.data.workflowRuns
                    dao.clearRunsForRepo(repoFullName)
                    dao.upsertRuns(runs.map { it.toEntity(repoFullName, now) })
                    ApiResult.Success(runs)
                }
                is ApiResult.Error -> result
            }
        }

    suspend fun fetchWorkflowRun(repoFullName: String, runId: Long): ApiResult<WorkflowRun> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeCall { api.getWorkflowRun(owner, repo, runId) }
    }

    suspend fun fetchRunJobs(repoFullName: String, runId: Long): ApiResult<List<WorkflowJob>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return when (val r = safeCall { api.getRunJobs(owner, repo, runId) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.jobs)
            is ApiResult.Error -> r
        }
    }

    suspend fun fetchJobLogs(repoFullName: String, jobId: Long): ApiResult<String> =
        withContext(Dispatchers.IO) {
            val (owner, repo) = splitRepo(repoFullName)
                ?: return@withContext ApiResult.Error("Invalid repository.")
            val url = "${NetworkModule.GITHUB_API_BASE_URL}repos/$owner/$repo/actions/jobs/$jobId/logs"
            try {
                networkModule.executeWithSafeRedirect(
                    url = url,
                    accept = "application/vnd.github+json",
                    includeAuth = true
                ).use { resp ->
                    if (!resp.isSuccessful) {
                        val bodyMsg = runCatching { resp.body?.string() }.getOrNull()
                        val msg = when (resp.code) {
                            404 -> "Logs are not available yet or have expired for this job."
                            else -> GitHubErrorMapper.mapHttpError(resp.code, parseMessageFromJson(bodyMsg))
                        }
                        return@withContext ApiResult.Error(msg, resp.code)
                    }
                    val text = resp.body?.string().orEmpty()
                    ApiResult.Success(text)
                }
            } catch (e: Exception) {
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    suspend fun fetchRepoArtifacts(repoFullName: String): ApiResult<List<WorkflowArtifact>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return when (val r = safeCall { api.getRepoArtifacts(owner, repo) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.artifacts)
            is ApiResult.Error -> r
        }
    }

    suspend fun fetchRunArtifacts(repoFullName: String, runId: Long): ApiResult<List<WorkflowArtifact>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return when (val r = safeCall { api.getRunArtifacts(owner, repo, runId) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.artifacts)
            is ApiResult.Error -> r
        }
    }

    suspend fun fetchReleases(repoFullName: String): ApiResult<List<GitHubRelease>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeCall { api.getReleases(owner, repo) }
    }

    suspend fun fetchWorkflows(repoFullName: String): ApiResult<List<GitHubWorkflow>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return when (val r = safeCall { api.getWorkflows(owner, repo) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.workflows.filter { it.state == "active" })
            is ApiResult.Error -> r
        }
    }

    suspend fun fetchBranches(repoFullName: String): ApiResult<List<GitHubBranch>> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeCall { api.getBranches(owner, repo) }
    }

    suspend fun fetchWorkflowDispatchMetadata(
        repoFullName: String,
        workflow: GitHubWorkflow,
        ref: String
    ): ApiResult<WorkflowDispatchMetadata> = withContext(Dispatchers.IO) {
        val (owner, repo) = splitRepo(repoFullName)
            ?: return@withContext ApiResult.Error("Invalid repository.")
        when (val r = safeCall { api.getRepoFileContent(owner, repo, workflow.path, ref) }) {
            is ApiResult.Success -> {
                val rawContent = r.data.content.replace("\n", "").replace("\r", "")
                val decoded = runCatching {
                    String(Base64.decode(rawContent, Base64.DEFAULT), Charsets.UTF_8)
                }.getOrDefault("")
                ApiResult.Success(
                    WorkflowDispatchMetadata(
                        workflow = workflow,
                        supportsDispatch = WorkflowYamlParser.supportsManualDispatch(decoded),
                        inputs = WorkflowYamlParser.parseDispatchInputs(decoded)
                    )
                )
            }
            is ApiResult.Error -> r
        }
    }

    suspend fun dispatchWorkflow(
        repoFullName: String,
        workflowId: Long,
        ref: String,
        inputs: Map<String, String>
    ): ApiResult<Unit> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeUnitCall {
            api.dispatchWorkflow(owner, repo, workflowId, WorkflowDispatchRequest(ref = ref, inputs = inputs))
        }
    }

    suspend fun rerunWorkflow(repoFullName: String, runId: Long): ApiResult<Unit> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeUnitCall { api.rerunWorkflow(owner, repo, runId) }
    }

    suspend fun rerunFailedJobs(repoFullName: String, runId: Long): ApiResult<Unit> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeUnitCall { api.rerunFailedJobs(owner, repo, runId) }
    }

    suspend fun cancelWorkflowRun(repoFullName: String, runId: Long): ApiResult<Unit> {
        val (owner, repo) = splitRepo(repoFullName) ?: return ApiResult.Error("Invalid repository.")
        return safeUnitCall { api.cancelWorkflowRun(owner, repo, runId) }
    }

    private fun splitRepo(fullName: String): Pair<String, String>? {
        val parts = fullName.split('/')
        return if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            parts[0] to parts[1]
        } else null
    }

    private suspend fun <T> safeCall(block: suspend () -> Response<T>): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val response = block()
                if (response.isSuccessful) {
                    val body = response.body()
                    if (body != null) ApiResult.Success(body)
                    else ApiResult.Error("Empty response from GitHub.", response.code())
                } else {
                    ApiResult.Error(extractError(response), response.code())
                }
            } catch (e: Exception) {
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    private suspend fun safeUnitCall(block: suspend () -> Response<Unit>): ApiResult<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val response = block()
                if (response.isSuccessful) ApiResult.Success(Unit)
                else ApiResult.Error(extractError(response), response.code())
            } catch (e: Exception) {
                ApiResult.Error(GitHubErrorMapper.mapThrowable(e))
            }
        }

    private fun <T> extractError(response: Response<T>): String {
        val errText = runCatching { response.errorBody()?.string() }.getOrNull()
        return GitHubErrorMapper.mapHttpError(response.code(), parseMessageFromJson(errText))
    }

    private fun parseMessageFromJson(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            networkModule.json.parseToJsonElement(raw).jsonObject["message"]?.jsonPrimitive?.content
        }.getOrNull()
    }
}
