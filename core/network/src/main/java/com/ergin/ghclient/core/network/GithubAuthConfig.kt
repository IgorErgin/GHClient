package com.ergin.ghclient.core.network

object GithubAuthConfig {
    const val REDIRECT_URI = "ghclient://oauth/callback"
    const val SCOPES = "repo user read:org gist"
}
