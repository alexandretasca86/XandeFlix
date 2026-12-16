package com.processoagil.jellystream.domain.model

import com.processoagil.jellystream.data.remote.dto.BaseItemDto

/** Temporada de uma série. */
data class Season(
    val id: String,
    val name: String,
    val number: Int?,
)

/** Episódio de uma série (para a lista na tela de detalhe). */
data class Episode(
    val id: String,
    val name: String,
    val episodeNumber: Int?,
    val seasonNumber: Int?,
    val overview: String?,
    val imageUrl: String?,
    val runtimeMinutes: Int?,
    val played: Boolean,
    val resumePositionMs: Long,
)

fun BaseItemDto.toSeason(): Season = Season(
    id = id,
    name = name ?: "Temporada ${indexNumber ?: ""}".trim(),
    number = indexNumber,
)

fun BaseItemDto.toEpisode(serverUrl: String?): Episode {
    val imageUrl = imageTags?.get("Primary")?.let { tag ->
        serverUrl?.let { "$it/Items/$id/Images/Primary?tag=$tag&fillHeight=300&quality=90" }
    }
    return Episode(
        id = id,
        name = name ?: "Episódio ${indexNumber ?: ""}".trim(),
        episodeNumber = indexNumber,
        seasonNumber = parentIndexNumber,
        overview = overview,
        imageUrl = imageUrl,
        runtimeMinutes = runTimeTicks?.let { (it / 10_000_000L / 60L).toInt() },
        played = userData?.played == true,
        resumePositionMs = (userData?.playbackPositionTicks ?: 0L) / 10_000L,
    )
}
