package com.ergin.ghclient.feature.search.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.feature.favorites.domain.usecase.ToggleFavoriteUseCase
import com.ergin.ghclient.feature.search.domain.model.Repo
import com.ergin.ghclient.feature.search.domain.usecase.SearchReposUseCase
import com.ergin.ghclient.feature.search.impl.presentation.contract.SearchEffect
import com.ergin.ghclient.feature.search.impl.presentation.contract.SearchEvent
import com.ergin.ghclient.feature.search.impl.presentation.contract.SearchState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchReposUseCase: SearchReposUseCase,
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchState())
    val uiState: StateFlow<SearchState> = _uiState.asStateFlow()

    private val _effect = Channel<SearchEffect>(
        capacity = Channel.BUFFERED,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val effect = _effect.receiveAsFlow()
    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var activeQuery: String = ""

    init {
        search()
    }

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.QueryChanged -> {
                _uiState.update { it.copy(query = event.query) }
            }
            is SearchEvent.LanguageFilterSelected -> {
                _uiState.update { it.copy(selectedLanguage = event.language) }
                search()
            }
            SearchEvent.SearchClicked, SearchEvent.RetryClicked, SearchEvent.SyncClicked -> search()
            SearchEvent.LoadMoreClicked -> loadMore()
            is SearchEvent.RepoClicked -> {
                viewModelScope.launch {
                    _effect.send(
                        SearchEffect.NavigateToDetails(
                            owner = event.repo.ownerName.value,
                            repoName = event.repo.name
                        )
                    )
                }
            }
            is SearchEvent.ToggleFavoriteClicked -> {
                toggleFavorite(event.repo)
            }
        }
    }

    private fun search() {
        val query = _uiState.value.query.trim().ifBlank { "kotlin" }
        val language = _uiState.value.selectedLanguage
        activeQuery = if (!language.isNullOrBlank() && language != "ВСЕ") {
            "$query language:${language.lowercase()}"
        } else query
        searchJob?.cancel()
        loadMoreJob?.cancel()
        _uiState.update { it.copy(isLoading = true, isLoadingMore = false, hasMore = false, page = 0, errorMessage = null, isOffline = false) }
        searchJob = viewModelScope.launch {
            try {
                when (val result = searchReposUseCase(activeQuery, page = 1)) {
                    is Result.Success -> _uiState.update {
                        it.copy(repos = result.data, page = 1, hasMore = result.data.size == 30,
                            isLoading = false, isOffline = false, errorMessage = null)
                    }
                    is Result.Error -> {
                        if (result.error == DomainError.Network.NO_INTERNET) {
                            val cached = searchReposUseCase.getCachedRepositories().first()
                            if (cached.isNotEmpty()) {
                                _uiState.update { it.copy(repos = cached, page = 0, hasMore = false,
                                    isLoading = false, isOffline = true, errorMessage = null) }
                                return@launch
                            }
                        }
                        _uiState.update { it.copy(isLoading = false, errorMessage = mapErrorToMessage(result.error)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Произошла непредвиденная ошибка") }
            }
        }
    }

    private fun loadMore() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore || current.isOffline) return
        val nextPage = current.page + 1
        val query = activeQuery
        _uiState.update { it.copy(isLoadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            try {
                when (val result = searchReposUseCase(query, page = nextPage)) {
                    is Result.Success -> _uiState.update { state ->
                        state.copy(repos = (state.repos + result.data).distinctBy { it.id.value },
                            page = nextPage, hasMore = result.data.size == 30, isLoadingMore = false)
                    }
                    is Result.Error -> {
                        _uiState.update { it.copy(isLoadingMore = false) }
                        _effect.send(SearchEffect.ShowSnackbar(mapErrorToMessage(result.error)))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingMore = false) }
                _effect.send(SearchEffect.ShowSnackbar("Не удалось загрузить следующую страницу"))
            }
        }
    }

    private fun toggleFavorite(repo: Repo) {
        viewModelScope.launch {
            try {
                toggleFavoriteUseCase(repo)
                search()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _effect.send(SearchEffect.ShowSnackbar("Не удалось изменить звезду на GitHub"))
            }
        }
    }

    private fun mapErrorToMessage(error: DomainError.Network): String {
        return when (error) {
            DomainError.Network.NO_INTERNET -> "Отсутствует подключение к интернету"
            DomainError.Network.TIMEOUT -> "Превышено время ожидания ответа"
            DomainError.Network.UNAUTHORIZED -> "Ошибка авторизации"
            DomainError.Network.FORBIDDEN -> "Недостаточно прав на GitHub"
            DomainError.Network.CONFLICT -> "Конфликт изменений: обновите данные и повторите"
            DomainError.Network.VALIDATION_ERROR -> "GitHub отклонил данные запроса"
            DomainError.Network.NOT_FOUND -> "Репозитории не найдены"
            DomainError.Network.SERVER_ERROR -> "Ошибка сервера GitHub"
            DomainError.Network.UNKNOWN -> "Неизвестная ошибка сети"
        }
    }
}
