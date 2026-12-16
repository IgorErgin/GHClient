package com.ergin.ghclient.feature.repository.impl.data.remote.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DeleteFileRequestDto(
    @SerialName("message") val message: String,
    @SerialName("sha") val sha: String
)
