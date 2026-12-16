package com.xandeflix.app.ui

import androidx.lifecycle.ViewModel
import com.xandeflix.app.data.session.AuthEventBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Expõe o estado de "sessão inválida" (401) para o NavHost redirecionar ao login. */
@HiltViewModel
class NavEventsViewModel @Inject constructor(
    private val authEventBus: AuthEventBus,
) : ViewModel() {
    val sessionInvalid: StateFlow<Boolean> = authEventBus.sessionInvalid

    fun onHandledLogout() = authEventBus.reset()
}
