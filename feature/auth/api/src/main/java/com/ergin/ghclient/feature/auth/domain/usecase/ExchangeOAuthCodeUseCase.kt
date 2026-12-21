package com.ergin.ghclient.feature.auth.domain.usecase

import com.ergin.ghclient.feature.auth.domain.repository.AuthRepository
import javax.inject.Inject

class ExchangeOAuthCodeUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(code: String, state: String) =
        authRepository.exchangeAuthorizationCode(code, state)
}
