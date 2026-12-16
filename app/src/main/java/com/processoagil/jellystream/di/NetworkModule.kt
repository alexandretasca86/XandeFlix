package com.processoagil.jellystream.di

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.processoagil.jellystream.data.remote.JellyfinApi
import com.processoagil.jellystream.data.remote.interceptor.HostSelectionInterceptor
import com.processoagil.jellystream.data.remote.interceptor.JellyfinAuthInterceptor
import com.processoagil.jellystream.data.remote.interceptor.UnauthorizedInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * baseUrl é apenas um placeholder válido — o destino real é reescrito a cada
     * chamada pelo [HostSelectionInterceptor] com base no servidor configurado.
     */
    private const val PLACEHOLDER_BASE_URL = "http://localhost/"

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true      // Jellyfin retorna muitos campos; ignoramos os não mapeados.
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        hostSelectionInterceptor: HostSelectionInterceptor,
        authInterceptor: JellyfinAuthInterceptor,
        unauthorizedInterceptor: UnauthorizedInterceptor,
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC // trocar para BODY ao depurar
        }
        return OkHttpClient.Builder()
            .addInterceptor(hostSelectionInterceptor) // 1º: define o host real
            .addInterceptor(authInterceptor)          // 2º: injeta Authorization
            .addInterceptor(unauthorizedInterceptor)  // 3º: detecta 401 -> volta ao login
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideJellyfinApi(retrofit: Retrofit): JellyfinApi =
        retrofit.create(JellyfinApi::class.java)
}
