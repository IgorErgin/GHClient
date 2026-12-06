package com.ergin.ghclient.feature.issues.impl.data.remote

import com.ergin.ghclient.feature.issues.impl.data.remote.model.CreateIssueRequestDto
import com.ergin.ghclient.feature.issues.impl.data.remote.model.IssueDto
import com.ergin.ghclient.feature.issues.impl.data.remote.model.UpdateIssueRequestDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface IssueApi {

    @GET("repos/{owner}/{repo}/issues")
    suspend fun getIssues(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("state") state: String = "all",
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 100
    ): List<IssueDto>

    @PATCH("repos/{owner}/{repo}/issues/{issue_number}")
    suspend fun updateIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("issue_number") issueNumber: Int,
        @Body body: UpdateIssueRequestDto
    ): IssueDto

    @POST("repos/{owner}/{repo}/issues")
    suspend fun createIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateIssueRequestDto
    ): IssueDto
}
