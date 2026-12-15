package com.ergin.ghclient.feature.repository.impl.presentation.contract

import com.ergin.ghclient.core.ui.mvi.UiEffect
import com.ergin.ghclient.core.ui.mvi.UiEvent
import com.ergin.ghclient.core.ui.mvi.UiState
import com.ergin.ghclient.feature.issues.domain.model.Issue
import com.ergin.ghclient.feature.repository.domain.model.Commit
import com.ergin.ghclient.feature.repository.domain.model.CommitDiff
import com.ergin.ghclient.feature.repository.domain.model.FileNode
import com.ergin.ghclient.feature.repository.domain.model.PullRequest
import com.ergin.ghclient.feature.repository.domain.model.RepoDetails

enum class RepoTab(val label: String) {
    README("[README]"),
    TREE("[ДРЕВО]"),
    COMMITS("[КОММИТЫ]"),
    ISSUES("[ЗАДАЧИ]"),
    RELEASES("[РЕЛИЗЫ]")
}

data class RepoDetailsState(
    val owner: String = "",
    val repoName: String = "",
    val details: RepoDetails? = null,
    val readmeContent: String? = null,
    val fileNodes: List<FileNode> = emptyList(),
    val currentPath: String = "",
    val isLoadingFiles: Boolean = false,
    val commits: List<Commit> = emptyList(),
    val branches: List<String> = emptyList(),
    val isLoadingBranches: Boolean = false,
    val isLoadingBranchContent: Boolean = false,
    val selectedFilePath: String? = null,
    val fileContent: String? = null,
    val isLoadingFileContent: Boolean = false,
    val selectedCommitDiff: CommitDiff? = null,
    val isLoadingCommitDiff: Boolean = false,
    val issues: List<Issue> = emptyList(),
    val issuesPage: Int = 0,
    val hasMoreIssues: Boolean = false,
    val isLoadingMoreIssues: Boolean = false,
    val pullRequests: List<PullRequest> = emptyList(),
    val selectedTab: RepoTab = RepoTab.README,
    val selectedBranch: String = "master",
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null
) : UiState

sealed interface RepoDetailsEvent : UiEvent {
    data class LoadDetails(val owner: String, val repoName: String) : RepoDetailsEvent
    data class TabSelected(val tab: RepoTab) : RepoDetailsEvent
    data class BranchSelected(val branch: String) : RepoDetailsEvent
    data object BackClicked : RepoDetailsEvent
    data object CreateIssueClicked : RepoDetailsEvent
    data object UploadFileClicked : RepoDetailsEvent
    data class OpenDirectory(val path: String) : RepoDetailsEvent
    data object GoUpDirectory : RepoDetailsEvent
    data object LoadMoreIssues : RepoDetailsEvent
    data class OpenFile(val path: String) : RepoDetailsEvent
    data object CloseFileViewer : RepoDetailsEvent
    data class OpenCommitDiff(val sha: String) : RepoDetailsEvent
    data object CloseCommitDiff : RepoDetailsEvent
    data class DeleteFileClicked(val path: String, val sha: String) : RepoDetailsEvent
    data class UpdateIssueClicked(val number: Int, val title: String, val body: String) : RepoDetailsEvent
    data class CloseIssueClicked(val number: Int) : RepoDetailsEvent
    data object RetryClicked : RepoDetailsEvent
    data object SyncClicked : RepoDetailsEvent
}

sealed interface RepoDetailsEffect : UiEffect {
    data object NavigateBack : RepoDetailsEffect
    data class NavigateToCreateIssue(val owner: String, val repoName: String) : RepoDetailsEffect
    data class NavigateToUploadFile(val owner: String, val repoName: String, val branch: String) : RepoDetailsEffect
    data class ShowSnackbar(val message: String) : RepoDetailsEffect
}
