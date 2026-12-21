package com.ergin.ghclient.core.network

import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException

suspend inline fun <T> safeApiCall(
    crossinline apiCall: suspend () -> T
): Result<T, DomainError.Network> {
    return try {
        val data = apiCall()
        Result.Success(data)
    } catch (e: HttpException) {
        when (e.code()) {
            401 -> Result.Error(DomainError.Network.UNAUTHORIZED)
            403 -> Result.Error(DomainError.Network.FORBIDDEN)
            404 -> Result.Error(DomainError.Network.NOT_FOUND)
            409 -> Result.Error(DomainError.Network.CONFLICT)
            422 -> Result.Error(DomainError.Network.VALIDATION_ERROR)
            in 500..599 -> Result.Error(DomainError.Network.SERVER_ERROR)
            else -> Result.Error(DomainError.Network.UNKNOWN)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: SocketTimeoutException) {
        Result.Error(DomainError.Network.TIMEOUT)
    } catch (_: IOException) {
        Result.Error(DomainError.Network.NO_INTERNET)
    } catch (_: Exception) {
        Result.Error(DomainError.Network.UNKNOWN)
    }
}
