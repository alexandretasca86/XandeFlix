package com.processoagil.jellystream.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fonte da verdade da sessão em memória. Guarda VÁRIAS contas (perfis) e qual está ativa;
 * os interceptors do OkHttp leem servidor/token/deviceId da conta ATIVA de forma síncrona.
 * A persistência fica no [SessionStore]; chame [hydrate] uma vez ao iniciar o app.
 */
@Singleton
class SessionManager @Inject constructor(
    private val store: SessionStore,
    private val preferencesStore: PreferencesStore,
) {
    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var activeUserId: String? = null
    private var castLocal: String? = null

    // Acessores síncronos para os interceptors (conta ativa).
    val serverUrl: String? get() = _state.value.serverUrl
    val castLocalUrl: String? get() = _state.value.castLocalUrl
    val accessToken: String? get() = _state.value.accessToken
    val userId: String? get() = _state.value.userId
    val isAuthenticated: Boolean get() = _state.value.accessToken != null
    val activeAccount: Account? get() = _accounts.value.firstOrNull { it.userId == activeUserId }

    /** Estável entre execuções — gerado e persistido na primeira hidratação. */
    var deviceId: String = "pending"
        private set

    suspend fun hydrate() {
        val persisted = store.read()
        deviceId = persisted.deviceId ?: UUID.randomUUID().toString().also { store.saveDeviceId(it) }
        castLocal = persisted.castLocalUrl
        _accounts.value = persisted.accounts
        activeUserId = persisted.activeUserId ?: persisted.accounts.firstOrNull()?.userId
        refreshState()
    }

    private fun refreshState() {
        val acc = activeAccount
        _state.value = SessionState(
            serverUrl = acc?.serverUrl ?: _state.value.serverUrl, // preserva o transitório do login
            castLocalUrl = castLocal,
            accessToken = acc?.token,
            userId = acc?.userId,
            userName = acc?.userName,
        )
    }

    /** Servidor transitório (para o interceptor durante login/validação, antes de existir conta). */
    fun setServerUrl(url: String) {
        _state.value = _state.value.copy(serverUrl = url.trim().trimEnd('/'))
    }

    /** Adiciona (ou atualiza) uma conta e a torna ativa. */
    suspend fun addOrUpdateAccount(account: Account) {
        val list = _accounts.value.filterNot { it.userId == account.userId } + account
        _accounts.value = list
        activeUserId = account.userId
        store.saveAccounts(list)
        store.saveActiveUserId(account.userId)
        refreshState()
    }

    /** Troca para outra conta já salva (instantâneo, sem re-login). */
    suspend fun switchTo(userId: String) {
        if (_accounts.value.none { it.userId == userId }) return
        activeUserId = userId
        store.saveActiveUserId(userId)
        refreshState()
    }

    /** Remove uma conta. Se era a ativa, passa para outra (ou nenhuma). Retorna se ainda há conta ativa. */
    suspend fun removeAccount(userId: String): Boolean {
        val list = _accounts.value.filterNot { it.userId == userId }
        _accounts.value = list
        if (activeUserId == userId) activeUserId = list.firstOrNull()?.userId
        store.saveAccounts(list)
        store.saveActiveUserId(activeUserId)
        preferencesStore.remove(userId) // descarta as preferências do perfil removido
        refreshState()
        return activeUserId != null
    }

    /** Altera o endereço do servidor da conta ATIVA (editor de configurações). */
    suspend fun updateActiveServerUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        val active = activeAccount ?: run { setServerUrl(normalized); return }
        val list = _accounts.value.map { if (it.userId == active.userId) it.copy(serverUrl = normalized) else it }
        _accounts.value = list
        store.saveAccounts(list)
        refreshState()
    }

    suspend fun setCastLocalUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        castLocal = normalized.ifBlank { null }
        store.saveCastLocalUrl(normalized)
        refreshState()
    }

    /** Sessão inválida (401) ou "sair": remove a conta ativa. */
    suspend fun clear() {
        val active = activeUserId ?: return
        removeAccount(active)
    }
}

data class SessionState(
    val serverUrl: String? = null,
    val castLocalUrl: String? = null,
    val accessToken: String? = null,
    val userId: String? = null,
    val userName: String? = null,
)
