package com.ergin.ghclient.feature.search.impl.presentation

import com.ergin.ghclient.feature.search.domain.model.Repo
import com.ergin.ghclient.feature.search.impl.presentation.contract.SearchState

internal sealed interface SearchAction {
    data class QueryChanged(val query: String) : SearchAction
    data class LanguageSelected(val language: String?) : SearchAction
    data class SearchStarted(val requestId: Long, val query: String) : SearchAction
    data class PageStarted(val requestId: Long, val page: Int) : SearchAction
    data class SearchSucceeded(
        val requestId: Long,
        val page: Int,
        val repos: List<Repo>,
        val isOffline: Boolean = false
    ) : SearchAction

    data class SearchFailed(
        val requestId: Long,
        val page: Int,
        val message: String
    ) : SearchAction
}

internal fun reduceSearch(state: SearchState, action: SearchAction): SearchState =
    when (action) {
        is SearchAction.QueryChanged -> state.copy(query = action.query)
        is SearchAction.LanguageSelected -> state.copy(selectedLanguage = action.language)
        is SearchAction.SearchStarted -> state.copy(
            requestId = action.requestId,
            submittedQuery = action.query,
            isLoading = true,
            isLoadingMore = false,
            hasMore = false,
            page = 0,
            errorMessage = null,
            isOffline = false
        )
        is SearchAction.PageStarted -> {
            if (action.requestId == state.requestId && action.page == state.page + 1 &&
                !state.isLoading && !state.isLoadingMore && state.hasMore && !state.isOffline
            ) {
                state.copy(isLoadingMore = true)
            } else {
                state
            }
        }
        is SearchAction.SearchSucceeded -> when {
            !state.isAwaiting(action.requestId, action.page) -> state
            action.page == 1 -> state.copy(
                repos = action.repos,
                page = if (action.isOffline) 0 else 1,
                hasMore = !action.isOffline && action.repos.size == SEARCH_PAGE_SIZE,
                isLoading = false,
                isOffline = action.isOffline,
                errorMessage = null
            )
            else -> state.copy(
                repos = (state.repos + action.repos).distinctBy { it.id.value },
                page = action.page,
                hasMore = action.repos.size == SEARCH_PAGE_SIZE,
                isLoadingMore = false
            )
        }
        is SearchAction.SearchFailed -> when {
            !state.isAwaiting(action.requestId, action.page) -> state
            action.page == 1 -> state.copy(isLoading = false, errorMessage = action.message)
            else -> state.copy(isLoadingMore = false)
        }
    }

private fun SearchState.isAwaiting(requestId: Long, page: Int): Boolean =
    this.requestId == requestId && if (page == 1) isLoading else isLoadingMore && page == this.page + 1

private const val SEARCH_PAGE_SIZE = 30
