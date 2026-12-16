package com.ergin.ghclient.upload

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoName
import com.ergin.ghclient.feature.upload.domain.usecase.UploadFileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class UploadFileState(
    val owner: String = "",
    val repoName: String = "",
    val branch: String = "",
    val fileName: String = "",
    val path: String = "",
    val message: String = "",
    val selectedUri: Uri? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class UploadFileViewModel @Inject constructor(
    private val uploadFile: UploadFileUseCase,
    @param:ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val _state = MutableStateFlow(UploadFileState(
        owner = savedStateHandle["owner"] ?: "",
        repoName = savedStateHandle["repoName"] ?: "",
        branch = savedStateHandle["branch"] ?: ""
    ))
    val state = _state.asStateFlow()

    fun selectFile(uri: Uri) {
        viewModelScope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: uri.lastPathSegment.orEmpty()
                }
                _state.update { it.copy(selectedUri = uri, fileName = name, path = name, message = "Upload $name", errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(errorMessage = "Не удалось открыть выбранный файл") }
            }
        }
    }

    fun setPath(value: String) { _state.update { it.copy(path = value) } }
    fun setMessage(value: String) { _state.update { it.copy(message = value) } }

    fun submit() {
        val snapshot = _state.value
        if (snapshot.isLoading) return
        val uri = snapshot.selectedUri
        if (uri == null || snapshot.path.isBlank() || snapshot.message.isBlank() || snapshot.branch.isBlank()) {
            _state.update { it.copy(errorMessage = "Выберите файл и укажите путь и сообщение коммита") }
            return
        }
        _state.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    val bytes = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (bytes.size() + count > 10 * 1024 * 1024) throw IllegalArgumentException("Файл больше 10 МБ")
                            bytes.write(buffer, 0, count)
                        }
                    } ?: throw IllegalArgumentException("Не удалось открыть файл")
                    Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
                }
                when (val result = uploadFile(OwnerName(snapshot.owner), RepoName(snapshot.repoName),
                    snapshot.path.trim(), content, snapshot.message.trim(), snapshot.branch)) {
                    is Result.Success -> _state.update { it.copy(isLoading = false, isSuccess = true) }
                    is Result.Error -> _state.update { it.copy(isLoading = false, errorMessage = errorMessage(result.error)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, errorMessage = e.message ?: "Не удалось прочитать файл") }
            }
        }
    }

    private fun errorMessage(error: DomainError.Network): String = when (error) {
        DomainError.Network.UNAUTHORIZED -> "Требуется авторизация GitHub"
        DomainError.Network.FORBIDDEN -> "Нет прав на загрузку файла"
        DomainError.Network.CONFLICT -> "Файл изменён на сервере; обновите репозиторий"
        DomainError.Network.VALIDATION_ERROR -> "GitHub отклонил файл или путь"
        DomainError.Network.NOT_FOUND -> "Репозиторий или ветка не найдены"
        DomainError.Network.NO_INTERNET -> "Нет подключения к интернету"
        DomainError.Network.TIMEOUT -> "Превышено время ожидания"
        DomainError.Network.SERVER_ERROR -> "Ошибка сервера GitHub"
        DomainError.Network.UNKNOWN -> "Не удалось загрузить файл"
    }
}
