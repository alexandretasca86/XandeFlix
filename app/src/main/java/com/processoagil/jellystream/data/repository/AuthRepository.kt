package com.processoagil.jellystream.data.repository

import com.processoagil.jellystream.data.remote.JellyfinApi
import com.processoagil.jellystream.data.remote.dto.AuthenticateByNameRequest
import com.processoagil.jellystream.data.session.Account
import com.processoagil.jellystream.data.session.SessionManager
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: JellyfinApi,
    private val sessionManager: SessionManager,
) {
    val sessionState: StateFlow<*> get() = sessionManager.state
    val isAuthenticated: Boolean get() = sessionManager.isAuthenticated
    val currentServerUrl: String? get() = sessionManager.serverUrl

    /**
     * Valida que o endereço aponta para um servidor Jellyfin acessível.
     * Define o servidor antes, pois o HostSelectionInterceptor depende dele.
     */
    suspend fun validateServer(url: String): Result<String> = runCatching {
        sessionManager.setServerUrl(url)
        val info = api.getPublicSystemInfo()
        info.serverName ?: info.productName ?: "Jellyfin"
    }

    /** Define o servidor e autentica usuário/senha, adicionando a conta (perfil) em caso de sucesso. */
    suspend fun login(serverUrl: String, username: String, password: String): Result<Unit> = runCatching {
        val normalized = serverUrl.trim().trimEnd('/')
        sessionManager.setServerUrl(normalized) // transitório, para o interceptor no login
        val result = api.authenticateByName(
            AuthenticateByNameRequest(username = username, pw = password),
        )
        sessionManager.addOrUpdateAccount(
            Account(
                userId = result.user.id,
                userName = result.user.name,
                serverUrl = normalized,
                token = result.accessToken,
                avatarTag = result.user.primaryImageTag,
            ),
        )
    }

    /** Sai da conta ATIVA (revoga o token no servidor). Retorna true se ainda há outra conta ativa. */
    suspend fun logout(): Boolean {
        runCatching { api.logout() }
        val active = sessionManager.userId ?: return false
        return sessionManager.removeAccount(active)
    }
}
