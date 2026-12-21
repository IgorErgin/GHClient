package com.ergin.ghclient.feature.auth.impl.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.ergin.ghclient.core.database.dao.RepoDao
import com.ergin.ghclient.core.datastore.TokenStorage
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.core.network.GithubAuthConfig
import com.ergin.ghclient.feature.auth.domain.model.AccessToken
import com.ergin.ghclient.feature.auth.domain.repository.AuthRepository
import com.ergin.ghclient.feature.auth.impl.BuildConfig
import com.ergin.ghclient.feature.auth.impl.data.remote.OAuthApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class AuthRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val tokenStorage: TokenStorage,
    private val oAuthApi: OAuthApi,
    private val repoDao: RepoDao
) : AuthRepository {

    private val oauthPreferences = context.getSharedPreferences("github_oauth", Context.MODE_PRIVATE)

    override val isAuthorized: Flow<Boolean> = tokenStorage.tokenFlow.map { token ->
        token != null && token.value.isNotBlank()
    }

    override suspend fun saveToken(token: AccessToken): Result<Unit, DomainError.Local> {
        return try {
            tokenStorage.saveToken(token)
            Result.Success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.Error(DomainError.Local.IO_EXCEPTION)
        }
    }

    override suspend fun createAuthorizationUrl(): Result<String, DomainError.Local> {
        if (BuildConfig.GITHUB_CLIENT_ID.contains("YOUR_") ||
            BuildConfig.GITHUB_CLIENT_SECRET.isBlank() ||
            BuildConfig.GITHUB_CLIENT_SECRET.contains("YOUR_")
        ) {
            return Result.Error(DomainError.Local.IO_EXCEPTION)
        }

        return try {
            val state = randomUrlSafeValue(32)
            val verifier = randomUrlSafeValue(64)
            val challenge = Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val saved = oauthPreferences.edit()
                .putString(KEY_STATE, state)
                .putString(KEY_VERIFIER, verifier)
                .commit()
            if (!saved) return Result.Error(DomainError.Local.IO_EXCEPTION)

            val url = Uri.parse("https://github.com/login/oauth/authorize").buildUpon()
                .appendQueryParameter("client_id", BuildConfig.GITHUB_CLIENT_ID)
                .appendQueryParameter("redirect_uri", GithubAuthConfig.REDIRECT_URI)
                .appendQueryParameter("scope", GithubAuthConfig.SCOPES)
                .appendQueryParameter("state", state)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .build()
                .toString()
            Result.Success(url)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.Error(DomainError.Local.IO_EXCEPTION)
        }
    }

    override suspend fun exchangeAuthorizationCode(
        code: String,
        state: String
    ): Result<AccessToken, DomainError.Network> {
        val savedState = oauthPreferences.getString(KEY_STATE, null)
        val verifier = oauthPreferences.getString(KEY_VERIFIER, null)
        oauthPreferences.edit().remove(KEY_STATE).remove(KEY_VERIFIER).apply()
        if (savedState.isNullOrBlank() || verifier.isNullOrBlank() ||
            !MessageDigest.isEqual(savedState.toByteArray(), state.toByteArray())
        ) {
            return Result.Error(DomainError.Network.UNKNOWN)
        }

        return try {
            val response = oAuthApi.exchangeAuthorizationCode(
                clientId = BuildConfig.GITHUB_CLIENT_ID,
                clientSecret = BuildConfig.GITHUB_CLIENT_SECRET,
                code = code,
                redirectUri = GithubAuthConfig.REDIRECT_URI,
                codeVerifier = verifier
            )
            val token = response.accessToken
            if (token.isNullOrBlank()) {
                Result.Error(DomainError.Network.UNKNOWN)
            } else {
                Result.Success(AccessToken(token))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.Error(DomainError.Network.UNKNOWN)
        }
    }

    override suspend fun clearToken(): Result<Unit, DomainError.Local> {
        return try {
            repoDao.clearNonFavoriteRepos()
            tokenStorage.clearToken()
            Result.Success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.Error(DomainError.Local.IO_EXCEPTION)
        }
    }

    private fun randomUrlSafeValue(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    private companion object {
        const val KEY_STATE = "oauth_state"
        const val KEY_VERIFIER = "oauth_code_verifier"
    }
}
