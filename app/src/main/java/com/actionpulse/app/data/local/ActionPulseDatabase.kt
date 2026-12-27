package com.actionpulse.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.actionpulse.app.data.model.GitHubOwner
import com.actionpulse.app.data.model.GitHubRepo
import com.actionpulse.app.data.model.HeadCommit
import com.actionpulse.app.data.model.WorkflowRun
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "repos")
data class CachedRepoEntity(
    @PrimaryKey val fullName: String,
    val id: Long,
    val name: String,
    val ownerLogin: String,
    val ownerAvatarUrl: String,
    val isPrivate: Boolean,
    val description: String?,
    val defaultBranch: String,
    val updatedAt: String?,
    val pushedAt: String?,
    val htmlUrl: String,
    val language: String?,
    val stargazersCount: Int,
    val isPinned: Boolean = false,
    val syncedAtMillis: Long = System.currentTimeMillis()
)

fun CachedRepoEntity.toModel(): GitHubRepo = GitHubRepo(
    id = id,
    name = name,
    fullName = fullName,
    owner = GitHubOwner(login = ownerLogin, avatarUrl = ownerAvatarUrl),
    private = isPrivate,
    description = description,
    defaultBranch = defaultBranch,
    updatedAt = updatedAt,
    pushedAt = pushedAt,
    htmlUrl = htmlUrl,
    stargazersCount = stargazersCount,
    language = language
)

fun GitHubRepo.toEntity(isPinned: Boolean, syncedAt: Long): CachedRepoEntity = CachedRepoEntity(
    fullName = fullName,
    id = id,
    name = name,
    ownerLogin = owner.login,
    ownerAvatarUrl = owner.avatarUrl,
    isPrivate = private,
    description = description,
    defaultBranch = defaultBranch,
    updatedAt = updatedAt,
    pushedAt = pushedAt,
    htmlUrl = htmlUrl,
    language = language,
    stargazersCount = stargazersCount,
    isPinned = isPinned,
    syncedAtMillis = syncedAt
)

@Entity(tableName = "workflow_runs")
data class CachedRunEntity(
    @PrimaryKey val id: Long,
    val repoFullName: String,
    val name: String?,
    val displayTitle: String?,
    val runNumber: Int,
    val runAttempt: Int,
    val headBranch: String?,
    val headSha: String,
    val event: String,
    val status: String?,
    val conclusion: String?,
    val workflowId: Long,
    val path: String,
    val htmlUrl: String,
    val createdAt: String?,
    val updatedAt: String?,
    val runStartedAt: String?,
    val actorLogin: String?,
    val actorAvatarUrl: String?,
    val commitMessage: String?,
    val syncedAtMillis: Long = System.currentTimeMillis()
)

fun CachedRunEntity.toModel(): WorkflowRun = WorkflowRun(
    id = id,
    name = name,
    displayTitle = displayTitle,
    runNumber = runNumber,
    runAttempt = runAttempt,
    headBranch = headBranch,
    headSha = headSha,
    event = event,
    status = status,
    conclusion = conclusion,
    workflowId = workflowId,
    path = path,
    htmlUrl = htmlUrl,
    createdAt = createdAt,
    updatedAt = updatedAt,
    runStartedAt = runStartedAt,
    actor = actorLogin?.let { GitHubOwner(it, actorAvatarUrl.orEmpty()) },
    headCommit = commitMessage?.let { HeadCommit(id = headSha, message = it) }
)

fun WorkflowRun.toEntity(repoFullName: String, syncedAt: Long): CachedRunEntity = CachedRunEntity(
    id = id,
    repoFullName = repoFullName,
    name = name,
    displayTitle = displayTitle,
    runNumber = runNumber,
    runAttempt = runAttempt,
    headBranch = headBranch,
    headSha = headSha,
    event = event,
    status = status,
    conclusion = conclusion,
    workflowId = workflowId,
    path = path,
    htmlUrl = htmlUrl,
    createdAt = createdAt,
    updatedAt = updatedAt,
    runStartedAt = runStartedAt,
    actorLogin = actor?.login,
    actorAvatarUrl = actor?.avatarUrl,
    commitMessage = headCommit?.message,
    syncedAtMillis = syncedAt
)

@Dao
interface ActionPulseDao {
    @Query("SELECT * FROM repos ORDER BY isPinned DESC, pushedAt DESC, updatedAt DESC")
    fun observeRepos(): Flow<List<CachedRepoEntity>>

    @Query("SELECT fullName FROM repos WHERE isPinned = 1")
    suspend fun getPinnedRepoNames(): List<String>

    @Query("SELECT COUNT(*) FROM repos")
    fun observeRepoCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepos(repos: List<CachedRepoEntity>)

    @Query("DELETE FROM repos")
    suspend fun clearRepos()

    @Query("UPDATE repos SET isPinned = :pinned WHERE fullName = :fullName")
    suspend fun setRepoPinned(fullName: String, pinned: Boolean)

    @Query("SELECT * FROM workflow_runs WHERE repoFullName = :repoFullName ORDER BY createdAt DESC, id DESC")
    fun observeRuns(repoFullName: String): Flow<List<CachedRunEntity>>

    @Query("DELETE FROM workflow_runs WHERE repoFullName = :repoFullName")
    suspend fun clearRunsForRepo(repoFullName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRuns(runs: List<CachedRunEntity>)

    @Query("DELETE FROM workflow_runs")
    suspend fun clearAllRuns()
}

@Database(
    entities = [CachedRepoEntity::class, CachedRunEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ActionPulseDatabase : RoomDatabase() {
    abstract fun dao(): ActionPulseDao

    companion object {
        @Volatile
        private var INSTANCE: ActionPulseDatabase? = null

        fun getInstance(context: Context): ActionPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ActionPulseDatabase::class.java,
                    "actionpulse.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
