package com.processoagil.jellystream.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Resposta de GET /System/Info/Public — endpoint que NÃO exige autenticação.
 * Serve para validar se o endereço configurado (rede local / Tailscale) é
 * realmente um servidor Jellyfin acessível antes de tentar o login.
 */
@Serializable
data class PublicSystemInfoDto(
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("ProductName") val productName: String? = null,
    @SerialName("Id") val id: String? = null,
)
