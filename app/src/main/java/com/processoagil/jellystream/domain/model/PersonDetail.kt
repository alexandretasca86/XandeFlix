package com.processoagil.jellystream.domain.model

import com.processoagil.jellystream.data.remote.dto.BaseItemDto

/** Detalhe de uma pessoa (ator/diretor): foto, biografia e — à parte — sua filmografia. */
data class PersonDetail(
    val id: String,
    val name: String,
    val overview: String?,
    val imageUrl: String?,
)

fun BaseItemDto.toPersonDetail(serverUrl: String?): PersonDetail {
    val media = toMediaItem(serverUrl)
    return PersonDetail(
        id = id,
        name = media.name,
        overview = overview,
        imageUrl = media.imageUrl,
    )
}
