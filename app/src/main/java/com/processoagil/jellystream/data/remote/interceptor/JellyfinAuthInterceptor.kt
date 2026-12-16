package com.processoagil.jellystream.data.remote.interceptor

import android.os.Build
import com.processoagil.jellystream.BuildConfig
import com.processoagil.jellystream.data.session.SessionManager
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adiciona o header de autenticação que o Jellyfin exige em TODAS as requisições.
 *
 * Formato (esquema "MediaBrowser"):
 *   Authorization: MediaBrowser Client="...", Device="...", DeviceId="...", Version="..."[, Token="..."]
 *
 * O Token só é incluído depois do login (quando [SessionManager] já tem accessToken).
 * Antes disso (ex.: AuthenticateByName) o header vai sem Token, que é o esperado.
 */
@Singleton
class JellyfinAuthInterceptor @Inject constructor(
    private val sessionManager: SessionManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val device = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"

        val sb = StringBuilder("MediaBrowser ")
            .append("Client=\"").append(BuildConfig.CLIENT_NAME).append("\", ")
            .append("Device=\"").append(device).append("\", ")
            .append("DeviceId=\"").append(sessionManager.deviceId).append("\", ")
            .append("Version=\"").append(BuildConfig.CLIENT_VERSION).append("\"")

        sessionManager.accessToken?.let { token ->
            sb.append(", Token=\"").append(token).append("\"")
        }

        val request = chain.request().newBuilder()
            .header("Authorization", sb.toString())
            .header("Accept", "application/json")
            .build()

        return chain.proceed(request)
    }
}
