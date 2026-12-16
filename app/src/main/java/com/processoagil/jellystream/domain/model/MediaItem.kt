package com.processoagil.jellystream.domain.model

import com.processoagil.jellystream.data.remote.dto.BaseItemDto

/**
 * Modelo de UI enxuto para exibição em grades/listas. Separa a camada de rede
 * (BaseItemDto, em PascalCase) da apresentação, já trazendo a URL de imagem pronta.
 */
data class MediaItem(
    val id: String,
    val name: String,
    val originalName: String?,
    val type: String?,
    val collectionType: String?,
    val year: Int?,
    val imageUrl: String?,
    val playedPercentage: Double? = null,  // progresso 0–100 (retomar), quando houver
    val played: Boolean = false,           // marcado como assistido
)

/**
 * Converte um item do Jellyfin em [MediaItem], montando a URL absoluta da imagem
 * "Primary". O endpoint de imagem é público (não exige token), então o Coil
 * consegue baixar direto. O parâmetro `tag` permite cache correto quando a arte muda.
 */
fun BaseItemDto.toMediaItem(serverUrl: String?): MediaItem {
    val primaryTag = imageTags?.get("Primary")
    val imageUrl = serverUrl?.let { base ->
        buildString {
            append(base)
            append("/Items/").append(id).append("/Images/Primary")
            append("?fillHeight=480&quality=90")
            if (primaryTag != null) append("&tag=").append(primaryTag)
        }
    }
    return MediaItem(
        id = id,
        name = name ?: "—",
        originalName = originalTitle,
        type = type,
        collectionType = collectionType,
        year = productionYear,
        imageUrl = imageUrl,
        playedPercentage = userData?.playedPercentage,
        played = userData?.played == true,
    )
}
