package com.ergin.ghclient.upload

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun UploadFileRoute(onBack: () -> Unit, viewModel: UploadFileViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val queue by viewModel.queueState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.selectFile(uri)
    }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Загрузка в ${state.owner}/${state.repoName} · ${state.branch}")
                    OutlinedButton(onClick = { picker.launch("*/*") }, enabled = !state.isSaving) {
                        Text(state.fileName.ifBlank { "Выбрать файл" })
                    }
                    OutlinedTextField(
                        value = state.path,
                        onValueChange = viewModel::setPath,
                        label = { Text("Путь в репозитории") },
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.message,
                        onValueChange = viewModel::setMessage,
                        label = { Text("Сообщение коммита") },
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    state.errorMessage?.let { Text(it) }
                    Button(
                        onClick = viewModel::submit,
                        enabled = !state.isSaving && state.selectedUri != null &&
                            state.path.isNotBlank() && state.message.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (state.isSaving) "Сохранение…" else "Добавить в очередь") }
                    OutlinedButton(onClick = onBack, enabled = !state.isSaving) { Text("Назад") }
                    HorizontalDivider()
                    Text("Ожидают загрузки: ${queue.entries.count { it.error == null }}")
                    queue.storageError?.let { Text(it) }
                    queue.lastUploaded?.let { Text("Последний загруженный файл: $it") }
                }
            }
            items(queue.entries, key = { it.id }) { item ->
                val uploading = queue.uploadingId == item.id
                Column {
                    Text("${item.owner}/${item.repo} · ${item.branch} · ${item.path}")
                    Text(when {
                        item.error != null -> item.error
                        uploading -> "Загрузка…"
                        queue.retryingId == item.id -> queue.retryMessage.orEmpty()
                        else -> "В очереди"
                    })
                    Row {
                        if (item.error != null) {
                            TextButton(onClick = { viewModel.retry(item.id) }, enabled = !state.isSaving) {
                                Text("Повторить")
                            }
                        }
                        TextButton(
                            onClick = { viewModel.remove(item.id) },
                            enabled = !state.isSaving && !uploading
                        ) { Text("Убрать из очереди") }
                    }
                }
            }
        }
    }
}
