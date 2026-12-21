package com.ergin.ghclient.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.ergin.ghclient.core.ui.components.CrtNavTransitions
import com.ergin.ghclient.feature.auth.impl.presentation.ui.AuthRoute
import com.ergin.ghclient.feature.auth.impl.presentation.ui.OAuthCallbackRoute
import com.ergin.ghclient.feature.favorites.impl.presentation.ui.FavoritesRoute
import com.ergin.ghclient.feature.issues.impl.presentation.ui.CreateIssueRoute
import com.ergin.ghclient.feature.profile.impl.presentation.ui.ProfileRoute
import com.ergin.ghclient.feature.repository.impl.presentation.ui.RepoDetailsRoute
import com.ergin.ghclient.feature.search.impl.presentation.ui.SearchRoute
import com.ergin.ghclient.upload.UploadFileRoute

@Composable
fun GHClientNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: Any = AuthDestination
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { CrtNavTransitions.enterTransition },
        exitTransition = { CrtNavTransitions.exitTransition },
        popEnterTransition = { CrtNavTransitions.popEnterTransition },
        popExitTransition = { CrtNavTransitions.popExitTransition }
    ) {
        composable<AuthDestination> {
            AuthRoute(
                onNavigateToHome = {
                    navController.navigate(SearchDestination) {
                        popUpTo<AuthDestination> { inclusive = true }
                    }
                }
            )
        }

        composable<OAuthCallbackDestination>(
            deepLinks = listOf(
                navDeepLink {
                    uriPattern = "ghclient://oauth/callback?code={code}&state={state}&error={error}"
                }
            )
        ) { entry ->
            val callback = entry.toRoute<OAuthCallbackDestination>()
            OAuthCallbackRoute(
                code = callback.code,
                state = callback.state,
                error = callback.error,
                onNavigateToHome = {
                    navController.navigate(SearchDestination) {
                        popUpTo<OAuthCallbackDestination> { inclusive = true }
                    }
                }
            )
        }

        composable<SearchDestination> {
            SearchRoute(
                onNavigateToDetails = { owner, repoName ->
                    navController.navigate(RepoDetailsDestination(owner = owner, repoName = repoName))
                }
            )
        }

        composable<FavoritesDestination> {
            FavoritesRoute(
                onNavigateToDetails = { owner, repoName ->
                    navController.navigate(RepoDetailsDestination(owner = owner, repoName = repoName))
                }
            )
        }

        composable<RepoDetailsDestination> {
            RepoDetailsRoute(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToCreateIssue = { owner, repoName ->
                    navController.navigate(CreateIssueDestination(owner = owner, repoName = repoName))
                },
                onNavigateToUploadFile = { owner, repoName, branch ->
                    navController.navigate(UploadFileDestination(owner, repoName, branch))
                }
            )
        }

        composable<UploadFileDestination> {
            UploadFileRoute(onBack = { navController.popBackStack() })
        }

        composable<CreateIssueDestination> {
            CreateIssueRoute(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable<ProfileDestination> {
            ProfileRoute(
                onNavigateToAuth = {
                    navController.navigate(AuthDestination) {
                        popUpTo<SearchDestination> { inclusive = true }
                    }
                },
                onNavigateToDetails = { owner, repoName ->
                    navController.navigate(RepoDetailsDestination(owner = owner, repoName = repoName))
                }
            )
        }
    }
}
