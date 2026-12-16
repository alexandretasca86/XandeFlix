package com.processoagil.jellystream.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Resultado de busca de legenda em provedor remoto (OpenSubtitles etc.) via Jellyfin. */
@Serializable
data class RemoteSubtitleInfoDto(
    @SerialName("Id") val id: String,
    @SerialName("ProviderName") val providerName: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("Format") val format: String? = null,
    @SerialName("Author") val author: String? = null,
    @SerialName("Comment") val comment: String? = null,
    @SerialName("ThreeLetterISOLanguageName") val threeLetterIso: String? = null,
    @SerialName("IsHashMatch") val isHashMatch: Boolean = false,
    @SerialName("DownloadCount") val downloadCount: Int? = null,
    @SerialName("CommunityRating") val communityRating: Double? = null,
)
