package com.processoagil.jellystream.domain.model

import com.processoagil.jellystream.data.remote.dto.RemoteSubtitleInfoDto

/** Uma legenda encontrada em provedor remoto, pronta para baixar pelo servidor. */
data class RemoteSubtitle(
    val id: String,
    val providerName: String,
    val name: String,
    val downloadCount: Int?,
    val communityRating: Double?,
    val isHashMatch: Boolean,
    val isBrazilian: Boolean,
)

fun RemoteSubtitleInfoDto.toRemoteSubtitle(): RemoteSubtitle {
    val haystack = listOfNotNull(name, comment, author, threeLetterIso).joinToString(" ").lowercase()
    val brazilian = listOf("brazil", "brasil", "pt-br", "ptbr", "pob", "(br)").any { haystack.contains(it) }
    return RemoteSubtitle(
        id = id,
        providerName = providerName ?: "—",
        name = name?.takeIf { it.isNotBlank() } ?: (comment ?: "Legenda"),
        downloadCount = downloadCount,
        communityRating = communityRating,
        isHashMatch = isHashMatch,
        isBrazilian = brazilian,
    )
}
