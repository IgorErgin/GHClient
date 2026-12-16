package com.ergin.ghclient.upload

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun UploadFileRoute(onBack: () -> Unit, viewModel: UploadFileViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.selectFile(uri)
    }
    LaunchedEffect(state.isSuccess) {
        if (state.isSuccess) onBack()
    }
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Загрузка в ${state.owner}/${state.repoName} · ${state.branch}")
            OutlinedButton(onClick = { picker.launch("*/*") }, enabled = !state.isLoading) {
                Text(if (state.fileName.isBlank()) "Выбрать файл" else state.fileName)
            }
            OutlinedTextField(
                value = state.path,
                onValueChange = viewModel::setPath,
                label = { Text("Путь в репозитории") },
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.message,
                onValueChange = viewModel::setMessage,
                label = { Text("Сообщение коммита") },
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            )
            state.errorMessage?.let { Text(it) }
            if (state.isLoading) CircularProgressIndicator()
            Button(
                onClick = viewModel::submit,
                enabled = !state.isLoading && state.selectedUri != null && state.path.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Загрузить на GitHub") }
            OutlinedButton(onClick = onBack, enabled = !state.isLoading) { Text("Назад") }
        }
    }
}
