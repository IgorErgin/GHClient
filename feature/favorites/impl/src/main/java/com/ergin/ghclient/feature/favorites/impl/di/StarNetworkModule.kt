package com.ergin.ghclient.feature.favorites.impl.di

import com.ergin.ghclient.feature.favorites.impl.data.remote.StarApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StarNetworkModule {
    @Provides
    @Singleton
    fun provideStarApi(retrofit: Retrofit): StarApi = retrofit.create(StarApi::class.java)
}
