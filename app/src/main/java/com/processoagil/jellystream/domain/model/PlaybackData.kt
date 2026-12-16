package com.processoagil.jellystream.domain.model

/** Tudo que o player (local e Cast) precisa para reproduzir um item. */
data class PlaybackData(
    val itemId: String,
    val mediaSourceId: String,
    val serverBase: String,          // base usada pelo celular (ex.: Tailscale http://100.x:8096)
    val castBase: String,            // base usada pela Chromecast (LAN em casa, ou = serverBase)
    val streamUrl: String,
    val streamPath: String,
    val startPositionMs: Long,
    val externalSubtitles: List<ExternalSubtitle>,
    val title: String,
    val posterUrl: String?,
    val mimeType: String,
    // Cast: o Chromecast não toca HLS sem CORS; quando há transcode usamos MP4 progressivo.
    val castStreamPath: String = streamPath,
    val castMimeType: String = mimeType,
    val castIsTranscode: Boolean = false,
    // Seleção de áudio.
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioIndex: Int? = null,
    val isTranscoding: Boolean = false,
    val nextEpisodeId: String? = null,   // próximo episódio (para autoplay), se for série
    // Hierarquia (para montar a fila do Cast) e duração do item.
    val seriesId: String? = null,
    val seasonId: String? = null,
    val runTimeMs: Long = 0,
    // Segmentos detectados (Intro Skipper): abertura e início dos créditos, em ms.
    val introStartMs: Long? = null,
    val introEndMs: Long? = null,        // alvo do "Pular abertura"
    val outroStartMs: Long? = null,      // quando mostrar "Próximo episódio"
)

/**
 * Um item da FILA do Cast (playlist enviada à Chromecast, que avança sozinha).
 * [uri] já é a URL completa (base do Cast + caminho transcodificado, com legenda queimada).
 */
data class CastQueueItem(
    val itemId: String,
    val uri: String,
    val mimeType: String,
    val title: String,
    val posterUrl: String?,
    val runTimeMs: Long = 0,
)

/**
 * Legenda externa em WebVTT (o Chromecast só renderiza VTT; o ExoPlayer também aceita).
 * [path] é relativo (sem base) para montar a URL com o servidor local OU com a base de Cast.
 */
data class ExternalSubtitle(
    val serverIndex: Int,   // índice no Jellyfin (para "queimar" no vídeo no Cast)
    val path: String,
    val language: String?,
    val label: String,
)

/**
 * Uma trilha de áudio selecionável.
 * [serverIndex] = índice no Jellyfin (para recarregar/transcodificar com ela).
 * [ordinal] = posição entre as faixas de áudio (para override direto no ExoPlayer).
 */
data class AudioTrackOption(
    val serverIndex: Int,
    val ordinal: Int,
    val label: String,
    val language: String?,
)
