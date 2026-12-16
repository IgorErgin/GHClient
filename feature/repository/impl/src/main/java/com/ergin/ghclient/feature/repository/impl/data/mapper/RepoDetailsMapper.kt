package com.ergin.ghclient.feature.repository.impl.data.mapper

import com.ergin.ghclient.core.database.entity.RepoDetailsEntity
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoId
import com.ergin.ghclient.core.domain.model.Sha
import com.ergin.ghclient.feature.repository.domain.model.Commit
import com.ergin.ghclient.feature.repository.domain.model.CommitDiff
import com.ergin.ghclient.feature.repository.domain.model.ChangedFile
import com.ergin.ghclient.feature.repository.domain.model.FileNode
import com.ergin.ghclient.feature.repository.domain.model.PullRequest
import com.ergin.ghclient.feature.repository.domain.model.PullRequestId
import com.ergin.ghclient.feature.repository.domain.model.RepoDetails
import com.ergin.ghclient.feature.repository.impl.data.remote.model.CommitDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.CommitDiffDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.FileNodeDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.FileContentDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.PullRequestDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.ReadmeDto
import com.ergin.ghclient.feature.repository.impl.data.remote.model.RepoDetailsDto
import java.util.Base64

fun RepoDetailsDto.toDomain(): RepoDetails {
    return RepoDetails(
        id = RepoId(id),
        name = name,
        description = description,
        language = language,
        stars = stargazersCount,
        forks = forksCount,
        openIssuesCount = openIssuesCount,
        ownerName = OwnerName(owner.login),
        ownerAvatarUrl = owner.avatarUrl,
        defaultBranch = defaultBranch
    )
}

fun RepoDetailsEntity.toDomain(): RepoDetails {
    return RepoDetails(
        id = RepoId(repoId),
        name = name,
        description = description,
        language = language,
        stars = stars,
        forks = forks,
        openIssuesCount = openIssuesCount,
        ownerName = OwnerName(ownerName),
        ownerAvatarUrl = ownerAvatarUrl,
        defaultBranch = defaultBranch
    )
}

fun RepoDetails.toEntity(readmeContent: String? = null): RepoDetailsEntity {
    return RepoDetailsEntity(
        repoId = id.value,
        name = name,
        ownerName = ownerName.value,
        ownerAvatarUrl = ownerAvatarUrl,
        description = description,
        language = language,
        stars = stars,
        forks = forks,
        openIssuesCount = openIssuesCount,
        defaultBranch = defaultBranch,
        readmeContent = readmeContent
    )
}

fun FileContentDto.toDomain(): String {
    val raw = content ?: return ""
    if (encoding != "base64") return raw
    val normalized = raw.replace("\n", "").replace("\r", "")
    return try {
        String(Base64.getDecoder().decode(normalized), Charsets.UTF_8)
    } catch (e: IllegalArgumentException) {
        raw
    }
}

fun ReadmeDto.toDomain(): String {
    val rawContent = content ?: return ""
    val cleanContent = rawContent.replace("\n", "").replace("\r", "")
    return try {
        val decodedBytes = Base64.getDecoder().decode(cleanContent)
        String(decodedBytes, Charsets.UTF_8)
    } catch (e: Exception) {
        rawContent
    }
}

fun FileNodeDto.toDomain(): FileNode {
    val fileType = when (type.lowercase()) {
        "file" -> FileNode.FileType.FILE
        "dir" -> FileNode.FileType.DIRECTORY
        "symlink" -> FileNode.FileType.SYMLINK
        "submodule" -> FileNode.FileType.SUBMODULE
        else -> FileNode.FileType.FILE
    }
    return FileNode(
        name = name,
        path = path,
        type = fileType,
        size = size,
        downloadUrl = downloadUrl,
        sha = Sha(sha)
    )
}

fun CommitDiffDto.toDomain(): CommitDiff = CommitDiff(
    sha = sha,
    message = commit.message,
    files = files.map { ChangedFile(it.filename, it.status, it.additions, it.deletions, it.patch) }
)

fun CommitDto.toDomain(): Commit {
    return Commit(
        sha = Sha(sha),
        message = commit.message,
        authorName = author?.login ?: commit.author?.name ?: "Unknown",
        authorAvatarUrl = author?.avatarUrl,
        date = commit.author?.date ?: ""
    )
}

fun PullRequestDto.toDomain(): PullRequest {
    return PullRequest(
        id = PullRequestId(id),
        number = number,
        title = title,
        state = state,
        authorName = user?.login ?: "Unknown",
        authorAvatarUrl = user?.avatarUrl ?: "",
        createdAt = createdAt
    )
}
