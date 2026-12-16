package com.processoagil.jellystream.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Resposta de POST /Items/{id}/PlaybackInfo. O Jellyfin decide, com base no
 * DeviceProfile enviado, se o item toca direto ou precisa transcodificar — e
 * quando precisa, já devolve a [MediaSourceInfo.transcodingUrl] (HLS) pronta.
 */
@Serializable
data class PlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<MediaSourceInfo> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null,
)

@Serializable
data class MediaSourceInfo(
    @SerialName("Id") val id: String? = null,
    @SerialName("SupportsDirectStream") val supportsDirectStream: Boolean = false,
    @SerialName("SupportsTranscoding") val supportsTranscoding: Boolean = false,
    @SerialName("TranscodingUrl") val transcodingUrl: String? = null,
)
