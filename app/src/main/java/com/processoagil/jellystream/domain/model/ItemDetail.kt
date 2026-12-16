package com.processoagil.jellystream.domain.model

import com.processoagil.jellystream.data.remote.dto.BaseItemDto

/** Detalhe de um item para a tela de detalhe (ficha completa, estilo Jellyfin web). */
data class ItemDetail(
    val id: String,
    val name: String,
    val type: String?,          // "Movie", "Series", "Episode", …
    val year: Int?,
    val overview: String?,
    val imageUrl: String?,
    val runtimeMinutes: Int?,
    val genres: List<String>,
    val tags: List<String>,
    val officialRating: String?,   // ex.: "14", "PG-13"
    val communityRating: Double?,  // ex.: 7.8
    val tagline: String?,
    val directors: List<String>,
    val writers: List<String>,
    val studios: List<String>,
    val cast: List<CastMember>,
)

/** Um membro do elenco (ator) com o personagem e a foto, quando disponível. */
data class CastMember(
    val id: String?,
    val name: String,
    val role: String?,
    val imageUrl: String?,
)

fun BaseItemDto.toItemDetail(serverUrl: String?): ItemDetail {
    val media = toMediaItem(serverUrl)
    val minutes = runTimeTicks?.let { (it / 10_000_000L / 60L).toInt() }
    val allPeople = people.orEmpty()

    fun personImage(personId: String?, tag: String?): String? =
        if (serverUrl != null && personId != null && tag != null) {
            "$serverUrl/Items/$personId/Images/Primary?fillHeight=300&quality=90&tag=$tag"
        } else {
            null
        }

    return ItemDetail(
        id = id,
        name = media.name,
        type = type,
        year = productionYear,
        overview = overview,
        imageUrl = media.imageUrl,
        runtimeMinutes = minutes,
        genres = genres.orEmpty(),
        tags = tags.orEmpty(),
        officialRating = officialRating,
        communityRating = communityRating,
        tagline = taglines.orEmpty().firstOrNull()?.takeIf { it.isNotBlank() },
        directors = allPeople.filter { it.type == "Director" }.mapNotNull { it.name },
        writers = allPeople.filter { it.type == "Writer" }.mapNotNull { it.name },
        studios = studios.orEmpty().mapNotNull { it.name },
        cast = allPeople.filter { it.type == "Actor" }.map {
            CastMember(
                id = it.id,
                name = it.name ?: "—",
                role = it.role?.takeIf { r -> r.isNotBlank() },
                imageUrl = personImage(it.id, it.primaryImageTag),
            )
        },
    )
}
