package com.processoagil.jellystream.data.session

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "session")

/**
 * Persistência da sessão em disco (DataStore Preferences).
 * Guarda uma LISTA de contas (perfis) + qual está ativa, além do deviceId e do
 * endereço local de Cast (globais). Migra automaticamente a sessão única antiga.
 */
@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val accountsSerializer = ListSerializer(Account.serializer())

    private object Keys {
        val ACCOUNTS = stringPreferencesKey("accounts_json")
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val CAST_LOCAL_URL = stringPreferencesKey("cast_local_url")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DOWNLOADED_SUBS = stringSetPreferencesKey("downloaded_subtitle_ids")

        // Legado (sessão única) — usados só para migrar na primeira execução.
        val LEGACY_SERVER_URL = stringPreferencesKey("server_url")
        val LEGACY_TOKEN = stringPreferencesKey("access_token")
        val LEGACY_USER_ID = stringPreferencesKey("user_id")
        val LEGACY_USER_NAME = stringPreferencesKey("user_name")
    }

    suspend fun read(): PersistedState {
        val p = context.dataStore.data.first()
        var accounts = p[Keys.ACCOUNTS]?.let {
            runCatching { json.decodeFromString(accountsSerializer, it) }.getOrDefault(emptyList())
        } ?: emptyList()

        // Migração: se não há lista mas existe a sessão única antiga, converte.
        if (accounts.isEmpty()) {
            val token = p[Keys.LEGACY_TOKEN]
            val userId = p[Keys.LEGACY_USER_ID]
            val server = p[Keys.LEGACY_SERVER_URL]
            if (!token.isNullOrBlank() && !userId.isNullOrBlank() && !server.isNullOrBlank()) {
                accounts = listOf(
                    Account(
                        userId = userId,
                        userName = p[Keys.LEGACY_USER_NAME] ?: "Usuário",
                        serverUrl = server,
                        token = token,
                    ),
                )
                saveAccounts(accounts)
                saveActiveUserId(userId)
            }
        }

        return PersistedState(
            accounts = accounts,
            activeUserId = p[Keys.ACTIVE_USER_ID] ?: accounts.firstOrNull()?.userId,
            castLocalUrl = p[Keys.CAST_LOCAL_URL],
            deviceId = p[Keys.DEVICE_ID],
        )
    }

    suspend fun saveAccounts(accounts: List<Account>) {
        context.dataStore.edit { it[Keys.ACCOUNTS] = json.encodeToString(accountsSerializer, accounts) }
    }

    suspend fun saveActiveUserId(userId: String?) {
        context.dataStore.edit {
            if (userId == null) it.remove(Keys.ACTIVE_USER_ID) else it[Keys.ACTIVE_USER_ID] = userId
        }
    }

    /** Endereço LAN do servidor para o Cast em casa (global do aparelho). */
    suspend fun saveCastLocalUrl(url: String) {
        context.dataStore.edit {
            if (url.isBlank()) it.remove(Keys.CAST_LOCAL_URL) else it[Keys.CAST_LOCAL_URL] = url
        }
    }

    suspend fun saveDeviceId(deviceId: String) {
        context.dataStore.edit { it[Keys.DEVICE_ID] = deviceId }
    }

    /** IDs de legendas remotas já baixadas (para marcar com ✓ na busca). */
    suspend fun downloadedSubtitleIds(): Set<String> =
        context.dataStore.data.first()[Keys.DOWNLOADED_SUBS] ?: emptySet()

    suspend fun addDownloadedSubtitleId(id: String) {
        context.dataStore.edit { p ->
            p[Keys.DOWNLOADED_SUBS] = (p[Keys.DOWNLOADED_SUBS] ?: emptySet()) + id
        }
    }
}

data class PersistedState(
    val accounts: List<Account> = emptyList(),
    val activeUserId: String? = null,
    val castLocalUrl: String? = null,
    val deviceId: String? = null,
)
