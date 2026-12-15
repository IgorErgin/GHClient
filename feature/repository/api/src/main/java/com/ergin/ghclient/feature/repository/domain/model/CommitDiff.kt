package com.ergin.ghclient.feature.repository.domain.model

data class CommitDiff(
    val sha: String,
    val message: String,
    val files: List<ChangedFile>
)

data class ChangedFile(
    val path: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String?
)
