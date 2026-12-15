package com.ergin.ghclient.feature.repository.impl.data.remote.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FileContentDto(
    @SerialName("content") val content: String? = null,
    @SerialName("encoding") val encoding: String? = null
)
