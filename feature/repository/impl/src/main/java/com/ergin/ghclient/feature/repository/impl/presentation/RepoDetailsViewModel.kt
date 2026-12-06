package com.ergin.ghclient.feature.repository.impl.presentation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoName
import com.ergin.ghclient.feature.issues.domain.usecase.GetIssuesUseCase
import com.ergin.ghclient.feature.issues.domain.repository.IssueRepository
import com.ergin.ghclient.feature.repository.domain.repository.RepoDetailsRepository
import com.ergin.ghclient.feature.repository.domain.usecase.GetCommitsUseCase
import com.ergin.ghclient.feature.repository.domain.usecase.GetPullRequestsUseCase
import com.ergin.ghclient.feature.repository.domain.usecase.GetRepoContentsUseCase
import com.ergin.ghclient.feature.repository.domain.usecase.GetRepoDetailsUseCase
import com.ergin.ghclient.feature.repository.domain.usecase.GetRepoReadmeUseCase
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsEffect
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsEvent
import com.ergin.ghclient.feature.repository.impl.presentation.contract.RepoDetailsState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RepoDetailsViewModel @Inject constructor(
    private val getRepoDetailsUseCase: GetRepoDetailsUseCase,
    private val getRepoReadmeUseCase: GetRepoReadmeUseCase,
    private val getRepoContentsUseCase: GetRepoContentsUseCase,
    private val getCommitsUseCase: GetCommitsUseCase,
    private val getIssuesUseCase: GetIssuesUseCase,
    private val getPullRequestsUseCase: GetPullRequestsUseCase,
    private val issueRepository: IssueRepository,
    private val repoDetailsRepository: RepoDetailsRepository,
    @param:ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val ownerParam: String = savedStateHandle["owner"] ?: "jetbrains"
    private val repoNameParam: String = savedStateHandle["repoName"] ?: "kotlin"

    private val _uiState = MutableStateFlow(RepoDetailsState(owner = ownerParam, repoName = repoNameParam))
    val uiState: StateFlow<RepoDetailsState> = _uiState.asStateFlow()

    private val _effect = Channel<RepoDetailsEffect>(
        capacity = Channel.BUFFERED,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val effect = _effect.receiveAsFlow()

    init {
        loadData(ownerParam, repoNameParam)
    }

    fun onEvent(event: RepoDetailsEvent) {
        when (event) {
            is RepoDetailsEvent.LoadDetails -> {
                loadData(event.owner, event.repoName)
            }
            is RepoDetailsEvent.TabSelected -> {
                _uiState.update { it.copy(selectedTab = event.tab) }
            }
            is RepoDetailsEvent.BranchSelected -> {
                _uiState.update { it.copy(selectedBranch = event.branch) }
            }
            RepoDetailsEvent.BackClicked -> {
                viewModelScope.launch { _effect.send(RepoDetailsEffect.NavigateBack) }
            }
            RepoDetailsEvent.CreateIssueClicked -> {
                viewModelScope.launch {
                    _effect.send(
                        RepoDetailsEffect.NavigateToCreateIssue(
                            owner = _uiState.value.owner,
                            repoName = _uiState.value.repoName
                        )
                    )
                }
            }
            is RepoDetailsEvent.DeleteFileClicked -> viewModelScope.launch {
                when (val result = repoDetailsRepository.deleteFile(OwnerName(_uiState.value.owner), RepoName(_uiState.value.repoName), event.path, event.sha)) {
                    is Result.Success -> {
                        _uiState.update { state -> state.copy(fileNodes = state.fileNodes.filterNot { it.path == event.path }) }
                        _effect.send(RepoDetailsEffect.ShowSnackbar("Файл удалён"))
                    }
                    is Result.Error -> _effect.send(RepoDetailsEffect.ShowSnackbar(mapErrorToMessage(result.error)))
                }
            }
            is RepoDetailsEvent.UpdateIssueClicked -> updateIssue(event.number, event.title, event.body, null)
            is RepoDetailsEvent.CloseIssueClicked -> updateIssue(event.number, null, null, "closed")
            RepoDetailsEvent.UploadFileClicked -> viewModelScope.launch {
                _effect.send(RepoDetailsEffect.NavigateToUploadFile(_uiState.value.owner, _uiState.value.repoName, _uiState.value.details?.defaultBranch.orEmpty()))
            }
            is RepoDetailsEvent.OpenDirectory -> loadDirectory(event.path)
            RepoDetailsEvent.GoUpDirectory -> {
                val parent = _uiState.value.currentPath.substringBeforeLast('/', "")
                loadDirectory(parent)
            }
            RepoDetailsEvent.LoadMoreIssues -> loadMoreIssues()
            RepoDetailsEvent.RetryClicked, RepoDetailsEvent.SyncClicked -> {
                loadData(_uiState.value.owner, _uiState.value.repoName)
            }
        }
    }

    private fun updateIssue(number: Int, title: String?, body: String?, state: String?) {
        viewModelScope.launch {
            when (val result = issueRepository.updateIssue(OwnerName(_uiState.value.owner), RepoName(_uiState.value.repoName), number, title, body, state)) {
                is Result.Success -> {
                    _effect.send(RepoDetailsEffect.ShowSnackbar("Issue обновлён"))
                    loadData(_uiState.value.owner, _uiState.value.repoName)
                }
                is Result.Error -> _effect.send(RepoDetailsEffect.ShowSnackbar(mapErrorToMessage(result.error)))
            }
        }
    }

    private fun loadDirectory(path: String) {
        if (_uiState.value.isLoadingFiles) return
        _uiState.update { it.copy(isLoadingFiles = true) }
        viewModelScope.launch {
            when (val result = getRepoContentsUseCase(OwnerName(_uiState.value.owner), RepoName(_uiState.value.repoName), path)) {
                is Result.Success -> _uiState.update { it.copy(currentPath = path, fileNodes = result.data, isLoadingFiles = false) }
                is Result.Error -> {
                    _uiState.update { it.copy(isLoadingFiles = false) }
                    _effect.send(RepoDetailsEffect.ShowSnackbar(mapErrorToMessage(result.error)))
                }
            }
        }
    }

    private fun loadMoreIssues() {
        val state = _uiState.value
        if (state.isLoadingMoreIssues || !state.hasMoreIssues || state.isOffline) return
        val next = state.issuesPage + 1
        _uiState.update { it.copy(isLoadingMoreIssues = true) }
        viewModelScope.launch {
            when (val result = getIssuesUseCase(OwnerName(state.owner), RepoName(state.repoName), next)) {
                is Result.Success -> _uiState.update {
                    it.copy(issues = (it.issues + result.data).distinctBy { issue -> issue.id.value },
                        issuesPage = next, hasMoreIssues = result.data.size == 100, isLoadingMoreIssues = false)
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isLoadingMoreIssues = false) }
                    _effect.send(RepoDetailsEffect.ShowSnackbar(mapErrorToMessage(result.error)))
                }
            }
        }
    }

    private fun loadData(ownerStr: String, repoStr: String) {
        if (ownerStr.isBlank() || repoStr.isBlank()) return

        val owner = OwnerName(ownerStr)
        val repo = RepoName(repoStr)

        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val connected = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        _uiState.update { it.copy(isLoading = true, errorMessage = null, isOffline = !connected, currentPath = "", fileNodes = emptyList(), issues = emptyList(), issuesPage = 0, hasMoreIssues = false) }

        viewModelScope.launch {
            try {
                when (val detailsResult = getRepoDetailsUseCase(owner, repo)) {
                    is Result.Success -> {
                        _uiState.update {
                            it.copy(
                                details = detailsResult.data,
                                selectedBranch = "${detailsResult.data.defaultBranch}*",
                                isLoading = false,
                                errorMessage = null
                            )
                        }

                        // Load Readme in background
                        val readmeResult = getRepoReadmeUseCase(owner, repo)
                        if (readmeResult is Result.Success) {
                            _uiState.update { it.copy(readmeContent = readmeResult.data) }
                        }

                        // Load Contents in background
                        val contentsResult = getRepoContentsUseCase(owner, repo, "")
                        if (contentsResult is Result.Success) {
                            _uiState.update { it.copy(fileNodes = contentsResult.data, currentPath = "") }
                        }

                        // Load Commits in background
                        val commitsResult = getCommitsUseCase(owner, repo)
                        if (commitsResult is Result.Success) {
                            _uiState.update { it.copy(commits = commitsResult.data) }
                        }

                        // Load Issues in background
                        val issuesResult = getIssuesUseCase(owner, repo)
                        if (issuesResult is Result.Success) {
                            _uiState.update { it.copy(issues = issuesResult.data, issuesPage = 1, hasMoreIssues = issuesResult.data.size == 100) }
                        }

                        // Load Pull Requests / Releases in background
                        val prsResult = getPullRequestsUseCase(owner, repo)
                        if (prsResult is Result.Success) {
                            _uiState.update { it.copy(pullRequests = prsResult.data) }
                        }
                    }
                    is Result.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = mapErrorToMessage(detailsResult.error)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Произошла ошибка при загрузке данных"
                    )
                }
            }
        }
    }

    private fun mapErrorToMessage(error: DomainError.Network): String {
        return when (error) {
            DomainError.Network.NO_INTERNET -> "Отсутствует подключение к сети ГОСТ"
            DomainError.Network.TIMEOUT -> "Превышено время ожидания ответа"
            DomainError.Network.UNAUTHORIZED -> "Ошибка авторизации"
            DomainError.Network.FORBIDDEN -> "Недостаточно прав на GitHub"
            DomainError.Network.CONFLICT -> "Конфликт изменений: обновите данные и повторите"
            DomainError.Network.VALIDATION_ERROR -> "GitHub отклонил данные запроса"
            DomainError.Network.NOT_FOUND -> "Репозиторий не найден"
            DomainError.Network.SERVER_ERROR -> "Ошибка сервера GitHub"
            DomainError.Network.UNKNOWN -> "Неизвестная ошибка сети"
        }
    }
}
