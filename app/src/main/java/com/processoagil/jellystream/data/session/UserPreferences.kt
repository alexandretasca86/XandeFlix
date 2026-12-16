package com.processoagil.jellystream.data.session

import kotlinx.serialization.Serializable

/**
 * Preferências de um perfil, salvas localmente no aparelho (não no servidor).
 * Aplicadas automaticamente ao tocar/castar quando o usuário está ativo.
 */
@Serializable
data class UserPreferences(
    /** Código ISO do idioma de áudio preferido (ex.: "por", "eng"). null = usar o default do servidor. */
    val preferredAudioLanguage: String? = null,
    /** Código ISO do idioma de legenda preferido (ex.: "por", "eng"). null = legenda desligada. */
    val preferredSubtitleLanguage: String? = null,
    /** Tocar automaticamente o próximo episódio ao terminar. */
    val autoplayNext: Boolean = true,
)
