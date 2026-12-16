package com.processoagil.jellystream.data.remote.interceptor

import com.processoagil.jellystream.data.session.SessionManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reescreve o host/porta/esquema de cada requisição para o endereço do servidor
 * configurado em runtime ([SessionManager.serverUrl]).
 *
 * Isso é o que permite o "endereço de servidor configurável" via Tailscale: o
 * Retrofit é criado com uma baseUrl placeholder e este interceptor substitui o
 * destino real a cada chamada — sem recriar o Retrofit quando o usuário muda o servidor.
 */
@Singleton
class HostSelectionInterceptor @Inject constructor(
    private val sessionManager: SessionManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val serverUrl = sessionManager.serverUrl
            ?: throw IOException("Nenhum servidor configurado. Configure o endereço do Jellyfin antes de chamar a API.")

        val newBase = serverUrl.toHttpUrlOrNull()
            ?: throw IOException("URL de servidor inválida: $serverUrl")

        val newUrl = request.url.newBuilder()
            .scheme(newBase.scheme)
            .host(newBase.host)
            .port(newBase.port)
            .build()

        return chain.proceed(request.newBuilder().url(newUrl).build())
    }
}
