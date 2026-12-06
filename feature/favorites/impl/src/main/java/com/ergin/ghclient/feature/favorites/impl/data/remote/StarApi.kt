package com.ergin.ghclient.feature.favorites.impl.data.remote

import retrofit2.http.DELETE
import retrofit2.http.PUT
import retrofit2.http.Path

interface StarApi {
    @PUT("user/starred/{owner}/{repo}")
    suspend fun star(@Path("owner") owner: String, @Path("repo") repo: String)

    @DELETE("user/starred/{owner}/{repo}")
    suspend fun unstar(@Path("owner") owner: String, @Path("repo") repo: String)
}
