package com.ergin.ghclient.feature.auth.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.feature.auth.domain.model.AccessToken
import com.ergin.ghclient.feature.auth.domain.usecase.ExchangeOAuthCodeUseCase
import com.ergin.ghclient.feature.auth.domain.usecase.ObserveAuthStateUseCase
import com.ergin.ghclient.feature.auth.domain.usecase.SaveTokenUseCase
import com.ergin.ghclient.feature.auth.domain.usecase.StartOAuthAuthorizationUseCase
import com.ergin.ghclient.feature.auth.impl.BuildConfig
import com.ergin.ghclient.feature.auth.impl.presentation.contract.AuthEffect
import com.ergin.ghclient.feature.auth.impl.presentation.contract.AuthEvent
import com.ergin.ghclient.feature.auth.impl.presentation.contract.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val saveTokenUseCase: SaveTokenUseCase,
    private val startOAuthAuthorizationUseCase: StartOAuthAuthorizationUseCase,
    private val exchangeOAuthCodeUseCase: ExchangeOAuthCodeUseCase,
    private val observeAuthStateUseCase: ObserveAuthStateUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthState())
    val uiState: StateFlow<AuthState> = _uiState.asStateFlow()

    private val _effect = Channel<AuthEffect>(
        capacity = Channel.BUFFERED,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val effect = _effect.receiveAsFlow()

    init {
        viewModelScope.launch {
            observeAuthStateUseCase().collectLatest { isAuth ->
                _uiState.update { it.copy(isAuthorized = isAuth) }
            }
        }
    }

    fun onEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.TokenInputChanged ->
                _uiState.update { it.copy(tokenInput = event.token) }
            is AuthEvent.OfflineModeToggled ->
                _uiState.update { it.copy(isOfflineModeEnabled = event.enabled) }
            AuthEvent.LoginWithOAuthClicked -> startOAuth()
            is AuthEvent.OAuthCallbackReceived -> exchangeCode(event.code, event.state)
            AuthEvent.SubmitTokenClicked -> submitToken()
            AuthEvent.GuestModeClicked ->
                viewModelScope.launch { _effect.send(AuthEffect.NavigateToHome) }
        }
    }

    private fun startOAuth() {
        if (BuildConfig.GITHUB_CLIENT_ID.contains("YOUR_") ||
            BuildConfig.GITHUB_CLIENT_SECRET.isBlank() ||
            BuildConfig.GITHUB_CLIENT_SECRET.contains("YOUR_")
        ) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "Укажите GitHub Client ID и Client Secret в local.properties."
                )
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = startOAuthAuthorizationUseCase()) {
                is Result.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                    _effect.send(AuthEffect.OpenOAuthWebPage(result.data))
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Не удалось начать авторизацию GitHub.")
                }
            }
        }
    }

    private fun exchangeCode(code: String, state: String) {
        if (code.isBlank() || state.isBlank()) {
            _uiState.update {
                it.copy(isLoading = false, errorMessage = "GitHub не вернул код авторизации.")
            }
            return
        }
        if (_uiState.value.isLoading) return

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = exchangeOAuthCodeUseCase(code, state)) {
                is Result.Success -> {
                    when (saveTokenUseCase(result.data)) {
                        is Result.Success -> {
                            _uiState.update { it.copy(isLoading = false, isAuthorized = true) }
                            _effect.send(AuthEffect.NavigateToHome)
                        }
                        is Result.Error -> _uiState.update {
                            it.copy(isLoading = false, errorMessage = "Не удалось сохранить GitHub-токен.")
                        }
                    }
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "GitHub OAuth не завершился. Попробуйте войти ещё раз.")
                }
            }
        }
    }

    private fun submitToken() {
        val token = _uiState.value.tokenInput.trim()
        if (token.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Введите GitHub-токен.") }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (saveTokenUseCase(AccessToken(token))) {
                is Result.Success -> {
                    _uiState.update { it.copy(isLoading = false, isAuthorized = true, tokenInput = "") }
                    _effect.send(AuthEffect.NavigateToHome)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Не удалось сохранить GitHub-токен.")
                }
            }
        }
    }
}
