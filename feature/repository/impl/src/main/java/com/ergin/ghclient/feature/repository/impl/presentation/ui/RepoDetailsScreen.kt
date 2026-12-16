package com.ergin.ghclient.feature.repository.impl.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoId
import com.ergin.ghclient.core.ui.components.CrtScreenOverlay
import com.ergin.ghclient.core.ui.components.ErrorView
import com.ergin.ghclient.core.ui.components.LoadingView
import com.ergin.ghclient.core.ui.components.OfflineBanner
import com.ergin.ghclient.feature.repository.domain.model.RepoDetails
import com.ergin.ghclient.feature.repository.impl.presentation.RepoDetailsViewModel
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsEffect
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsEvent
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsState
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoTab
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.BranchTelemetryBar
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.CreateIssueActionButton
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.CommitDiffViewer
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.FileCassettesCard
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoCommitsCassette
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoContentCassetteBlock
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoDetailsTabs
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoHardwareStatusStrip
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoInspectorHeader
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoIssuesCassette
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoMetricsGauges
import com.ergin.ghclient.feature.repository.impl.presentation.ui.components.RepoReleasesCassette
import com.ergin.ghclient.ui.theme.GHClientTheme
import kotlinx.coroutines.flow.collectLatest

@Composable
fun RepoDetailsRoute(
    onNavigateBack: () -> Unit,
    onNavigateToCreateIssue: (owner: String, repoName: String) -> Unit,
    onNavigateToUploadFile: (owner: String, repoName: String, branch: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepoDetailsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var firstResume by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        if (firstResume) firstResume = false else viewModel.onEvent(RepoDetailsEvent.SyncClicked)
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            when (effect) {
                RepoDetailsEffect.NavigateBack -> onNavigateBack()
                is RepoDetailsEffect.NavigateToCreateIssue -> onNavigateToCreateIssue(effect.owner, effect.repoName)
                is RepoDetailsEffect.NavigateToUploadFile -> onNavigateToUploadFile(effect.owner, effect.repoName, effect.branch)
                is RepoDetailsEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    RepoDetailsScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        snackbarHostState = snackbarHostState,
        modifier = modifier
    )
}

@Composable
fun RepoDetailsScreen(
    uiState: RepoDetailsState,
    onEvent: (RepoDetailsEvent) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    CrtScreenOverlay(modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    RepoInspectorHeader(
                        onBackClick = { onEvent(RepoDetailsEvent.BackClicked) }
                    )
                    if (uiState.isOffline) {
                        OfflineBanner(onSyncClick = { onEvent(RepoDetailsEvent.SyncClicked) })
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                // Real Hardware Status Strip
                RepoHardwareStatusStrip(
                    owner = uiState.details?.ownerName?.value ?: uiState.owner,
                    repoName = uiState.details?.name ?: uiState.repoName
                )

                // Real Branch & Telemetry Bar
                BranchTelemetryBar(
                    selectedBranch = uiState.selectedBranch,
                    branches = if (uiState.isOffline) emptyList() else uiState.branches,
                    isLoadingBranches = uiState.isLoadingBranches,
                    onBranchSelected = { onEvent(RepoDetailsEvent.BranchSelected(it)) },
                    language = uiState.details?.language
                )

                when {
                    uiState.isLoading -> {
                        LoadingView()
                    }
                    uiState.errorMessage != null -> {
                        ErrorView(
                            message = uiState.errorMessage,
                            onRetry = { onEvent(RepoDetailsEvent.RetryClicked) }
                        )
                    }
                    else -> {
                        val details = uiState.details
                        val stars = details?.stars ?: 0
                        val forks = details?.forks ?: 0
                        val issues = details?.openIssuesCount ?: 0
                        val desc = details?.description ?: "Описание репозитория отсутствует"

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Gauges Grid with Real API Data
                            item {
                                RepoMetricsGauges(
                                    starsCount = stars,
                                    forksCount = forks,
                                    issuesCount = issues
                                )
                            }

                            // Toggle Tabs
                            item {
                                RepoDetailsTabs(
                                    selectedTab = uiState.selectedTab,
                                    onTabSelected = { onEvent(RepoDetailsEvent.TabSelected(it)) }
                                )
                            }

                            // Dynamic Tab Content Display
                            item {
                                when (uiState.selectedTab) {
                                    RepoTab.README -> {
                                        RepoContentCassetteBlock(
                                            moduleTitle = "# ${details?.name ?: uiState.repoName}",
                                            descriptionText = desc,
                                            readmeText = uiState.readmeContent
                                        )
                                    }
                                    RepoTab.TREE -> {
                                        FileCassettesCard(fileNodes = uiState.fileNodes, currentPath = uiState.currentPath, isLoading = uiState.isLoadingFiles || uiState.isLoadingBranchContent, isOffline = uiState.isOffline, onOpenDirectory = { onEvent(RepoDetailsEvent.OpenDirectory(it.path)) }, onBackDirectory = { onEvent(RepoDetailsEvent.GoUpDirectory) }, onDeleteFile = { onEvent(RepoDetailsEvent.DeleteFileClicked(it.path, it.sha.value)) }, onOpenFile = { onEvent(RepoDetailsEvent.OpenFile(it.path)) })
                                    }
                                    RepoTab.COMMITS -> {
                                        RepoCommitsCassette(commits = uiState.commits, onCommitClick = { onEvent(RepoDetailsEvent.OpenCommitDiff(it.sha.value)) })
                                    }
                                    RepoTab.ISSUES -> {
                                        RepoIssuesCassette(issues = uiState.issues, hasMore = uiState.hasMoreIssues, isLoadingMore = uiState.isLoadingMoreIssues, isOffline = uiState.isOffline, onLoadMore = { onEvent(RepoDetailsEvent.LoadMoreIssues) }, onEditIssue = { issue, title, body -> onEvent(RepoDetailsEvent.UpdateIssueClicked(issue.number.value, title, body)) }, onCloseIssue = { onEvent(RepoDetailsEvent.CloseIssueClicked(it.number.value)) })
                                    }
                                    RepoTab.RELEASES -> {
                                        RepoReleasesCassette(pullRequests = uiState.pullRequests)
                                    }
                                }
                            }

                            if (uiState.selectedFilePath != null) item {
                                AlertDialog(
                                    onDismissRequest = { onEvent(RepoDetailsEvent.CloseFileViewer) },
                                    title = { Text(uiState.selectedFilePath) },
                                    text = {
                                        if (uiState.isLoadingFileContent) CircularProgressIndicator()
                                        else SelectionContainer {
                                            Text(
                                                text = uiState.fileContent ?: "Содержимое файла пусто",
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.verticalScroll(rememberScrollState())
                                            )
                                        }
                                    },
                                    confirmButton = { TextButton(onClick = { onEvent(RepoDetailsEvent.CloseFileViewer) }) { Text("Закрыть") } }
                                )
                            }
                            if (uiState.isLoadingCommitDiff || uiState.selectedCommitDiff != null) item {
                                val diff = uiState.selectedCommitDiff
                                AlertDialog(
                                    onDismissRequest = { onEvent(RepoDetailsEvent.CloseCommitDiff) },
                                    title = { Text(if (diff == null) "Загрузка diff…" else "Коммит ${diff.sha.take(7)}") },
                                    text = {
                                        if (uiState.isLoadingCommitDiff) CircularProgressIndicator()
                                        else Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 520.dp)
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = diff?.message.orEmpty(),
                                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                                            )
                                            CommitDiffViewer(files = diff?.files.orEmpty())
                                        }
                                    },
                                    confirmButton = { TextButton(onClick = { onEvent(RepoDetailsEvent.CloseCommitDiff) }) { Text("Закрыть") } }
                                )
                            }

                            if (uiState.selectedTab == RepoTab.TREE) item {
                                TextButton(onClick = { onEvent(RepoDetailsEvent.UploadFileClicked) }, enabled = !uiState.isOffline) { Text("Загрузить файл") }
                            }

                            if (uiState.selectedTab == RepoTab.ISSUES && !uiState.isOffline) item {
                                CreateIssueActionButton(
                                    onCreateIssueClick = { onEvent(RepoDetailsEvent.CreateIssueClicked) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// === PREVIEWS ===

@Preview(showBackground = true, name = "Repo Details - Real Data Success State")
@Composable
fun RepoDetailsScreenSuccessPreview() {
    GHClientTheme {
        RepoDetailsScreen(
            uiState = RepoDetailsState(
                owner = "jetbrains",
                repoName = "kotlin",
                details = RepoDetails(
                    id = RepoId(1L),
                    name = "kotlin",
                    description = "Язык программирования Kotlin. Корутины, мультиплатформа и K2 компилятор.",
                    language = "Kotlin",
                    stars = 47820,
                    forks = 5618,
                    openIssuesCount = 132,
                    ownerName = OwnerName("jetbrains"),
                    ownerAvatarUrl = "",
                    defaultBranch = "master"
                )
            ),
            onEvent = {},
            snackbarHostState = remember { SnackbarHostState() }
        )
    }
}

@Preview(showBackground = true, name = "Repo Details - Loading State")
@Composable
fun RepoDetailsScreenLoadingPreview() {
    GHClientTheme {
        RepoDetailsScreen(
            uiState = RepoDetailsState(
                owner = "jetbrains",
                repoName = "kotlin",
                isLoading = true
            ),
            onEvent = {},
            snackbarHostState = remember { SnackbarHostState() }
        )
    }
}

@Preview(showBackground = true, name = "Repo Details - Offline State")
@Composable
fun RepoDetailsScreenOfflinePreview() {
    GHClientTheme {
        RepoDetailsScreen(
            uiState = RepoDetailsState(
                owner = "jetbrains",
                repoName = "kotlin",
                isOffline = true
            ),
            onEvent = {},
            snackbarHostState = remember { SnackbarHostState() }
        )
    }
}

@Preview(showBackground = true, name = "Repo Details - Error State")
@Composable
fun RepoDetailsScreenErrorPreview() {
    GHClientTheme {
        RepoDetailsScreen(
            uiState = RepoDetailsState(
                owner = "jetbrains",
                repoName = "kotlin",
                errorMessage = "Ошибка подключения к сети ГОСТ"
            ),
            onEvent = {},
            snackbarHostState = remember { SnackbarHostState() }
        )
    }
}
