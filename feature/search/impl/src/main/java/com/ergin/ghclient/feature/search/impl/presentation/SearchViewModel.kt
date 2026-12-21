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

    init {
        search()
    }

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.QueryChanged -> {
                dispatch(SearchAction.QueryChanged(event.query))
            }
            is SearchEvent.LanguageFilterSelected -> {
                dispatch(SearchAction.LanguageSelected(event.language))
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

    private fun dispatch(action: SearchAction): Boolean {
        val current = _uiState.value
        val next = reduceSearch(current, action)
        _uiState.value = next
        return next !== current
    }

    private fun search() {
        val current = _uiState.value
        val query = current.query.trim().ifBlank { "kotlin" }
        val language = current.selectedLanguage
        val submittedQuery = if (!language.isNullOrBlank() && language != "ВСЕ") {
            "$query language:${language.lowercase()}"
        } else {
            query
        }
        val requestId = current.requestId + 1
        dispatch(SearchAction.SearchStarted(requestId, submittedQuery))
        searchJob?.cancel()
        loadMoreJob?.cancel()
        searchJob = viewModelScope.launch {
            requestPage(requestId, submittedQuery, page = 1)
        }
    }

    private fun loadMore() {
        val current = _uiState.value
        val page = current.page + 1
        if (!dispatch(SearchAction.PageStarted(current.requestId, page))) return
        loadMoreJob = viewModelScope.launch {
            requestPage(current.requestId, current.submittedQuery, page)
        }
    }

    private suspend fun requestPage(requestId: Long, query: String, page: Int) {
        val action = try {
            when (val result = searchReposUseCase(query, page = page)) {
                is Result.Success -> SearchAction.SearchSucceeded(requestId, page, result.data)
                is Result.Error -> {
                    val cached = if (page == 1 && result.error == DomainError.Network.NO_INTERNET) {
                        searchReposUseCase.getCachedRepositories().first()
                    } else {
                        emptyList()
                    }
                    if (cached.isNotEmpty()) {
                        SearchAction.SearchSucceeded(requestId, page, cached, isOffline = true)
                    } else {
                        SearchAction.SearchFailed(requestId, page, mapErrorToMessage(result.error))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val message = if (page == 1) {
                "Произошла непредвиденная ошибка"
            } else {
                "Не удалось загрузить следующую страницу"
            }
            SearchAction.SearchFailed(requestId, page, message)
        }

        if (dispatch(action) && action is SearchAction.SearchFailed && page > 1) {
            _effect.trySend(SearchEffect.ShowSnackbar(action.message))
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
