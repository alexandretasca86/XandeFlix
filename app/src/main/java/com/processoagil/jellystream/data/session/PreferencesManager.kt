package com.processoagil.jellystream.data.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fonte da verdade das [UserPreferences] do perfil ATIVO. Reage à troca de perfil
 * (observa o userId no [SessionManager]) recarregando as preferências desse usuário.
 */
@Singleton
class PreferencesManager @Inject constructor(
    private val store: PreferencesStore,
    private val sessionManager: SessionManager,
    private val appScope: CoroutineScope,
) {
    private val _preferences = MutableStateFlow(UserPreferences())
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    private var currentUserId: String? = null

    init {
        appScope.launch {
            sessionManager.state
                .map { it.userId }
                .distinctUntilChanged()
                .collect { userId ->
                    currentUserId = userId
                    _preferences.value = userId?.let { store.read(it) } ?: UserPreferences()
                }
        }
    }

    /** Acesso síncrono para quem precisa do valor atual (ex.: PlayerViewModel no load). */
    val current: UserPreferences get() = _preferences.value

    fun setPreferredAudioLanguage(code: String?) = update { it.copy(preferredAudioLanguage = code) }

    fun setPreferredSubtitleLanguage(code: String?) = update { it.copy(preferredSubtitleLanguage = code) }

    fun setAutoplayNext(enabled: Boolean) = update { it.copy(autoplayNext = enabled) }

    private fun update(transform: (UserPreferences) -> UserPreferences) {
        val userId = currentUserId ?: return
        val updated = transform(_preferences.value)
        _preferences.value = updated
        appScope.launch { store.save(userId, updated) }
    }
}
