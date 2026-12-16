package com.processoagil.jellystream.ui.libraries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.data.repository.AuthRepository
import com.processoagil.jellystream.data.repository.LibraryRepository
import com.processoagil.jellystream.data.session.Account
import com.processoagil.jellystream.data.session.PreferencesManager
import com.processoagil.jellystream.data.session.SessionManager
import com.processoagil.jellystream.data.session.UserPreferences
import com.processoagil.jellystream.domain.model.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibrariesUiState(
    val isLoading: Boolean = true,
    val libraries: List<MediaItem> = emptyList(),
    val continueWatching: List<MediaItem> = emptyList(),
    val nextUp: List<MediaItem> = emptyList(),
    val latest: List<MediaItem> = emptyList(),
    val error: String? = null,
    val userName: String = "",
    val serverUrl: String = "",
    val castLocalUrl: String = "",
    // Perfis (multiusuário).
    val accounts: List<Account> = emptyList(),
    val activeUserId: String? = null,
    val activeAvatarUrl: String? = null,
    val preferences: UserPreferences = UserPreferences(),
    // Item que está tocando na TV agora (atalho "voltar ao controle do Cast"); null = nada castando.
    val castingItemId: String? = null,
    val loggedOut: Boolean = false,
)

@HiltViewModel
class LibrariesViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager,
    private val preferencesManager: PreferencesManager,
    private val castPlayerHolder: com.processoagil.jellystream.ui.player.CastPlayerHolder,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibrariesUiState())
    val uiState: StateFlow<LibrariesUiState> = _uiState.asStateFlow()

    init {
        syncAccountState()
        viewModelScope.launch {
            preferencesManager.preferences.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        // Atalho de Cast: reage a conectar/trocar/desconectar a transmissão.
        viewModelScope.launch {
            castPlayerHolder.castingItemId.collect { id ->
                _uiState.update { it.copy(castingItemId = id) }
            }
        }
        load()
    }

    /** Força um recálculo do item em cast (chamado ao retomar a tela). */
    fun refreshCastingState() = castPlayerHolder.refresh()

    fun setPreferredAudioLanguage(code: String?) = preferencesManager.setPreferredAudioLanguage(code)

    fun setPreferredSubtitleLanguage(code: String?) = preferencesManager.setPreferredSubtitleLanguage(code)

    fun setAutoplayNext(enabled: Boolean) = preferencesManager.setAutoplayNext(enabled)

    /** Atualiza os campos de perfil/servidor no state a partir do SessionManager. */
    private fun syncAccountState() {
        val active = sessionManager.activeAccount
        _uiState.update {
            it.copy(
                userName = active?.userName.orEmpty(),
                serverUrl = sessionManager.serverUrl.orEmpty(),
                castLocalUrl = sessionManager.castLocalUrl.orEmpty(),
                accounts = sessionManager.accounts.value,
                activeUserId = active?.userId,
                activeAvatarUrl = active?.avatarUrl,
            )
        }
    }

    /** Troca instantânea de perfil e recarrega a home com os dados desse usuário. */
    fun switchUser(userId: String) {
        if (userId == _uiState.value.activeUserId) return
        viewModelScope.launch {
            sessionManager.switchTo(userId)
            syncAccountState()
            load()
        }
    }

    /** Remove um perfil. Se era o único, dispara o retorno ao login. */
    fun removeAccount(userId: String) {
        viewModelScope.launch {
            val stillActive = sessionManager.removeAccount(userId)
            if (!stillActive) {
                _uiState.update { it.copy(loggedOut = true) }
            } else {
                syncAccountState()
                load()
            }
        }
    }

    fun saveSettings(serverUrl: String, castLocalUrl: String) {
        viewModelScope.launch {
            if (serverUrl.isNotBlank()) sessionManager.updateActiveServerUrl(serverUrl)
            sessionManager.setCastLocalUrl(castLocalUrl)
            syncAccountState()
            load()
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getUserViews()
                .onSuccess { libs ->
                    _uiState.update { it.copy(isLoading = false, libraries = libs) }
                    _uiState.update {
                        it.copy(
                            continueWatching = libraryRepository.getContinueWatching().getOrDefault(emptyList()),
                            nextUp = libraryRepository.getNextUp().getOrDefault(emptyList()),
                            latest = libraryRepository.getLatest().getOrDefault(emptyList()),
                        )
                    }
                }
                .onFailure { t -> _uiState.update { it.copy(isLoading = false, error = t.message ?: "Falha ao carregar bibliotecas.") } }
        }
    }

    /** Sai da conta ativa. Se ainda houver outra, troca e recarrega; senão volta ao login. */
    fun logout() {
        viewModelScope.launch {
            val stillActive = authRepository.logout()
            if (!stillActive) {
                _uiState.update { it.copy(loggedOut = true) }
            } else {
                syncAccountState()
                load()
            }
        }
    }
}
