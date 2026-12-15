package com.ergin.ghclient.feature.repository.impl.data.remote.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CommitDiffDto(
    @SerialName("sha") val sha: String,
    @SerialName("commit") val commit: CommitDetailDto,
    @SerialName("files") val files: List<ChangedFileDto> = emptyList()
)

@Serializable
data class ChangedFileDto(
    @SerialName("filename") val filename: String,
    @SerialName("status") val status: String,
    @SerialName("additions") val additions: Int,
    @SerialName("deletions") val deletions: Int,
    @SerialName("patch") val patch: String? = null
)
