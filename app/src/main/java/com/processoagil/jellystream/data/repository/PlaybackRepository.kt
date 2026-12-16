package com.processoagil.jellystream.data.repository

import com.processoagil.jellystream.data.remote.JellyfinApi
import com.processoagil.jellystream.data.remote.dto.BaseItemDto
import com.processoagil.jellystream.data.remote.dto.PlaybackProgressInfo
import com.processoagil.jellystream.domain.model.CastQueueItem
import com.processoagil.jellystream.data.remote.dto.PlaybackStartInfo
import com.processoagil.jellystream.data.remote.dto.PlaybackStopInfo
import com.processoagil.jellystream.data.session.SessionManager
import com.processoagil.jellystream.domain.model.AudioTrackOption
import com.processoagil.jellystream.domain.model.ExternalSubtitle
import com.processoagil.jellystream.domain.model.PlaybackData
import com.processoagil.jellystream.domain.model.SubtitleCue
import com.processoagil.jellystream.domain.model.parseVtt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackRepository @Inject constructor(
    private val api: JellyfinApi,
    private val sessionManager: SessionManager,
    private val json: Json,
) {
    // Cliente leve (timeout curto) só para testar se o servidor local está alcançável (Cast em casa).
    private val reachClient = OkHttpClient.Builder()
        .callTimeout(3, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .build()

    /**
     * Escolhe a base do Cast: usa o **endereço local** (LAN) se ele estiver alcançável — caso
     * de estar em casa; senão cai no [fallback] (domínio/servidor), para funcionar fora de casa.
     * Se não houver endereço local configurado, usa direto o [fallback].
     */
    suspend fun resolveCastBase(fallback: String): String {
        val local = sessionManager.castLocalUrl?.takeIf { it.isNotBlank() } ?: return fallback
        val reachable = withContext(Dispatchers.IO) {
            runCatching {
                reachClient.newCall(
                    Request.Builder().url("$local/System/Info/Public").build(),
                ).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
        return if (reachable) local else fallback
    }

    suspend fun loadPlayback(
        itemId: String,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        castMaxBitrate: Int = 20_000_000,
        castMaxWidth: Int = 1920,
        forceCastTranscode: Boolean = false,
    ): Result<PlaybackData> = runCatching {
        val userId = sessionManager.userId ?: error("Sessão expirada.")
        val server = sessionManager.serverUrl ?: error("Servidor não configurado.")
        val token = sessionManager.accessToken ?: error("Sem token de acesso.")
        val deviceId = sessionManager.deviceId
        // PlaySessionId novo a cada carga: força o Jellyfin a iniciar um transcode NOVO ao
        // trocar de áudio/legenda/qualidade. Sem isso ele reusa a sessão da deviceId e
        // ignora o AudioStreamIndex (servindo sempre o áudio inicial).
        val playSessionId = java.util.UUID.randomUUID().toString().replace("-", "")

        // Base do Cast = FALLBACK (servidor/domínio). Em casa, o app troca para o IP local
        // se ele estiver alcançável — decidido na hora de castar por resolveCastBase().
        val castBase = server

        val item = api.getItem(userId, itemId)
        val mediaSourceId = itemId

        // Próximo episódio (para autoplay), quando o item é um episódio de série.
        val nextEpisodeId = if (item.type == "Episode" && !item.seriesId.isNullOrBlank()) {
            runCatching {
                // Mesma ordem da tela de detalhes: ordem natural do nome do arquivo na pasta.
                val eps = api.getEpisodes(item.seriesId, userId, item.parentId).items
                    .sortedWith(
                        compareBy<BaseItemDto, String>(NATURAL_ORDER) { it.fileName() }
                            .thenBy { it.indexNumber ?: Int.MAX_VALUE },
                    )
                val idx = eps.indexOfFirst { it.id == itemId }
                if (idx in 0 until eps.size - 1) eps[idx + 1].id else null
            }.getOrNull()
        } else {
            null
        }

        // Trilhas de áudio disponíveis (para o seletor).
        val audioStreams = item.mediaStreams.orEmpty()
            .filter { it.type == "Audio" }
            .sortedBy { it.index }
        val audioTracks = audioStreams.mapIndexed { ordinal, s ->
            AudioTrackOption(
                serverIndex = s.index,
                ordinal = ordinal,
                label = s.displayTitle ?: s.title ?: s.language ?: "Áudio ${ordinal + 1}",
                language = s.language,
            )
        }
        val selectedAudioIndex = audioStreamIndex
            ?: audioStreams.firstOrNull { it.isDefault }?.index
            ?: audioStreams.firstOrNull()?.index

        // PlaybackInfo decide: direct play (compatível) ou transcode HLS (ex.: áudio DTS).
        val pbInfo = runCatching {
            api.getPlaybackInfo(itemId, userId, buildProfileBody(), audioStreamIndex)
        }.getOrNull()
        val transcodingUrl = pbInfo?.mediaSources?.firstOrNull()?.transcodingUrl

        val streamPath: String
        val mimeType: String
        if (!transcodingUrl.isNullOrBlank()) {
            // HLS transcodificado. Montamos a URL explicitamente (em vez de usar a
            // transcodingUrl devolvida pelo servidor) para GARANTIR que a faixa de áudio
            // escolhida seja aplicada — a transcodingUrl nem sempre carrega o AudioStreamIndex.
            // Vídeo é copiado quando já é H264/HEVC; só o áudio incompatível vira AAC.
            streamPath = buildString {
                append("/Videos/").append(itemId).append("/master.m3u8")
                append("?api_key=").append(token)
                append("&deviceId=").append(deviceId)
                append("&PlaySessionId=").append(playSessionId)
                append("&MediaSourceId=").append(mediaSourceId)
                append("&VideoCodec=h264,hevc&AudioCodec=aac")
                append("&SegmentContainer=ts&MinSegments=2")
                if (audioStreamIndex != null) append("&AudioStreamIndex=").append(audioStreamIndex)
            }
            mimeType = MIME_HLS
        } else {
            // Direct stream do arquivo original.
            streamPath = buildString {
                append("/Videos/").append(itemId).append("/stream")
                append("?static=true")
                append("&mediaSourceId=").append(mediaSourceId)
                append("&deviceId=").append(deviceId)
                append("&api_key=").append(token)
            }
            mimeType = containerToMime(item.container)
        }
        val streamUrl = server + streamPath

        // Caminho para o Cast. Híbrido de legenda:
        //  - quando o vídeo toca direto (sem transcode), a legenda vai como FAIXA VTT
        //    side-loaded (o Chromecast renderiza; sem queimar, troca instantânea) — por isso
        //    legenda NÃO força transcode aqui;
        //  - quando já há transcode (áudio/codec) ou qualidade forçada, a legenda é "queimada"
        //    no vídeo (único jeito confiável sobre HLS).
        val needsCastTranscode = !transcodingUrl.isNullOrBlank() || forceCastTranscode
        val castStreamPath = if (needsCastTranscode) {
            buildString {
                append("/Videos/").append(itemId).append("/master.m3u8")
                append("?api_key=").append(token)
                append("&deviceId=").append(deviceId)
                append("&PlaySessionId=").append(playSessionId)
                append("&MediaSourceId=").append(mediaSourceId)
                append("&VideoCodec=h264&AudioCodec=aac&MaxAudioChannels=2")
                // Qualidade do Cast escolhida (bitrate + resolução). Evita o downscale p/ 416px.
                append("&VideoBitrate=").append(castMaxBitrate)
                append("&MaxWidth=").append(castMaxWidth)
                append("&SegmentContainer=ts&MinSegments=2")
                if (audioStreamIndex != null) append("&AudioStreamIndex=").append(audioStreamIndex)
                if (subtitleStreamIndex != null) {
                    append("&SubtitleStreamIndex=").append(subtitleStreamIndex)
                    append("&SubtitleMethod=Encode")
                }
            }
        } else {
            streamPath // arquivo direto (mp4) — já toca no Chromecast
        }
        val castMime = if (needsCastTranscode) "application/x-mpegURL" else "video/mp4"

        // Legendas em WebVTT (Jellyfin converte SRT/ASS→VTT; funciona no ExoPlayer e no Chromecast).
        // Inclui tanto as externas (.srt/.ass soltos) quanto as EMBUTIDAS de texto no MKV —
        // o Jellyfin extrai ambas pelo mesmo endpoint Stream.vtt. Legendas de imagem
        // (PGS/VOBSUB, isTextSubtitleStream=false) ficam de fora: só funcionam "queimadas".
        val subtitles = item.mediaStreams.orEmpty()
            .filter { it.type == "Subtitle" && (it.isTextSubtitleStream || it.isExternal) }
            .map { s ->
                val path = buildString {
                    append("/Videos/").append(itemId).append("/").append(mediaSourceId)
                    append("/Subtitles/").append(s.index).append("/0/Stream.vtt")
                    append("?api_key=").append(token)
                }
                ExternalSubtitle(
                    serverIndex = s.index,
                    path = path,
                    language = s.language,
                    label = s.displayTitle ?: s.title ?: s.language ?: "Legenda",
                )
            }

        val startMs = (item.userData?.playbackPositionTicks ?: 0L) / TICKS_PER_MS

        // Segmentos detectados (Intro Skipper): abertura e início dos créditos.
        val segments = runCatching { api.getMediaSegments(itemId).items }.getOrDefault(emptyList())
        val intro = segments.firstOrNull { it.type.equals("Intro", ignoreCase = true) }
        val outro = segments.firstOrNull { it.type.equals("Outro", ignoreCase = true) }

        // Pôster do Cast: usa a base do Cast (a Chromecast precisa alcançar a imagem também).
        val posterUrl = item.imageTags?.get("Primary")?.let {
            "$castBase/Items/$itemId/Images/Primary?tag=$it&fillHeight=480&quality=90"
        }

        PlaybackData(
            itemId = itemId,
            mediaSourceId = mediaSourceId,
            serverBase = server,
            castBase = castBase,
            streamUrl = streamUrl,
            streamPath = streamPath,
            startPositionMs = startMs.coerceAtLeast(0),
            externalSubtitles = subtitles,
            title = item.name ?: "Reproduzindo",
            posterUrl = posterUrl,
            mimeType = mimeType,
            castStreamPath = castStreamPath,
            castMimeType = castMime,
            castIsTranscode = needsCastTranscode,
            audioTracks = audioTracks,
            selectedAudioIndex = selectedAudioIndex,
            isTranscoding = !transcodingUrl.isNullOrBlank(),
            nextEpisodeId = nextEpisodeId,
            seriesId = item.seriesId,
            seasonId = item.parentId,
            runTimeMs = (item.runTimeTicks ?: 0L) / TICKS_PER_MS,
            introStartMs = intro?.let { it.startTicks / TICKS_PER_MS },
            introEndMs = intro?.let { it.endTicks / TICKS_PER_MS },
            outroStartMs = outro?.let { it.startTicks / TICKS_PER_MS },
        )
    }

    /**
     * Monta a FILA do Cast (playlist) do episódio [fromItemId] até o fim da temporada, já com a
     * qualidade do Cast e a legenda/áudio preferidos QUEIMADOS por episódio. A Chromecast avança
     * sozinha por essa fila, independente do celular. O item atual fica no índice 0.
     */
    suspend fun buildCastQueue(
        seriesId: String,
        seasonId: String?,
        fromItemId: String,
        castBase: String,
        castMaxBitrate: Int,
        castMaxWidth: Int,
        preferredAudioLang: String?,
        preferredSubtitleLang: String?,
    ): Result<List<CastQueueItem>> = runCatching {
        val userId = sessionManager.userId ?: error("Sessão expirada.")
        val token = sessionManager.accessToken ?: error("Sem token de acesso.")
        val deviceId = sessionManager.deviceId
        val eps = api.getEpisodes(seriesId, userId, seasonId, "MediaStreams,Path").items
            .sortedWith(
                compareBy<BaseItemDto, String>(NATURAL_ORDER) { it.fileName() }
                    .thenBy { it.indexNumber ?: Int.MAX_VALUE },
            )
        val startIdx = eps.indexOfFirst { it.id == fromItemId }
        val slice = if (startIdx >= 0) eps.drop(startIdx) else eps
        slice.map { ep ->
            buildCastQueueItem(
                ep, castBase, token, deviceId, castMaxBitrate, castMaxWidth,
                preferredAudioLang, preferredSubtitleLang,
            )
        }
    }

    private fun buildCastQueueItem(
        ep: BaseItemDto,
        castBase: String,
        token: String,
        deviceId: String,
        bitrate: Int,
        maxWidth: Int,
        audioLang: String?,
        subLang: String?,
    ): CastQueueItem {
        val id = ep.id
        val streams = ep.mediaStreams.orEmpty()
        val audioStreams = streams.filter { it.type == "Audio" }
        val audioIdx = audioLang
            ?.let { lang -> audioStreams.firstOrNull { langFamily(it.language) == langFamily(lang) }?.index }
            ?: audioStreams.firstOrNull { it.isDefault }?.index
            ?: audioStreams.firstOrNull()?.index
        val subIdx = subLang?.let { lang ->
            streams.filter { it.type == "Subtitle" }
                .firstOrNull { langFamily(it.language) == langFamily(lang) }?.index
        }
        val playSessionId = java.util.UUID.randomUUID().toString().replace("-", "")
        val path = buildString {
            append("/Videos/").append(id).append("/master.m3u8")
            append("?api_key=").append(token)
            append("&deviceId=").append(deviceId)
            append("&PlaySessionId=").append(playSessionId)
            append("&MediaSourceId=").append(id)
            append("&VideoCodec=h264&AudioCodec=aac&MaxAudioChannels=2")
            append("&VideoBitrate=").append(bitrate)
            append("&MaxWidth=").append(maxWidth)
            append("&SegmentContainer=ts&MinSegments=2")
            if (audioIdx != null) append("&AudioStreamIndex=").append(audioIdx)
            if (subIdx != null) {
                append("&SubtitleStreamIndex=").append(subIdx)
                append("&SubtitleMethod=Encode")
            }
        }
        val poster = ep.imageTags?.get("Primary")?.let {
            "$castBase/Items/$id/Images/Primary?tag=$it&fillHeight=480&quality=90"
        }
        return CastQueueItem(
            itemId = id,
            uri = castBase + path,
            mimeType = MIME_HLS,
            title = ep.name ?: "Episódio",
            posterUrl = poster,
            runTimeMs = (ep.runTimeTicks ?: 0L) / TICKS_PER_MS,
        )
    }

    private fun langFamily(code: String?): String {
        val c = code?.lowercase()?.substringBefore('-') ?: return ""
        return when (c) {
            "por", "pt", "pob" -> "pt"
            "eng", "en" -> "en"
            "spa", "es" -> "es"
            else -> c
        }
    }

    /** Baixa e interpreta uma legenda WebVTT (caminho relativo) para renderização própria. */
    suspend fun fetchSubtitleCues(path: String): Result<List<SubtitleCue>> = runCatching {
        parseVtt(api.getSubtitle(path).string())
    }

    /** Corpo do PlaybackInfo: { "DeviceProfile": {...} }. */
    private fun buildProfileBody(): JsonObject = buildJsonObject {
        put("DeviceProfile", json.parseToJsonElement(DEVICE_PROFILE))
    }

    /** Deriva o content-type a partir do container do Jellyfin (para o Cast). */
    private fun containerToMime(container: String?): String =
        when (container?.substringBefore(',')?.trim()?.lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts", "m2ts" -> "video/mp2t"
            else -> "video/mp4"
        }

    suspend fun reportStart(itemId: String, mediaSourceId: String, positionMs: Long) {
        runCatching {
            api.reportPlaybackStart(PlaybackStartInfo(itemId, mediaSourceId, positionMs * TICKS_PER_MS))
        }
    }

    suspend fun reportProgress(itemId: String, mediaSourceId: String, positionMs: Long, isPaused: Boolean) {
        runCatching {
            api.reportPlaybackProgress(
                PlaybackProgressInfo(itemId, mediaSourceId, positionMs * TICKS_PER_MS, isPaused),
            )
        }
    }

    suspend fun reportStopped(itemId: String, mediaSourceId: String, positionMs: Long) {
        runCatching {
            api.reportPlaybackStopped(PlaybackStopInfo(itemId, mediaSourceId, positionMs * TICKS_PER_MS))
        }
    }

    private companion object {
        const val MIME_SRT = "application/x-subrip"
        const val MIME_SSA = "text/x-ssa"
        const val MIME_HLS = "application/x-mpegURL"
        const val TICKS_PER_MS = 10_000L

        // Direct play apenas para áudio universalmente suportado (AAC/MP3);
        // o resto (DTS, TrueHD, etc.) é transcodificado para AAC via HLS.
        // Vídeo H264/HEVC é copiado (sem re-encodar) quando possível.
        const val DEVICE_PROFILE = """
        {"MaxStreamingBitrate":120000000,
         "DirectPlayProfiles":[
           {"Container":"mp4,m4v","Type":"Video","VideoCodec":"h264,hevc","AudioCodec":"aac,mp3"},
           {"Container":"mkv","Type":"Video","VideoCodec":"h264,hevc","AudioCodec":"aac,mp3"}],
         "TranscodingProfiles":[
           {"Container":"ts","Type":"Video","Protocol":"hls","VideoCodec":"h264","AudioCodec":"aac","Context":"Streaming","MaxAudioChannels":"2","MinSegments":"1","BreakOnNonKeyFrames":true}],
         "CodecProfiles":[],"ContainerProfiles":[],
         "SubtitleProfiles":[
           {"Format":"vtt","Method":"Hls"},
           {"Format":"srt","Method":"External"},
           {"Format":"ass","Method":"External"},
           {"Format":"subrip","Method":"External"}]}
        """
    }
}
