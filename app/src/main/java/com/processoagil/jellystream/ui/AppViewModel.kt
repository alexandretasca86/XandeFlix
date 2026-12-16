package com.processoagil.jellystream.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.data.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Estado de inicialização do app: reidrata a sessão persistida (token, servidor)
 * antes de decidir a tela inicial. Enquanto [AppState.isLoading], mostra um loader.
 */
data class AppState(
    val isLoading: Boolean = true,
    val isAuthenticated: Boolean = false,
)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessionManager: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.hydrate()
            _state.value = AppState(
                isLoading = false,
                isAuthenticated = sessionManager.isAuthenticated,
            )
        }
    }
}
