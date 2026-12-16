package com.processoagil.jellystream.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Modelo genérico de item do Jellyfin. Quase tudo no Jellyfin é um BaseItem:
 * biblioteca (CollectionFolder), filme (Movie), série (Series), temporada (Season),
 * episódio (Episode) etc. O campo [type] discrimina.
 *
 * Mantemos só os campos básicos por enquanto — expandimos conforme as telas pedirem.
 */
@Serializable
data class BaseItemDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("OriginalTitle") val originalTitle: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("Container") val container: String? = null,

    // Hierarquia (série > temporada > episódio)
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("ParentId") val parentId: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,

    // Caminho do arquivo no servidor (Fields=Path). Usado para ordenar episódios
    // na mesma ordem (alfabética/natural) em que os arquivos estão na pasta.
    @SerialName("Path") val path: String? = null,

    // Duração em ticks (1 tick = 100 ns). 10_000_000 ticks = 1 segundo.
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,

    // Tags de imagem usadas para montar a URL de thumbnail/poster.
    @SerialName("ImageTags") val imageTags: Map<String, String>? = null,
    @SerialName("BackdropImageTags") val backdropImageTags: List<String>? = null,

    // Progresso de reprodução do usuário.
    @SerialName("UserData") val userData: UserItemDataDto? = null,

    // Trilhas de mídia (vídeo/áudio/legenda) — preenchido quando Fields=MediaStreams.
    @SerialName("MediaStreams") val mediaStreams: List<MediaStreamDto>? = null,

    // Metadados de catálogo (preenchidos com Fields=Genres,Studios,People,Tags,Taglines).
    @SerialName("Genres") val genres: List<String>? = null,
    @SerialName("Studios") val studios: List<NameGuidPair>? = null,
    @SerialName("People") val people: List<PersonDto>? = null,
    @SerialName("Tags") val tags: List<String>? = null,
    @SerialName("Taglines") val taglines: List<String>? = null,
    @SerialName("OfficialRating") val officialRating: String? = null,   // ex.: "14", "PG-13"
    @SerialName("CommunityRating") val communityRating: Double? = null, // ex.: 7.8
)

/** Pessoa do elenco/equipe (ator, diretor, roteirista, …). */
@Serializable
data class PersonDto(
    @SerialName("Name") val name: String? = null,
    @SerialName("Id") val id: String? = null,
    @SerialName("Role") val role: String? = null,          // personagem (para atores)
    @SerialName("Type") val type: String? = null,          // "Actor" | "Director" | "Writer" | "Producer"
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
)

/** Par nome+id usado por estúdios, gêneros como objetos, etc. */
@Serializable
data class NameGuidPair(
    @SerialName("Name") val name: String? = null,
    @SerialName("Id") val id: String? = null,
)

/**
 * Uma trilha dentro do arquivo de mídia: vídeo, áudio ou legenda.
 * Para legendas externas (arquivos .srt/.ass soltos), [isExternal] = true.
 */
@Serializable
data class MediaStreamDto(
    @SerialName("Type") val type: String,            // "Video" | "Audio" | "Subtitle"
    @SerialName("Index") val index: Int,
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("IsExternal") val isExternal: Boolean = false,
    @SerialName("IsDefault") val isDefault: Boolean = false,
    // Legenda de texto (srt/ass/ssa) — extraível para WebVTT pelo Jellyfin.
    // false em legendas de imagem (PGS/VOBSUB), que só funcionam "queimadas".
    @SerialName("IsTextSubtitleStream") val isTextSubtitleStream: Boolean = false,
)

@Serializable
data class UserItemDataDto(
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
)

/**
 * Envelope de resposta dos endpoints de listagem (GET /Users/{id}/Items etc.).
 */
@Serializable
data class BaseItemDtoQueryResult(
    @SerialName("Items") val items: List<BaseItemDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
    @SerialName("StartIndex") val startIndex: Int = 0,
)

/**
 * Segmento de mídia (abertura/créditos/recap) detectado por plugin (ex.: Intro Skipper).
 * [type] é string do enum do Jellyfin: "Intro", "Outro", "Recap", "Preview", "Commercial".
 * Tempos em ticks (1 tick = 100 ns; 10_000_000 ticks = 1 s).
 */
@Serializable
data class MediaSegmentDto(
    @SerialName("Type") val type: String? = null,
    @SerialName("StartTicks") val startTicks: Long = 0,
    @SerialName("EndTicks") val endTicks: Long = 0,
)

@Serializable
data class MediaSegmentDtoQueryResult(
    @SerialName("Items") val items: List<MediaSegmentDto> = emptyList(),
)
