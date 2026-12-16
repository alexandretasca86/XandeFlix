package com.processoagil.jellystream.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sinaliza que a sessão ficou inválida (401 — token expirado/revogado).
 * Usa StateFlow (não evento) para evitar corrida: um coletor que assina depois
 * do disparo ainda enxerga o estado atual e redireciona ao login.
 */
@Singleton
class AuthEventBus @Inject constructor() {
    private val _sessionInvalid = MutableStateFlow(false)
    val sessionInvalid: StateFlow<Boolean> = _sessionInvalid.asStateFlow()

    fun notifyUnauthorized() {
        _sessionInvalid.value = true
    }

    /** Chamado após o redirecionamento ao login, para não disparar de novo. */
    fun reset() {
        _sessionInvalid.value = false
    }
}
