package com.actionpulse.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.actionpulse.app.ui.AppViewModel
import com.actionpulse.app.ui.components.DownloadBanner
import com.actionpulse.app.ui.components.RepoPickerBottomSheet
import com.actionpulse.app.ui.components.WorkflowDispatchBottomSheet
import com.actionpulse.app.ui.screens.auth.AuthScreen
import com.actionpulse.app.ui.screens.downloads.DownloadsScreen
import com.actionpulse.app.ui.screens.logs.JobLogsScreen
import com.actionpulse.app.ui.screens.logs.JobLogsViewModel
import com.actionpulse.app.ui.screens.rundetail.RunDetailScreen
import com.actionpulse.app.ui.screens.rundetail.RunDetailViewModel
import com.actionpulse.app.ui.screens.runs.RunsScreen
import com.actionpulse.app.ui.screens.settings.SettingsScreen
import com.actionpulse.app.ui.theme.ActionPulseTheme

private object Routes {
    const val RUNS = "runs"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val RUN_DETAIL = "run_detail/{repo}/{runId}"
    const val JOB_LOGS = "job_logs/{repo}/{jobId}/{jobName}"

    fun runDetail(repo: String, runId: Long): String =
        "run_detail/${Uri.encode(repo)}/$runId"

    fun jobLogs(repo: String, jobId: Long, jobName: String): String =
        "job_logs/${Uri.encode(repo)}/$jobId/${Uri.encode(jobName.ifBlank { "Job $jobId" })}"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val iconRes: Int
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.RUNS, "Runs", R.drawable.ic_runs),
    BottomNavTab(Routes.DOWNLOADS, "Builds", R.drawable.ic_download),
    BottomNavTab(Routes.SETTINGS, "Settings", R.drawable.ic_settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ActionPulseApp).container
        setContent {
            ActionPulseRoot(container)
        }
    }
}

@Composable
private fun ActionPulseRoot(container: AppContainer) {
    val appViewModel: AppViewModel = viewModel(factory = AppViewModel.Factory(container))
    val uiState by appViewModel.uiState.collectAsState()
    val preferences by appViewModel.preferences.collectAsState()
    val rateLimit by appViewModel.rateLimit.collectAsState()
    val cachedRepoCount by appViewModel.cachedRepoCount.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            appViewModel.consumeSnackbar()
        }
    }

    ActionPulseTheme(themeMode = preferences.themeMode) {
        if (!uiState.isAuthenticated) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    AuthScreen(
                        isLoading = uiState.authLoading,
                        error = uiState.authError,
                        savedClientId = preferences.oauthClientId,
                        oauthState = uiState.oauthState,
                        onConnectPat = appViewModel::connectWithPat,
                        onStartOAuth = appViewModel::startOAuthDeviceFlow,
                        onCancelOAuth = appViewModel::cancelOAuthFlow,
                        onShowMessage = appViewModel::showMessage
                    )
                }
            }
        } else {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            val showBottomBar = currentRoute in setOf(Routes.RUNS, Routes.DOWNLOADS, Routes.SETTINGS)
            var showRepoPicker by remember { mutableStateOf(false) }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (currentRoute != tab.route) {
                                            navController.navigate(tab.route) {
                                                popUpTo(Routes.RUNS) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(tab.iconRes),
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    if (showBottomBar) {
                        DownloadBanner(
                            state = uiState.downloadState,
                            onInstall = appViewModel::installDownloadedFile,
                            onShare = appViewModel::shareDownloadedFile,
                            onDismiss = appViewModel::dismissDownloadBanner
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.RUNS,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(Routes.RUNS) {
                            RunsScreen(
                                state = uiState,
                                autoPollEnabled = preferences.autoPollEnabled,
                                onOpenRepoPicker = { showRepoPicker = true },
                                onRefresh = { appViewModel.refreshRuns(silent = false) },
                                onSelectFilter = appViewModel::setRunFilter,
                                onOpenRun = { run ->
                                    val repoName = uiState.selectedRepo?.fullName ?: return@RunsScreen
                                    navController.navigate(Routes.runDetail(repoName, run.id))
                                },
                                onOpenDispatch = appViewModel::openDispatchSheet
                            )
                        }

                        composable(Routes.DOWNLOADS) {
                            DownloadsScreen(
                                state = uiState,
                                onRefresh = appViewModel::refreshBuilds,
                                onDownloadArtifact = appViewModel::downloadArtifact,
                                onDownloadReleaseAsset = appViewModel::downloadReleaseAsset
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                preferences = preferences,
                                authMethod = uiState.authMethod,
                                tokenScopes = uiState.tokenScopes,
                                cachedRepoCount = cachedRepoCount,
                                rateLimit = rateLimit,
                                onSetTheme = appViewModel::setThemeMode,
                                onSetAutoPoll = appViewModel::setAutoPollEnabled,
                                onSaveOAuthClientId = appViewModel::updateOAuthClientId,
                                onClearCache = appViewModel::clearCache,
                                onSignOut = appViewModel::signOut
                            )
                        }

                        composable(
                            route = Routes.RUN_DETAIL,
                            arguments = listOf(
                                navArgument("repo") { type = NavType.StringType },
                                navArgument("runId") { type = NavType.LongType }
                            )
                        ) { entry ->
                            val repo = Uri.decode(entry.arguments?.getString("repo").orEmpty())
                            val runId = entry.arguments?.getLong("runId") ?: 0L
                            val detailVm: RunDetailViewModel = viewModel(
                                key = "run_${repo}_$runId",
                                factory = RunDetailViewModel.Factory(container, repo, runId)
                            )
                            RunDetailScreen(
                                repoFullName = repo,
                                viewModel = detailVm,
                                downloadState = uiState.downloadState,
                                onBack = { navController.popBackStack() },
                                onOpenLogs = { jobId, jobName ->
                                    navController.navigate(Routes.jobLogs(repo, jobId, jobName))
                                },
                                onDownloadArtifact = appViewModel::downloadArtifact,
                                onInstallFile = appViewModel::installDownloadedFile,
                                onShareFile = appViewModel::shareDownloadedFile,
                                onDismissDownload = appViewModel::dismissDownloadBanner,
                                onShowMessage = appViewModel::showMessage
                            )
                        }

                        composable(
                            route = Routes.JOB_LOGS,
                            arguments = listOf(
                                navArgument("repo") { type = NavType.StringType },
                                navArgument("jobId") { type = NavType.LongType },
                                navArgument("jobName") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val repo = Uri.decode(entry.arguments?.getString("repo").orEmpty())
                            val jobId = entry.arguments?.getLong("jobId") ?: 0L
                            val jobName = Uri.decode(entry.arguments?.getString("jobName").orEmpty())
                            val logsVm: JobLogsViewModel = viewModel(
                                key = "logs_${repo}_$jobId",
                                factory = JobLogsViewModel.Factory(container, repo, jobId, jobName)
                            )
                            JobLogsScreen(
                                jobName = jobName,
                                viewModel = logsVm,
                                onBack = { navController.popBackStack() },
                                onShowMessage = appViewModel::showMessage
                            )
                        }
                    }
                }
            }

            if (showRepoPicker) {
                RepoPickerBottomSheet(
                    repos = uiState.repos,
                    selectedFullName = uiState.selectedRepo?.fullName,
                    isLoading = uiState.reposLoading,
                    onSelect = appViewModel::selectRepo,
                    onTogglePin = appViewModel::toggleRepoPin,
                    onRefresh = { appViewModel.refreshRepos(initialLoad = false) },
                    onDismiss = { showRepoPicker = false }
                )
            }

            if (uiState.dispatchState.isOpen) {
                WorkflowDispatchBottomSheet(
                    state = uiState.dispatchState,
                    onSelectWorkflow = appViewModel::selectDispatchWorkflow,
                    onSelectBranch = appViewModel::selectDispatchBranch,
                    onTrigger = appViewModel::triggerDispatch,
                    onDismiss = appViewModel::closeDispatchSheet
                )
            }
        }
    }
}
