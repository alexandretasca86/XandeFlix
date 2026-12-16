package com.processoagil.jellystream.data.remote.interceptor

import com.processoagil.jellystream.data.session.AuthEventBus
import com.processoagil.jellystream.data.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detecta respostas 401 em chamadas autenticadas (token expirado/revogado),
 * limpa a sessão e dispara um evento para a UI voltar ao login.
 * Ignora os endpoints de login/validação, onde 401 é um resultado esperado.
 */
@Singleton
class UnauthorizedInterceptor @Inject constructor(
    private val sessionManager: SessionManager,
    private val authEventBus: AuthEventBus,
    private val appScope: CoroutineScope,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        if (response.code == 401) {
            val path = request.url.encodedPath
            val isAuthEndpoint = path.contains("AuthenticateByName") ||
                path.contains("System/Info/Public")
            if (!isAuthEndpoint && sessionManager.isAuthenticated) {
                appScope.launch { sessionManager.clear() }
                authEventBus.notifyUnauthorized()
            }
        }
        return response
    }
}
