package com.processoagil.jellystream.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.BuildConfig
import com.processoagil.jellystream.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false,
    val serverStatus: String? = null, // resultado da validação do servidor
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LoginUiState(
            serverUrl = authRepository.currentServerUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER,
        ),
    )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onServerUrlChange(value: String) =
        _uiState.update { it.copy(serverUrl = value, error = null, serverStatus = null) }

    fun onUsernameChange(value: String) =
        _uiState.update { it.copy(username = value, error = null) }

    fun onPasswordChange(value: String) =
        _uiState.update { it.copy(password = value, error = null) }

    /** Botão opcional "Testar servidor" — valida o endereço antes do login. */
    fun validateServer() {
        val url = normalizedUrl() ?: return showError("Informe o endereço do servidor.")
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, serverStatus = null) }
            authRepository.validateServer(url)
                .onSuccess { name -> _uiState.update { it.copy(isLoading = false, serverStatus = "Conectado a: $name") } }
                .onFailure { _uiState.update { it.copy(isLoading = false, error = "Servidor inacessível. Verifique o endereço e o Tailscale.") } }
        }
    }

    fun login() {
        val state = _uiState.value
        val url = normalizedUrl() ?: return showError("Informe o endereço do servidor.")
        if (state.username.isBlank()) return showError("Informe o usuário.")

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            authRepository.login(url, state.username.trim(), state.password)
                .onSuccess { _uiState.update { it.copy(isLoading = false, loggedIn = true) } }
                .onFailure { t ->
                    _uiState.update {
                        it.copy(isLoading = false, error = mapError(t))
                    }
                }
        }
    }

    private fun normalizedUrl(): String? {
        val raw = _uiState.value.serverUrl.trim()
        if (raw.isBlank()) return null
        // Aceita "host:porta" sem esquema, assumindo http (rede local / Tailscale).
        return if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw"
    }

    private fun mapError(t: Throwable): String = when {
        t.message?.contains("401") == true -> "Usuário ou senha inválidos."
        t.message?.contains("servidor", ignoreCase = true) == true -> t.message!!
        else -> "Falha ao conectar. Verifique o endereço e a conexão."
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    private companion object {
        // Servidor pré-preenchido no login (editável). Vem de local.properties
        // (xandeflix.defaultServer), fora do git; vazio se não configurado.
        const val DEFAULT_SERVER = BuildConfig.DEFAULT_SERVER
    }
}
