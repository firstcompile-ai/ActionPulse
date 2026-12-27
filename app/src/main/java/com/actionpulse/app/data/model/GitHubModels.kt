package com.actionpulse.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubUser(
    val id: Long = 0,
    val login: String = "",
    val name: String? = null,
    @SerialName("avatar_url") val avatarUrl: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("public_repos") val publicRepos: Int = 0,
    @SerialName("total_private_repos") val totalPrivateRepos: Int = 0
)

@Serializable
data class GitHubOwner(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = ""
)

@Serializable
data class GitHubRepo(
    val id: Long = 0,
    val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    val owner: GitHubOwner = GitHubOwner(),
    val private: Boolean = false,
    val description: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("open_issues_count") val openIssuesCount: Int = 0,
    @SerialName("stargazers_count") val stargazersCount: Int = 0,
    val language: String? = null
)

@Serializable
data class WorkflowRunsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("workflow_runs") val workflowRuns: List<WorkflowRun> = emptyList()
)

@Serializable
data class HeadCommit(
    val id: String = "",
    val message: String = "",
    val timestamp: String? = null
)

@Serializable
data class WorkflowRun(
    val id: Long = 0,
    val name: String? = null,
    @SerialName("display_title") val displayTitle: String? = null,
    @SerialName("run_number") val runNumber: Int = 0,
    @SerialName("run_attempt") val runAttempt: Int = 1,
    @SerialName("head_branch") val headBranch: String? = null,
    @SerialName("head_sha") val headSha: String = "",
    val event: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    @SerialName("workflow_id") val workflowId: Long = 0,
    val path: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("run_started_at") val runStartedAt: String? = null,
    val actor: GitHubOwner? = null,
    @SerialName("head_commit") val headCommit: HeadCommit? = null
) {
    val isActive: Boolean
        get() = status == "queued" || status == "in_progress" || status == "waiting" || status == "requested" || status == "pending"

    val isFailure: Boolean
        get() = conclusion == "failure" || conclusion == "timed_out" || conclusion == "startup_failure"

    val isSuccess: Boolean
        get() = conclusion == "success"

    val shortSha: String
        get() = headSha.take(7).ifEmpty { "—" }

    val title: String
        get() = name?.takeIf { it.isNotBlank() } ?: displayTitle?.takeIf { it.isNotBlank() } ?: "Workflow Run"

    val commitHeadline: String
        get() = headCommit?.message?.lineSequence()?.firstOrNull()?.trim().orEmpty()
}

@Serializable
data class JobsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val jobs: List<WorkflowJob> = emptyList()
)

@Serializable
data class WorkflowJob(
    val id: Long = 0,
    @SerialName("run_id") val runId: Long = 0,
    val name: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("runner_name") val runnerName: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val steps: List<JobStep> = emptyList()
) {
    val isActive: Boolean
        get() = status == "queued" || status == "in_progress" || status == "waiting"
}

@Serializable
data class JobStep(
    val name: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    val number: Int = 0,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null
)

@Serializable
data class ArtifactsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val artifacts: List<WorkflowArtifact> = emptyList()
)

@Serializable
data class ArtifactWorkflowRunRef(
    val id: Long = 0,
    @SerialName("head_branch") val headBranch: String? = null,
    @SerialName("head_sha") val headSha: String? = null
)

@Serializable
data class WorkflowArtifact(
    val id: Long = 0,
    val name: String = "",
    @SerialName("size_in_bytes") val sizeInBytes: Long = 0,
    @SerialName("archive_download_url") val archiveDownloadUrl: String = "",
    val expired: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("workflow_run") val workflowRun: ArtifactWorkflowRunRef? = null
) {
    val looksLikeApk: Boolean
        get() = name.contains("apk", ignoreCase = true) || name.contains("android", ignoreCase = true) || name.contains("debug", ignoreCase = true) || name.contains("release", ignoreCase = true)
}

@Serializable
data class WorkflowsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val workflows: List<GitHubWorkflow> = emptyList()
)

@Serializable
data class GitHubWorkflow(
    val id: Long = 0,
    val name: String = "",
    val path: String = "",
    val state: String = "",
    @SerialName("html_url") val htmlUrl: String = ""
)

@Serializable
data class RepoContentResponse(
    val name: String = "",
    val path: String = "",
    val encoding: String = "",
    val content: String = ""
)

@Serializable
data class GitHubBranch(
    val name: String = ""
)

@Serializable
data class WorkflowDispatchRequest(
    val ref: String,
    val inputs: Map<String, String> = emptyMap()
)

@Serializable
data class GitHubRelease(
    val id: Long = 0,
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<ReleaseAsset> = emptyList()
)

@Serializable
data class ReleaseAsset(
    val id: Long = 0,
    val name: String = "",
    val url: String = "",
    @SerialName("content_type") val contentType: String = "",
    val size: Long = 0,
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("updated_at") val updatedAt: String? = null
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
}

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String = "",
    @SerialName("user_code") val userCode: String = "",
    @SerialName("verification_uri") val verificationUri: String = "https://github.com/login/device",
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null
)

@Serializable
data class DeviceTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("token_type") val tokenType: String? = null,
    val scope: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val interval: Int? = null
)
