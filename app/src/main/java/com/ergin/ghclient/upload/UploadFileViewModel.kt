package com.ergin.ghclient.upload

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class UploadFileState(
    val owner: String,
    val repoName: String,
    val branch: String,
    val fileName: String = "",
    val path: String = "",
    val message: String = "",
    val selectedUri: Uri? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
internal class UploadFileViewModel @Inject constructor(
    private val queue: UploadQueue,
    @param:ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow(UploadFileState(
        owner = savedStateHandle["owner"] ?: "",
        repoName = savedStateHandle["repoName"] ?: "",
        branch = savedStateHandle["branch"] ?: ""
    ))
    val state = mutableState.asStateFlow()
    val queueState = queue.state

    fun selectFile(uri: Uri) {
        editForm {
            val name = withContext(Dispatchers.IO) {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            } ?: uri.lastPathSegment.orEmpty()
            mutableState.update {
                it.copy(selectedUri = uri, fileName = name, path = name, message = "Upload $name")
            }
        }
    }

    fun setPath(value: String) { mutableState.update { it.copy(path = value) } }
    fun setMessage(value: String) { mutableState.update { it.copy(message = value) } }

    fun submit() {
        val form = state.value
        val uri = form.selectedUri
        if (uri == null || form.path.isBlank() || form.message.isBlank() || form.branch.isBlank()) {
            mutableState.update { it.copy(errorMessage = "Выберите файл и укажите путь и сообщение коммита") }
            return
        }
        editForm {
            queue.enqueue(uri, form.owner, form.repoName, form.branch, form.path.trim(), form.message.trim())
            mutableState.update { it.copy(selectedUri = null, fileName = "", path = "", message = "") }
        }
    }

    fun retry(id: String) = editForm { queue.retry(id) }
    fun remove(id: String) = editForm { queue.remove(id) }

    private fun editForm(operation: suspend () -> Unit) {
        if (state.value.isSaving) return
        mutableState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(errorMessage = e.message ?: "Не удалось сохранить загрузку") }
            } finally {
                mutableState.update { it.copy(isSaving = false) }
            }
        }
    }
}
