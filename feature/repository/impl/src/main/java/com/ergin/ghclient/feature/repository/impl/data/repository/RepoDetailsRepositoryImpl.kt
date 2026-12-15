package com.ergin.ghclient.feature.repository.impl.data.repository

import com.ergin.ghclient.core.database.dao.RepoDetailsDao
import com.ergin.ghclient.core.domain.DomainError
import com.ergin.ghclient.core.domain.Result
import com.ergin.ghclient.core.domain.model.OwnerName
import com.ergin.ghclient.core.domain.model.RepoName
import com.ergin.ghclient.core.network.safeApiCall
import com.ergin.ghclient.feature.repository.domain.model.Commit
import com.ergin.ghclient.feature.repository.domain.model.CommitDiff
import com.ergin.ghclient.feature.repository.domain.model.FileNode
import com.ergin.ghclient.feature.repository.domain.model.PullRequest
import com.ergin.ghclient.feature.repository.domain.model.RepoDetails
import com.ergin.ghclient.feature.repository.domain.repository.RepoDetailsRepository
import com.ergin.ghclient.feature.repository.impl.data.mapper.toDomain
import com.ergin.ghclient.feature.repository.impl.data.mapper.toEntity
import com.ergin.ghclient.feature.repository.impl.data.remote.RepositoryApi
import javax.inject.Inject

class RepoDetailsRepositoryImpl @Inject constructor(
    private val repositoryApi: RepositoryApi,
    private val repoDetailsDao: RepoDetailsDao
) : RepoDetailsRepository {

    override suspend fun getRepoDetails(
        owner: OwnerName,
        repo: RepoName
    ): Result<RepoDetails, DomainError.Network> {
        val result = safeApiCall {
            repositoryApi.getRepoDetails(owner.value, repo.value)
        }
        return when (result) {
            is Result.Success -> {
                val details = result.data.toDomain()
                val existingEntity = repoDetailsDao.getRepoDetails(owner.value, repo.value)
                repoDetailsDao.insertRepoDetails(
                    details.toEntity(readmeContent = existingEntity?.readmeContent)
                )
                Result.Success(details)
            }
            is Result.Error -> {
                if (result.error == DomainError.Network.NO_INTERNET) {
                    val cachedEntity = repoDetailsDao.getRepoDetails(owner.value, repo.value)
                    if (cachedEntity != null) {
                        return Result.Success(cachedEntity.toDomain())
                    }
                }
                Result.Error(result.error)
            }
        }
    }

    override suspend fun getBranches(owner: OwnerName, repo: RepoName): Result<List<String>, DomainError.Network> {
        return when (val result = safeApiCall { repositoryApi.getBranches(owner.value, repo.value) }) {
            is Result.Success -> Result.Success(result.data.map { it.name })
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun getRepoReadme(
        owner: OwnerName,
        repo: RepoName,
        ref: String?
    ): Result<String, DomainError.Network> {
        val result = safeApiCall {
            repositoryApi.getRepoReadme(owner.value, repo.value, ref)
        }
        return when (result) {
            is Result.Success -> {
                val readme = result.data.toDomain()
                repoDetailsDao.updateReadme(owner.value, repo.value, readme)
                Result.Success(readme)
            }
            is Result.Error -> {
                if (result.error == DomainError.Network.NO_INTERNET) {
                    val cachedEntity = repoDetailsDao.getRepoDetails(owner.value, repo.value)
                    val cachedReadme = cachedEntity?.readmeContent
                    if (cachedReadme != null) {
                        return Result.Success(cachedReadme)
                    }
                }
                Result.Error(result.error)
            }
        }
    }

    override suspend fun getRepoContents(
        owner: OwnerName,
        repo: RepoName,
        path: String,
        ref: String?
    ): Result<List<FileNode>, DomainError.Network> {
        val result = safeApiCall {
            repositoryApi.getRepoContents(owner.value, repo.value, path, ref)
        }
        return when (result) {
            is Result.Success -> Result.Success(result.data.map { it.toDomain() })
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun deleteFile(owner: OwnerName, repo: RepoName, path: String, sha: String): Result<Unit, DomainError.Network> {
        return when (val result = safeApiCall {
            repositoryApi.deleteFile(owner.value, repo.value, path, com.ergin.ghclient.feature.repository.impl.data.remote.model.DeleteFileRequestDto("Delete $path", sha))
        }) {
            is Result.Success -> Result.Success(Unit)
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun getFileContent(owner: OwnerName, repo: RepoName, path: String, ref: String): Result<String, DomainError.Network> {
        return when (val result = safeApiCall {
            repositoryApi.getFileContent(owner.value, repo.value, path, ref)
        }) {
            is Result.Success -> Result.Success(result.data.toDomain())
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun getCommitDiff(owner: OwnerName, repo: RepoName, sha: String): Result<CommitDiff, DomainError.Network> {
        return when (val result = safeApiCall {
            repositoryApi.getCommitDiff(owner.value, repo.value, sha)
        }) {
            is Result.Success -> Result.Success(result.data.toDomain())
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun getCommits(
        owner: OwnerName,
        repo: RepoName,
        branch: String?
    ): Result<List<Commit>, DomainError.Network> {
        val result = safeApiCall {
            repositoryApi.getCommits(owner.value, repo.value, branch)
        }
        return when (result) {
            is Result.Success -> Result.Success(result.data.map { it.toDomain() })
            is Result.Error -> Result.Error(result.error)
        }
    }

    override suspend fun getPullRequests(
        owner: OwnerName,
        repo: RepoName
    ): Result<List<PullRequest>, DomainError.Network> {
        val result = safeApiCall {
            repositoryApi.getPullRequests(owner.value, repo.value)
        }
        return when (result) {
            is Result.Success -> Result.Success(result.data.map { it.toDomain() })
            is Result.Error -> Result.Error(result.error)
        }
    }
}
