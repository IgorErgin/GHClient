package com.ergin.ghclient.navigation

import kotlinx.serialization.Serializable

@Serializable
data object AuthDestination

@Serializable
data class OAuthCallbackDestination(
    val code: String? = null,
    val state: String? = null,
    val error: String? = null
)

@Serializable
data object SearchDestination

@Serializable
data class RepoDetailsDestination(
    val owner: String,
    val repoName: String
)

@Serializable
data class CreateIssueDestination(
    val owner: String,
    val repoName: String
)

@Serializable
data class UploadFileDestination(val owner: String, val repoName: String, val branch: String)

@Serializable
data object FavoritesDestination

@Serializable
data object ProfileDestination
