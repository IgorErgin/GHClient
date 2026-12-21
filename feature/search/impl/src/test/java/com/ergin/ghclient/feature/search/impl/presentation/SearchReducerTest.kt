package com.ergin.ghclient.feature.search.impl.presentation

import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoId
import com.ergin.ghclient.feature.search.domain.model.Repo
import com.ergin.ghclient.feature.search.impl.presentation.contract.SearchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchReducerTest {

    @Test
    fun `current request starts loading and publishes its results`() {
        val started = reduceSearch(
            SearchState(errorMessage = "Previous error"),
            SearchAction.SearchStarted(1, "kotlin")
        )
        val repos = listOf(repo(1))
        val succeeded = reduceSearch(started, SearchAction.SearchSucceeded(1, 1, repos))

        assertTrue(started.isLoading)
        assertNull(started.errorMessage)
        assertEquals(repos, succeeded.repos)
        assertEquals(1, succeeded.page)
        assertFalse(succeeded.isLoading)
    }

    @Test
    fun `current request failure stops loading and shows error`() {
        val started = reduceSearch(SearchState(), SearchAction.SearchStarted(1, "kotlin"))
        val failed = reduceSearch(started, SearchAction.SearchFailed(1, 1, "Timeout"))

        assertFalse(failed.isLoading)
        assertEquals("Timeout", failed.errorMessage)
    }

    @Test
    fun `late success from A keeps results for B`() {
        val completedB = completedSecondSearch()

        val afterLateSuccess = reduceSearch(
            completedB,
            SearchAction.SearchSucceeded(1, 1, listOf(repo(1)))
        )

        assertSame(completedB, afterLateSuccess)
        assertEquals("B", afterLateSuccess.query)
        assertEquals(listOf(repo(2)), afterLateSuccess.repos)
    }

    @Test
    fun `late failure from A keeps results for B`() {
        val completedB = completedSecondSearch()

        val afterLateFailure = reduceSearch(
            completedB,
            SearchAction.SearchFailed(1, 1, "Timeout")
        )

        assertSame(completedB, afterLateFailure)
        assertNull(afterLateFailure.errorMessage)
    }

    @Test
    fun `old page responses leave the new search loading`() {
        var state = reduceSearch(SearchState(), SearchAction.SearchStarted(1, "A"))
        state = reduceSearch(
            state,
            SearchAction.SearchSucceeded(1, 1, (1L..30L).map(::repo))
        )
        state = reduceSearch(state, SearchAction.PageStarted(1, 2))
        assertTrue(state.isLoadingMore)
        val startedB = reduceSearch(state, SearchAction.SearchStarted(2, "B"))

        assertSame(startedB, reduceSearch(startedB, SearchAction.SearchSucceeded(1, 2, listOf(repo(31)))))
        assertSame(startedB, reduceSearch(startedB, SearchAction.SearchFailed(1, 2, "Timeout")))
        assertTrue(startedB.isLoading)
        assertFalse(startedB.isLoadingMore)
    }

    private fun completedSecondSearch(): SearchState {
        val startedA = reduceSearch(SearchState(query = "A"), SearchAction.SearchStarted(1, "A"))
        val queryB = reduceSearch(startedA, SearchAction.QueryChanged("B"))
        val startedB = reduceSearch(queryB, SearchAction.SearchStarted(2, "B"))
        return reduceSearch(startedB, SearchAction.SearchSucceeded(2, 1, listOf(repo(2))))
    }

    private fun repo(id: Long) = Repo(
        id = RepoId(id),
        name = "repo$id",
        description = null,
        language = null,
        stars = 0,
        ownerName = OwnerName("owner"),
        ownerAvatarUrl = ""
    )
}
