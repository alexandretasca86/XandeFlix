package com.processoagil.jellystream.data.session

import kotlinx.serialization.Serializable

/**
 * Uma conta salva (perfil) — servidor + usuário + token do Jellyfin.
 * Guardamos o token para permitir a troca instantânea entre usuários, sem re-login.
 */
@Serializable
data class Account(
    val userId: String,
    val userName: String,
    val serverUrl: String,
    val token: String,
    val avatarTag: String? = null,
) {
    /** URL da foto do usuário no Jellyfin (ou null se não tiver). */
    val avatarUrl: String?
        get() = avatarTag?.let { "$serverUrl/Users/$userId/Images/Primary?tag=$it&quality=90" }
}
