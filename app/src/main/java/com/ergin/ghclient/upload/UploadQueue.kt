package com.ergin.ghclient.upload

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Base64
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoName
import com.ergin.ghclient.feature.upload.domain.usecase.UploadFileUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
internal data class QueuedUpload(
    val id: String,
    val owner: String,
    val repo: String,
    val branch: String,
    val path: String,
    val message: String,
    val error: String? = null
)

internal data class UploadQueueState(
    val entries: List<QueuedUpload> = emptyList(),
    val uploadingId: String? = null,
    val retryingId: String? = null,
    val retryMessage: String? = null,
    val storageError: String? = null,
    val lastUploaded: String? = null
)

@Singleton
internal class UploadQueue @Inject constructor(
    @ApplicationContext private val context: Context,
    private val uploadFile: UploadFileUseCase,
    private val json: Json
) {
    private val directory = File(context.noBackupFilesDir, "upload-queue")
    private val index = AtomicFile(File(directory, "queue.json"))
    private val mutex = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(UploadQueueState())
    val state = mutableState.asStateFlow()
    private var initialized = false

    init {
        scope.launch {
            wake.trySend(Unit)
            for (signal in wake) drain()
        }
    }

    suspend fun enqueue(uri: Uri, owner: String, repo: String, branch: String, path: String, message: String) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                initialize()
                if (!directory.isDirectory && !directory.mkdirs()) {
                    throw IOException("Не удалось создать папку очереди")
                }
                val entry = QueuedUpload(UUID.randomUUID().toString(), owner, repo, branch, path, message)
                val file = payload(entry)
                try {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Не удалось прочитать файл")
                    input.use {
                        file.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var total = 0
                            while (true) {
                                val size = input.read(buffer)
                                if (size < 0) break
                                total += size
                                if (total > MAX_FILE_BYTES) throw IOException("Файл больше 10 МБ")
                                output.write(buffer, 0, size)
                            }
                            output.fd.sync()
                        }
                    }
                    persist(state.value.entries + entry)
                } catch (e: Exception) {
                    file.delete()
                    throw e
                }
                wake.trySend(Unit)
            }
        }
    }

    suspend fun retry(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val entries = state.value.entries
            val item = entries.firstOrNull { it.id == id && it.error != null } ?: return@withLock
            persist(entries.filterNot { it.id == id } + item.copy(error = null))
            wake.trySend(Unit)
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value
            if (current.uploadingId == id) return@withLock
            val item = current.entries.firstOrNull { it.id == id } ?: return@withLock
            persist(current.entries.filterNot { it.id == id })
            payload(item).delete()
            wake.trySend(Unit)
        }
    }

    private suspend fun drain() {
        var previousId: String? = null
        var retryDelay = INITIAL_DELAY_MS
        while (true) {
            val item = try {
                mutex.withLock {
                    initialize()
                    val current = state.value
                    val head = current.entries.firstOrNull { it.error == null }
                    mutableState.value = current.copy(
                        uploadingId = head?.id,
                        retryingId = null,
                        retryMessage = null,
                        storageError = null
                    )
                    head
                }
            } catch (_: IOException) {
                reportStorageError()
                delay(INITIAL_DELAY_MS)
                continue
            } catch (_: SerializationException) {
                reportStorageError()
                return
            } ?: return

            if (previousId != item.id) retryDelay = INITIAL_DELAY_MS
            previousId = item.id
            val error = send(item)
            if (error == DomainError.Network.NO_INTERNET ||
                error == DomainError.Network.TIMEOUT ||
                error == DomainError.Network.SERVER_ERROR
            ) {
                mutex.withLock {
                    mutableState.value = state.value.copy(
                        uploadingId = null,
                        retryingId = item.id,
                        retryMessage = "${uploadErrorMessage(error)}. Повтор через ${retryDelay / 1_000} с"
                    )
                }
                delay(retryDelay)
                retryDelay = (retryDelay * 2).coerceAtMost(MAX_DELAY_MS)
            } else {
                finish(item, error)
            }
        }
    }

    private suspend fun send(item: QueuedUpload): DomainError.Network? {
        return try {
            val content = Base64.encodeToString(payload(item).readBytes(), Base64.NO_WRAP)
            when (val result = uploadFile(
                OwnerName(item.owner), RepoName(item.repo), item.path, content, item.message, item.branch
            )) {
                is Result.Success -> null
                is Result.Error -> result.error
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DomainError.Network.UNKNOWN
        }
    }

    // Once GitHub replies, retry saving the outcome locally without resending the request.
    private suspend fun finish(item: QueuedUpload, error: DomainError.Network?) {
        while (true) {
            try {
                mutex.withLock {
                    val entries = state.value.entries
                    if (error == null) {
                        persist(entries.filterNot { it.id == item.id })
                        payload(item).delete()
                    } else {
                        persist(entries.map {
                            if (it.id == item.id) it.copy(error = uploadErrorMessage(error)) else it
                        })
                    }
                    mutableState.value = state.value.copy(
                        uploadingId = null,
                        lastUploaded = if (error == null) item.path else state.value.lastUploaded
                    )
                }
                return
            } catch (_: IOException) {
                reportStorageError()
                delay(INITIAL_DELAY_MS)
            }
        }
    }

    private suspend fun reportStorageError() = mutex.withLock {
        mutableState.value = state.value.copy(storageError = "Не удалось открыть или сохранить очередь загрузок")
    }

    private fun initialize() {
        if (initialized) return
        val entries = try {
            json.decodeFromString<List<QueuedUpload>>(index.readFully().decodeToString())
        } catch (_: FileNotFoundException) {
            if (index.baseFile.exists()) throw IOException("Не удалось прочитать очередь")
            emptyList()
        }
        val retained = entries.mapTo(mutableSetOf()) { payload(it).name }
        directory.listFiles()?.filter { it.extension == "upload" && it.name !in retained }
            ?.forEach { it.delete() }
        mutableState.value = UploadQueueState(entries = entries)
        initialized = true
    }

    private fun persist(entries: List<QueuedUpload>) {
        val bytes = json.encodeToString(entries).encodeToByteArray()
        val output = index.startWrite()
        try {
            output.write(bytes)
            index.finishWrite(output)
        } catch (e: IOException) {
            index.failWrite(output)
            throw e
        }
        mutableState.value = state.value.copy(entries = entries, storageError = null)
    }

    private fun payload(item: QueuedUpload) = File(directory, "${item.id}.upload")

    private companion object {
        const val MAX_FILE_BYTES = 10 * 1024 * 1024
        const val INITIAL_DELAY_MS = 3_000L
        const val MAX_DELAY_MS = 30_000L
    }
}

internal fun uploadErrorMessage(error: DomainError.Network): String = when (error) {
    DomainError.Network.UNAUTHORIZED -> "Требуется авторизация GitHub"
    DomainError.Network.FORBIDDEN -> "Нет прав на загрузку файла"
    DomainError.Network.CONFLICT -> "Конфликт в репозитории. Проверьте файл и ветку"
    DomainError.Network.VALIDATION_ERROR -> "GitHub отклонил файл или путь"
    DomainError.Network.NOT_FOUND -> "Репозиторий или ветка не найдены"
    DomainError.Network.NO_INTERNET -> "Нет подключения к интернету"
    DomainError.Network.TIMEOUT -> "Превышено время ожидания"
    DomainError.Network.SERVER_ERROR -> "Ошибка сервера GitHub"
    DomainError.Network.UNKNOWN -> "Не удалось загрузить файл"
}
