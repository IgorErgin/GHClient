package com.ergin.ghclient.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ergin.ghclient.core.database.entity.IssueEntity

@Dao
interface IssueDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIssues(issues: List<IssueEntity>)

    @Query("DELETE FROM issues WHERE repoOwner = :repoOwner AND repoName = :repoName")
    suspend fun deleteIssues(repoOwner: String, repoName: String)

    @Transaction
    suspend fun replaceIssues(repoOwner: String, repoName: String, issues: List<IssueEntity>) {
        deleteIssues(repoOwner, repoName)
        insertIssues(issues)
    }

    @Query("SELECT * FROM issues WHERE repoOwner = :repoOwner AND repoName = :repoName ORDER BY number DESC")
    suspend fun getIssues(repoOwner: String, repoName: String): List<IssueEntity>
}
